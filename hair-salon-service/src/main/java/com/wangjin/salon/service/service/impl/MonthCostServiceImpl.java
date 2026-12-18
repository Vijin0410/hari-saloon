package com.wangjin.salon.service.service.impl;

import cn.hutool.core.util.IdUtil;
import com.wangjin.common.exception.BizException;
import com.wangjin.common.security.util.SecurityUtils;
import com.wangjin.salon.service.mapper.MonthCostMapper;
import com.wangjin.salon.service.model.form.MonthCostForm;
import com.wangjin.salon.service.model.query.*;
import com.wangjin.salon.service.model.vo.*;
import com.wangjin.salon.service.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;

@Service
@RequiredArgsConstructor
public class MonthCostServiceImpl implements MonthCostService {
    private final MonthCostMapper mapper;
    private final FinanceService finance;
    private static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");

    private Long access(Long store,String period) {
        if (YearMonth.parse(period).isAfter(YearMonth.now(ZONE))) throw new BizException("不可核算未来月份");
        if (finance.storeOptions(null).stream().noneMatch(o->store.equals(o.getValue())))
            throw new BizException("无权核算该门店");
        return SecurityUtils.getTenantId();
    }

    @Override
    public MonthReportVO report(MonthCostQuery q) {
        Long tenant=access(q.getStoreId(),q.getPeriod());
        var month=YearMonth.parse(q.getPeriod());
        var query=new FinanceQuery();
        query.setStoreId(q.getStoreId());
        query.setStartDate(month.atDay(1));
        query.setEndDate(month.equals(YearMonth.now(ZONE))?LocalDate.now(ZONE):month.atEndOfMonth());
        var summary=finance.report(query).getSummary();
        var rows=mapper.rows(tenant,q.getStoreId(),q.getPeriod());
        BigDecimal salaries=BigDecimal.ZERO, expenses=BigDecimal.ZERO;
        long missing=0;
        for (var row:rows) {
            if (!"SALARY".equals(row.getCategory())) {
                expenses=expenses.add(row.getAmount());
                continue;
            }
            if (row.getId()==null) {
                missing++;
                salaries=salaries.add(row.getCommission());
                continue;
            }
            BigDecimal basis=row.getPaidAt()==null?row.getCommission():row.getPaidCommission();
            BigDecimal gross=row.getAmount().add(basis).max(row.getGuarantee()).add(row.getBonus());
            row.setGross(gross);
            row.setNet(gross.subtract(row.getDeduction()));
            salaries=salaries.add(gross).add(row.getEmployer());
        }
        MonthReportVO result=new MonthReportVO();
        result.setRows(rows);
        result.setRevenue(summary.getConfirmedNetRevenue());
        result.setPending(summary.getPendingAmount());
        result.setMissing(missing);
        result.setSalaries(salaries);
        result.setExpenses(expenses);
        result.setEstimatedProfit(result.getRevenue().subtract(salaries).subtract(expenses));
        return result;
    }

    @Override @Transactional(rollbackFor=Exception.class)
    public void add(MonthCostForm form) {
        Long tenant=access(form.getStoreId(),form.getPeriod());
        form.setEvidence(form.getEvidence().trim());
        if ("SALARY".equals(form.getCategory())) {
            if (form.getStaffId()==null || mapper.rows(tenant,form.getStoreId(),form.getPeriod()).stream()
                    .noneMatch(r->form.getStaffId().equals(r.getStaffId()))) throw new BizException("请选择本店工资归属员工");
        } else if (form.getStaffId()!=null || form.getAmount().signum()<=0 ||
                form.getGuarantee().add(form.getBonus()).add(form.getEmployer()).add(form.getDeduction()).signum()!=0)
            throw new BizException("费用须大于零且不可附带工资信息");
        try {
            mapper.add(tenant,IdUtil.getSnowflakeNextId(),form,SecurityUtils.getUserId());
        } catch (DuplicateKeyException e) {
            throw new BizException("该员工工资或凭据已登记，请先核对原记录");
        }
    }

    @Override @Transactional(rollbackFor=Exception.class)
    public void mark(MonthCostQuery q,Long id,boolean paid) {
        var row=report(q).getRows().stream().filter(r->id.equals(r.getId())).findFirst()
                .orElseThrow(()->new BizException("未找到该月记录"));
        if (paid && (row.getStaffId()==null || row.getPending()>0 || row.getNet().signum()<0
                || !YearMonth.parse(q.getPeriod()).isBefore(YearMonth.now(ZONE))))
            throw new BizException("请在月末后核对实发与提成月结");
        if (mapper.mark(SecurityUtils.getTenantId(),q.getStoreId(),row,SecurityUtils.getUserId(),paid)!=1)
            throw new BizException("记录已变更或已发放");
    }
}
