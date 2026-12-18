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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "我的业绩")
@RestController
@RequestMapping("/api/v1/my-work")
@RequiredArgsConstructor
public class MyWorkController {
    private final CommissionService commissionService;

    @Operation(summary = "查询本人服务、销售与提成变动")
    @GetMapping("/report")
    @PreAuthorize("hasAuthority('biz:myWork:list')")
    public Result<MyWorkReportVO> report(@Valid MyWorkQuery query) {
        return Result.success(commissionService.myWork(query));
    }
}
