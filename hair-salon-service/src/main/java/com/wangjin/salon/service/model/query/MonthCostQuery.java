package com.wangjin.salon.service.model.query;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Data
@Schema(description = "月度成本查询")
public class MonthCostQuery {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;
    @Schema(description = "月份")
    @NotBlank @Pattern(regexp="[0-9]{4}-(0[1-9]|1[0-2])")
    private String period;
}
