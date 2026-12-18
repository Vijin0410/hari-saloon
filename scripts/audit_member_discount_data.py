#!/usr/bin/env python3
"""只读核查本机public现有成交守恒、历史资金覆盖及当前源码财务SQL；不修补历史数据。"""
import argparse
from datetime import date, datetime, timedelta
from zoneinfo import ZoneInfo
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
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--start-date', type=date.fromisoformat, help='财报起始日，默认包含最早交易')
    parser.add_argument('--end-date', type=date.fromisoformat, default=datetime.now(ZoneInfo('Asia/Shanghai')).date(),
                        help='财报截止日（含），默认上海当天。历史完整性检查始终覆盖全库')
    args = parser.parse_args()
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
        start = args.start_date or conn.execute("""
            SELECT LEAST(%s::date, MIN(event_date)) start_date FROM (
                SELECT MIN(paid_time)::date event_date FROM salon_order WHERE deleted=0
                UNION ALL SELECT MIN(pay_time)::date FROM salon_recharge_order WHERE deleted=0
                UNION ALL SELECT MIN(success_time)::date FROM salon_refund_order WHERE deleted=0
                UNION ALL SELECT MIN(success_time)::date FROM salon_recharge_refund WHERE deleted=0
                UNION ALL SELECT MIN(create_time)::date FROM salon_member_balance_log WHERE deleted=0
            ) dates
        """, (args.end_date.replace(month=1, day=1),)).fetchone()['start_date']
        end = args.end_date
        if start > end:
            parser.error('开始日期不能晚于结束日期')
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
            performance = conn.execute("""
                WITH pools AS (
                    SELECT source_item_id, SUM(face_amount) face
                    FROM salon_commission_record
                    WHERE tenant_id=%s AND deleted=0 AND direction='ACCRUAL' AND source_type IN ('SERVICE','GOODS')
                    GROUP BY source_item_id
                )
                SELECT count(p.face) matched_items,
                    count(*) FILTER (WHERE p.face IS NOT NULL AND p.face<>i.subtotal) split_mismatch,
                    count(*) FILTER (WHERE p.face IS NULL AND COALESCE(i.commissionable,1)=1) missing_accrual,
                    count(*) FILTER (WHERE p.face IS NOT NULL AND i.commissionable=0) excluded_accrual,
                    (SELECT count(*) FROM salon_recharge_order r WHERE r.tenant_id=%s AND r.deleted=0 AND r.status=1
                      AND NOT EXISTS (SELECT 1 FROM salon_commission_record c WHERE c.tenant_id=r.tenant_id
                          AND c.deleted=0 AND c.direction='ACCRUAL' AND c.source_type='RECHARGE' AND c.source_id=r.id)
                    ) missing_recharge_accrual
                FROM salon_order_item i JOIN salon_order o ON o.id=i.order_id AND o.tenant_id=i.tenant_id
                LEFT JOIN pools p ON p.source_item_id=i.id
                WHERE o.tenant_id=%s AND i.deleted=0 AND o.deleted=0 AND o.status IN (1,2,3)
            """, (tid,tid,tid)).fetchone()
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
            values = {'q.tenantId': tid, 'q.startTime': datetime.combine(start, datetime.min.time()),
                      'q.endTime': datetime.combine(end + timedelta(days=1), datetime.min.time()),
                      'q.startDate': start, 'q.endDate': end}
            params = []
            def bind(match):
                params.append(values[match.group(1)])
                return '%s'
            statement = re.sub(r'#\{([^}]+)\}', bind, render(summary))
            finance = conn.execute(statement, params).fetchone()
            source = conn.execute("""
                SELECT count(*) order_count, COALESCE(SUM(received_amount),0) consumption_amount,
                    COALESCE(SUM(payable_amount),0) face_amount
                FROM salon_order WHERE tenant_id=%s AND deleted=0 AND status IN (1,2,3)
                    AND paid_time >= %s AND paid_time < %s
            """, (tid,values['q.startTime'],values['q.endTime'])).fetchone()
            differences = {key: finance[key] - value for key, value in source.items() if finance[key] != value}
            result['tenants'].append(dict(tenantId=tid, tenantCode=tenant['code'], orders=orders, recharges=recharges,
                                          performance=performance, financeRange=[str(start), str(end)],
                                          orderSummaryDifferences=differences, currentSourceFinanceSql=finance))
        result['commissionSnapshotColumnDeployed'] = bool(conn.execute("SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='salon_order_item' AND column_name='commissionable'").fetchone())
        result['notes'] = ['财务数值由当前工作树FinanceMapper汇总SQL只读执行，未调用运行中HTTP接口。',
                           '旧负优惠头不等于多收款；新应用读模型从有效行快照派生，原字段仍保留。',
                           '储值分摊缺失使本金/赠送及消费收入无法完整追溯，不能把整笔储值面额都视作漏记收入。',
                           '手工渠道费/净额未知时net_revenue=null是待确认，不视为0手续费。']
    (output / 'current-data-audit.json').write_text(json.dumps(result, ensure_ascii=False, indent=2, default=str), encoding='utf-8')
    print(json.dumps({'output': str(output), **result}, ensure_ascii=False, default=str))


if __name__ == '__main__':
    main()
