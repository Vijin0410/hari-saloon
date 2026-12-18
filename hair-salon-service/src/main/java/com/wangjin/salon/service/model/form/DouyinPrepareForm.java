package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.ToString;

@Data
@ToString(onlyExplicitlyIncluded = true)
@Schema(description = "团购验券准备")
public class DouyinPrepareForm {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;

    @Schema(description = "数字券码或抖音扫码短链")
    @NotBlank @Pattern(regexp = "[0-9]{6,32}|https://v[.]douyin[.]com/[a-zA-Z0-9_-]+/?", message = "请输入6至32位数字券码或扫描抖音团购码")
    private String code;
}
