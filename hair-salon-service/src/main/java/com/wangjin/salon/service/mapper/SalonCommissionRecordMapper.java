package com.wangjin.salon.service.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wangjin.salon.service.model.entity.SalonCommissionRecord;
import org.apache.ibatis.annotations.Mapper;
import com.wangjin.salon.service.model.query.CommissionQuery;
import com.wangjin.salon.service.model.bo.StoreDataScopeBO;
import com.wangjin.salon.service.model.vo.*;
import org.apache.ibatis.annotations.Param;
import java.util.List;
@Mapper
public interface SalonCommissionRecordMapper extends BaseMapper<SalonCommissionRecord> {
    CommissionReportVO summary(@Param("q") CommissionQuery query, @Param("scope") StoreDataScopeBO scope, @Param("self") Long self);
    List<CommissionGroupVO> groups(@Param("q") CommissionQuery query, @Param("scope") StoreDataScopeBO scope, @Param("self") Long self, @Param("group") String group);
    List<CommissionRecordVO> records(@Param("q") CommissionQuery query, @Param("scope") StoreDataScopeBO scope, @Param("self") Long self, @Param("offset") long offset, @Param("limit") int limit, @Param("id") Long id);
}
