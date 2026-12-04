#!/usr/bin/env python3
"""只读核查本机public现有成交守恒、历史资金覆盖及当前源码财务SQL；不修补历史数据。"""
from datetime import date, datetime
from decimal import Decimal
import json
from pathlib import Path
import re
from urllib.parse import urlsplit
import uuid
import xml.etree.ElementTree as ET
import psycopg
from psycopg.rows import dict_row
import yaml


def main():
    root = Path(__file__).resolve().parents[1]
    resources = root / 'hair-salon-boot/src/main/resources'
    profile = yaml.safe_load((resources / 'application.yml').read_text(encoding='utf-8'))['spring']['profiles']['active']
    config = yaml.safe_load((resources / f'application-{profile}.yml').read_text(encoding='utf-8'))['spring']['datasource']
    url = urlsplit(config['url'].removeprefix('jdbc:'))
    if url.hostname not in {'localhost', '127.0.0.1', '::1'}:
        raise SystemExit('拒绝非本机数据库')
    output = root / 'hair-salon-service/target/business-simulation/member-discount' / ('audit_' + datetime.now().strftime('%Y%m%d_%H%M%S_') + uuid.uuid4().hex[:8])
    output.mkdir(parents=True, exist_ok=False)
    result = {'mode': 'read-only-public', 'profile': profile, 'timezone': 'Asia/Shanghai', 'tenants': []}
    xml = ET.parse(root / 'hair-salon-service/src/main/resources/mapper/FinanceMapper.xml').getroot()
    fragments = {node.attrib['id']: node for node in xml.findall('sql')}
    summary = xml.find("select[@id='summary']")
    with psycopg.connect(host=url.hostname, port=url.port or 5432, dbname=url.path.lstrip('/'),
                         user=str(config['username']), password=str(config['password']), row_factory=dict_row) as conn:
        conn.execute('SET TRANSACTION ISOLATION LEVEL REPEATABLE READ, READ ONLY')
        conn.execute('SET LOCAL search_path TO public')
        result['transactionReadOnly'] = conn.execute('SHOW transaction_read_only').fetchone()['transaction_read_only']
        assert result['transactionReadOnly'] == 'on'
        tenants = conn.execute('SELECT id,code FROM sys_tenant WHERE deleted=0 ORDER BY id').fetchall()
        for tenant in tenants:
            tid = tenant['id']
            orders = conn.execute('''
                SELECT count(*) successful_orders,
                  count(*) FILTER (WHERE o.discount_amount<0) old_negative_discount_headers,
                  count(*) FILTER (WHERE o.received_amount+o.point_deduct_amount<>o.payable_amount) payable_mismatch,
                  count(*) FILTER (WHERE o.received_amount<>COALESCE(p.amount,0)) payment_mismatch,
                  count(*) FILTER (WHERE i.id IS NULL) no_active_items,
                  count(*) FILTER (WHERE b.amount>0 AND COALESCE(a.amount,0)<>b.amount) balance_allocation_mismatch,
                  COALESCE(SUM(b.amount) FILTER (WHERE b.amount>0 AND COALESCE(a.amount,0)<>b.amount),0) untraced_balance_payment_face
                FROM salon_order o
                LEFT JOIN LATERAL(SELECT sum(amount) amount FROM salon_order_payment WHERE tenant_id=o.tenant_id AND order_id=o.id AND deleted=0 AND pay_method<>7)p ON true
                LEFT JOIN LATERAL(SELECT sum(amount) amount FROM salon_order_payment WHERE tenant_id=o.tenant_id AND order_id=o.id AND deleted=0 AND pay_method=5)b ON true
                LEFT JOIN LATERAL(SELECT sum(face_amount) amount FROM salon_balance_allocation WHERE tenant_id=o.tenant_id AND order_id=o.id AND deleted=0 AND direction='CONSUME')a ON true
                LEFT JOIN LATERAL(SELECT min(id) id FROM salon_order_item WHERE tenant_id=o.tenant_id AND order_id=o.id AND deleted=0)i ON true
                WHERE o.tenant_id=%s AND o.deleted=0 AND o.status IN(1,2,3)
            ''', (tid,)).fetchone()
            recharges = conn.execute('''SELECT count(*) successful_recharges,
                  count(*) FILTER (WHERE b.id IS NULL) recharges_without_batches,
                  COALESCE(sum(r.principal_amount) FILTER (WHERE b.id IS NULL),0) untraced_recharge_principal
                FROM salon_recharge_order r LEFT JOIN salon_member_balance_batch b
                  ON b.recharge_order_id=r.id AND b.tenant_id=r.tenant_id AND b.deleted=0
                WHERE r.tenant_id=%s AND r.deleted=0 AND r.status=1''', (tid,)).fetchone()
            stores = [r['id'] for r in conn.execute('SELECT id FROM salon_store WHERE tenant_id=%s AND deleted=0', (tid,))] or [-1]
            def render(node):
                text = node.text or ''
                for child in node:
                    if child.tag == 'include':
                        text += render(fragments[child.attrib['refid']])
                    elif child.tag == 'foreach':
                        text += child.attrib.get('open', '') + ','.join(str(int(s)) for s in stores) + child.attrib.get('close', '')
                    else:
                        raise ValueError('未支持的Mapper动态节点：' + child.tag)
                    text += child.tail or ''
                return text
            values = {'q.tenantId': tid, 'q.startTime': datetime(2026, 1, 1), 'q.endTime': datetime(2026, 12, 3),
                      'q.startDate': date(2026, 1, 1), 'q.endDate': date(2026, 12, 2)}
            params = []
            def bind(match):
                params.append(values[match.group(1)])
                return '%s'
            statement = re.sub(r'#\{([^}]+)\}', bind, render(summary))
            finance = conn.execute(statement, params).fetchone()
            result['tenants'].append(dict(tenantId=tid, tenantCode=tenant['code'], orders=orders, recharges=recharges,
                                          financeRange=['2026-01-01', '2026-12-02'], currentSourceFinanceSql=finance))
        result['commissionSnapshotColumnDeployed'] = bool(conn.execute("SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='salon_order_item' AND column_name='commissionable'").fetchone())
        result['notes'] = ['财务数值由当前工作树FinanceMapper汇总SQL只读执行，未调用运行中HTTP接口。',
                           '旧负优惠头不等于多收款；新应用读模型从有效行快照派生，原字段仍保留。',
                           '储值分摊缺失使本金/赠送及消费收入无法完整追溯，不能把整笔储值面额都视作漏记收入。',
                           '手工渠道费/净额未知时net_revenue=null是待确认，不视为0手续费。']
    (output / 'current-data-audit.json').write_text(json.dumps(result, ensure_ascii=False, indent=2, default=str), encoding='utf-8')
    print(json.dumps({'output': str(output), **result}, ensure_ascii=False, default=str))


if __name__ == '__main__':
    main()
