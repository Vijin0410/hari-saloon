package com.wangjin.salon.service.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.wangjin.salon.service.mapper.SalonRechargeOrderMapper;
import com.wangjin.salon.service.model.entity.SalonRechargeOrder;
import com.wangjin.salon.service.service.MemberAssetService;
import com.wangjin.salon.service.service.MemberBalanceBatchService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 充值赠送解冻单笔执行器。
 * <p>
 * 独立 bean 的原因：占坑更新（unfrozen_time 条件置位）与解冻流水必须在同一事务，
 * 若放在 {@code RechargeOrderServiceImpl} 内被同类自调用，@Transactional 不走代理、事务失效。
 */
@Service
@RequiredArgsConstructor
public class RechargeGiftUnfreezeExecutor {

    private final SalonRechargeOrderMapper rechargeOrderMapper;
    private final MemberAssetService memberAssetService;
    private final MemberBalanceBatchService memberBalanceBatchService;

    /** 余额桶：3冻结；变动类型 9=解冻 */
    private static final int BUCKET_FROZEN = 3;
    private static final int CT_UNFREEZE = 9;

    /**
     * 单笔解冻：条件更新占坑（幂等，rows=0 表示已被处理），成功后冻结桶扣减一行流水，同一事务。
     * 赠送桶原值保留（冻结仅是占用标记），解冻即释放占用、可用余额随之恢复。
     *
     * @return 是否实际执行了解冻
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean unfreeze(SalonRechargeOrder order) {
        int rows = rechargeOrderMapper.update(null, Wrappers.<SalonRechargeOrder>lambdaUpdate()
                .set(SalonRechargeOrder::getUnfrozenTime, LocalDateTime.now())
                .eq(SalonRechargeOrder::getId, order.getId())
                .isNull(SalonRechargeOrder::getUnfrozenTime));
        if (rows == 0) {
            return false;
        }
        // 不保留旧账回退：缺批次视为不完整权益来源，不能再次盲扣汇总冻结桶。
        return memberBalanceBatchService.unfreezeByRechargeOrder(order.getId());
    }
}
