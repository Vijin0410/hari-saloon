package com.wangjin.salon.service.controller;

import com.wangjin.common.result.Result;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.AgendaQuery;
import com.wangjin.salon.service.model.query.RosterQuery;
import com.wangjin.salon.service.model.vo.AgendaVO;
import com.wangjin.salon.service.model.vo.RosterVO;
import com.wangjin.salon.service.service.AgendaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name="员工排班和预约接待")
@RestController
@RequestMapping("/api/v1/agenda")
@RequiredArgsConstructor
public class AgendaController {
    private final AgendaService service;

    @GetMapping("/day")
    @Operation(summary="按营业日查看排班、预约和可约时段")
    @PreAuthorize("hasAuthority('biz:agenda:list')")
    public Result<AgendaVO> day(@Valid AgendaQuery query) {
        return Result.success(service.day(query));
    }

    @GetMapping("/month")
    @Operation(summary = "查询门店月度班表")
    @PreAuthorize("hasAuthority('biz:roster:list')")
    public Result<RosterVO> month(@Valid RosterQuery query) {
        return Result.success(service.month(query));
    }

    @PostMapping("/roster/add")
    @Operation(summary = "批量设置员工日班表、休息与请假")
    @PreAuthorize("hasAuthority('biz:agenda:shift')")
    public Result<Void> roster(@Valid @RequestBody RosterForm form) {
        service.roster(form);
        return Result.judge(true);
    }

    @PostMapping("/shift/add")
    @Operation(summary="添加班次")
    @PreAuthorize("hasAuthority('biz:agenda:shift')")
    public Result<Void> shift(@Valid @RequestBody ShiftForm form) {
        service.shift(form);
        return Result.judge(true);
    }

    @PostMapping("/book/add")
    @Operation(summary="登记预约")
    @PreAuthorize("hasAuthority('biz:agenda:book')")
    public Result<Void> book(@Valid @RequestBody BookingForm form) {
        service.book(form);
        return Result.judge(true);
    }

    @PostMapping("/walk-in/add")
    @Operation(summary="按当前时间登记现场散客")
    @PreAuthorize("hasAuthority('biz:agenda:book')")
    public Result<Void> walkIn(@Valid @RequestBody WalkInForm form) {
        service.walkIn(form);
        return Result.judge(true);
    }

    @PostMapping("/{id}/remove")
    @Operation(summary="移除班次")
    @PreAuthorize("hasAuthority('biz:agenda:shift')")
    public Result<Void> remove(@PathVariable Long id, @RequestParam Long storeId, @Valid @RequestBody AgendaChangeForm form) {
        service.change(storeId,id,form,"REMOVE");
        return Result.judge(true);
    }

    @PostMapping("/{id}/move")
    @Operation(summary="调整预约")
    @PreAuthorize("hasAuthority('biz:agenda:book')")
    public Result<Void> move(@PathVariable Long id, @RequestParam Long storeId, @Valid @RequestBody AgendaChangeForm form) {
        service.change(storeId,id,form,"MOVE");
        return Result.judge(true);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary="取消预约")
    @PreAuthorize("hasAuthority('biz:agenda:book')")
    public Result<Void> cancel(@PathVariable Long id, @RequestParam Long storeId, @Valid @RequestBody AgendaChangeForm form) {
        service.change(storeId,id,form,"CANCEL");
        return Result.judge(true);
    }

    @PostMapping("/{id}/done")
    @Operation(summary="完成预约")
    @PreAuthorize("hasAuthority('biz:agenda:book')")
    public Result<Void> done(@PathVariable Long id, @RequestParam Long storeId, @Valid @RequestBody AgendaChangeForm form) {
        service.change(storeId,id,form,"DONE");
        return Result.judge(true);
    }

    @PostMapping("/{id}/contacted")
    @Operation(summary="确认已通知顾客")
    @PreAuthorize("hasAuthority('biz:agenda:book')")
    public Result<Void> contacted(@PathVariable Long id, @RequestParam Long storeId) {
        service.contacted(storeId,id);
        return Result.judge(true);
    }
}
