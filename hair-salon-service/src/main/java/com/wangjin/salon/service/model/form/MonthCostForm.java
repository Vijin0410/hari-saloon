package com.wangjin.salon.service.model.form;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Data
@Schema(description = "月度工资或成本登记")
public class MonthCostForm {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;
    @Schema(description = "月份")
    @NotBlank @Pattern(regexp="[0-9]{4}-(0[1-9]|1[0-2])")
    private String period;
    @Schema(description = "归属员工ID")
    @Positive
    private Long staffId;
    @Schema(description = "类别")
    @NotBlank @Pattern(regexp="SALARY|RENT|UTILITY|GOODS|MATERIAL|OTHER")
    private String category;
    @Schema(description = "凭据编号")
    @NotBlank @Size(max=100)
    private String evidence;
    @Schema(description = "底薪或成本金额")
    @NotNull @DecimalMin("0") @Digits(integer=9,fraction=2)
    private BigDecimal amount;
    @Schema(description = "保底金额")
    @NotNull @DecimalMin("0") @Digits(integer=9,fraction=2)
    private BigDecimal guarantee;
    @Schema(description = "补贴奖金")
    @NotNull @DecimalMin("0") @Digits(integer=9,fraction=2)
    private BigDecimal bonus;
    @Schema(description = "代扣")
    @NotNull @DecimalMin("0") @Digits(integer=9,fraction=2)
    private BigDecimal deduction;
    @Schema(description = "额外雇主成本")
    @NotNull @DecimalMin("0") @Digits(integer=9,fraction=2)
    private BigDecimal employer;
    @Schema(description = "计薪时使用的薪酬档ID")
    @Positive
    private Long profileId;
    @Schema(description = "核实计薪工时")
    @DecimalMin("0") @DecimalMax("744") @Digits(integer = 3, fraction = 2, message = "工时最多两位小数")
    private BigDecimal workHours;
}
