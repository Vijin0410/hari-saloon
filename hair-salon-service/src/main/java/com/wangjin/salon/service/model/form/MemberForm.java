package com.wangjin.salon.service.model.form;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Schema(description = "会员表单")
public class MemberForm {

    @Schema(description = "会员ID")
    @Positive(message = "会员ID不正确")
    private Long id;

    @Schema(description = "会员姓名")
    @NotBlank(message = "会员姓名不能为空")
    @Size(max = 64, message = "会员姓名不能超过64个字符")
    private String name;

    @Schema(description = "手机号")
    @Pattern(regexp = "^(1[3-9]\\d{9})?$", message = "手机号格式不正确")
    private String phone;
    @Schema(description = "性别（字典 gender）")
    @NotNull(message = "性别不能为空")
    @Min(value = 0, message = "性别不正确") @Max(value = 2, message = "性别不正确")
    private Integer gender;

    @Schema(description = "生日")
    @JsonFormat(pattern = "yyyy-MM-dd")
    @Past(message = "生日必须早于今天")
    private LocalDate birthday;

    @Schema(description = "会员等级ID（关联salon_member_level）")
    @Positive(message = "会员等级不正确")
    private Long levelId;
    @Schema(description = "来源（字典 member_source）")
    @Size(max = 32, message = "来源不能超过32个字符")
    private String source;
    @Schema(description = "状态：1启用 0禁用")
    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态不正确") @Max(value = 1, message = "状态不正确")
    private Integer status;
    @Schema(description = "备注")
    @Size(max = 255, message = "备注不能超过255个字符")
    private String remark;

    @Schema(description = "所属门店ID")
    @NotNull(message = "所属门店不能为空")
    @Positive(message = "所属门店不正确")
    private Long storeId;
}
