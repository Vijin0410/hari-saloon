package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;

@Data
@Schema(description = "登记服务预约")
public class BookingForm {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;
    @Schema(description = "员工ID")
    @NotNull @Positive
    private Long staffId;
    @Schema(description = "营业日")
    @NotNull
    private LocalDate workDay;
    @Schema(description = "开始时间")
    @NotBlank @Pattern(regexp = "([01][0-9]|2[0-3]):[0-5][0-9]")
    private String startAt;
    @Schema(description = "服务项目ID")
    @NotNull @Positive
    private Long serviceId;
    @Schema(description = "顾客称呼")
    @NotBlank @Size(max=40)
    private String guest;
    @Schema(description = "联系手机")
    @NotBlank @Pattern(regexp="1[3-9][0-9]{9}",message="手机号格式不正确")
    private String phone;
}
