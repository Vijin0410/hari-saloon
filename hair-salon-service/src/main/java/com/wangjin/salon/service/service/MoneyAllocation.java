package com.wangjin.salon.service.service;

import com.wangjin.common.exception.BizException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 分币比例分配：最大余数法，输入顺序决定同余尾差，合计严格等于目标。 */
public final class MoneyAllocation {
    private MoneyAllocation() { }

    public static List<BigDecimal> split(BigDecimal total, List<BigDecimal> weights) {
        long cents = total.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact();
        if (cents < 0) throw new BizException("分配金额不能为负");
        BigDecimal weightTotal = weights.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (weights.stream().anyMatch(w -> w.signum() < 0) || weightTotal.signum() == 0 && cents > 0) {
            throw new BizException("金额分配权重不正确");
        }
        List<Long> allocated = new ArrayList<>();
        List<BigDecimal> remainders = new ArrayList<>();
        long used = 0;
        for (BigDecimal weight : weights) {
            BigDecimal raw = weightTotal.signum() == 0 ? BigDecimal.ZERO
                    : BigDecimal.valueOf(cents).multiply(weight).divide(weightTotal, 12, RoundingMode.DOWN);
            long floor = raw.setScale(0, RoundingMode.DOWN).longValueExact();
            allocated.add(floor); remainders.add(raw.subtract(BigDecimal.valueOf(floor))); used += floor;
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < weights.size(); i++) order.add(i);
        order.sort(Comparator.<Integer, BigDecimal>comparing(remainders::get).reversed().thenComparingInt(i -> i));
        for (long i = 0; i < cents - used; i++) {
            int index = order.get((int) (i % order.size())); allocated.set(index, allocated.get(index) + 1);
        }
        return allocated.stream().map(v -> BigDecimal.valueOf(v, 2)).toList();
    }

    /** 累计退款分配；已成功份额是下限，避免最大余数法在后续一分钱退款时出现逆向份额。 */
    public static List<BigDecimal> incremental(BigDecimal amount, List<BigDecimal> originals, List<BigDecimal> previous) {
        BigDecimal paid = originals.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal returned = previous.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (returned.add(amount).compareTo(paid) > 0) throw new BizException("退款超过原支付额度");
        List<BigDecimal> targets = split(returned.add(amount), originals);
        List<BigDecimal> increments = new ArrayList<>();
        for (int i = 0; i < targets.size(); i++) increments.add(targets.get(i).subtract(previous.get(i)).max(BigDecimal.ZERO));
        long excess = increments.stream().reduce(BigDecimal.ZERO, BigDecimal::add).subtract(amount).movePointRight(2).longValueExact();
        for (int i = increments.size() - 1; i >= 0 && excess > 0; i--) {
            long available = increments.get(i).movePointRight(2).longValueExact();
            long take = Math.min(excess, available);
            increments.set(i, increments.get(i).subtract(BigDecimal.valueOf(take, 2))); excess -= take;
        }
        return increments;
    }
}
