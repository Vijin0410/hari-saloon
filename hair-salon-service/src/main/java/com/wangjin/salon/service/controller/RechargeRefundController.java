package com.wangjin.salon.service.controller;

import com.wangjin.common.result.Result;
import com.wangjin.common.web.annotation.PreventDuplicateResubmit;
import com.wangjin.salon.service.model.form.RechargeRefundEvidenceForm;
import com.wangjin.salon.service.model.form.RechargeRefundForm;
import com.wangjin.salon.service.model.vo.RechargeRefundVO;
import com.wangjin.salon.service.service.RechargeRefundService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/recharges")
@Tag(name = "充值撤销与批次退卡")
public class RechargeRefundController {
    private final RechargeRefundService service;
    @GetMapping("/{id}/refunds")
    @Operation(summary = "按原充值单找回充值退款记录")
    @PreAuthorize("hasAuthority('biz:recharge:refund')")
    public Result<List<RechargeRefundVO>> list(@PathVariable Long id) {
        return Result.success(service.listByRecharge(id));
    }
    @GetMapping("/{id}/reversal-preview")
    @Operation(summary = "充值撤销或退卡预览")
    @PreAuthorize("hasAuthority('biz:recharge:refund')")
    public Result<RechargeRefundVO> preview(@PathVariable Long id, @RequestParam String type) {
        return Result.success(service.preview(id, type));
    }
    @PostMapping("/{id}/reverse")
    @Operation(summary = "建立充值撤销或退卡单据并发起原路退款")
    @PreventDuplicateResubmit
    @PreAuthorize("hasAuthority('biz:recharge:refund')")
    public Result<RechargeRefundVO> apply(@PathVariable Long id, @Valid @RequestBody RechargeRefundForm form) {
        return Result.success(service.apply(id, form));
    }
    @GetMapping("/refunds/{id}/detail")
    @Operation(summary = "查询充值退款单据")
    @PreAuthorize("hasAuthority('biz:recharge:refund')")
    public Result<RechargeRefundVO> detail(@PathVariable Long id) { return Result.success(service.detail(id)); }
    @PostMapping("/refunds/{id}/retry")
    @Operation(summary = "以原幂等单号重试充值渠道退款")
    @PreventDuplicateResubmit
    @PreAuthorize("hasAuthority('biz:recharge:refund')")
    public Result<RechargeRefundVO> retry(@PathVariable Long id) { return Result.success(service.execute(id)); }
    @PostMapping("/refunds/{id}/query")
    @Operation(summary = "查询原路退款结果并确认权益撤销")
    @PreAuthorize("hasAuthority('biz:recharge:refund')")
    public Result<RechargeRefundVO> query(@PathVariable Long id) { return Result.success(service.query(id)); }
    @PostMapping("/refunds/{id}/confirm-offline")
    @Operation(summary = "凭证确认线下充值已退回资金")
    @PreventDuplicateResubmit
    @PreAuthorize("hasAuthority('biz:recharge:refund')")
    public Result<RechargeRefundVO> confirmOffline(@PathVariable Long id, @Valid @RequestBody RechargeRefundEvidenceForm form) {
        return Result.success(service.confirmOffline(id, form.getEvidenceReference()));
    }
}
