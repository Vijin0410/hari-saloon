package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Schema(description = "按券核对平台账单与实际到账")
public class DouyinSettlementForm {
    @Schema(description = "账单明细唯一编号")
    @NotBlank @Pattern(regexp = "[A-Za-z0-9_./:-]{1,80}", message = "请填写有效账单明细编号")
    private String statementRef;
    @Schema(description = "费前分账金额")
    @NotNull @Digits(integer = 9, fraction = 2) @DecimalMin("0.01")
    private BigDecimal settledGross;
    @Schema(description = "手续费")
    @NotNull @Digits(integer = 9, fraction = 2) @DecimalMin("0")
    private BigDecimal settledFee;
    @Schema(description = "实际到账金额")
    @NotNull @Digits(integer = 9, fraction = 2) @DecimalMin("0")
    private BigDecimal settledNet;
    @Schema(description = "银行到账日期")
    @NotNull
    private LocalDate receivedDate;
    @Schema(description = "更正所依据的版本，首次确认不传")
    @Min(0)
    private Integer version;
    @Schema(description = "更正原因")
    @Size(max=200)
    private String reason;
}
