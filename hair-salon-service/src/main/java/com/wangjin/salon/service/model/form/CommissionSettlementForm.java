package com.wangjin.salon.service.model.form;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;
@Data
@Schema(description = "提成月结表单")
public class CommissionSettlementForm {
    @Schema(description = "门店ID") @NotNull(message = "门店不能为空") @Positive(message = "门店ID不正确")
    private Long storeId;
    @Schema(description = "结算月份（yyyy-MM）") @NotBlank(message = "结算月份不能为空") @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "结算月份不正确")
    private String period;
    @Schema(description = "结算说明") @NotBlank(message = "结算说明不能为空") @Size(max = 255, message = "结算说明不能超过255字")
    private String reason;
}
