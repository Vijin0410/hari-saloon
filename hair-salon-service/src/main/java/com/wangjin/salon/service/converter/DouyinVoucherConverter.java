package com.wangjin.salon.service.converter;

import com.wangjin.salon.service.model.entity.SalonDouyinVoucher;
import com.wangjin.salon.service.model.entity.SalonServiceItem;
import com.wangjin.salon.service.model.vo.DouyinLineVO;
import com.wangjin.salon.service.model.vo.DouyinVoucherVO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.math.BigDecimal;

@Mapper(componentModel = "spring")
public interface DouyinVoucherConverter {
    @Mapping(target = "demo", expression = "java(\"DEMO\".equals(row.getPoiId()))")
    @Mapping(target = "items", ignore = true)
    DouyinVoucherVO toVO(SalonDouyinVoucher row);

    @Mapping(target = "amount", source = "amount")
    DouyinLineVO priced(DouyinLineVO line, BigDecimal amount);

    @Mapping(target = "serviceId", source = "id")
    @Mapping(target = "amount", ignore = true)
    DouyinLineVO line(SalonServiceItem item);
}
