package com.wangjin.salon.service.controller;

import com.wangjin.common.result.Result;
import com.wangjin.common.web.annotation.PreventDuplicateResubmit;
import com.wangjin.salon.service.model.form.ReconcilePaymentForm;
import com.wangjin.salon.service.model.form.ReconStatementImportForm;
import com.wangjin.salon.service.model.form.ReconcileRefundFeeForm;
import com.wangjin.salon.service.model.vo.ReconStatementVO;
import com.wangjin.salon.service.model.vo.ReconAdjustmentVO;
import com.wangjin.salon.service.model.query.FinanceQuery;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wangjin.common.result.PageResult;
import java.util.List;
import com.wangjin.salon.service.service.PaymentReconciliationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 平台账单费用确认入口；实际自动导入器复用同一 Service。 */
@Tag(name = "22.支付对账")
@RestController
@RequestMapping("/api/v1/pay/reconciliation")
@RequiredArgsConstructor
public class PaymentReconciliationController {
    private final PaymentReconciliationService reconciliationService;

    @Operation(summary = "确认支付流水手续费与商家实收")
    @PostMapping("/{id}/confirm")
    @PreventDuplicateResubmit
    @PreAuthorize("hasAuthority('biz:pay:reconcile:confirm') or T(com.wangjin.common.security.util.SecurityUtils).isRoot()")
    public Result<Void> confirm(@PathVariable Long id, @Valid @RequestBody ReconcilePaymentForm form) {
        reconciliationService.reconcile(id, form);
        return Result.success();
    }

    @Operation(summary = "导入规范化平台支付账单")
    @PostMapping("/statements/import")
    @PreAuthorize("hasAuthority('biz:pay:reconcile:import') or T(com.wangjin.common.security.util.SecurityUtils).isRoot()")
    public Result<ReconStatementVO> importStatement(@Valid @RequestBody ReconStatementImportForm form) {
        return Result.success(reconciliationService.importStatement(form));
    }

    @Operation(summary = "查询账单匹配与差异详情")
    @GetMapping("/statements/{id}/detail")
    @PreAuthorize("hasAuthority('biz:pay:reconcile:view') or T(com.wangjin.common.security.util.SecurityUtils).isRoot()")
    public Result<ReconStatementVO> detail(@PathVariable Long id) { return Result.success(reconciliationService.statementDetail(id)); }

    @Operation(summary = "查询支付费用确认与差异审计")
    @GetMapping("/{id}/adjustments")
    @PreAuthorize("hasAuthority('biz:pay:reconcile:view') or T(com.wangjin.common.security.util.SecurityUtils).isRoot()")
    public Result<List<ReconAdjustmentVO>> adjustments(@PathVariable Long id) { return Result.success(reconciliationService.adjustments(id)); }

    @Operation(summary = "平台对账批次分页")
    @GetMapping("/statements/page")
    @PreAuthorize("hasAuthority('biz:pay:reconcile:view') or T(com.wangjin.common.security.util.SecurityUtils).isRoot()")
    public PageResult<ReconStatementVO> statements(FinanceQuery query) {
        Page<ReconStatementVO> page = reconciliationService.statements(query);
        return PageResult.success(page.getRecords(), page.getTotal());
    }

    @Operation(summary = "确认退款明细实际返还手续费")
    @PostMapping("/refund-payments/{id}/fee-confirm")
    @PreventDuplicateResubmit
    @PreAuthorize("hasAuthority('biz:pay:reconcile:confirm') or T(com.wangjin.common.security.util.SecurityUtils).isRoot()")
    public Result<Void> refundFee(@PathVariable Long id, @Valid @RequestBody ReconcileRefundFeeForm form) {
        reconciliationService.reconcileRefundFee(id, form);
        return Result.success();
    }
}
