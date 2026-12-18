package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import java.time.LocalDateTime;

@Data
@ToString(onlyExplicitlyIncluded = true)
@EqualsAndHashCode(callSuper = true)
@TableName("salon_douyin_voucher")
public class SalonDouyinVoucher extends BaseTenantEntity<Long> {
    /** 门店ID */
    private Long storeId;
    /** 抖音门店标识或演示标记 */
    private String poiId;
    /** 验券准备批次 */
    private String batchNo;
    /** 平台券标识 */
    private String certificateId;
    /** 套餐名称 */
    private String title;
    /** 平台核销流水号 */
    private String verifyId;
    /** 核销状态 */
    private String status;
    /** 发起核销时间 */
    private LocalDateTime verifiedAt;
    /** 撤销原因 */
    private String cancelReason;
    /** 撤销人ID */
    private Long cancelBy;
    /** 撤销成功时间 */
    private LocalDateTime cancelledAt;
    /** 加密保存的平台密文券码 */
    private String codeCipher;
    /** 加密保存的验券凭据 */
    private String tokenCipher;
    /** 抖音商品标识 */
    private String productId;
    /** 抖音规格标识 */
    private String skuId;
    /** 抖音订单标识 */
    private String platformOrder;
    /** 平台返回用户实付（元） */
    private java.math.BigDecimal buyerPaid;
    /** 核销套餐版本 */
    private Long planId;
    /** 核销主服务人员ID */
    private Long staffId;
    /** 核销助理ID */
    private Long assistantId;
    /** 关联消费或充值订单ID */
    private Long orderId;
    /** 关联消费或充值订单号 */
    private String orderNo;
    /** 套餐预计费前应收（元） */
    private java.math.BigDecimal expectedAmount;
    /** 账单明细唯一编号 */
    private String statementRef;
    /** 账单费前分账金额（元） */
    private java.math.BigDecimal settledGross;
    /** 账单手续费（元） */
    private java.math.BigDecimal settledFee;
    /** 实际到账金额（元） */
    private java.math.BigDecimal settledNet;
    /** 银行到账日期 */
    private java.time.LocalDate receivedDate;
    /** 核对人ID */
    private Long settledBy;
    /** 核对时间 */
    private java.time.LocalDateTime settledAt;
    /** 对账版本 */
    private Integer settlementVersion;
    /** 储值券充值会员ID */
    private Long memberId;
    /** 储值券赠送额（元） */
    private java.math.BigDecimal giftAmount;
}
