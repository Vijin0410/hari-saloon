package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Schema(description = "抖音团购券核销记录")
public class DouyinVoucherVO {
    @Schema(description = "记录ID")
    private Long id;

    @Schema(description = "演示模式")
    private boolean demo;

    @Schema(description = "验券人ID")
    private Long createBy;

    @Schema(description = "验券准备时间")
    private LocalDateTime createTime;

    @Schema(description = "门店ID")
    private Long storeId;

    @Schema(description = "平台券标识")
    private String certificateId;

    @Schema(description = "套餐名称")
    private String title;

    @Schema(description = "平台核销流水号")
    private String verifyId;

    @Schema(description = "核销状态")
    private String status;

    @Schema(description = "发起核销时间")
    private LocalDateTime verifiedAt;

    @Schema(description = "撤销原因")
    private String cancelReason;

    @Schema(description = "撤销人ID")
    private Long cancelBy;

    @Schema(description = "撤销成功时间")
    private LocalDateTime cancelledAt;
}
