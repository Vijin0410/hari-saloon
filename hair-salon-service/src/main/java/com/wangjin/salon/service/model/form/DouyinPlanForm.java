package com.wangjin.salon.service.model.form;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

@Data
@Schema(description = "服务套餐配置")
public class DouyinPlanForm {
    @Schema(description = "服务明细")
    @NotEmpty @Size(max = 10)
    private java.util.List<@NotNull @jakarta.validation.Valid DouyinLineForm> items;
}
