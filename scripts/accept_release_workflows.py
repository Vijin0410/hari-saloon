#!/usr/bin/env python3
"""构建并启动本机隔离schema应用，验收四角色HTTP流程并清理；不连接真实支付渠道。"""
import argparse
import json
import os
import socket
import subprocess
import time
import re
from datetime import datetime, timedelta
from decimal import Decimal
from pathlib import Path
from urllib.error import HTTPError
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, urlopen
from zoneinfo import ZoneInfo
import psycopg
from psycopg import sql
import yaml
import uuid

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / 'hair-salon-service/target/task126-acceptance'
STATE = {}
BASE = 'http://127.0.0.1:8082'
CASES = []


def database_config():
    resources = ROOT / 'hair-salon-boot/src/main/resources'
    profile = yaml.safe_load((resources / 'application.yml').read_text(encoding='utf-8'))['spring']['profiles']['active']
    return yaml.safe_load((resources / f'application-{profile}.yml').read_text(encoding='utf-8'))


def connect_database():
    cfg = database_config()['spring']['datasource']
    parsed = urlsplit(cfg['url'].removeprefix('jdbc:'))
    assert parsed.hostname in ('localhost', '127.0.0.1', '::1'), '只允许本机测试库'
    return psycopg.connect(host=parsed.hostname, port=parsed.port or 5432, dbname=parsed.path[1:],
                           user=cfg['username'], password=str(cfg['password']), autocommit=True)


def redis_command(db, command):
    cfg = database_config().get('spring', {}).get('data', {}).get('redis', {})
    host, port = cfg.get('host', '127.0.0.1'), cfg.get('port', 6379)
    assert host in ('localhost', '127.0.0.1', '::1'), '只允许本机Redis'
    def execute(stream, *args):
        values = [str(a).encode() for a in args]
        stream.write(b'*' + str(len(values)).encode() + b'\r\n' + b''.join(b'$' + str(len(v)).encode() + b'\r\n' + v + b'\r\n' for v in values))
        stream.flush()
        line = stream.readline()
        if line.startswith(b'-'): raise RuntimeError('Redis测试连接失败')
        return line[1:].strip().decode()
    with socket.create_connection((host, port), timeout=5) as sock, sock.makefile('rwb') as stream:
        if cfg.get('password'): execute(stream, 'AUTH', cfg['password'])
        execute(stream, 'SELECT', db)
        return execute(stream, command)


