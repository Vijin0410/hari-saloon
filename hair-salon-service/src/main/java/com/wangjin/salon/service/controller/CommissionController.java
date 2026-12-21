package com.wangjin.salon.service.controller;
import com.wangjin.common.result.Result;
import com.wangjin.common.web.annotation.PreventDuplicateResubmit;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.CommissionQuery;
import com.wangjin.salon.service.model.vo.*;
import com.wangjin.salon.service.service.CommissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@Tag(name = "员工绩效提成")
@RestController
@RequestMapping("/api/v1/commissions")
@RequiredArgsConstructor
public class CommissionController {
    private final CommissionService service;
    @Operation(summary = "提成规则列表") @GetMapping("/rules") @PreAuthorize("hasAuthority('biz:commission:rule')")
    public Result<List<CommissionRuleVO>> rules() { return Result.success(service.rules()); }
    @Operation(summary = "新增提成规则草稿") @PostMapping("/rules/add") @PreAuthorize("hasAuthority('biz:commission:rule')") @PreventDuplicateResubmit
    public Result<Long> add(@Valid @RequestBody CommissionRuleForm form) { return Result.success(service.createRule(form)); }
    @Operation(summary = "发布提成规则") @PostMapping("/rules/{id}/publish") @PreAuthorize("hasAuthority('biz:commission:rule')") @PreventDuplicateResubmit
    public Result<Void> publish(@PathVariable Long id) { service.publishRule(id); return Result.success(); }
    @Operation(summary = "提成明细与汇总") @GetMapping("/report") @PreAuthorize("hasAuthority('biz:commission:list')")
    public Result<CommissionReportVO> report(@Valid CommissionQuery query) { return Result.success(service.report(query)); }
    @Operation(summary = "导出绩效明细（最多10000条，沿用本人及门店范围）")
    @GetMapping("/export") @PreAuthorize("hasAuthority('biz:commission:list')")
    public Result<List<CommissionRecordVO>> export(@Valid CommissionQuery query) { return Result.success(service.exportRecords(query)); }
    @Operation(summary = "绩效记录详情")
    @GetMapping("/{id}/detail") @PreAuthorize("hasAuthority('biz:commission:list')")
    public Result<CommissionRecordVO> detail(@PathVariable Long id) { return Result.success(service.detail(id)); }
    @Operation(summary = "补录原计提的缺失归属或金额，提交确认")
    @PostMapping("/{id}/resolve")
    @PreAuthorize("hasAuthority('biz:commission:settle')")
    public Result<Void> resolve(@PathVariable Long id, @Valid @RequestBody CommissionResolveForm form) {
        service.resolve(id, form);
        return Result.success();
    }

    @Operation(summary = "确认提成") @PostMapping("/{id}/confirm") @PreAuthorize("hasAuthority('biz:commission:confirm')") @PreventDuplicateResubmit
    public Result<Void> confirm(@PathVariable Long id) { service.confirm(id); return Result.success(); }
    @Operation(summary = "提成月结") @PostMapping("/settlements/add") @PreAuthorize("hasAuthority('biz:commission:settle')") @PreventDuplicateResubmit
    public Result<Long> settle(@Valid @RequestBody CommissionSettlementForm form) { return Result.success(service.settle(form)); }
}
