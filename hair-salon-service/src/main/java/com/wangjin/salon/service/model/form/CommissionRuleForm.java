package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Schema(description = "提成规则草稿")
public class CommissionRuleForm {
    @Schema(description = "规则名称") @NotBlank(message = "规则名称不能为空") @Size(max = 64, message = "规则名称不能超过64字")
    private String name;
    @Schema(description = "门店ID，空表示租户默认") @Positive(message = "门店ID不正确")
    private Long storeId;
    @Schema(description = "来源类型：SERVICE/GOODS/RECHARGE") @NotBlank(message = "来源类型不能为空") @Pattern(regexp = "SERVICE|GOODS|RECHARGE", message = "来源类型不正确")
    private String sourceType;
    @Schema(description = "员工ID，空表示全部") @Positive(message = "员工ID不正确")
    private Long staffId;
    @Schema(description = "具体项目ID，空表示业务默认") @Positive(message = "项目ID不正确")
    private Long itemId;
    @Schema(description = "计算模式：PERCENT/FIXED/TIERED") @NotBlank(message = "计算模式不能为空") @Pattern(regexp = "PERCENT|FIXED|TIERED", message = "计算模式不正确")
    private String mode;
    @Schema(description = "基数：LABOR独立劳动基数/NET净值") @NotBlank(message = "基数类型不能为空") @Pattern(regexp = "LABOR|NET", message = "基数类型不正确")
    private String basis;
    @Schema(description = "提成比例，0.2表示20%") @DecimalMin(value = "0", message = "提成比例不能为负数") @DecimalMax(value = "1", message = "提成比例不能超过100%") @Digits(integer = 1, fraction = 6, message = "提成比例最多六位小数")
    private BigDecimal rate;
    @Schema(description = "单行或单笔提成分档门槛")
    @Positive(message = "门槛须大于零") @Digits(integer = 9, fraction = 2, message = "门槛最多两位小数")
    private BigDecimal tierThreshold;
    @Schema(description = "超过门槛部分的提成比例")
    @DecimalMin("0") @DecimalMax(value = "1", message = "提成比例不能超过100%") @Digits(integer = 1, fraction = 6)
    private BigDecimal tierRate;
    @Schema(description = "固定提成（每单位）") @DecimalMin(value = "0", message = "固定提成不能为负数") @Digits(integer = 9, fraction = 2, message = "固定提成最多两位小数")
    private BigDecimal fixedAmount;
    @Schema(description = "助理份额，主员工为1减此值") @NotNull(message = "助理份额不能为空") @DecimalMin(value = "0", message = "助理份额不能为负数") @DecimalMax(value = "1", message = "助理份额不能超过100%")
    private BigDecimal assistantShare;
    @Schema(description = "退款是否回冲：1是0否") @NotNull(message = "退款政策不能为空") @Min(value = 0, message = "退款政策不正确") @Max(value = 1, message = "退款政策不正确")
    private Integer refundClawback;
    @Schema(description = "生效日期") @NotNull(message = "生效日期不能为空")
    private LocalDate startDate;
    @Schema(description = "失效日期，空表示长期")
    private LocalDate endDate;
}
