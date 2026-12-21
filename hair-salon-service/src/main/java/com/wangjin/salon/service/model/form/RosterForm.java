package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "按员工和营业日批量设置班表")
public record RosterForm(
        @Schema(description = "门店ID") @NotNull @Positive Long storeId,
        @Schema(description = "员工日班表") @NotEmpty @Size(max = 3100) List<@NotNull @Valid Day> days) {

    @Schema(description = "一名员工一天的完整班表")
    public record Day(
            @Schema(description = "员工ID") @NotNull @Positive Long staffId,
            @Schema(description = "营业日") @NotNull LocalDate workDay,
            @Schema(description = "值班、休息、请假或清空")
            @NotBlank @Pattern(regexp = "SHIFT|REST|LEAVE|CLEAR") String kind,
            @Schema(description = "原班表行ID，新增时为空数组")
            @NotNull @Size(max = 96) List<@NotNull @Positive Long> previous,
            @Schema(description = "值班时间段，休息、请假或清空时为空数组")
            @NotNull @Size(max = 12) List<@NotNull @Valid Period> periods) {}

    @Schema(description = "同一天内的工作时段")
    public record Period(
            @Schema(description = "上班时间") @NotBlank @Pattern(regexp = "([01][0-9]|2[0-3]):[0-5][0-9]") String startAt,
            @Schema(description = "下班时间") @NotBlank @Pattern(regexp = "([01][0-9]|2[0-3]):[0-5][0-9]") String endAt) {}
}
