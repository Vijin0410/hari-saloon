package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import jakarta.validation.constraints.*;

@Data
@Schema(description = "分摊门店及权重")
public class StoreWeightForm {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;
    @Schema(description = "门店分摊权重")
    @NotNull @Min(1) @Max(1000000)
    private Integer weight;
}
