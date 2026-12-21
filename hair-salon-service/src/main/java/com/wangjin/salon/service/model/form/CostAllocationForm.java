package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

@Data
@Schema(description = "跨店工资或经营费用分摊")
public class CostAllocationForm {
    @Schema(description = "待分摊的手工工资或费用凭据")
    @Valid @NotNull
    private MonthCostForm cost;
    @Schema(description = "分摊门店及权重")
    @NotNull @Size(min = 2, max = 100, message = "请选择2至100家门店")
    private List<@NotNull @Valid StoreWeightForm> stores;
}
