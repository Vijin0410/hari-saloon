package com.wangjin.salon.service.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.wangjin.salon.service.model.form.MonthCostForm;
import com.wangjin.salon.service.model.vo.MonthCostVO;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface MonthCostMapper {
    @InterceptorIgnore(tenantLine="true")
    List<MonthCostVO> rows(@Param("t") Long tenant,@Param("store") Long store,@Param("period") String period);
    void add(@Param("t") Long tenant,@Param("id") Long id,@Param("r") MonthCostForm form,@Param("user") Long user);
    int mark(@Param("t") Long tenant,@Param("store") Long store,@Param("r") MonthCostVO row,@Param("user") Long user,@Param("paid") boolean paid);
}
