package com.wangjin.salon.service.model.query;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import jakarta.validation.constraints.*;

@Data
@Schema(description = "查询员工薪酬档")
public class SalaryProfileQuery {
    @Schema(description = "计薪门店ID")
    @NotNull @Positive
    private Long storeId;
    @Schema(description = "员工ID")
    @NotNull @Positive
    private Long staffId;
}
