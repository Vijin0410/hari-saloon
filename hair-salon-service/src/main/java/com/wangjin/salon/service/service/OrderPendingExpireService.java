package com.wangjin.salon.service.service;

public interface OrderPendingExpireService {

    /** 逐启用租户取消已到期且无未决/成功扫码流水的散客挂单，返回归档订单数。 */
    int expireDueOrders();
}
