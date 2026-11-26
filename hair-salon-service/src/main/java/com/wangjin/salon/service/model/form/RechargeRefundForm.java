package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "充值撤销或整批退卡申请")
public class RechargeRefundForm {
    @Schema(description = "退款类型（REVERSAL未消费撤销/RETURN_CARD剩余批次退卡）")
    @NotBlank(message = "退款类型不能为空")
    @Pattern(regexp = "REVERSAL|RETURN_CARD", message = "退款类型不正确")
    private String refundType;
    @Schema(description = "退款原因及协议说明")
    @NotBlank(message = "退款原因不能为空")
    @Size(max = 500, message = "退款原因最多500字")
    private String reason;
}
