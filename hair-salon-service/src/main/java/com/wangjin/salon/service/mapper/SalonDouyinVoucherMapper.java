package com.wangjin.salon.service.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wangjin.salon.service.model.entity.SalonDouyinVoucher;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SalonDouyinVoucherMapper extends BaseMapper<SalonDouyinVoucher> {
    boolean activeStaff(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("userId") Long userId);
}
