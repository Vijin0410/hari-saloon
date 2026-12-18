package com.wangjin.salon.service.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wangjin.salon.service.model.form.DouyinPrepareForm;
import com.wangjin.salon.service.model.form.DouyinSettlementForm;
import com.wangjin.salon.service.model.form.DouyinPlanForm;
import com.wangjin.salon.service.model.form.DouyinVerifyForm;
import com.wangjin.salon.service.model.vo.DouyinLineVO;
import com.wangjin.salon.service.model.query.DouyinVoucherQuery;
import com.wangjin.salon.service.model.vo.DouyinVoucherVO;
import java.util.List;

public interface DouyinVoucherService {
    List<DouyinVoucherVO> prepare(DouyinPrepareForm form);
    List<DouyinLineVO> options(Long storeId);
    DouyinVoucherVO bind(Long id, DouyinPlanForm form);
    DouyinVoucherVO verify(Long id, DouyinVerifyForm form);
    DouyinVoucherVO cancel(Long id, String reason);
    DouyinVoucherVO settle(Long id, DouyinSettlementForm form);
    DouyinVoucherVO check(Long id);
    Page<DouyinVoucherVO> page(DouyinVoucherQuery query);
}
