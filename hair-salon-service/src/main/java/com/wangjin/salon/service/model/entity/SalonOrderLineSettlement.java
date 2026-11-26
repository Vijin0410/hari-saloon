package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

/** 订单行结算构成，劳动基数与积分/本金/赠送支付方式独立。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salon_order_line_settlement")
public class SalonOrderLineSettlement extends BaseTenantEntity<Long> {
    /** 订单ID。 */
    private Long orderId;
    /** 订单行ID。 */
    private Long orderItemId;
    /** 劳动计提基数（折后、支付前行金额）。 */
    private BigDecimal laborBase;
    /** 积分支付折算面额。 */
    private BigDecimal pointAmount;
    /** 储值余额支付面额。 */
    private BigDecimal balanceAmount;
    /** 外部支付面额。 */
    private BigDecimal externalAmount;
}
