package com.wangjin.salon.service.model.form;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.LocalDate;

/** 未传保持；可选字段显式 null 清空；必填字段不能清空。 */
@Data
@Schema(description = "会员部分更新表单")
public class MemberUpdateForm {
    @Schema(description = "会员姓名")
    @Pattern(regexp = "(?s).*\\S.*", message = "会员姓名不能为空")
    @Size(max = 64, message = "会员姓名不能超过64个字符")
    private JsonNullable<String> name = JsonNullable.undefined();
    @Schema(description = "手机号")
    @Pattern(regexp = "^(1[3-9]\\d{9})?$", message = "手机号格式不正确")
    private JsonNullable<String> phone = JsonNullable.undefined();
    @Schema(description = "性别（字典 gender）")
    @Min(value = 0, message = "性别不正确") @Max(value = 2, message = "性别不正确")
    private JsonNullable<Integer> gender = JsonNullable.undefined();
    @Schema(description = "生日")
    @Past(message = "生日必须早于今天")
    private JsonNullable<LocalDate> birthday = JsonNullable.undefined();
    @Schema(description = "会员等级ID（关联salon_member_level）")
    @Positive(message = "会员等级不正确")
    private JsonNullable<Long> levelId = JsonNullable.undefined();
    @Schema(description = "来源（字典 member_source）")
    @Size(max = 32, message = "来源不能超过32个字符")
    private JsonNullable<String> source = JsonNullable.undefined();
    @Schema(description = "状态：1启用 0禁用")
    @Min(value = 0, message = "状态不正确") @Max(value = 1, message = "状态不正确")
    private JsonNullable<Integer> status = JsonNullable.undefined();
    @Schema(description = "备注")
    @Size(max = 255, message = "备注不能超过255个字符")
    private JsonNullable<String> remark = JsonNullable.undefined();
    @Schema(description = "所属门店ID")
    @Positive(message = "所属门店不正确")
    private JsonNullable<Long> storeId = JsonNullable.undefined();

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "会员姓名、性别、状态和所属门店不能清空")
    public boolean isRequiredValuesValid() {
        return nonNullIfPresent(name) && nonNullIfPresent(gender)
                && nonNullIfPresent(status) && nonNullIfPresent(storeId);
    }

    private static boolean nonNullIfPresent(JsonNullable<?> value) {
        return value != null && (!value.isPresent() || value.get() != null);
    }
}
