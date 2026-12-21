package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

@Data
@Schema(description = "门店日程")
public class AgendaEntryVO {
    @Schema(description = "日程ID")
    private Long id;
    @Schema(description = "班表所属门店ID")
    private Long storeId;
    @Schema(description = "员工ID")
    private Long staffId;
    @Schema(description = "员工姓名")
    private String staffName;
    @Schema(description = "营业日")
    private LocalDate workDay;
    @Schema(description = "开始时间")
    private String startAt;
    @Schema(description = "结束时间")
    private String endAt;
    @Schema(description = "是否为现场散客接待")
    private boolean walkIn;
    @Schema(description = "日程类型")
    private String kind;
    @Schema(description = "日程状态")
    private String state;
    @Schema(description = "服务项目ID")
    private Long serviceId;
    @Schema(description = "服务项目")
    private String serviceName;
    @Schema(description = "顾客称呼")
    private String guest;
    @Schema(description = "联系手机")
    private String phone;
    @Schema(description = "日程版本")
    private Integer version;
    @Schema(description = "日程取消原因")
    private String cancelReason;
    @Schema(description = "调整通知")
    private String message;
}
