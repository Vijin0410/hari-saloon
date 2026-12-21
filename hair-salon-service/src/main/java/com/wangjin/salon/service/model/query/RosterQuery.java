package com.wangjin.salon.service.model.query;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.time.LocalDate;

@Data
@Schema(description = "门店月历查询")
public class RosterQuery {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;

    @Schema(description = "目标月任一日期")
    @NotNull
    private LocalDate date;
}
