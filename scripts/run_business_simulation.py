#!/usr/bin/env python3
"""本机开发业务验收：默认临时schema试跑，--persist才向现有库创建新租户。"""
import argparse
import json
import os
from pathlib import Path
import secrets
import subprocess
import sys
from urllib.parse import urlsplit
import uuid

import psycopg
from psycopg import sql
import yaml


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--persist', action='store_true', help='保留当前开发库中新建验收租户')
    parser.add_argument('--tenant-code', default='xinghe_acceptance_20261201')
    parser.add_argument('--skip-build', action='store_true')
    parser.add_argument('--finalize', action='store_true', help='仅确认并月结持久租户的2026-12提成')
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    resources = root / 'hair-salon-boot/src/main/resources'
    profile = yaml.safe_load((resources/'application.yml').read_text(encoding='utf-8'))['spring']['profiles']['active']
    config = yaml.safe_load((resources/f'application-{profile}.yml').read_text(encoding='utf-8'))['spring']['datasource']
    url = urlsplit(config['url'].removeprefix('jdbc:'))
    if url.hostname not in {'localhost', '127.0.0.1', '::1'}:
        raise SystemExit('仅支持本机开发数据库')
    params = dict(host=url.hostname, port=url.port or 5432, dbname=url.path.lstrip('/'),
                  user=str(config['username']), password=str(config['password']), connect_timeout=5)
    if args.finalize and not args.persist:
        raise SystemExit('--finalize 需指定 --persist')
    mode = 'persistent' if args.persist else 'dry-run'
    output = root/'hair-salon-service/target/business-simulation'/mode
    output.mkdir(parents=True, exist_ok=True)
    credentials = output/'accounts.local.json'
    if credentials.exists():
        credential_data = json.loads(credentials.read_text(encoding='utf-8'))
        password = credential_data['password']
    else:
        password = 'Xh!' + secrets.token_urlsafe(18) + '7a'
        credential_data = {'tenantCode': args.tenant_code, 'password': password,
                           'usernames': ['accept_admin', 'manager_a', 'manager_b', 'stylist_a1',
                                         'stylist_a2', 'stylist_b1', 'stylist_b2', 'assistant_a',
                                         'assistant_b', 'stylist_cross']}
        credentials.write_text(json.dumps(credential_data, ensure_ascii=False, indent=2), encoding='utf-8')
    if not args.skip_build:
        subprocess.run(['mvn.cmd', '-q', '-pl', 'hair-salon-service', '-am', 'test-compile', '-DskipTests'], cwd=root, check=True)
    classpath_file = root/'hair-salon-service/target/simulation-classpath.txt'
    if not classpath_file.exists():
        subprocess.run(['mvn.cmd', '-q', '-pl', 'hair-salon-service', 'dependency:build-classpath',
                        '-Dmdep.includeScope=test', '-Dmdep.outputFile=target/simulation-classpath.txt'], cwd=root, check=True)
    dependency_paths = [p for p in classpath_file.read_text(encoding='utf-8').strip().split(os.pathsep)
                        if 'hair-salon-system' not in p and 'hair-salon-service' not in p]
    cp = os.pathsep.join([str(root/'hair-salon-service/target/test-classes'),
                           str(root/'hair-salon-service/target/classes'),
                           str(root/'hair-salon-system/target/classes'),
                           *dependency_paths])
    schema = None
    jdbc = config['url']
    if not args.persist:
        schema = 'simulation_trial_' + uuid.uuid4().hex
        with psycopg.connect(**params, autocommit=True) as conn:
            with conn.cursor() as c:
                c.execute(sql.SQL('CREATE SCHEMA {}').format(sql.Identifier(schema)))
                c.execute(sql.SQL('SET search_path TO {}').format(sql.Identifier(schema)))
                c.execute((resources/'schema.sql').read_text(encoding='utf-8'))
                c.execute((resources/'init_data.sql').read_text(encoding='utf-8'))
        jdbc += ('&' if '?' in jdbc else '?') + 'currentSchema=' + schema
    env = os.environ.copy()
    env.update(SALON_SIMULATION_ENABLED='true', SALON_SIMULATION_TENANT_CODE=args.tenant_code,
               SALON_SIMULATION_PASSWORD=password, SALON_SIMULATION_OUTPUT=str(output),
               SALON_SIM_DB_URL=jdbc, SALON_SIM_DB_USER=str(config['username']),
               SALON_SIM_DB_PASSWORD=str(config['password']))
    if args.finalize:
        env['SALON_SIMULATION_FINALIZE']='true'
    log = output/'execution.log'
    print(json.dumps({'mode': mode, 'output': str(output), 'log': str(log)}, ensure_ascii=False), flush=True)
    try:
        with log.open('w', encoding='utf-8') as stream:
            result = subprocess.run(['java', '-Dfile.encoding=UTF-8', '-cp', cp,
                                      'com.wangjin.salon.service.ProductionSimulation'],
                                     cwd=root, env=env, stdout=stream, stderr=subprocess.STDOUT)
        print(json.dumps({'exitCode': result.returncode, 'log': str(log)}, ensure_ascii=False), flush=True)
        if result.returncode:
            print('\n'.join(log.read_text(encoding='utf-8', errors='replace').splitlines()[-55:]))
        return result.returncode
    finally:
        if schema:
            with psycopg.connect(**params, autocommit=True) as conn:
                with conn.cursor() as c:
                    c.execute(sql.SQL('DROP SCHEMA {} CASCADE').format(sql.Identifier(schema)))


if __name__ == '__main__':
    sys.exit(main())
