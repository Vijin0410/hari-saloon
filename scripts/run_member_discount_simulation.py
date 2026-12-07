#!/usr/bin/env python3
"""会员优惠真实业务链验收；默认随机schema，--persist仅新建专用租户。"""
import argparse
from datetime import date, datetime
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import sys
from urllib.parse import urlsplit, parse_qs
import uuid
from zoneinfo import ZoneInfo


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--persist', action='store_true')
    parser.add_argument('--tenant-code')
    parser.add_argument('--skip-build', action='store_true', help='仅用于代码已编译后的重复验收')
    parser.add_argument('--baseline', action='store_true', help='在本次随机schema及唯一目录回归原无折扣模拟器')
    parser.add_argument('--start-date', default='2026-10-01', help='优惠模拟的历史月份首日，如2026-07-01；跨度至两个月后首日')
    args = parser.parse_args()
    try:
        start = date.fromisoformat(args.start_date)
        month_index = start.year * 12 + start.month - 1 + 2
        end = date(month_index // 12, month_index % 12 + 1, 1)
        if start.day != 1 or end > datetime.now(ZoneInfo('Asia/Shanghai')).date():
            parser.error('--start-date必须为历史月份首日，且两个月后的首日不能晚于今天')
    except ValueError:
        parser.error('--start-date须为YYYY-MM-DD格式的有效日期')
    if args.baseline and args.start_date != '2026-10-01':
        parser.error('--start-date仅适用于会员优惠模拟，不能改原无折扣基准日期')
    if args.baseline and args.persist:
        parser.error('--baseline只允许随机临时schema，不允许持久模式')
    root = Path(__file__).resolve().parents[1]
    run_id = datetime.now(ZoneInfo('Asia/Shanghai')).strftime('%Y%m%d_%H%M%S_') + uuid.uuid4().hex[:10]
    output = root / 'hair-salon-service/target/business-simulation/member-discount' / run_id
    output.mkdir(parents=True, exist_ok=False)
    summary = {'runId': run_id, 'mode': 'persistent' if args.persist else 'temporary-schema',
               'timezone': 'Asia/Shanghai', 'realPlatformPayments': False, 'status': 'STARTING',
               'startDate': start.isoformat(), 'endDate': end.isoformat()}
    schema = None
    created = False
    params = None
    exit_code = 1
    try:
        import psycopg
        from psycopg import sql
        import yaml
        resources = root / 'hair-salon-boot/src/main/resources'
        profile = yaml.safe_load((resources / 'application.yml').read_text(encoding='utf-8'))['spring']['profiles']['active']
        config = yaml.safe_load((resources / f'application-{profile}.yml').read_text(encoding='utf-8'))['spring']['datasource']
        parsed = urlsplit(config['url'].removeprefix('jdbc:'))
        if parsed.hostname not in {'localhost', '127.0.0.1', '::1'}:
            raise RuntimeError('拒绝非本机数据库')
        if 'currentSchema' in parse_qs(parsed.query):
            raise RuntimeError('profile含currentSchema，请先明确本机基础连接，避免写错schema')
        java = subprocess.run(['java', '-version'], capture_output=True, text=True, check=True)
        if not re.search(r'version "17[.\"]', java.stderr + java.stdout):
            raise RuntimeError('必须使用Java17')
        params = dict(host=parsed.hostname, port=parsed.port or 5432, dbname=parsed.path.lstrip('/'),
                      user=str(config['username']), password=str(config['password']), connect_timeout=5)
        tenant = args.tenant_code or ('discount_' + run_id)
        if not re.fullmatch(r'[A-Za-z0-9_]{1,64}', tenant):
            raise RuntimeError('tenant-code须为1至64位字母数字下划线')
        # 持久模式必须先完成至少一次同版本的隔离验收。
        revision = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=root, text=True).strip()
        summary.update(codeRevision=revision, tenantCode=tenant,
                       worktree=subprocess.check_output(['git', 'status', '--short'], cwd=root, text=True))
        source_hash = hashlib.sha256()
        for folder in ['hair-salon-service/src', 'hair-salon-system/src', 'hair-salon-boot/src/main/resources', 'frontend/src']:
            for file in sorted((root / folder).rglob('*')):
                if file.is_file():
                    source_hash.update(str(file.relative_to(root)).encode())
                    source_hash.update(file.read_bytes())
        summary['sourceFingerprint'] = source_hash.hexdigest()
        if args.persist:
            previous = [json.loads(p.read_text(encoding='utf-8')) for p in output.parent.glob('*/run-summary.json')]
            if not any(s.get('mode') == 'temporary-schema' and s.get('status') == 'PASSED'
                       and s.get('sourceFingerprint') == summary['sourceFingerprint']
                       and s.get('startDate') == start.isoformat()
                       and s.get('endDate') == end.isoformat()
                       and s.get('workload') != 'original-no-discount-baseline'
                       and s.get('temporarySchemaCleaned') for s in previous):
                raise RuntimeError('必须先以当前源码完成默认随机schema验收')
        persistent = root / 'hair-salon-service/target/business-simulation/persistent'
        def hashes():
            return {str(p.relative_to(persistent)): hashlib.sha256(p.read_bytes()).hexdigest()
                    for p in persistent.rglob('*') if p.is_file()} if persistent.exists() else {}
        before = hashes()
        password = 'Discount!' + secrets.token_urlsafe(20) + '7a'
        with psycopg.connect(**params, autocommit=True) as conn:
            if args.persist and conn.execute('SELECT count(*) FROM public.sys_tenant WHERE code=%s', (tenant,)).fetchone()[0]:
                raise RuntimeError('租户编码已存在，拒绝覆盖')
            if args.persist and not conn.execute("SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='salon_order_item' AND column_name='commissionable'").fetchone():
                raise RuntimeError('现有业务schema尚未部署sql/update.sql中的订单行提成资格快照区块（2026-12-04）；不自动修改业务库结构')
        log = output / 'execution.log'
        if not args.skip_build:
            with log.open('w', encoding='utf-8') as stream:
                subprocess.run(['mvn.cmd', '-q', '-pl', 'hair-salon-service', '-am', 'test-compile', '-DskipTests'],
                               cwd=root, stdout=stream, stderr=subprocess.STDOUT, check=True)
        classpath = output / 'classpath.local.txt'
        subprocess.run(['mvn.cmd', '-q', '-pl', 'hair-salon-service', 'dependency:build-classpath',
                        '-Dmdep.includeScope=test', f'-Dmdep.outputFile={classpath}'], cwd=root, check=True,
                       stdout=subprocess.DEVNULL)
        dependencies = [p for p in classpath.read_text().strip().split(os.pathsep)
                        if 'hair-salon-system' not in p and 'hair-salon-service' not in p]
        cp = os.pathsep.join([str(root / f'{m}/target/{d}') for m, d in
                             [('hair-salon-service', 'test-classes'), ('hair-salon-service', 'classes'),
                              ('hair-salon-system', 'classes')]] + dependencies)
        jdbc = config['url']
        if not args.persist:
            schema = 'member_discount_trial_' + uuid.uuid4().hex
            with psycopg.connect(**params, autocommit=True) as conn:
                conn.execute(sql.SQL('CREATE SCHEMA {}').format(sql.Identifier(schema)))
                created = True
                conn.execute(sql.SQL('SET search_path TO {}').format(sql.Identifier(schema)))
                conn.execute((resources / 'schema.sql').read_text(encoding='utf-8'))
                conn.execute((resources / 'init_data.sql').read_text(encoding='utf-8'))
            jdbc += ('&' if '?' in jdbc else '?') + 'currentSchema=' + schema
        env = os.environ.copy()
        env.update(SALON_SIM_DB_URL=jdbc, SALON_SIM_DB_USER=str(config['username']), SALON_SIM_DB_PASSWORD=str(config['password']),
                   SALON_DISCOUNT_TENANT=tenant, SALON_DISCOUNT_PASSWORD=password, SALON_DISCOUNT_OUTPUT=str(output),
                   SALON_DISCOUNT_START_DATE=start.isoformat())
        if args.baseline:
            env.update(SALON_SIMULATION_ENABLED='true', SALON_SIMULATION_TENANT_CODE=tenant,
                       SALON_SIMULATION_PASSWORD=password, SALON_SIMULATION_OUTPUT=str(output))
        if args.persist:
            (output / 'accounts.local.json').write_text(json.dumps({'tenantCode': tenant, 'username': 'accept_admin', 'password': password}), encoding='utf-8')
        print(json.dumps({'runId': run_id, 'output': str(output), 'schema': schema, 'mode': summary['mode']}, ensure_ascii=False), flush=True)
        with log.open('a', encoding='utf-8') as stream:
            result = subprocess.run(['java', '-Duser.timezone=Asia/Shanghai', '-Dfile.encoding=UTF-8', '-cp', cp,
                                     'com.wangjin.salon.service.' + ('ProductionSimulation' if args.baseline else 'MemberDiscountSimulation')], cwd=root, env=env,
                                    stdout=stream, stderr=subprocess.STDOUT)
        if args.baseline:
            differences = json.loads((output / 'differences.json').read_text(encoding='utf-8'))
            summary.update(status='PASSED' if result.returncode == 0 and not differences else 'FAILED',
                           workload='original-no-discount-baseline', differences=len(differences))
        else:
            summary.update(json.loads((output / 'run-summary.json').read_text(encoding='utf-8')))
        summary['originalPersistentFilesUnchanged'] = before == hashes()
        if not summary['originalPersistentFilesUnchanged']:
            raise RuntimeError('原persistent文件指纹发生变化')
        exit_code = result.returncode
    except Exception as exc:
        summary.update(status='FAILED', error=type(exc).__name__ + ': ' + str(exc))
        print('执行失败：' + type(exc).__name__ + '；请检查本次输出目录。', file=sys.stderr)
    finally:
        if schema and created and re.fullmatch(r'member_discount_trial_[0-9a-f]{32}', schema):
            try:
                with psycopg.connect(**params, autocommit=True) as conn:
                    conn.execute(sql.SQL('DROP SCHEMA {} CASCADE').format(sql.Identifier(schema)))
                summary['temporarySchemaCleaned'] = True
            except Exception:
                summary.update(status='FAILED', temporarySchemaCleaned=False)
        (output / 'run-summary.json').write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding='utf-8')
        print(json.dumps({'status': summary['status'], 'output': str(output)}, ensure_ascii=False))
    return exit_code if summary['status'] == 'PASSED' else 1


if __name__ == '__main__':
    sys.exit(main())
