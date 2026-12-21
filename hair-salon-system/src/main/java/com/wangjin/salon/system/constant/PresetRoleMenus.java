package com.wangjin.salon.system.constant;

import com.wangjin.salon.system.model.entity.SysMenu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 租户开通角色模板：按权限标识授权并补齐父级菜单，不依赖固定菜单ID。
 * 与 data.sql 的预置角色授权同步维护，由 BootstrapDataIntegrationTest 校验一致性。
 */
public final class PresetRoleMenus {

    /** 店长负责日常门店运营；支付密钥、积分开关、提成规则/月结及角色授权交由租户管理员。 */
    private static final Set<String> MANAGER_PERMISSIONS = Set.of(
            "system:user:list", "system:user:view", "system:user:add", "system:user:edit",
            "system:user:delete", "system:user:password", "system:user:status",
            "system:dept:list", "system:dept:view", "system:dept:add", "system:dept:edit",
            "biz:store:list", "biz:store:view", "biz:store:edit",
            "biz:member:list", "biz:member:view", "biz:member:add", "biz:member:edit",
            "biz:member:delete", "biz:member:tag",
            "biz:memberBalance:adjust", "biz:memberBalance:log", "biz:memberPoint:adjust", "biz:memberPoint:log",
            "biz:memberLevel:list", "biz:memberLevel:view", "biz:memberLevel:add", "biz:memberLevel:edit", "biz:memberLevel:delete",
            "biz:memberTag:list", "biz:memberTag:view", "biz:memberTag:add", "biz:memberTag:edit", "biz:memberTag:delete",
            "biz:serviceCategory:list", "biz:serviceCategory:view", "biz:serviceCategory:add", "biz:serviceCategory:edit", "biz:serviceCategory:delete",
            "biz:serviceItem:list", "biz:serviceItem:view", "biz:serviceItem:add", "biz:serviceItem:edit", "biz:serviceItem:delete",
            "biz:goodsCategory:list", "biz:goodsCategory:view", "biz:goodsCategory:add", "biz:goodsCategory:edit", "biz:goodsCategory:delete",
            "biz:goods:list", "biz:goods:view", "biz:goods:add", "biz:goods:edit", "biz:goods:delete",
            "biz:order:list", "biz:order:view", "biz:order:add", "biz:order:pay", "biz:order:cancel", "biz:order:refund", "biz:order:staff-edit",
            "biz:recharge:list", "biz:recharge:view", "biz:recharge:add", "biz:recharge:refund",
            "biz:rechargeActivity:list", "biz:rechargeActivity:view", "biz:rechargeActivity:add", "biz:rechargeActivity:edit", "biz:rechargeActivity:delete",
            "biz:memberSettings:list", "biz:finance:list", "biz:finance:settle", "biz:finance:export", "biz:report:list",
            "biz:pay:reconcile:view", "biz:pay:reconcile:import", "biz:pay:reconcile:confirm",
            "biz:douyin:list", "biz:douyin:verify",
            "biz:roster:list", "biz:agenda:list", "biz:agenda:book", "biz:myWork:list", "biz:commission:list", "biz:commission:confirm", "biz:douyin:cancel", "biz:douyin:settle", "biz:douyin:bind", "biz:agenda:shift"
    );

    /** 员工负责接待、收银及本人业绩查看；不授权退款、调资、配置及全店财务。 */
    private static final Set<String> STAFF_PERMISSIONS = Set.of(
            "biz:store:list", "biz:store:view",
            "biz:member:list", "biz:member:view", "biz:member:add", "biz:member:edit", "biz:member:tag",
            "biz:memberBalance:log", "biz:memberPoint:log",
            "biz:serviceCategory:list", "biz:serviceCategory:view", "biz:serviceItem:list", "biz:serviceItem:view",
            "biz:goodsCategory:list", "biz:goodsCategory:view", "biz:goods:list", "biz:goods:view",
            "biz:order:list", "biz:order:view", "biz:order:add", "biz:order:pay",
            "biz:recharge:list", "biz:recharge:view", "biz:douyin:list", "biz:douyin:verify",
            "biz:roster:list", "biz:agenda:list", "biz:agenda:book", "biz:myWork:list", "biz:commission:list"
    );

    private PresetRoleMenus() {
    }

    public static List<Long> resolve(RoleCodes role, List<SysMenu> menus) {
        Map<Long, SysMenu> byId = new HashMap<>();
        menus.forEach(menu -> byId.put(menu.getId(), menu));
        Set<Long> selected = new LinkedHashSet<>();
        for (SysMenu menu : menus) {
            if (!allows(role, menu.getPerm())) {
                continue;
            }
            SysMenu current = menu;
            while (current != null && selected.add(current.getId())) {
                current = byId.get(current.getParentId());
            }
        }
        return new ArrayList<>(selected);
    }

    private static boolean allows(RoleCodes role, String permission) {
        if (role == RoleCodes.ROOT) {
            return true;
        }
        if (permission == null || permission.isBlank()) {
            return false;
        }
        return switch (role) {
            // 菜单/字典属于平台共享配置，租户管理员只管理本租户的用户、角色、部门及业务。
            case TENANT_ADMIN -> permission.startsWith("biz:") || permission.startsWith("system:user:")
                    || permission.startsWith("system:role:") || permission.startsWith("system:dept:");
            case STORE_MANAGER -> MANAGER_PERMISSIONS.contains(permission);
            case STORE_STAFF -> STAFF_PERMISSIONS.contains(permission);
            default -> false;
        };
    }
}
