package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "充值线下退款资金确认凭证")
public class RechargeRefundEvidenceForm {
    @Schema(description = "已实际完成退款的凭证引用")
    @NotBlank(message = "退款凭证不能为空")
    @Size(max = 500, message = "退款凭证最多500字")
    private String evidenceReference;
}
