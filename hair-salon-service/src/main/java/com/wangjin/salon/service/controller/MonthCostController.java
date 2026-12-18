package com.wangjin.salon.service.controller;

import com.wangjin.common.result.Result;
import com.wangjin.salon.service.model.form.MonthCostForm;
import com.wangjin.salon.service.model.query.MonthCostQuery;
import com.wangjin.salon.service.model.vo.MonthReportVO;
import com.wangjin.salon.service.service.MonthCostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name="工资与成本")
@RestController
@RequestMapping("/api/v1/month-cost")
@RequiredArgsConstructor
public class MonthCostController {
    private final MonthCostService service;

    @GetMapping("/report")
    @Operation(summary="门店月度工资与利润暂估")
    @PreAuthorize("hasAuthority('biz:cost:list')")
    public Result<MonthReportVO> report(@Valid MonthCostQuery query) {
        return Result.success(service.report(query));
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
}
