package com.wangjin.salon.service.model.query;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;
@Data
@Schema(description = "提成台账查询")
public class CommissionQuery {
    @Schema(description = "门店ID") private Long storeId;
    @Schema(description = "员工ID") private Long staffId;
    @Schema(description = "结算月份（yyyy-MM）") @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "月份不正确") private String period;
    @Schema(description = "业务来源（SERVICE/GOODS/RECHARGE）") @Pattern(regexp = "SERVICE|GOODS|RECHARGE", message = "业务来源不正确") private String sourceType;
    @Schema(description = "状态") @Pattern(regexp = "NEEDS_RULE|NEEDS_STAFF|PENDING_FUNDS|PENDING|CONFIRMED|SETTLED", message = "提成状态不正确") private String status;
    @Schema(description = "页码") @Min(value = 1, message = "页码不正确") private Integer pageNum = 1;
    @Schema(description = "每页数量") @Min(value = 1, message = "每页数量不正确") @Max(value = 1000, message = "每页最多1000条") private Integer pageSize = 1000;
}
