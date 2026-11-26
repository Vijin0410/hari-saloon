package com.wangjin.salon.service.model.query;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
@Data
@Schema(description = "提成台账查询")
public class CommissionQuery {
    @Schema(description = "门店ID") private Long storeId;
    @Schema(description = "员工ID") private Long staffId;
    @Schema(description = "结算月份（yyyy-MM）") @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "月份不正确") private String period;
    @Schema(description = "业务来源（SERVICE/GOODS/RECHARGE）") private String sourceType;
    @Schema(description = "状态") private String status;
}
