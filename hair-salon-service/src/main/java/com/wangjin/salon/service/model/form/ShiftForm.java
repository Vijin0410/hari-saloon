package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;

@Data
@Schema(description = "添加班次")
public class ShiftForm {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;
    @Schema(description = "员工ID")
    @NotNull @Positive
    private Long staffId;
    @Schema(description = "营业日")
    @NotNull
    private LocalDate workDay;
    @Schema(description = "开始时间")
    @NotBlank @Pattern(regexp = "([01][0-9]|2[0-3]):[0-5][0-9]")
    private String startAt;
    @Schema(description = "结束时间")
    @NotBlank @Pattern(regexp = "([01][0-9]|2[0-3]):[0-5][0-9]")
    private String endAt;
}
