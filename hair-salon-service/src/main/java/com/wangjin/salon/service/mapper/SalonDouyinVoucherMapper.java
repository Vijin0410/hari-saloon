package com.wangjin.salon.service.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wangjin.salon.service.model.entity.SalonDouyinVoucher;
import com.wangjin.salon.service.model.vo.DouyinLedgerVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface SalonDouyinVoucherMapper extends BaseMapper<SalonDouyinVoucher> {
    boolean activeStaff(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("userId") Long userId);

    record Plan(Long id, String itemsJson) {}

    Plan plan(@Param("v") SalonDouyinVoucher voucher, @Param("id") Long id);

    int bind(@Param("v") SalonDouyinVoucher voucher, @Param("plan") Plan plan, @Param("user") Long user);

    record Scope(Long tenant,Long store,LocalDate day) {}
    record Bill(String ledger,String certificate,String order,BigDecimal paid,String status) {}
    record Progress(String pageCursor,LocalDateTime updatedAt) {}
    Progress cursor(@Param("q") Scope scope);
    int progress(@Param("q") Scope scope,@Param("cursor") String cursor,@Param("version") LocalDateTime version);
    void bills(@Param("q") Scope scope,@Param("rows") List<Bill> rows);
    // 两个子查询均显式限定服务端租户与门店，避免拦截器将全连接改为单侧过滤。
    @InterceptorIgnore(tenantLine="true")
    List<DouyinLedgerVO> compare(@Param("q") Scope scope);
    void revision(@Param("v") SalonDouyinVoucher row,@Param("reason") String reason,@Param("id") Long id);
}