def prepare(skip_build):
    OUTPUT.mkdir(parents=True, exist_ok=True)
    with socket.socket() as probe:
        try: probe.bind(('127.0.0.1', 8082))
        except OSError as exc: raise RuntimeError('8082已被占用；不会接管其他运行中的服务') from exc
    if not skip_build:
        with (OUTPUT / 'build.log').open('w', encoding='utf-8') as log:
            subprocess.run(['mvn.cmd', '-q', 'package', '-DskipTests'], cwd=ROOT, stdout=log, stderr=subprocess.STDOUT, check=True)
    configured_db = database_config().get('spring', {}).get('data', {}).get('redis', {}).get('database', 0)
    redis_db = next((db for db in range(15, 0, -1) if db != configured_db and redis_command(db, 'DBSIZE') == '0'), None)
    if redis_db is None: raise RuntimeError('没有空闲Redis测试库')
    STATE.update(schema='http126_' + uuid.uuid4().hex, password='Acceptance!' + uuid.uuid4().hex + '7a', redisDb=redis_db, redisWasEmpty=True)
    resources = ROOT / 'hair-salon-boot/src/main/resources'
    with connect_database() as conn:
        conn.execute(sql.SQL('CREATE SCHEMA {}').format(sql.Identifier(STATE['schema'])))
        conn.execute(sql.SQL('SET search_path TO {}').format(sql.Identifier(STATE['schema'])))
        conn.execute((resources / 'schema.sql').read_text(encoding='utf-8'))
        conn.execute((resources / 'init_data.sql').read_text(encoding='utf-8'))
        conn.execute('UPDATE sys_user SET password=%s,last_password_change_time=CURRENT_TIMESTAMP WHERE id=1', ('{noop}' + STATE['password'],))
    cfg = database_config()['spring']['datasource']
    temp = OUTPUT / 'temp'; temp.mkdir(exist_ok=True)
    env = os.environ.copy()
    env.update(SPRING_DATASOURCE_URL=cfg['url'] + ('&' if '?' in cfg['url'] else '?') + 'currentSchema=' + STATE['schema'],
               SPRING_DATASOURCE_USERNAME=str(cfg['username']), SPRING_DATASOURCE_PASSWORD=str(cfg['password']),
               SPRING_DATA_REDIS_DATABASE=str(redis_db), SERVER_PORT='8082', WJ_MINIO_CREATE_BUCKET_IF_MISSING='false')
    with (OUTPUT / 'server.log').open('w', encoding='utf-8') as log:
        process = subprocess.Popen(['java', '-Dsalon.acceptance.schema=' + STATE['schema'], '-Duser.timezone=Asia/Shanghai', '-Djava.io.tmpdir=' + str(temp), '-jar',
                                    str(ROOT / 'hair-salon-boot/target/hair-salon-boot-1.0.0-SNAPSHOT.jar')],
                                   cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, creationflags=subprocess.CREATE_NO_WINDOW)
    STATE['pid'] = process.pid
    (OUTPUT / 'state.local.json').write_text(json.dumps(STATE), encoding='utf-8')
    for _ in range(120):
        if process.poll() is not None: raise RuntimeError('测试应用启动失败，请查看server.log')
        try:
            with urlopen(BASE + '/api/v1/tenants/options-public', timeout=2) as response:
                if response.status == 200: return process
        except Exception:
            time.sleep(1)
    raise RuntimeError('测试应用启动超时')


