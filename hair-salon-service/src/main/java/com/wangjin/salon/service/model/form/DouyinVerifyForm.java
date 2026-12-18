package com.wangjin.salon.service.model.form;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

@Data
@Schema(description = "确认服务团购核销")
public class DouyinVerifyForm {
    @Schema(description = "确认的套餐版本")
    @NotNull @Positive
    private Long planId;
    @Schema(description = "主服务人员ID")
    @NotNull(message = "请选择服务人员") @Positive
    private Long staffId;
    @Schema(description = "助理ID")
    @Positive
    private Long assistantId;
    @Schema(description="充值会员ID")
    @Positive
    private Long memberId;
}
