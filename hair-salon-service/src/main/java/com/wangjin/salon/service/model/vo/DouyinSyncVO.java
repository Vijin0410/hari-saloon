package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "抖音同步结果")
public class DouyinSyncVO {
    @Schema(description = "联通或拉取结果")
    private String message;
    @Schema(description = "是否有下一页")
    private boolean more;
    @Schema(description = "明细")
    private List<DouyinLedgerVO> records;
}
