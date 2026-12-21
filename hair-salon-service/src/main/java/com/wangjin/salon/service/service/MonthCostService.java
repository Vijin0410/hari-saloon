package com.wangjin.salon.service.service;

import com.wangjin.salon.service.model.form.MonthCostForm;
import com.wangjin.salon.service.model.form.MonthAdjustmentForm;
import com.wangjin.salon.service.model.query.MonthCostQuery;
import com.wangjin.salon.service.model.vo.MonthReportVO;

public interface MonthCostService {
    MonthReportVO report(MonthCostQuery query);
    void add(MonthCostForm form);
    void mark(MonthCostQuery query,Long id,boolean paid);
    void submit(MonthCostQuery query, String reason);
    void review(MonthCostQuery query, Long id, boolean approve, String reply);
    MonthReportVO snapshot(MonthCostQuery query, Long id);
    void adjust(MonthCostQuery query, MonthAdjustmentForm form);
}
