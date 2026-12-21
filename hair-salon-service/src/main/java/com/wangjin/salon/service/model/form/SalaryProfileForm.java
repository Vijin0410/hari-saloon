package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Data
@Schema(description = "新增员工薪酬档")
public class SalaryProfileForm {
    @Schema(description = "计薪门店ID")
    @NotNull @Positive
    private Long storeId;
    @Schema(description = "员工ID")
    @NotNull @Positive
    private Long staffId;
    @Schema(description = "生效月份")
    @NotBlank @Pattern(regexp = "[1-9][0-9]{3}-(0[1-9]|1[0-2])", message = "请选择生效月份")
    private String effectiveMonth;
    @Schema(description = "计薪方式")
    @NotBlank @Pattern(regexp = "MONTHLY|HOURLY", message = "请选择计薪方式")
    private String mode;
    @Schema(description = "月度底薪或每小时工资")
    @NotNull @DecimalMin("0") @Digits(integer = 9, fraction = 2, message = "请输入非负金额，最多两位小数")
    private BigDecimal rate;
    @Schema(description = "月度保底金额")
    @NotNull @DecimalMin("0") @Digits(integer = 9, fraction = 2, message = "请输入非负金额，最多两位小数")
    private BigDecimal guarantee;
    @Schema(description = "定薪依据")
    @NotBlank(message = "请填写定薪依据") @Size(max = 180, message = "定薪依据最多180字")
    private String reason;
}
