package com.wangjin.salon.service.model.query;

import com.wangjin.common.base.BasePageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "收银台挂单查询（未选会员仅本店散客，选会员查询其授权门店挂单）")
public class OrderPendingPageQuery extends BasePageQuery {

    @NotNull(message = "请选择收银门店")
    @Schema(description = "当前收银门店ID")
    private Long storeId;

    @Schema(description = "选中的会员ID（为空时仅查询本店散客挂单）")
    private Long memberId;
}
