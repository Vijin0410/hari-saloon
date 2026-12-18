package com.wangjin.salon.service.mapper;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wangjin.salon.service.model.bo.StoreDataScopeBO;
import com.wangjin.salon.service.model.entity.SalonCommissionRecord;
import com.wangjin.salon.service.model.query.CommissionQuery;
import com.wangjin.salon.service.model.query.MyWorkQuery;
import com.wangjin.salon.service.model.vo.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
@Mapper
public interface SalonCommissionRecordMapper extends BaseMapper<SalonCommissionRecord> {
    // CTE 各分支显式过滤登录租户、本人及门店，避免自动改写临时结果集。
    @InterceptorIgnore(tenantLine = "true")
    MyWorkReportVO myWork(@Param("q") MyWorkQuery query, @Param("tenant") Long tenant,
                          @Param("self") Long self, @Param("scope") StoreDataScopeBO scope,
                          @Param("offset") long offset);

    CommissionReportVO summary(@Param("q") CommissionQuery query, @Param("scope") StoreDataScopeBO scope, @Param("self") Long self);
    List<CommissionGroupVO> groups(@Param("q") CommissionQuery query, @Param("scope") StoreDataScopeBO scope, @Param("self") Long self, @Param("group") String group);
    List<CommissionRecordVO> records(@Param("q") CommissionQuery query, @Param("scope") StoreDataScopeBO scope, @Param("self") Long self, @Param("offset") long offset, @Param("limit") int limit, @Param("id") Long id);
}
