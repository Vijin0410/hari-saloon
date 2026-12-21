package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Data
@Schema(description = "已发工资或关账后费用调整")
public class MonthAdjustmentForm {
    @Schema(description = "调整类别")
    @NotBlank @Pattern(regexp = "SALARY|COMMISSION|EXPENSE", message = "调整类别不正确")
    private String kind;
    @Schema(description = "原工资单ID")
    @Positive
    private Long costId;
    @Schema(description = "调整凭据编号")
    @NotBlank(message = "请填写凭据编号") @Size(max = 100, message = "凭据编号不能超过100字")
    private String evidence;
    @Schema(description = "调整金额，正数增加、负数扣减")
    @NotNull @Digits(integer = 9, fraction = 2, message = "金额最多九位整数、两位小数")
    private BigDecimal amount;
    @Schema(description = "说明")
    @NotBlank(message = "请填写说明") @Size(max = 255, message = "说明不能超过255字")
    private String reason;
}
