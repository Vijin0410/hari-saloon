package com.wangjin.salon.service.model.query;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import jakarta.validation.constraints.*;

@Data
@Schema(description = "门店团购核销记录查询")
public class DouyinVoucherQuery {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;

    @Schema(description = "页码")
    @Min(1)
    private int pageNum = 1;

    @Schema(description = "每页数量")
    @Min(1) @Max(100)
    private int pageSize = 10;
}
