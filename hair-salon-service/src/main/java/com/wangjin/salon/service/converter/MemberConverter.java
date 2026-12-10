package com.wangjin.salon.service.converter;

import com.wangjin.salon.service.model.entity.SalonMember;
import com.wangjin.salon.service.model.form.MemberForm;
import com.wangjin.salon.service.model.vo.MemberDetailVO;
import com.wangjin.salon.service.model.vo.MemberPageVO;
import org.mapstruct.*;
import org.openapitools.jackson.nullable.JsonNullable;
import com.wangjin.salon.service.model.form.MemberUpdateForm;

@Mapper(componentModel = "spring")
public interface MemberConverter {

    MemberPageVO entity2PageVo(SalonMember entity);

    MemberDetailVO entity2DetailVo(SalonMember entity);

    @Mapping(target = "id", ignore = true)
    SalonMember form2Entity(MemberForm form);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    @Mapping(target = "name", source = "name")
    @Mapping(target = "phone", source = "phone")
    @Mapping(target = "gender", source = "gender")
    @Mapping(target = "birthday", source = "birthday")
    @Mapping(target = "levelId", source = "levelId")
    @Mapping(target = "source", source = "source")
    @Mapping(target = "status", source = "status")
    @Mapping(target = "remark", source = "remark")
    @Mapping(target = "storeId", source = "storeId")
    SalonMember editable(SalonMember member);

    @BeanMapping(ignoreByDefault = true, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "name", source = "name")
    @Mapping(target = "phone", source = "phone")
    @Mapping(target = "gender", source = "gender")
    @Mapping(target = "birthday", source = "birthday")
    @Mapping(target = "levelId", source = "levelId")
    @Mapping(target = "source", source = "source")
    @Mapping(target = "status", source = "status")
    @Mapping(target = "remark", source = "remark")
    @Mapping(target = "storeId", source = "storeId")
    void merge(MemberUpdateForm form, @MappingTarget SalonMember member);

    @Condition
    default boolean defined(JsonNullable<?> value) { return value != null && value.isPresent(); }

    default <T> T unwrap(JsonNullable<T> value) { return value.orElse(null); }
}
