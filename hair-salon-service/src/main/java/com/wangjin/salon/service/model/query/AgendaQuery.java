package com.wangjin.salon.service.model.query;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;

@Data
@Schema(description = "门店日程查询")
public class AgendaQuery {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;
    @Schema(description = "营业日")
    @NotNull
    private LocalDate workDay;
    @Schema(description = "可约服务项目ID")
    @Positive
    private Long serviceId;
    @Schema(description = "改期原预约ID")
    @Positive
    private Long excludeId;
}
