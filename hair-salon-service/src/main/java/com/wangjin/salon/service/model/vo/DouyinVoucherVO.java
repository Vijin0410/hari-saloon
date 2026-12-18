package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Schema(description = "抖音团购券核销记录")
public class DouyinVoucherVO {
    @Schema(description = "记录ID")
    private Long id;

    @Schema(description = "演示模式")
    private boolean demo;

    @Schema(description = "验券人ID")
    private Long createBy;

    @Schema(description = "验券准备时间")
    private LocalDateTime createTime;

    @Schema(description = "门店ID")
    private Long storeId;

    @Schema(description = "平台券标识")
    private String certificateId;

    @Schema(description = "套餐名称")
    private String title;

    @Schema(description = "平台核销流水号")
    private String verifyId;

    @Schema(description = "核销状态")
    private String status;

    @Schema(description = "发起核销时间")
    private LocalDateTime verifiedAt;

    @Schema(description = "撤销原因")
    private String cancelReason;

    @Schema(description = "撤销人ID")
    private Long cancelBy;

    @Schema(description = "撤销成功时间")
    private LocalDateTime cancelledAt;
    @Schema(description = "抖音商品标识")
    private String productId;
    @Schema(description = "抖音规格标识")
    private String skuId;
    @Schema(description = "抖音订单标识")
    private String platformOrder;
    @Schema(description = "平台返回用户实付（元）")
    private BigDecimal buyerPaid;
    @Schema(description = "核销套餐版本")
    private Long planId;
    @Schema(description = "核销主服务人员ID")
    private Long staffId;
    @Schema(description = "核销助理ID")
    private Long assistantId;
    @Schema(description = "关联消费或充值订单ID")
    private Long orderId;
    @Schema(description = "关联消费或充值订单号")
    private String orderNo;
    @Schema(description = "套餐预计费前应收（元）")
    private BigDecimal expectedAmount;
    @Schema(description = "本店套餐明细")
    private List<DouyinLineVO> items;
    @Schema(description = "账单明细唯一编号")
    private String statementRef;
    @Schema(description = "账单费前分账金额（元）")
    private BigDecimal settledGross;
    @Schema(description = "账单手续费（元）")
    private BigDecimal settledFee;
    @Schema(description = "实际到账金额（元）")
    private BigDecimal settledNet;
    @Schema(description = "银行到账日期")
    private LocalDate receivedDate;
    @Schema(description = "核对人ID")
    private Long settledBy;
    @Schema(description = "核对时间")
    private LocalDateTime settledAt;
    @Schema(description = "对账版本")
    private Integer settlementVersion;
    @Schema(description = "储值券充值会员ID")
    private Long memberId;
    @Schema(description = "储值券赠送额（元）")
    private BigDecimal giftAmount;
}
