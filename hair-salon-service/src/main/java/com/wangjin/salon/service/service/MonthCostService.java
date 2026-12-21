package com.wangjin.salon.service.service;

import com.wangjin.salon.service.model.form.MonthCostForm;
import com.wangjin.salon.service.model.form.CostAllocationForm;
import com.wangjin.salon.service.model.form.MonthAdjustmentForm;
import com.wangjin.salon.service.model.vo.MySalaryVO;
import java.util.List;
import com.wangjin.salon.service.model.form.SalaryProfileForm;
import com.wangjin.salon.service.model.query.SalaryProfileQuery;
import com.wangjin.salon.service.model.query.MonthCostQuery;
import com.wangjin.salon.service.model.vo.MonthReportVO;
import com.wangjin.salon.service.model.vo.MonthOverviewVO;
import com.wangjin.salon.service.model.vo.CostShareVO;
import com.wangjin.salon.service.model.vo.SalaryProfileVO;

public interface MonthCostService {
    List<SalaryProfileVO> profiles(SalaryProfileQuery query);
    void createProfile(SalaryProfileForm form);
    void voidProfile(SalaryProfileQuery query, Long id);
    MonthOverviewVO overview(String period);
    MonthReportVO report(MonthCostQuery query);
    void add(MonthCostForm form);
    List<CostShareVO> preview(CostAllocationForm form);
    void allocate(CostAllocationForm form);
    void voidAllocation(MonthCostQuery query, Long id);
    void mark(MonthCostQuery query,Long id,boolean paid);
    void submit(MonthCostQuery query, String reason);
    void review(MonthCostQuery query, Long id, boolean approve, String reply);
    MonthReportVO snapshot(MonthCostQuery query, Long id);
    void adjust(MonthCostQuery query, MonthAdjustmentForm form);
    List<MySalaryVO> salaries(String period);
    void raiseIssue(MonthCostQuery query, Long costId, String reason);
    void resolve(MonthCostQuery query, Long id, String reply);
}
