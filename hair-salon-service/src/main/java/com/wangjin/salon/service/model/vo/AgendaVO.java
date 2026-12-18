package com.wangjin.salon.service.model.vo;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

@Data
@Schema(description = "门店日程看板")
public class AgendaVO {
    @Schema(description = "日程")
    private java.util.List<AgendaEntryVO> entries;
    @Schema(description = "待联系顾客")
    private java.util.List<AgendaEntryVO> notices;
    @Schema(description = "可选服务")
    private java.util.List<AgendaOptionVO> services;
    @Schema(description = "在店人员")
    private java.util.List<AgendaOptionVO> staff;
    @Schema(description = "各员工可约时段")
    private java.util.Map<Long,java.util.List<String>> slots;
}
