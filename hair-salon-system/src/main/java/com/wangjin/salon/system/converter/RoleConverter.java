package com.wangjin.salon.system.converter;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wangjin.common.web.model.Option;
import com.wangjin.salon.system.constant.RoleCodes;
import com.wangjin.salon.system.model.entity.SysRole;
import com.wangjin.salon.system.model.form.RoleForm;
import com.wangjin.salon.system.model.vo.RolePageVO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;

import java.util.List;

/**
 * 角色对象转换器
 */
@Mapper(componentModel = "spring", imports = RoleCodes.class)
public interface RoleConverter {

    Page<RolePageVO> entity2Page(Page<SysRole> page);

    @Mappings({
            @Mapping(target = "value", source = "id"),
            @Mapping(target = "label", source = "name")
    })
    Option<Long> entity2Option(SysRole role);

    List<Option<Long>> entities2Options(List<SysRole> roles);

    SysRole form2Entity(RoleForm roleForm);

    @Mapping(target = "preset",
            expression = "java(RoleCodes.isPreset(entity.getCode()))")
    RoleForm entity2Form(SysRole entity);
}
