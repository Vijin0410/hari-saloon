package com.wangjin.salon.service.controller;

import com.wangjin.common.result.PageResult;
import com.wangjin.common.result.Result;
import com.wangjin.salon.service.model.form.DouyinCancelForm;
import com.wangjin.salon.service.model.form.DouyinCreditForm;
import com.wangjin.salon.service.model.form.DouyinPlanForm;
import com.wangjin.salon.service.model.form.DouyinPrepareForm;
import com.wangjin.salon.service.model.form.DouyinSettlementForm;
import com.wangjin.salon.service.model.form.DouyinSyncForm;
import com.wangjin.salon.service.model.form.DouyinVerifyForm;
import com.wangjin.salon.service.model.query.DouyinVoucherQuery;
import com.wangjin.salon.service.model.vo.DouyinLineVO;
import com.wangjin.salon.service.model.vo.DouyinSyncVO;
import com.wangjin.salon.service.model.vo.DouyinVoucherVO;
import com.wangjin.salon.service.service.DouyinVoucherService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "抖音团购核销")
@RestController
@RequestMapping("/api/v1/douyin-vouchers")
@RequiredArgsConstructor
public class DouyinVoucherController {
    private final DouyinVoucherService service;

    @GetMapping("/page")
    @Operation(summary = "门店核销台账")
    @PreAuthorize("hasAuthority('biz:douyin:list')")
    public PageResult<DouyinVoucherVO> page(@Valid DouyinVoucherQuery query) {
        var page = service.page(query);
        return PageResult.success(page.getRecords(), page.getTotal());
    }

    @PostMapping("/prepare")
    @Operation(summary = "查询门店可用的普通团购券")
    @PreAuthorize("hasAuthority('biz:douyin:verify')")
    public Result<List<DouyinVoucherVO>> prepare(@Valid @RequestBody DouyinPrepareForm form) {
        return Result.success(service.prepare(form));
    }

    @GetMapping("/options")
    @Operation(summary = "套餐可选服务")
    @PreAuthorize("hasAuthority('biz:douyin:bind')")
    public Result<List<DouyinLineVO>> options(@RequestParam Long storeId) {
        return Result.success(service.options(storeId));
    }

    @PostMapping("/{id}/credit")
    @Operation(summary = "绑定充值团购本金和赠送")
    @PreAuthorize("hasAuthority('biz:douyin:bind') and hasAuthority('biz:recharge:add')")
    public Result<DouyinVoucherVO> credit(@PathVariable Long id, @Valid @RequestBody DouyinCreditForm form) {
        return Result.success(service.credit(id, form));
    }

    @PostMapping("/{id}/bind")
    @Operation(summary = "按查验结果绑定门店服务套餐")
    @PreAuthorize("hasAuthority('biz:douyin:bind')")
    public Result<DouyinVoucherVO> bind(@PathVariable Long id, @Valid @RequestBody DouyinPlanForm form) {
        return Result.success(service.bind(id, form));
    }

    @PostMapping("/{id}/verify")
    @Operation(summary = "确认核销一张券")
    @PreAuthorize("hasAuthority('biz:douyin:verify')")
    public Result<DouyinVoucherVO> verify(@PathVariable Long id, @Valid @RequestBody DouyinVerifyForm form) {
        return Result.success(service.verify(id, form));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "撤销误核销")
    @PreAuthorize("hasAuthority('biz:douyin:cancel')")
    public Result<DouyinVoucherVO> cancel(@PathVariable Long id, @Valid @RequestBody DouyinCancelForm form) {
        return Result.success(service.cancel(id, form.getReason().trim()));
    }

    @PostMapping("/{id}/settle")
    @Operation(summary = "逐券确认抖音分账与银行到账")
    @PreAuthorize("hasAuthority('biz:douyin:settle')")
    public Result<DouyinVoucherVO> settle(@PathVariable Long id, @Valid @RequestBody DouyinSettlementForm form) {
        return Result.success(service.settle(id, form));
    }

    @PostMapping("/sync")
    @Operation(summary="按核销日期同步一页预计分账并比对")
    @PreAuthorize("hasAuthority('biz:douyin:settle')")
    public Result<DouyinSyncVO> sync(@Valid @RequestBody DouyinSyncForm form) {
        return Result.success(service.sync(form));
    }

    @GetMapping("/probe")
    @Operation(summary="只读检测门店与来客根账户")
    @PreAuthorize("hasAuthority('biz:douyin:settle')")
    public Result<DouyinSyncVO> probe(@RequestParam Long storeId) {
        return Result.success(service.probe(storeId));
    }

    @PostMapping("/{id}/check")
    @Operation(summary = "查询并核对不确定的核销结果")
    @PreAuthorize("hasAuthority('biz:douyin:verify')")
    public Result<DouyinVoucherVO> check(@PathVariable Long id) {
        return Result.success(service.check(id));
    }
}
