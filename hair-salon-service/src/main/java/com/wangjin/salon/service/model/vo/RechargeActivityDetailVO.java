package com.wangjin.salon.service.model.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 活动回显只使用出参模型，已发布规则禁止直接改写。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "充值活动详情及表单回显")
public class RechargeActivityDetailVO extends RechargeActivityPageVO {
    @Schema(description = "按比例赠送上限")
    private BigDecimal giftCap;
    @Schema(description = "指定解冻时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime unfreezeTime;
    @Schema(description = "冻结期间本金是否可用：1是 0否")
    private Integer principalUsableWhenFrozen;
    @Schema(description = "赠送是否允许独立使用：1是 0否")
    private Integer giftIndependentUse;
    @Schema(description = "是否临期赠送优先：1是 0否")
    private Integer nearExpiryPriority;
    @Schema(description = "赠送最低消费金额")
    private BigDecimal minConsumeAmount;
    @Schema(description = "单笔赠送使用上限")
    private BigDecimal singleUseLimit;
    @Schema(description = "周期赠送使用上限")
    private BigDecimal periodUseLimit;
    @Schema(description = "周期天数")
    private Integer periodDays;
    @Schema(description = "是否允许与会员折扣叠加：1是 0否")
    private Integer allowMemberDiscount;
    @Schema(description = "是否允许与积分抵扣叠加：1是 0否")
    private Integer allowPoints;
    @Schema(description = "是否允许与其他优惠叠加：1是 0否")
    private Integer allowOtherDiscount;
    @Schema(description = "适用门店ID JSON数组（空=全部）")
    private String allowedStoreIds;
    @Schema(description = "适用项目类型 JSON数组（空=全部）")
    private String allowedItemTypes;
    @Schema(description = "适用项目ID JSON数组（空=全部）")
    private String allowedItemIds;
}
