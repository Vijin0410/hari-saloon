package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "当前散客接待推荐")
public record ReceptionVO(
        @Schema(description = "员工ID") Long staffId,
        @Schema(description = "员工姓名") String name,
        @Schema(description = "当日已完成预约与正在接待的散客数") int count,
        @Schema(description = "上次接待开始时间") String lastStart,
        @Schema(description = "当前可接待时间") String startAt,
        @Schema(description = "预计完成时间") String endAt) {
}