def cleanup():
    if STATE.get('cleaned'):
        return
    if STATE.get('pid'):
        pid = int(STATE['pid'])
        command = subprocess.check_output(['powershell', '-NoProfile', '-Command', f"(Get-CimInstance Win32_Process -Filter 'ProcessId={pid}').CommandLine"], text=True).strip()
        if command:
            if '-Dsalon.acceptance.schema=' + STATE['schema'] not in command:
                raise RuntimeError('PID不再属于本次验收应用，拒绝终止')
            subprocess.run(['taskkill', '/PID', str(pid), '/T', '/F'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        STATE.pop('pid', None)
    schema = STATE.get('schema', '')
    if re.fullmatch(r'http126_[0-9a-f]{32}', schema):
        with connect_database() as conn:
            conn.execute(sql.SQL('DROP SCHEMA IF EXISTS {} CASCADE').format(sql.Identifier(schema)))
    if STATE.get('redisWasEmpty') and 1 <= STATE.get('redisDb', 0) <= 15:
        configured_db = database_config().get('spring', {}).get('data', {}).get('redis', {}).get('database', 0)
        if STATE['redisDb'] == configured_db: raise RuntimeError('拒绝清理当前应用使用的Redis库')
        redis_command(STATE['redisDb'], 'FLUSHDB')
    STATE['cleaned'] = True
    (OUTPUT / 'state.local.json').write_text(json.dumps(STATE), encoding='utf-8')


def call(actor, method, path, body=None, params=None, success=True):
    headers = {'Content-Type': 'application/json'}
    if actor:
        headers.update(actor)
    url = BASE + path + ('?' + urlencode(params) if params else '')
    request = Request(url, data=json.dumps(body).encode() if body is not None else None,
                      headers=headers, method=method)
    try:
        with urlopen(request, timeout=30) as response:
            status, result = response.status, json.loads(response.read())
    except HTTPError as error:
        status, result = error.code, json.loads(error.read())
    ok = str(result.get('code')) in ('00000', '0', '200') and status < 400
    CASES.append({'method': method, 'path': path, 'expectedSuccess': success,
                  'status': status, 'code': result.get('code'), 'passed': ok == success})
    if ok != success:
        raise AssertionError(f'{method} {path}: {status} {result}')
    return result.get('data')


def login(username, password, tenant='default'):
    result = call(None, 'POST', '/auth/login',
                  {'username': username, 'password': password, 'tenantCode': tenant})
    return {'Authorization': 'Bearer ' + result['token']}


def check(condition, name):
    CASES.append({'check': name, 'passed': bool(condition)})
    assert condition, name


def run():
    assert STATE['schema'].startswith('http126_') and len(STATE['schema']) == 40
    conn = connect_database()
    conn.execute(sql.SQL('SET search_path TO {}').format(sql.Identifier(STATE['schema'])))
    root = login('admin', STATE['password'])
    tenant_code = 'task126_' + uuid.uuid4().hex[:8]
    STATE['tenantCode'] = tenant_code
    (OUTPUT / 'state.local.json').write_text(json.dumps(STATE), encoding='utf-8')
    call(root, 'POST', '/api/v1/tenants/add', {'name': '四角色流程验收', 'code': tenant_code, 'status': 1,
         'adminUsername': 'qa_admin', 'adminNickname': '验收管理员', 'adminPassword': STATE['password']})
    tenant = conn.execute('SELECT id FROM sys_tenant WHERE code=%s', (tenant_code,)).fetchone()[0]
    conn.execute('UPDATE sys_user SET last_password_change_time=CURRENT_TIMESTAMP WHERE tenant_id=%s', (tenant,))
    admin = login('qa_admin', STATE['password'], tenant_code)
    root_scope = dict(root, **{'X-Tenant-Id': str(tenant)})
    call(root, 'GET', '/api/v1/services/page', success=False)
    call(root_scope, 'GET', '/api/v1/services/page')
    call(root_scope, 'GET', '/api/v1/goods/page')
    call(dict(admin, **{'X-Tenant-Id': '1'}), 'GET', '/api/v1/members/page', success=False)
    a = call(admin, 'POST', '/api/v1/stores/add', {'name': '验收A店', 'code': 'QAA', 'status': 1})
    b = call(admin, 'POST', '/api/v1/stores/add', {'name': '验收B店', 'code': 'QAB', 'status': 1})
    role_ids = dict(conn.execute('SELECT code,id FROM sys_role WHERE tenant_id=%s', (tenant,)).fetchall())
    for name, role, store in [('qa_manager', 'STORE_MANAGER', a), ('qa_staff', 'STORE_STAFF', a), ('qa_other', 'STORE_STAFF', b)]:
        call(admin, 'POST', '/api/v1/users/add', {'username': name, 'nickname': name, 'status': 1, 'gender': 1,
             'roleIds': [str(role_ids[role])], 'storeIds': [str(store)]})
        # Test credentials only in isolated schema; authentication still uses the real login service.
        conn.execute('UPDATE sys_user SET password=%s,last_password_change_time=CURRENT_TIMESTAMP WHERE tenant_id=%s AND username=%s',
                     ('{noop}' + STATE['password'], tenant, name))
    users = dict(conn.execute('SELECT username,id FROM sys_user WHERE tenant_id=%s', (tenant,)).fetchall())
    manager = login('qa_manager', STATE['password'], tenant_code)
    staff = login('qa_staff', STATE['password'], tenant_code)
    other = login('qa_other', STATE['password'], tenant_code)
    member = call(staff, 'POST', '/api/v1/members/add', {'name': 'HTTP验收会员', 'phone': '13912345678', 'birthday': '1990-01-01',
         'gender': 1, 'source': '1', 'status': 1, 'remark': '需清空', 'storeId': str(a)})
    call(staff, 'PUT', f'/api/v1/members/{member}/update', {'remark': '仅修改备注'})
    detail = call(staff, 'GET', f'/api/v1/members/{member}/detail')
    check(detail['phone'] == '13912345678' and detail['remark'] == '仅修改备注', '未传字段保持原值')
    call(staff, 'PUT', f'/api/v1/members/{member}/update', dict.fromkeys(['phone', 'birthday', 'levelId', 'source', 'remark']))
    detail = call(staff, 'GET', f'/api/v1/members/{member}/detail')
    check(all(detail.get(k) is None for k in ['phone', 'birthday', 'levelId', 'source', 'remark']), '五个字段显式null均清空')
    call(staff, 'PUT', f'/api/v1/members/{member}/update', {'phone': '123'}, success=False)
    call(staff, 'PUT', f'/api/v1/members/{member}/update', {'name': None}, success=False)
    call(other, 'GET', f'/api/v1/members/{member}/detail', success=False)
    call(staff, 'PUT', f'/api/v1/members/{member}/update', {'storeId': str(b)}, success=False)
    call(staff, 'POST', '/api/v1/recharges/add', {'memberId': str(member), 'amount': 100, 'payMethod': 1}, success=False)
    call(manager, 'POST', '/api/v1/recharges/add', {'memberId': str(member), 'amount': 100, 'payMethod': 1,
         'salesStaffId': str(users['qa_staff']), 'remark': '现金验收'})
    service = call(admin, 'POST', '/api/v1/services/add', {'name': '可计提服务', 'standardPrice': 100, 'discountable': 1, 'commissionable': 1, 'status': 1})
    excluded = call(admin, 'POST', '/api/v1/services/add', {'name': '不计提服务', 'standardPrice': 100, 'discountable': 1, 'commissionable': 0, 'status': 1})
    day = datetime.now(ZoneInfo('Asia/Shanghai')).date()
    rule = {'name': '验收服务20%', 'storeId': str(a), 'sourceType': 'SERVICE', 'mode': 'PERCENT', 'basis': 'LABOR',
            'rate': '0.20', 'assistantShare': 0, 'refundClawback': 1, 'startDate': str(day - timedelta(days=1))}
    call(manager, 'POST', '/api/v1/commissions/rules/add', rule, success=False)
    rule_id = call(admin, 'POST', '/api/v1/commissions/rules/add', rule)
    call(admin, 'POST', f'/api/v1/commissions/rules/{rule_id}/publish', {})
    level = call(admin, 'POST', '/api/v1/member-levels/add', {'name': '已停用九折', 'levelNo': 999, 'levelType': 'ACTIVITY',
         'cardTemplate': 'lilac', 'serviceDiscount': '0.90', 'goodsDiscount': 1, 'pointRate': 1, 'status': 0})
    call(admin, 'PUT', f'/api/v1/members/{member}/update', {'levelId': str(level)})
    orders = []
    for item in (service, excluded):
        order = call(staff, 'POST', '/api/v1/orders/add', {'memberId': str(member), 'storeId': str(a),
             'items': [{'itemType': 1, 'itemId': str(item), 'price': 100, 'quantity': 1, 'staffId': str(users['qa_staff'])}]})
        d = call(staff, 'GET', f'/api/v1/orders/{order}/detail')
        check(Decimal(str(d['payableAmount'])) == 100, '停用等级不参与新订单折扣')
        call(staff, 'POST', f'/api/v1/orders/{order}/pay', {'usePoints': 0, 'cashReceived': 100,
             'payments': [{'payMethod': 1, 'amount': 100}]})
        orders.append(order)
    report = call(staff, 'GET', '/api/v1/commissions/report', params={'period': str(day)[:7], 'pageSize': 1})
    check(not any(str(r['sourceId']) == str(orders[1]) for r in call(staff, 'GET', '/api/v1/commissions/export')), '不计提项目没有台账')
    check(int(report['total']) == 2 and len(report['records']) == 1 and report['commissionAmount'] == 20, '汇总覆盖完整筛选范围而非当前页')
    check(len(report['sources']) == 2 and len(report['staff']) == 1 and len(report['trend']) == 1, '分类汇总趋势与本人排行完整')
    record = next(r for r in call(staff, 'GET', '/api/v1/commissions/export') if r['sourceType'] == 'SERVICE')
    call(other, 'GET', f'/api/v1/commissions/{record["id"]}/detail', success=False)
    check(call(other, 'GET', '/api/v1/commissions/report')['total'] == '0', '另一店员工无本人绩效时为真实空数据')
    check(call(staff, 'GET', '/api/v1/commissions/report', params={'staffId': str(users['qa_other'])})['total'] == '0', '员工不能通过staffId查看他人')
    call(staff, 'GET', '/api/v1/commissions/report', params={'storeId': str(b)}, success=False)
    call(staff, 'POST', f'/api/v1/commissions/{record["id"]}/confirm', {}, success=False)
    call(manager, 'POST', f'/api/v1/commissions/{record["id"]}/confirm', {})
    call(staff, 'POST', f'/api/v1/orders/{orders[0]}/refund', {'refundAmount': 30, 'reason': '验收退款'}, success=False)
    call(manager, 'POST', f'/api/v1/orders/{orders[0]}/refund', {'refundAmount': 30, 'reason': '验收部分退'})
    report = call(manager, 'GET', '/api/v1/commissions/report')
    check(Decimal(str(report['commissionAmount'])) == 14, '退款按原规则回冲6元提成')
    call(staff, 'GET', '/api/v1/finance/report', success=False)
    call(staff, 'GET', '/api/v1/finance/ledger/export', success=False)
    call(manager, 'GET', '/api/v1/finance/report', params={'startDate': str(day), 'endDate': str(day), 'storeId': str(a)})
    call(manager, 'GET', '/api/v1/finance/report', params={'storeId': str(b)}, success=False)
    call(manager, 'GET', '/api/v1/finance/ledger/export', params={'startDate': str(day), 'endDate': str(day), 'storeId': str(a)})
    call(manager, 'POST', '/api/v1/finance/settlements/add', {'storeId': str(a), 'businessDate': str(day - timedelta(days=1)), 'remark': '验收日结'})
    call(staff, 'POST', '/api/v1/finance/settlements/add', {'storeId': str(a), 'businessDate': str(day - timedelta(days=1))}, success=False)
    call(root_scope, 'GET', '/api/v1/commissions/report')
    call(root_scope, 'GET', '/api/v1/commissions/export')
    call(root_scope, 'PUT', f'/api/v1/members/{member}/update', {'remark': 'ROOT操作租户写入验收'})
    second_code = 'task126_other_' + uuid.uuid4().hex[:8]
    call(root, 'POST', '/api/v1/tenants/add', {'name': '跨租户隔离验收', 'code': second_code, 'status': 1,
         'adminUsername': 'other_admin', 'adminPassword': STATE['password']})
    second_admin = login('other_admin', STATE['password'], second_code)
    call(second_admin, 'GET', f'/api/v1/members/{member}/detail', success=False)
    call(second_admin, 'GET', f'/api/v1/commissions/{record["id"]}/detail', success=False)
    check(int(call(second_admin, 'GET', '/api/v1/commissions/report')['total']) == 0, '跨租户不能读取台账')

    STATE.update(tenantId=str(tenant), storeA=str(a), storeB=str(b), memberId=str(member), recordId=str(record['id']))
    (OUTPUT / 'state.local.json').write_text(json.dumps(STATE), encoding='utf-8')
    conn.close()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--skip-build', action='store_true', help='使用刚构建的当前版本jar')
    parser.add_argument('--keep', action='store_true', help='保留隔离应用和schema供页面验收，结束后运行--cleanup')
    parser.add_argument('--existing', action='store_true', help='复用本脚本已启动的本机隔离应用')
    parser.add_argument('--cleanup', action='store_true', help='清理本次隔离应用、schema及专用Redis库')
    args = parser.parse_args()
    if args.existing or args.cleanup:
        STATE.update(json.loads((OUTPUT / 'state.local.json').read_text(encoding='utf-8')))
    if args.existing and STATE.get('cleaned'):
        parser.error('该次隔离环境已清理，请重新启动验收')
    if args.cleanup:
        cleanup()
    else:
        try:
            if not args.existing: prepare(args.skip_build)
            run()
        finally:
            OUTPUT.mkdir(parents=True, exist_ok=True)
            (OUTPUT / 'http-checks.json').write_text(json.dumps(CASES, ensure_ascii=False, indent=2), encoding='utf-8')
            print(json.dumps({'checks': len(CASES), 'passed': sum(c['passed'] for c in CASES)}))
            if not args.keep and not args.existing: cleanup()
