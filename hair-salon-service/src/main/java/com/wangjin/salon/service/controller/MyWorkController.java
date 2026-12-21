package com.wangjin.salon.service.controller;

import com.wangjin.common.result.Result;
import com.wangjin.salon.service.model.query.MyWorkQuery;
import com.wangjin.salon.service.model.vo.MyWorkReportVO;
import com.wangjin.salon.service.service.CommissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import com.wangjin.salon.service.model.form.MonthActionForm;
import com.wangjin.salon.service.model.query.MonthCostQuery;
import com.wangjin.salon.service.model.query.SalaryPeriodQuery;
import com.wangjin.salon.service.model.vo.MySalaryVO;
import com.wangjin.salon.service.service.MonthCostService;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@Tag(name = "我的业绩")
@RestController
@RequestMapping("/api/v1/my-work")
@RequiredArgsConstructor
public class MyWorkController {
    private final MonthCostService costs;
    private final CommissionService commissionService;

    @Operation(summary = "查询本人服务、销售与提成变动")
    @GetMapping("/report")
    @PreAuthorize("hasAuthority('biz:myWork:list')")
    public Result<MyWorkReportVO> report(@Valid MyWorkQuery query) {
        return Result.success(commissionService.myWork(query));
    }

    @Operation(summary = "按月查看本人已发放工资及异议答复")
    @GetMapping("/salaries")
    @PreAuthorize("hasAuthority('biz:myWork:list')")
    public Result<List<MySalaryVO>> salaries(@Valid SalaryPeriodQuery query) {
        return Result.success(costs.salaries(query.getPeriod()));
    }

    @Operation(summary = "提交本人工资异议")
    @PostMapping("/salaries/{id}/issues/add")
    @PreAuthorize("hasAuthority('biz:myWork:list')")
    public Result<Void> raiseIssue(@PathVariable Long id, @Valid MonthCostQuery query,
                                   @Valid @RequestBody MonthActionForm form) {
        costs.raiseIssue(query, id, form.getReason());
        return Result.judge(true);
    }
}
