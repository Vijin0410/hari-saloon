-- ============================================================================
-- 2026-12-04 | 订单行提成资格快照（原变更日期：2026-12-02）
-- 来源：原 sql/migrate-order-commissionable-snapshot.sql，现已合并到本文件。
-- 前置：salon_order_item 已存在；包含此快照的新后端部署前须先执行本段。
-- 影响：仅新增可空字段，新订单保存快照；历史空值沿用原计提规则。
-- 不按当前项目配置倒推历史，不重算或覆盖已结提成；可重复执行。
-- ============================================================================
ALTER TABLE salon_order_item ADD COLUMN IF NOT EXISTS commissionable int4;
COMMENT ON COLUMN salon_order_item.commissionable IS '是否计算提成快照（1=是 0=否；历史空值沿用原计提规则）';
