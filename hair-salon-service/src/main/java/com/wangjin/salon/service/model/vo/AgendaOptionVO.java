package com.wangjin.salon.service.model.vo;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

@Data
@Schema(description = "可选服务或员工")
public class AgendaOptionVO {
    @Schema(description = "选项ID")
    private Long id;
    @Schema(description = "名称")
    private String name;
    @Schema(description = "服务时长（分钟）")
    private Integer duration;
}
