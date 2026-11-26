package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import java.math.BigDecimal;

/** 退款渠道手续费返还人工确认表单；顾客退款金额不由本表修改。 */
@Data
@Schema(description = "退款渠道手续费返还确认表单")
public class ReconcileRefundFeeForm {
    @Schema(description = "实际返还的退款手续费金额（元）")
    @NotNull(message = "退款手续费返还金额不能为空")
    @DecimalMin(value = "0", message = "退款手续费返还金额不能为负数")
    @Digits(integer = 10, fraction = 2, message = "退款手续费返还金额最多保留2位小数")
    private BigDecimal returnedFeeAmount;
    @Schema(description = "审核说明")
    @NotBlank(message = "审核说明不能为空")
    @Size(max = 500, message = "审核说明长度不能超过500")
    private String reason;
    @Schema(description = "平台账单或银行凭证引用")
    @NotBlank(message = "退款手续费凭证不能为空")
    @Size(max = 500, message = "退款手续费凭证长度不能超过500")
    private String evidenceReference;
}
