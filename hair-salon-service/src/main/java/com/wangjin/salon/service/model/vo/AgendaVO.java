package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Schema(description = "门店日程看板")
public class AgendaVO {
    @Schema(description = "日程")
    private List<AgendaEntryVO> entries;
    @Schema(description = "待联系顾客")
    private List<AgendaEntryVO> notices;
    @Schema(description = "可选服务")
    private List<AgendaOptionVO> services;
    @Schema(description = "在店人员")
    private List<AgendaOptionVO> staff;
    @Schema(description = "各员工可约时段")
    private Map<Long,List<String>> slots;
}
