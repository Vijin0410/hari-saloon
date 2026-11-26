package com.wangjin.salon.service.model.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
@Data
@Schema(description = "提成明细")
public class CommissionRecordVO {
    @Schema(description = "台账ID") private Long id;
    @Schema(description = "门店ID") private Long storeId;
    @Schema(description = "员工ID") private Long staffId;
    @Schema(description = "员工名称") private String staffName;
    @Schema(description = "来源类型") private String sourceType;
    @Schema(description = "来源ID") private Long sourceId;
    @Schema(description = "原单号") private String sourceNo;
    @Schema(description = "来源行ID") private Long sourceItemId;
    @Schema(description = "项目名称") private String itemName;
    @Schema(description = "人员角色") private String staffRole;
    @Schema(description = "业绩面额") private BigDecimal faceAmount;
    @Schema(description = "劳动计提基数") private BigDecimal laborBasis;
    @Schema(description = "经营净值") private BigDecimal netBasis;
    @Schema(description = "规则ID") private Long ruleId;
    @Schema(description = "规则版本") private Integer ruleVersion;
    @Schema(description = "人员份额") private BigDecimal share;
    @Schema(description = "应计提成") private BigDecimal commissionAmount;
    @Schema(description = "业务日期") private LocalDate businessDate;
    @Schema(description = "结算月份") private String period;
    @Schema(description = "状态") private String status;
    @Schema(description = "方向") private String direction;
    @Schema(description = "原台账ID") private Long originalRecordId;
    @Schema(description = "退款ID") private Long refundId;
    @Schema(description = "结算单ID") private Long settlementId;
    @Schema(description = "原因") private String reason;
}
