"""从 data.sql 汇总生产种子；同时从 Java 角色模板生成 SQL，避免授权清单漂移。"""
from pathlib import Path
import argparse
import re

ROOT = Path(__file__).resolve().parents[1]
RESOURCES = ROOT / "hair-salon-boot/src/main/resources"
POLICY = ROOT / "hair-salon-system/src/main/java/com/wangjin/salon/system/constant/PresetRoleMenus.java"
ROLE_BEGIN = "-- @preset-role-menus-begin"
ROLE_END = "-- @preset-role-menus-end"
DEV_BEGIN = "-- @development-begin"
DEV_END = "-- @development-end"


def permissions(name):
    source = POLICY.read_text(encoding="utf-8")
    block = re.search(rf"{name}\s*=\s*Set\.of\((.*?)\n    \);", source, re.S)
    if block is None:
        raise ValueError(f"找不到角色权限清单：{name}")
    values = re.findall(r'"([a-zA-Z0-9:_-]+)"', block.group(1))
    if not values or len(values) != len(set(values)):
        raise ValueError(f"角色权限不能为空或重复：{name}")
    return values


def role_sql():
    manager = ",\n          ".join("'" + value + "'" for value in permissions("MANAGER_PERMISSIONS"))
    staff = ",\n          ".join("'" + value + "'" for value in permissions("STAFF_PERMISSIONS"))
    return f"""{ROLE_BEGIN}
-- 由 scripts/sync_init_data.py 按 PresetRoleMenus 生成；所有菜单插入完成后才授权。
-- 只补充缺失授权，不覆盖已有角色的人工配置；新建租户由相同 Java 模板初始化。
WITH RECURSIVE selected(role_id, menu_id) AS (
    SELECT r.id, m.id FROM sys_role r CROSS JOIN sys_menu m
    WHERE r.deleted = 0 AND m.deleted = 0 AND (
        (r.code = 'ROOT' AND r.tenant_id = 1)
        OR (r.code = 'TENANT_ADMIN' AND (
            m.perm LIKE 'biz:%' OR m.perm LIKE 'system:user:%'
            OR m.perm LIKE 'system:role:%' OR m.perm LIKE 'system:dept:%'))
        OR (r.code = 'STORE_MANAGER' AND m.perm IN (
          {manager}))
        OR (r.code = 'STORE_STAFF' AND m.perm IN (
          {staff}))
    )
    UNION
    SELECT s.role_id, parent.id FROM selected s
    JOIN sys_menu child ON child.id = s.menu_id
    JOIN sys_menu parent ON parent.id = child.parent_id AND parent.deleted = 0
)
INSERT INTO sys_role_menu(role_id, menu_id, type)
SELECT role_id, menu_id, 1 FROM selected
ON CONFLICT (role_id, menu_id, type) DO NOTHING;
{ROLE_END}"""


def render(data):
    data, count = re.subn(re.escape(ROLE_BEGIN) + r".*?" + re.escape(ROLE_END),
                         lambda _: role_sql(), data, flags=re.S)
    if count != 1:
        raise ValueError("data.sql 必须有且仅有一个角色授权区块")
    lines = []
    development = False
    for line in data.splitlines(keepends=True):
        if line.strip() == DEV_BEGIN:
            if development:
                raise ValueError("开发数据区块不能嵌套")
            development = True
        elif line.strip() == DEV_END:
            if not development:
                raise ValueError("开发数据结束标记缺少起始标记")
            development = False
        elif not development:
            lines.append(line)
    if development:
        raise ValueError("开发数据区块缺少结束标记")
    production = "".join(lines)
    production = production.replace("-- 开发汇总种子：包含系统数据、模板及开发租户示例；生产请执行 init_data.sql。",
        "-- 生产初始化种子：由 scripts/sync_init_data.py 从 data.sql 生成，请勿单独修改。\n"
        "-- 新库只需依次执行 schema.sql、init_data.sql；正式租户由开通服务创建。")
    production = re.sub(r"\n{3,}", "\n\n", production)
    return data, production


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="只校验生成文件是否同步")
    args = parser.parse_args()
    data_path = RESOURCES / "data.sql"
    data, production = render(data_path.read_text(encoding="utf-8"))
    targets = {data_path: data, RESOURCES / "init_data.sql": production}
    for path, expected in targets.items():
        if args.check:
            if not path.exists() or path.read_text(encoding="utf-8") != expected:
                raise SystemExit(f"{path.name} 未同步，请运行 python scripts/sync_init_data.py")
        else:
            path.write_text(expected, encoding="utf-8")
    print("SQL 种子与角色模板已同步" if not args.check else "SQL 种子与角色模板一致")


if __name__ == "__main__":
    main()
