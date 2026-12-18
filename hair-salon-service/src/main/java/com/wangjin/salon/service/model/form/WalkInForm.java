package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
@Schema(description = "现场散客接待")
public class WalkInForm {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;

    @Schema(description = "员工ID")
    @NotNull @Positive
    private Long staffId;

    @Schema(description = "服务项目ID")
    @NotNull @Positive
    private Long serviceId;
}
