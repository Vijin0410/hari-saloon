package com.wangjin.salon.service.model.vo;

import com.wangjin.common.web.annotation.Dict;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "充值活动分页")
public class RechargeActivityPageVO {

    @Schema(description = "活动ID")
    private Long id;
    @Schema(description = "活动名称")
    private String name;
    @Schema(description = "充值门槛")
    private BigDecimal thresholdAmount;
    @Schema(description = "赠送金额")
    private BigDecimal giftAmount;
    @Schema(description = "生效时间（空=立即生效）")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;
    @Schema(description = "失效时间（空=长期有效）")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;
    @Schema(description = "排序")
    private Integer sort;
    @Schema(description = "状态：1启用 0禁用")
    @Dict(dictCode = "status")
    private Integer status;
    @Schema(description = "备注")
    private String remark;
    @Schema(description = "赠送模式：FIXED固定金额、RATE按比例")
    private String giftMode;
    @Schema(description = "赠送比例")
    private BigDecimal giftRate;
    @Schema(description = "赠送冻结模式")
    private String freezeMode;
    @Schema(description = "赠送冻结天数")
    private Integer freezeDays;
    @Schema(description = "赠送有效天数")
    private Integer giftValidDays;
    @Schema(description = "赠送失效时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime giftExpireTime;
    @Schema(description = "发布版本号")
    private Integer versionNo;
    @Schema(description = "发布状态")
    private String publishStatus;
    @Schema(description = "发布时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime publishedAt;
    @Schema(description = "创建时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
