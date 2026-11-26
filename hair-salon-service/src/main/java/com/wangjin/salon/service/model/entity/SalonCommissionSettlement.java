package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

/** 月度提成结算审计单。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salon_commission_settlement")
public class SalonCommissionSettlement extends BaseTenantEntity<Long> {
    /** 结算门店ID。 */
    private Long storeId;
    /** 结算月份。 */
    private String period;
    /** 结算金额。 */
    private BigDecimal amount;
    /** 结算明细数量。 */
    private Integer recordCount;
    /** 不可变结算明细快照。 */
    private String snapshot;
    /** 状态（SETTLED/PAID）。 */
    private String status;
    /** 结算原因或说明。 */
    private String reason;
}
