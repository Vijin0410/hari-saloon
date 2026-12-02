-- 收银金额口径说明修订：仅更新注释，不改历史订单资金事实。
COMMENT ON COLUMN salon_order.item_amount IS '折前金额（明细收银单价×数量，未扣等级折扣）';
COMMENT ON COLUMN salon_order.discount_amount IS '等级折扣优惠（折前金额-折后应付，不含手工调价差额）';
COMMENT ON COLUMN salon_order_item.unit_price IS '下单时默认基准单价（服务可能为会员价，商品为销售价）';
COMMENT ON COLUMN salon_order_item.price IS '收银确认的等级折扣前单价（可与基准单价不同）';
