package com.wangjin.salon.service.model.form;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

@Data
@Schema(description = "账单同步")
public class DouyinSyncForm {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;
    @Schema(description = "核销日期")
    @NotNull @PastOrPresent
    private java.time.LocalDate billDate;
}
