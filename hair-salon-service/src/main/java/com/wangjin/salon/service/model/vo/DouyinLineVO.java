package com.wangjin.salon.service.model.vo;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

@Data
@Schema(description = "服务套餐项目")
public class DouyinLineVO {
    @Schema(description = "服务项目ID")
    private Long serviceId;
    @Schema(description = "服务项目名称")
    private String name;
    @Schema(description = "门市价")
    private java.math.BigDecimal standardPrice;
    @Schema(description = "是否计提")
    private Integer commissionable;
    @Schema(description = "单次预计费前应收")
    private java.math.BigDecimal amount;
    @Schema(description="非空表示储值券，金额为约定赠送")
    private java.math.BigDecimal gift;
}
