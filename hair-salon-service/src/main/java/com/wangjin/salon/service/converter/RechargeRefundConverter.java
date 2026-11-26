package com.wangjin.salon.service.converter;

import com.wangjin.salon.service.model.entity.SalonRechargeRefund;
import com.wangjin.salon.service.model.vo.RechargeRefundVO;
import org.mapstruct.Mapper;

/** 充值退卡/撤销展示转换。 */
@Mapper(componentModel = "spring")
public interface RechargeRefundConverter {
    RechargeRefundVO entity2Vo(SalonRechargeRefund entity);
}
