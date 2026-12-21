package com.wangjin.salon.service.controller;

import com.wangjin.common.result.Result;
import com.wangjin.salon.service.model.form.MonthCostForm;
import com.wangjin.salon.service.model.form.CostAllocationForm;
import com.wangjin.salon.service.model.form.MonthActionForm;
import com.wangjin.salon.service.model.form.MonthAdjustmentForm;
import com.wangjin.salon.service.model.form.SalaryProfileForm;
import com.wangjin.salon.service.model.query.SalaryProfileQuery;
import com.wangjin.salon.service.model.query.MonthCostQuery;
import com.wangjin.salon.service.model.query.SalaryPeriodQuery;
import com.wangjin.salon.service.model.vo.MonthReportVO;
import com.wangjin.salon.service.model.vo.MonthOverviewVO;
import com.wangjin.salon.service.model.vo.CostShareVO;
import com.wangjin.salon.service.model.vo.SalaryProfileVO;
import com.wangjin.salon.service.service.MonthCostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name="工资与成本")
@RestController
@RequestMapping("/api/v1/month-cost")
@RequiredArgsConstructor
public class MonthCostController {
    private final MonthCostService service;

    @GetMapping("/profiles")
    @Operation(summary = "查看门店员工的薪酬档历史")
    @PreAuthorize("hasAuthority('biz:cost:list')")
    public Result<List<SalaryProfileVO>> profiles(@Valid SalaryProfileQuery query) {
        return Result.success(service.profiles(query));
    }

    @PostMapping("/profiles/add")
    @Operation(summary = "按生效月新增薪酬档")
    @PreAuthorize("hasAuthority('biz:cost:manage')")
    public Result<Void> createProfile(@Valid @RequestBody SalaryProfileForm form) {
        service.createProfile(form);
        return Result.success();
    }

    @PostMapping("/profiles/{id}/void")
    @Operation(summary = "停用薪酬档，已登记的工资继续使用原档")
    @PreAuthorize("hasAuthority('biz:cost:manage')")
    public Result<Void> voidProfile(@PathVariable Long id, @Valid SalaryProfileQuery query) {
        service.voidProfile(query, id);
        return Result.success();
    }

    @GetMapping("/overview")
    @Operation(summary = "按归属月汇总所有授权门店的员工成本和管理利润")
    @PreAuthorize("hasAuthority('biz:cost:list')")
    public Result<MonthOverviewVO> overview(@Valid SalaryPeriodQuery query) {
        return Result.success(service.overview(query.getPeriod()));
    }

    @GetMapping("/report")
    @Operation(summary="门店月度工资与利润暂估")
    @PreAuthorize("hasAuthority('biz:cost:list')")
    public Result<MonthReportVO> report(@Valid MonthCostQuery query) {
        return Result.success(service.report(query));
    }

    @PostMapping("/allocations/preview")
    @Operation(summary = "预览跨店分摊凭据")
    @PreAuthorize("hasAuthority('biz:cost:manage')")
    public Result<List<CostShareVO>> preview(@Valid @RequestBody CostAllocationForm form) {
        return Result.success(service.preview(form));
    }

    @PostMapping("/allocations/add")
    @Operation(summary = "按已选门店权重批量登记工资或费用")
    @PreAuthorize("hasAuthority('biz:cost:manage')")
    public Result<Void> allocate(@Valid @RequestBody CostAllocationForm form) {
        service.allocate(form);
        return Result.success();
    }

    @PostMapping("/allocations/{id}/void")
    @Operation(summary = "按本店凭据ID整组作废未发放的分摊凭据")
    @PreAuthorize("hasAuthority('biz:cost:manage')")
    public Result<Void> voidAllocation(@PathVariable Long id, @Valid MonthCostQuery query) {
        service.voidAllocation(query, id);
        return Result.success();
    }

    @PostMapping("/add")
    @Operation(summary="登记月度工资或费用")
    @PreAuthorize("hasAuthority('biz:cost:manage')")
    public Result<Void> add(@Valid @RequestBody MonthCostForm form) {
        service.add(form);
        return Result.judge(true);
    }

    @PostMapping("/{id}/paid")
    @Operation(summary="登记工资已发放")
    @PreAuthorize("hasAuthority('biz:cost:manage')")
    public Result<Void> paid(@PathVariable Long id,@Valid MonthCostQuery query) {
        service.mark(query,id,true);
        return Result.judge(true);
    }

    @PostMapping("/{id}/void")
    @Operation(summary="作废未发放的工资或成本凭据")
    @PreAuthorize("hasAuthority('biz:cost:manage')")
    public Result<Void> cancel(@PathVariable Long id,@Valid MonthCostQuery query) {
        service.mark(query,id,false);
        return Result.judge(true);
    }

    @PostMapping("/close/submit")
    @Operation(summary = "送审关账或重述月报")
    @PreAuthorize("hasAuthority('biz:cost:manage')")
    public Result<Void> submit(@Valid MonthCostQuery query,
                             @Valid @RequestBody MonthActionForm form) {
        service.submit(query, form.getReason());
        return Result.judge(true);
    }

    @PostMapping("/close/{id}/approve")
    @Operation(summary = "复核通过并关账")
    @PreAuthorize("hasAuthority('biz:cost:review')")
    public Result<Void> approve(@PathVariable Long id, @Valid MonthCostQuery query,
                             @Valid @RequestBody MonthActionForm form) {
        service.review(query, id, true, form.getReason());
        return Result.judge(true);
    }

    @PostMapping("/close/{id}/return")
    @Operation(summary = "退回月报")
    @PreAuthorize("hasAuthority('biz:cost:review')")
    public Result<Void> returnReport(@PathVariable Long id, @Valid MonthCostQuery query,
                             @Valid @RequestBody MonthActionForm form) {
        service.review(query, id, false, form.getReason());
        return Result.judge(true);
    }

    @PostMapping("/adjustments/add")
    @Operation(summary = "登记已发工资或关账后费用差额")
    @PreAuthorize("hasAuthority('biz:cost:manage')")
    public Result<Void> adjust(@Valid MonthCostQuery query,
                             @Valid @RequestBody MonthAdjustmentForm form) {
        service.adjust(query, form);
        return Result.judge(true);
    }

    @PostMapping("/issues/{id}/resolve")
    @Operation(summary = "复核并答复工资异议")
    @PreAuthorize("hasAuthority('biz:cost:manage')")
    public Result<Void> resolve(@PathVariable Long id, @Valid MonthCostQuery query,
                             @Valid @RequestBody MonthActionForm form) {
        service.resolve(query, id, form.getReason());
        return Result.judge(true);
    }

    @GetMapping("/close/{id}/detail")
    @Operation(summary = "查看送审时的月报快照")
    @PreAuthorize("hasAuthority('biz:cost:list')")
    public Result<MonthReportVO> detail(@PathVariable Long id, @Valid MonthCostQuery query) {
        return Result.success(service.snapshot(query, id));
    }
}
