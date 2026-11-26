package com.wangjin.salon.service.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wangjin.salon.service.model.entity.SalonRechargeActivity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SalonRechargeActivityMapper extends BaseMapper<SalonRechargeActivity> {
    /** PostgreSQL事务级锁：同租户发布串行，防止并发发布冲突规则。 */
    @Select("SELECT pg_advisory_xact_lock(#{tenantId})::text")
    String lockPublishing(@Param("tenantId") Long tenantId);
}
