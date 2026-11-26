package com.wangjin.salon.service.service;

import com.wangjin.salon.service.model.form.RechargeRefundForm;
import com.wangjin.salon.service.model.vo.RechargeRefundVO;
import com.wangjin.salon.service.pay.ChannelRefundResult;
import java.util.List;

/** 独立于待支付取消的充值退卡/撤销资金状态机。 */
public interface RechargeRefundService {
    RechargeRefundVO preview(Long rechargeId, String type);
    RechargeRefundVO apply(Long rechargeId, RechargeRefundForm form);
    RechargeRefundVO detail(Long id);
    List<RechargeRefundVO> listByRecharge(Long rechargeId);
    RechargeRefundVO execute(Long id);
    RechargeRefundVO query(Long id);
    RechargeRefundVO confirmOffline(Long id, String evidence);
    /** 仅供已验签渠道回调使用，无HTTP直接确认入口。 */
    boolean handleVerifiedResult(String refundNo, ChannelRefundResult result);
    int compensateTenant();
}
