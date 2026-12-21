package com.wangjin.salon.service.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.wangjin.salon.service.model.form.MonthCostForm;
import java.util.Map;
import com.wangjin.salon.service.model.form.SalaryProfileForm;
import com.wangjin.salon.service.model.vo.*;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
@InterceptorIgnore(tenantLine = "true")
public interface MonthCostMapper {
    // PostgreSQL 事务锁将同门店、同月份的凭据、工资和关账操作串行化。
    @Select("SELECT pg_advisory_xact_lock(hashtextextended(concat_ws('/', 'month-cost', #{t}::text, #{store}::text, #{period}::text), 0))::text")
    String lock(@Param("t") Long tenant, @Param("store") Long store, @Param("period") String period);

    @Select("SELECT pg_advisory_xact_lock(hashtextextended(concat_ws('/', 'salary-profile', #{t}::text, #{store}::text, #{staff}::text), 0))::text")
    String lockProfile(Long t, Long store, Long staff);

    boolean assigned(Long t, Long store, Long staff);
    List<SalaryProfileVO> profiles(Long t, Long store, Long staff);
    void createProfile(Long t, Long id, SalaryProfileForm form, Long user);
    int voidProfile(Long t, Long store, Long staff, Long id, Long user);

    List<MonthCostVO> rows(Long t, List<Long> stores, String period);
    List<MonthStoreVO> closedProfits(Long t, List<Long> stores, String period);
    void add(@Param("t") Long tenant,@Param("id") Long id,@Param("r") MonthCostForm form,@Param("user") Long user);
    int mark(@Param("t") Long tenant,@Param("store") Long store,@Param("r") MonthCostVO row,@Param("user") Long user,@Param("paid") boolean paid);

    List<String> lockStores(Long t, List<Long> stores, String period);
    boolean blocked(Long t, List<Long> stores, String period);
    boolean conflict(Long t, List<Long> stores, MonthCostForm cost);
    int insertShares(Long t, Long groupId, MonthCostForm cost, Map<Long, CostShareVO> shares, Long user);
    List<Long> allocationStores(Long t, Long store, Long id, String period);
    int voidAllocation(Long t, List<Long> stores, Long id, String period, Long user);

    List<MonthCloseVO> history(Long t, Long store, String period);
    String snapshot(Long t, Long store, String period, Long id);
    void submit(Long t, Long store, String period, Long id, int revision, String snapshot, String reason, Long user);
    int review(Long t, Long store, String period, Long id, String status, String reply, Long user);

    List<MonthAdjustmentVO> adjustments(Long t, List<Long> stores, String period);
    void adjust(Long t, Long store, String period, MonthAdjustmentVO row);
    List<MySalaryVO> salaries(Long t, List<Long> stores, String period, Long user);
    List<SalaryIssueVO> issues(Long t, List<Long> stores, String period, Long user);
    int raiseIssue(Long t, Long store, String period, Long id, Long costId, String reason, Long user);
    int resolve(Long t, Long store, String period, Long id, String reply, Long user);
}
