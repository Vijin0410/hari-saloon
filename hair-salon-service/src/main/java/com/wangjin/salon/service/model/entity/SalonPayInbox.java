package com.wangjin.salon.service.model.entity;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
/** 验签后支付通知与主动查单确认的持久化收件箱。 */
@Data @EqualsAndHashCode(callSuper = true) @TableName("salon_pay_inbox")
public class SalonPayInbox extends BaseTenantEntity<Long> {
    /** 本地支付流水ID。 */ private Long payRecordId;
    /** 支付渠道。 */ private String channel;
    /** 渠道商户号。 */ private String merchantAccountId;
    /** 渠道交易号。 */ private String transactionId;
    /** 幂等事件键（渠道、商户、交易号）。 */ private String eventKey;
    /** 验签结果（仅验签通过的通知可进入本表）。 */ private String verifyStatus;
    /** 原始回调或查单报文。 */ private String rawPayload;
    /** 标准化确认参数JSON。 */ private String confirmationJson;
    /** 处理状态（PENDING/DONE/FAILED）。 */ private String status;
}
