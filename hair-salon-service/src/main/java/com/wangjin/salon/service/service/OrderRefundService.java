package com.wangjin.salon.service.service;

import com.wangjin.salon.service.model.form.OrderRefundForm;
import com.wangjin.salon.service.model.vo.OrderRefundVO;

import java.math.BigDecimal;
import java.util.List;

/**
 * 订单退款（P6，docs/payment-design.md §9 阶段5）。
 */
public interface OrderRefundService {

    /**
     * 发起退款（整单或部分金额）：门店权限校验 -> 校验可退余额（实收-已退-处理中）->
     * 按原支付构成比例分摊 -> 本地事务提交退款单与分摊行（持续占额）-> 事务外逐渠道原单退款 ->
     * 全部外部行成功后确认本地权益。未知结果查单，明确失败行按原单号重试。
     *
     * @param orderId 订单ID（须为已支付/部分退款）
     * @param form   退款表单（金额 + 原因）
     * @return 退款记录（status=0 处理中=渠道异步确认 / 1 成功=已生效）
     */
    OrderRefundVO apply(Long orderId, OrderRefundForm form);

    /** 复用原退款单号重试失败的渠道分摊行，不创建新退款单。 */
    OrderRefundVO retry(Long refundId);

    /** 仅供租户补偿任务使用：已知不存在或明确失败的分摊行按原单号重发。 */
    void retryPayment(Long paymentId);

    OrderRefundVO preview(Long orderId, BigDecimal amount);

    /**
     * 订单退款记录（含分摊明细，时间倒序）。
     */
    List<OrderRefundVO> listByOrder(Long orderId);
}
