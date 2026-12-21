package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "门店月度班表")
public record RosterVO(
        @Schema(description = "上海时区当天日期") LocalDate today,
        @Schema(description = "在店员工") List<AgendaOptionVO> staff,
        @Schema(description = "当月班次、休息和请假") List<AgendaEntryVO> entries) {}
