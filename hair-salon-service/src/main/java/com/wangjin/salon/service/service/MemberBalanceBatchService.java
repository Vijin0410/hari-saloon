package com.wangjin.salon.service.service;

import com.wangjin.salon.service.model.entity.SalonRechargeOrder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 储值批次领域服务，统一处理充值批次、比例核销和原构成退款。 */
public interface MemberBalanceBatchService {

    /** 为已支付充值建立批次；同一充值单重复调用必须幂等。 */
    void createRechargeBatch(SalonRechargeOrder order);

    /**
     * 按到账顺序和批次当前构成比例扣减会员权益。
     * @return 本次消费产生的分配行
     */
    List<BalanceAllocation> consume(Long memberId, Long orderId, Long orderItemId, BigDecimal amount);

    /** 按原消费分配累计比例恢复会员权益，退款行指向原分配行。 */
    List<BalanceAllocation> refund(Long memberId, Long orderId, Long refundId, BigDecimal amount);

    /** 解冻指定批次的冻结赠送。 */
    boolean unfreeze(Long batchId);

    /** 按充值单解冻对应赠送批次，供既有定时解冻任务幂等调用。 */
    boolean unfreezeByRechargeOrder(Long rechargeOrderId);

    /** 回填充值渠道商家净入账价值，并按批次分配比例刷新净值快照。 */
    void confirmNetValue(Long rechargeOrderId, BigDecimal netValueTotal);

    /** 生成订单逐行支付构成，并核销每行合格权益。 */
    void consumeOrder(Long memberId, Long orderId, BigDecimal balanceAmount, BigDecimal pointAmount);

    /** 手工调整须同步批次来源，不允许独立修改余额汇总。 */
    void adjust(Long memberId, int balanceType, BigDecimal changeAmount, String remark);

    /** 处理会员已到期的解冻和赠送失效，使用北京时间边界。 */
    int processDue(Long memberId, LocalDateTime now);

    /** 当前租户内批次解冻与过期。 */
    int processDue();

    /** 资金已实际退回后撤销整批剩余本金/赠送，成功重放幂等。 */
    void reverseBatch(Long batchId, Long refundId);

    record BalanceAllocation(Long batchId, BigDecimal faceAmount, BigDecimal principalAmount,
                             BigDecimal giftAmount, Long sourceAllocationId) {
    }
}
