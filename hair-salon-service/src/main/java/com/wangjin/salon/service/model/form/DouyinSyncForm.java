package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;

@Data
@Schema(description = "账单同步")
public class DouyinSyncForm {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;
    @Schema(description = "核销日期")
    @NotNull @PastOrPresent
    private LocalDate billDate;
}
