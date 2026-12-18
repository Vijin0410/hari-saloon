package com.wangjin.salon.service.converter;

import com.wangjin.salon.service.model.entity.SalonDouyinVoucher;
import com.wangjin.salon.service.model.vo.DouyinVoucherVO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface DouyinVoucherConverter {
    @Mapping(target = "demo", expression = "java(\"DEMO\".equals(row.getPoiId()))")
    @Mapping(target = "items", ignore = true)
    DouyinVoucherVO toVO(SalonDouyinVoucher row);

    @Mapping(target = "amount", source = "amount")
    com.wangjin.salon.service.model.vo.DouyinLineVO priced(com.wangjin.salon.service.model.vo.DouyinLineVO line, java.math.BigDecimal amount);

    @Mapping(target = "serviceId", source = "id")
    @Mapping(target = "amount", ignore = true)
    com.wangjin.salon.service.model.vo.DouyinLineVO line(com.wangjin.salon.service.model.entity.SalonServiceItem item);
}
