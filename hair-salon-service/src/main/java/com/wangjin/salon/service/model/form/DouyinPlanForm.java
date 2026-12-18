package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "服务套餐配置")
public class DouyinPlanForm {
    @Schema(description = "服务明细")
    @NotEmpty @Size(max = 10)
    private List<@NotNull @Valid DouyinLineForm> items;
}
