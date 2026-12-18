package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "服务套餐项目")
public class DouyinLineVO {
    @Schema(description = "服务项目ID")
    private Long serviceId;
    @Schema(description = "服务项目名称")
    private String name;
    @Schema(description = "门市价")
    private BigDecimal standardPrice;
    @Schema(description = "是否计提")
    private Integer commissionable;
    @Schema(description = "单次预计费前应收")
    private BigDecimal amount;
    @Schema(description="非空表示储值券，金额为约定赠送")
    private BigDecimal gift;
}
