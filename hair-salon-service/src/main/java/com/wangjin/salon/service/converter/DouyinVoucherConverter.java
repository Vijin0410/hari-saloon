package com.wangjin.salon.service.converter;

import com.wangjin.salon.service.model.entity.SalonDouyinVoucher;
import com.wangjin.salon.service.model.vo.DouyinVoucherVO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface DouyinVoucherConverter {
    @Mapping(target = "demo", expression = "java(\"DEMO\".equals(row.getPoiId()))")
    DouyinVoucherVO toVO(SalonDouyinVoucher row);
}
