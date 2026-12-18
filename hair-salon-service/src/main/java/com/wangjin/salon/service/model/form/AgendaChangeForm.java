package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;

@Data
@Schema(description = "日程变更")
public class AgendaChangeForm {
    @Schema(description = "日程版本")
    @NotNull @Positive
    private Integer version;
    @Schema(description = "变更原因")
    @NotBlank @Size(max=120)
    private String reason;
    @Schema(description = "新营业日")
    @FutureOrPresent
    private LocalDate workDay;
    @Schema(description = "新开始时间")
    @Pattern(regexp="([01][0-9]|2[0-3]):[0-5][0-9]")
    private String startAt;
}
