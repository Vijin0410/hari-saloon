package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "充值活动表单")
public class RechargeActivityForm {

    @Schema(description = "活动ID")
    private Long id;

    @Schema(description = "活动名称")
    @NotBlank(message = "活动名称不能为空")
    @Size(max = 64, message = "活动名称长度不能超过64")
    private String name;

    @Schema(description = "充值门槛（单笔充值金额>=该值可享）")
    @NotNull(message = "充值门槛不能为空")
    @DecimalMin(value = "0.01", message = "充值门槛必须大于0")
    private BigDecimal thresholdAmount;

    @Schema(description = "赠送金额")
    @DecimalMin(value = "0.01", message = "赠送金额必须大于0")
    @Digits(integer = 9, fraction = 2, message = "赠送金额最多两位小数")
    private BigDecimal giftAmount;

    @Schema(description = "生效时间（空=立即生效）")
    private LocalDateTime startTime;

    @Schema(description = "失效时间（空=长期有效）")
    private LocalDateTime endTime;

    @Schema(description = "排序")
    @Min(value = 0, message = "排序不能为负数")
    private Integer sort;

    @Schema(description = "状态：1启用 0禁用")
    @Min(value = 0, message = "状态不正确")
    @Max(value = 1, message = "状态不正确")
    private Integer status;

    @Schema(description = "备注")
    @Size(max = 255, message = "备注长度不能超过255")
    private String remark;

    @Schema(description = "赠送模式：FIXED固定金额、RATE按比例")
    @Pattern(regexp = "FIXED|RATE", message = "赠送模式不正确")
    private String giftMode;

    @Schema(description = "赠送比例（按比例模式，0.10表示10%）")
    @DecimalMin(value = "0", inclusive = false, message = "赠送比例须大于0且不超过100%")
    @DecimalMax(value = "1", message = "赠送比例须大于0且不超过100%")
    @Digits(integer = 1, fraction = 6, message = "赠送比例最多六位小数")
    private BigDecimal giftRate;

    @Schema(description = "按比例赠送上限（空=不限制）")
    @DecimalMin(value = "0.01", message = "赠送上限必须大于0")
    @Digits(integer = 9, fraction = 2, message = "赠送上限最多两位小数")
    private BigDecimal giftCap;

    @Schema(description = "赠送冻结模式：NONE不冻结、DAYS按天、NEXT_MONTH次月、UNTIL_DATE指定日期")
    @Pattern(regexp = "NONE|DAYS|NEXT_MONTH|UNTIL_DATE", message = "冻结模式不正确")
    private String freezeMode;

    @Schema(description = "赠送冻结天数")
    @Min(value = 1, message = "冻结天数必须大于0")
    @Max(value = 36500, message = "冻结天数不能超过36500")
    private Integer freezeDays;

    @Schema(description = "指定解冻时间")
    private LocalDateTime unfreezeTime;

    @Schema(description = "赠送有效天数（空=不设置有效期）")
    @Min(value = 1, message = "有效天数必须大于0")
    @Max(value = 36500, message = "有效天数不能超过36500")
    private Integer giftValidDays;

    @Schema(description = "赠送失效时间（空=按有效天数或长期有效）")
    private LocalDateTime giftExpireTime;

    @Schema(description = "冻结期间本金是否可用：1是 0否")
    @Min(value = 0, message = "本金可用选项不正确")
    @Max(value = 1, message = "本金可用选项不正确")
    private Integer principalUsableWhenFrozen;

    @Schema(description = "赠送是否允许独立使用：1是 0否")
    @Min(value = 0, message = "独立使用选项不正确")
    @Max(value = 1, message = "独立使用选项不正确")
    private Integer giftIndependentUse;

    @Schema(description = "是否临期赠送优先：1是 0否")
    @Min(value = 0, message = "临期优先选项不正确")
    @Max(value = 1, message = "临期优先选项不正确")
    private Integer nearExpiryPriority;

    @Schema(description = "赠送最低消费金额")
    @DecimalMin(value = "0.01", message = "最低消费必须大于0")
    @Digits(integer = 9, fraction = 2, message = "最低消费最多两位小数")
    private BigDecimal minConsumeAmount;

    @Schema(description = "单笔赠送使用上限")
    @DecimalMin(value = "0.01", message = "单笔上限必须大于0")
    @Digits(integer = 9, fraction = 2, message = "单笔上限最多两位小数")
    private BigDecimal singleUseLimit;

    @Schema(description = "周期赠送使用上限")
    @DecimalMin(value = "0.01", message = "周期上限必须大于0")
    @Digits(integer = 9, fraction = 2, message = "周期上限最多两位小数")
    private BigDecimal periodUseLimit;

    @Schema(description = "周期天数")
    @Min(value = 1, message = "周期天数必须大于0")
    @Max(value = 36500, message = "周期天数不能超过36500")
    private Integer periodDays;

    @Schema(description = "是否允许与会员折扣叠加：1是 0否")
    @Min(value = 0, message = "折扣叠加选项不正确")
    @Max(value = 1, message = "折扣叠加选项不正确")
    private Integer allowMemberDiscount;

    @Schema(description = "是否允许与积分抵扣叠加：1是 0否")
    @Min(value = 0, message = "积分叠加选项不正确")
    @Max(value = 1, message = "积分叠加选项不正确")
    private Integer allowPoints;

    @Schema(description = "是否允许与其他优惠叠加：1是 0否")
    @Min(value = 0, message = "优惠叠加选项不正确")
    @Max(value = 1, message = "优惠叠加选项不正确")
    private Integer allowOtherDiscount;

    @Schema(description = "适用门店 ID JSON 数组（空=全部）")
    @Size(max = 4096, message = "适用门店数量过多")
    private String allowedStoreIds;

    @Schema(description = "适用项目/商品类型 JSON 数组（空=全部）")
    @Size(max = 64, message = "适用类型数量过多")
    private String allowedItemTypes;

    @Schema(description = "适用项目/商品 ID JSON 数组（空=全部）")
    @Size(max = 8192, message = "适用项目数量过多")
    private String allowedItemIds;

    @Schema(description = "发布状态：DRAFT草稿、PUBLISHED已发布、DISABLED已停用")
    @Pattern(regexp = "DRAFT|PUBLISHED|DISABLED", message = "发布状态不正确")
    private String publishStatus;
}
