package com.wangjin.salon.service.service.impl;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.wangjin.common.exception.BizException;
import com.wangjin.salon.service.mapper.*;
import com.wangjin.salon.service.model.entity.*;
import com.wangjin.salon.service.service.MemberAssetService;
import com.wangjin.salon.service.service.MemberBalanceBatchService;
import com.wangjin.salon.service.service.MoneyAllocation;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;

/** 批次是储值真源；会员行锁串行化同一会员的扣款、退款、冻结、过期及调整。 */
@Service
@RequiredArgsConstructor
public class MemberBalanceBatchServiceImpl implements MemberBalanceBatchService {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private final SalonMemberBalanceBatchMapper batchMapper;
    private final SalonBalanceAllocationMapper allocationMapper;
    private final SalonOrderLineSettlementMapper lineMapper;
    private final SalonMemberMapper memberMapper;
    private final SalonOrderMapper orderMapper;
    private final SalonOrderItemMapper itemMapper;
    private final SalonRechargeOrderMapper rechargeMapper;
    private final SalonRechargeRefundMapper rechargeRefundMapper;
    private final MemberAssetService memberAssetService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createRechargeBatch(SalonRechargeOrder order) {
        if (order == null || order.getId() == null || !Integer.valueOf(1).equals(order.getStatus())) {
            throw new BizException("仅已支付充值单可以建立权益批次");
        }
        SalonMember member = lockMember(order.getMemberId());
        if (!Objects.equals(member.getStoreId(), order.getStoreId())) throw new BizException("充值门店与会员不一致");
        if (batchMapper.selectCount(Wrappers.<SalonMemberBalanceBatch>lambdaQuery()
                .eq(SalonMemberBalanceBatch::getRechargeOrderId, order.getId())) > 0) return;
        LocalDateTime paid = order.getPayTime() == null ? now() : order.getPayTime();
        JSONObject rule = rule(order.getActivitySnapshot());
        SalonMemberBalanceBatch batch = new SalonMemberBalanceBatch();
        batch.setMemberId(member.getId()); batch.setStoreId(order.getStoreId());
        batch.setRechargeOrderId(order.getId()); batch.setSourceType("RECHARGE");
        batch.setPrincipalOriginal(money(order.getPrincipalAmount())); batch.setGiftOriginal(money(order.getGiftAmount()));
        batch.setPrincipalRemaining(batch.getPrincipalOriginal()); batch.setGiftRemaining(batch.getGiftOriginal());
        batch.setRestrictionJson(order.getActivitySnapshot());
        batch.setUnlockAt(unlockAt(rule, paid));
        boolean frozen = batch.getUnlockAt() != null && batch.getUnlockAt().isAfter(paid);
        batch.setFrozenGiftRemaining(frozen ? batch.getGiftOriginal() : ZERO);
        batch.setUnfrozenTime(frozen ? null : paid);
        batch.setExpireTime(expireAt(rule, paid)); batch.setStatus("ACTIVE");
        boolean cash = Integer.valueOf(1).equals(order.getPayMethod());
        batch.setFeeStatus(cash ? "CONFIRMED" : "PENDING");
        if (cash) { batch.setNetValueTotal(batch.getPrincipalOriginal()); batch.setNetValueRemaining(batch.getPrincipalOriginal()); }
        batch.setCreateTime(paid);
        batchMapper.insert(batch);
        change(batch, 1, batch.getPrincipalOriginal(), 1, "RECHARGE", order.getId(), order.getRechargeNo(), "充值本金");
        change(batch, 2, batch.getGiftOriginal(), 2, "RECHARGE", order.getId(), order.getRechargeNo(), "充值赠送");
        change(batch, 3, batch.getFrozenGiftRemaining(), 8, "RECHARGE", order.getId(), order.getRechargeNo(), "活动赠送冻结");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void consumeOrder(Long memberId, Long orderId, BigDecimal balanceAmount, BigDecimal pointAmount) {
        SalonMember member = lockMember(memberId);
        SalonOrder order = requireOrder(memberId, orderId);
        if (lineMapper.selectCount(Wrappers.<SalonOrderLineSettlement>lambdaQuery().eq(SalonOrderLineSettlement::getOrderId, orderId)) > 0) {
            throw new BizException("订单结算构成已经生成，不能重复扣款");
        }
        processDueLocked(member, now());
        List<SalonOrderItem> items = itemMapper.selectList(Wrappers.<SalonOrderItem>lambdaQuery()
                .eq(SalonOrderItem::getOrderId, orderId).orderByAsc(SalonOrderItem::getId));
        if (items.isEmpty()) throw new BizException("订单没有可结算明细");
        List<BigDecimal> bases = items.stream().map(i -> money(i.getSubtotal())).toList();
        List<BigDecimal> points = MoneyAllocation.split(money(pointAmount), bases);
        List<BigDecimal> capacities = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) capacities.add(bases.get(i).subtract(points.get(i)));
        List<BigDecimal> balances = MoneyAllocation.split(money(balanceAmount), capacities);
        for (int i = 0; i < items.size(); i++) {
            SalonOrderLineSettlement line = new SalonOrderLineSettlement();
            line.setOrderId(orderId); line.setOrderItemId(items.get(i).getId()); line.setLaborBase(bases.get(i));
            line.setPointAmount(points.get(i)); line.setBalanceAmount(balances.get(i));
            line.setExternalAmount(capacities.get(i).subtract(balances.get(i)));
            if (line.getExternalAmount().signum() < 0) throw new BizException("订单行支付金额超过可支付面额");
            lineMapper.insert(line);
            if (balances.get(i).signum() > 0) consumeLocked(member, order, items.get(i), line, balances.get(i));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<BalanceAllocation> consume(Long memberId, Long orderId, Long orderItemId, BigDecimal amount) {
        SalonMember member = lockMember(memberId);
        SalonOrder order = requireOrder(memberId, orderId);
        SalonOrderItem item = orderItemId == null ? null : itemMapper.selectById(orderItemId);
        if (item == null || !orderId.equals(item.getOrderId())) throw new BizException("储值扣款必须关联原订单行");
        processDueLocked(member, now());
        return consumeLocked(member, order, item, null, money(amount));
    }

    private List<BalanceAllocation> consumeLocked(SalonMember member, SalonOrder order, SalonOrderItem item,
                                                 SalonOrderLineSettlement line, BigDecimal amount) {
        if (amount.signum() <= 0) return List.of();
        List<SalonMemberBalanceBatch> batches = batches(member.getId());
        BigDecimal left = amount;
        List<BalanceAllocation> result = new ArrayList<>();
        // 临期独立赠送先用；普通充送仍按原充值到账顺序，不把所有批次汇成一个比例。
        List<SalonMemberBalanceBatch> giftFirst = batches.stream()
                .filter(b -> nz(b.getPrincipalRemaining()).signum() == 0 || b.getExpireTime() != null && flag(rule(b.getRestrictionJson()), "nearExpiryPriority", true))
                .sorted(Comparator.comparing(SalonMemberBalanceBatch::getExpireTime, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SalonMemberBalanceBatch::getId)).toList();
        for (SalonMemberBalanceBatch batch : giftFirst) {
            if (left.signum() == 0) break;
            JSONObject policy = rule(batch.getRestrictionJson());
            if (!flag(policy, "giftIndependentUse", true)) continue;
            BigDecimal gift = giftCapacity(batch, order, item, line).min(left);
            if (gift.signum() == 0) continue;
            result.add(deduct(batch, order, item, ZERO, gift)); left = left.subtract(gift);
        }
        for (SalonMemberBalanceBatch batch : batches) {
            if (left.signum() == 0) break;
            BigDecimal principal = nz(batch.getPrincipalRemaining());
            BigDecimal gift = giftCapacity(batch, order, item, line);
            JSONObject policy = rule(batch.getRestrictionJson());
            if (nz(batch.getFrozenGiftRemaining()).signum() > 0 && !flag(policy, "principalUsableWhenFrozen", true)) principal = ZERO;
            if (principal.signum() == 0 && !flag(policy, "giftIndependentUse", true)) gift = ZERO;
            BigDecimal total = principal.add(gift);
            if (total.signum() == 0) continue;
            BigDecimal face = total.min(left);
            BigDecimal giftTake = face.multiply(gift).divide(total, 2, RoundingMode.HALF_UP).min(gift);
            BigDecimal principalTake = face.subtract(giftTake);
            if (principalTake.compareTo(principal) > 0) { principalTake = principal; giftTake = face.subtract(principal); }
            result.add(deduct(batch, order, item, principalTake, giftTake)); left = left.subtract(face);
        }
        if (left.signum() > 0) throw new BizException("合格储值权益不足，请减少余额支付或选择其他支付方式");
        return result;
    }

    private BalanceAllocation deduct(SalonMemberBalanceBatch batch, SalonOrder order, SalonOrderItem item, BigDecimal principal, BigDecimal gift) {
        batch.setPrincipalRemaining(nz(batch.getPrincipalRemaining()).subtract(principal));
        batch.setGiftRemaining(nz(batch.getGiftRemaining()).subtract(gift)); batchMapper.updateById(batch);
        SalonBalanceAllocation row = allocation(batch, "CONSUME", order.getId(), item.getId(), null, null, principal, gift);
        allocationMapper.insert(row); refreshNet(batch);
        change(batch, 1, principal.negate(), 3, "ORDER", order.getId(), order.getOrderNo(), "储值批次核销本金");
        change(batch, 2, gift.negate(), 3, "ORDER", order.getId(), order.getOrderNo(), "储值批次核销赠送");
        return view(row);
    }

    private BigDecimal giftCapacity(SalonMemberBalanceBatch batch, SalonOrder order, SalonOrderItem item, SalonOrderLineSettlement line) {
        BigDecimal capacity = nz(batch.getGiftRemaining()).subtract(nz(batch.getFrozenGiftRemaining())).max(ZERO);
        JSONObject policy = rule(batch.getRestrictionJson());
        if (policy == null || capacity.signum() == 0) return capacity;
        if (!scope(policy.getStr("allowedStoreIds"), order.getStoreId())
                || !scope(policy.getStr("allowedItemTypes"), item.getItemType())
                || !scope(policy.getStr("allowedItemIds"), item.getItemId())) return ZERO;
        BigDecimal min = policy.getBigDecimal("minConsumeAmount");
        if (min != null && nz(order.getPayableAmount()).compareTo(min) < 0) return ZERO;
        if (!flag(policy, "allowMemberDiscount", true) && item.getDiscountRate() != null && item.getDiscountRate().compareTo(BigDecimal.ONE) < 0) return ZERO;
        BigDecimal points = line == null ? nz(order.getPointDeductAmount()) : nz(line.getPointAmount());
        if (!flag(policy, "allowPoints", true) && points.signum() > 0) return ZERO;
        if (!flag(policy, "allowOtherDiscount", true) && item.getPrice() != null && item.getUnitPrice() != null && item.getPrice().compareTo(item.getUnitPrice()) < 0) return ZERO;
        List<SalonBalanceAllocation> used = allocationMapper.selectList(Wrappers.<SalonBalanceAllocation>lambdaQuery().eq(SalonBalanceAllocation::getBatchId, batch.getId()));
        BigDecimal single = policy.getBigDecimal("singleUseLimit");
        if (single != null) capacity = capacity.min(single.subtract(giftUsed(used, order.getId(), null)).max(ZERO));
        BigDecimal period = policy.getBigDecimal("periodUseLimit");
        Integer days = policy.getInt("periodDays");
        if (period != null && days != null) {
            LocalDateTime start = now().toLocalDate().minusDays(days - 1L).atStartOfDay();
            capacity = capacity.min(period.subtract(giftUsed(used, null, start)).max(ZERO));
        }
        return capacity;
    }

    private BigDecimal giftUsed(List<SalonBalanceAllocation> rows, Long orderId, LocalDateTime start) {
        return rows.stream().filter(r -> orderId == null || orderId.equals(r.getOrderId()))
                .filter(r -> start == null || r.getCreateTime() != null && !r.getCreateTime().isBefore(start))
                .map(r -> "REFUND".equals(r.getDirection()) ? nz(r.getGiftAmount()).negate() : nz(r.getGiftAmount()))
                .reduce(ZERO, BigDecimal::add).max(ZERO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<BalanceAllocation> refund(Long memberId, Long orderId, Long refundId, BigDecimal amount) {
        lockMember(memberId);
        List<SalonBalanceAllocation> prior = allocationMapper.selectList(Wrappers.<SalonBalanceAllocation>lambdaQuery()
                .eq(SalonBalanceAllocation::getOrderId, orderId).eq(SalonBalanceAllocation::getDirection, "REFUND"));
        List<SalonBalanceAllocation> same = prior.stream().filter(r -> Objects.equals(refundId, r.getRefundId())).toList();
        if (!same.isEmpty()) return same.stream().map(this::view).toList();
        List<SalonBalanceAllocation> source = allocationMapper.selectList(Wrappers.<SalonBalanceAllocation>lambdaQuery()
                .eq(SalonBalanceAllocation::getMemberId, memberId).eq(SalonBalanceAllocation::getOrderId, orderId)
                .eq(SalonBalanceAllocation::getDirection, "CONSUME").orderByAsc(SalonBalanceAllocation::getId));
        if (source.isEmpty()) throw new BizException("订单缺少储值批次原分配，不能退款");
        BigDecimal paid = source.stream().map(SalonBalanceAllocation::getFaceAmount).reduce(ZERO, BigDecimal::add);
        BigDecimal already = prior.stream().map(SalonBalanceAllocation::getFaceAmount).reduce(ZERO, BigDecimal::add);
        BigDecimal cumulative = already.add(money(amount));
        if (cumulative.compareTo(paid) > 0) throw new BizException("储值退款超过原消费金额");
        List<BigDecimal> oldAmounts = source.stream().map(s -> prior.stream()
                .filter(r -> s.getId().equals(r.getSourceAllocationId())).map(SalonBalanceAllocation::getFaceAmount)
                .reduce(ZERO, BigDecimal::add)).toList();
        List<BigDecimal> increments = MoneyAllocation.incremental(money(amount), source.stream().map(SalonBalanceAllocation::getFaceAmount).toList(), oldAmounts);
        List<BalanceAllocation> result = new ArrayList<>();
        for (int i = 0; i < source.size(); i++) {
            SalonBalanceAllocation original = source.get(i);
            List<SalonBalanceAllocation> restored = prior.stream().filter(r -> original.getId().equals(r.getSourceAllocationId())).toList();
            BigDecimal oldFace = restored.stream().map(SalonBalanceAllocation::getFaceAmount).reduce(ZERO, BigDecimal::add);
            BigDecimal face = increments.get(i);
            if (face.signum() <= 0) continue;
            BigDecimal oldP = restored.stream().map(SalonBalanceAllocation::getPrincipalAmount).reduce(ZERO, BigDecimal::add);
            BigDecimal targetFace = oldFace.add(face);
            BigDecimal pTarget = targetFace.compareTo(original.getFaceAmount()) == 0 ? original.getPrincipalAmount()
                    : original.getPrincipalAmount().multiply(targetFace).divide(original.getFaceAmount(), 2, RoundingMode.HALF_UP);
            BigDecimal principal = pTarget.subtract(oldP), gift = face.subtract(principal);
            SalonMemberBalanceBatch batch = requireBatch(original.getBatchId());
            if ("REVERSED".equals(batch.getStatus())) throw new BizException("已退卡批次不能恢复消费权益，请人工处理原退款");
            batch.setPrincipalRemaining(nz(batch.getPrincipalRemaining()).add(principal));
            batch.setGiftRemaining(nz(batch.getGiftRemaining()).add(gift)); batchMapper.updateById(batch);
            SalonBalanceAllocation row = allocation(batch, "REFUND", orderId, original.getOrderItemId(), refundId, original.getId(), principal, gift);
            allocationMapper.insert(row); refreshNet(batch);
            change(batch, 1, principal, 4, "REFUND", refundId, null, "原批次构成退回本金");
            change(batch, 2, gift, 4, "REFUND", refundId, null, "原批次构成退回赠送");
            processDueLocked(lockMember(memberId), now());
            result.add(view(row));
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adjust(Long memberId, int bucket, BigDecimal delta, String remark) {
        SalonMember member = lockMember(memberId);
        BigDecimal value = money(delta);
        if (bucket != 1 && bucket != 2) throw new BizException("仅可调整本金或赠送，冻结须按批次活动规则处理");
        if (value.signum() == 0) return;
        if (value.signum() > 0) {
            SalonMemberBalanceBatch batch = new SalonMemberBalanceBatch();
            batch.setMemberId(memberId); batch.setStoreId(member.getStoreId()); batch.setSourceType("MANUAL");
            batch.setPrincipalOriginal(bucket == 1 ? value : ZERO); batch.setPrincipalRemaining(batch.getPrincipalOriginal());
            batch.setGiftOriginal(bucket == 2 ? value : ZERO); batch.setGiftRemaining(batch.getGiftOriginal());
            batch.setFrozenGiftRemaining(ZERO); batch.setUnfrozenTime(now()); batch.setStatus("ACTIVE");
            // 人工增加本金未关联外部资金凭证，不能伪造已确认商家净收入；纯赠送的经营净值为0。
            batch.setFeeStatus(bucket == 1 ? "PENDING" : "CONFIRMED");
            batch.setNetValueTotal(bucket == 1 ? null : ZERO); batch.setNetValueRemaining(bucket == 1 ? null : ZERO);
            batchMapper.insert(batch); change(batch, bucket, value, 5, "MANUAL", batch.getId(), null, remark);
            return;
        }
        BigDecimal left = value.negate();
        for (SalonMemberBalanceBatch batch : batches(memberId)) {
            BigDecimal capacity = bucket == 1 ? nz(batch.getPrincipalRemaining())
                    : nz(batch.getGiftRemaining()).subtract(nz(batch.getFrozenGiftRemaining()));
            BigDecimal take = capacity.min(left);
            if (take.signum() <= 0) continue;
            if (bucket == 1) batch.setPrincipalRemaining(capacity.subtract(take)); else batch.setGiftRemaining(nz(batch.getGiftRemaining()).subtract(take));
            batchMapper.updateById(batch);
            SalonBalanceAllocation row = allocation(batch, "ADJUSTMENT", null, null, null, null, bucket == 1 ? take : ZERO, bucket == 2 ? take : ZERO);
            allocationMapper.insert(row); refreshNet(batch); change(batch, bucket, take.negate(), 5, "MANUAL", batch.getId(), null, remark);
            left = left.subtract(take); if (left.signum() == 0) break;
        }
        if (left.signum() > 0) throw new BizException("可调整批次余额不足");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean unfreeze(Long batchId) {
        SalonMemberBalanceBatch initial = batchMapper.selectById(batchId);
        if (initial == null) return false;
        lockMember(initial.getMemberId());
        SalonMemberBalanceBatch batch = requireBatch(batchId);
        if (batch.getUnlockAt() != null && batch.getUnlockAt().isAfter(now())) throw new BizException("赠送尚未到约定解冻时间");
        return unfreezeLocked(batch, now());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean unfreezeByRechargeOrder(Long rechargeId) {
        SalonMemberBalanceBatch batch = batchMapper.selectOne(Wrappers.<SalonMemberBalanceBatch>lambdaQuery().eq(SalonMemberBalanceBatch::getRechargeOrderId, rechargeId));
        if (batch == null) throw new BizException("充值缺少权益批次");
        return unfreeze(batch.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int processDue(Long memberId, LocalDateTime time) { return processDueLocked(lockMember(memberId), time); }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int processDue() {
        List<Long> memberIds = batchMapper.selectList(Wrappers.<SalonMemberBalanceBatch>lambdaQuery().eq(SalonMemberBalanceBatch::getStatus, "ACTIVE"))
                .stream().map(SalonMemberBalanceBatch::getMemberId).distinct().sorted().toList();
        int changed = 0;
        for (Long id : memberIds) changed += processDue(id, now());
        return changed;
    }

    private int processDueLocked(SalonMember member, LocalDateTime time) {
        int changed = 0;
        for (SalonMemberBalanceBatch batch : batches(member.getId())) {
            if (batch.getExpireTime() != null && !batch.getExpireTime().isAfter(time) && nz(batch.getGiftRemaining()).signum() > 0) {
                BigDecimal frozen = nz(batch.getFrozenGiftRemaining()), gift = nz(batch.getGiftRemaining());
                batch.setGiftRemaining(ZERO); batch.setFrozenGiftRemaining(ZERO); batchMapper.updateById(batch);
                change(batch, 3, frozen.negate(), 9, "EXPIRE", batch.getId(), null, "赠送失效释放冻结");
                change(batch, 2, gift.negate(), 10, "EXPIRE", batch.getId(), null, "批次赠送到期清零"); changed++;
            } else if (batch.getUnlockAt() != null && !batch.getUnlockAt().isAfter(time) && unfreezeLocked(batch, time)) changed++;
        }
        return changed;
    }

    private boolean unfreezeLocked(SalonMemberBalanceBatch batch, LocalDateTime time) {
        BigDecimal frozen = nz(batch.getFrozenGiftRemaining());
        if (frozen.signum() == 0) return false;
        batch.setFrozenGiftRemaining(ZERO); batch.setUnfrozenTime(time); batchMapper.updateById(batch);
        change(batch, 3, frozen.negate(), 9, "RECHARGE", batch.getRechargeOrderId(), null, "按充值快照解冻");
        if (batch.getRechargeOrderId() != null) rechargeMapper.update(null, Wrappers.<SalonRechargeOrder>lambdaUpdate()
                .set(SalonRechargeOrder::getUnfrozenTime, time).eq(SalonRechargeOrder::getId, batch.getRechargeOrderId()));
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmNetValue(Long rechargeId, BigDecimal net) {
        if (net == null || net.signum() < 0) throw new BizException("商家净入账价值不能为空或为负");
        SalonMemberBalanceBatch initial = batchMapper.selectOne(Wrappers.<SalonMemberBalanceBatch>lambdaQuery().eq(SalonMemberBalanceBatch::getRechargeOrderId, rechargeId));
        if (initial == null) throw new BizException("充值缺少权益批次");
        lockMember(initial.getMemberId());
        SalonMemberBalanceBatch batch = requireBatch(initial.getId());
        // 平台真实补贴可能使商家净额超过顾客本金；本金权益不变，资金凭证在对账服务校验。
        batch.setNetValueTotal(money(net)); batch.setFeeStatus("CONFIRMED"); refreshNet(batch);
    }

    /** 按累计已核销本金计算净值差额，末笔清空；赠送独立使用的本金为0，净值也为0。 */
    private void refreshNet(SalonMemberBalanceBatch batch) {
        if (batch.getNetValueTotal() == null) { batchMapper.updateById(batch); return; }
        BigDecimal original = nz(batch.getPrincipalOriginal()), signedPrincipal = ZERO, previousNet = ZERO;
        List<SalonBalanceAllocation> rows = allocationMapper.selectList(Wrappers.<SalonBalanceAllocation>lambdaQuery()
                .eq(SalonBalanceAllocation::getBatchId, batch.getId()).orderByAsc(SalonBalanceAllocation::getId));
        for (SalonBalanceAllocation row : rows) {
            boolean refund = "REFUND".equals(row.getDirection());
            signedPrincipal = signedPrincipal.add(refund ? nz(row.getPrincipalAmount()).negate() : nz(row.getPrincipalAmount()));
            BigDecimal cumulative = original.signum() == 0 ? ZERO : batch.getNetValueTotal().multiply(signedPrincipal).divide(original, 2, RoundingMode.HALF_UP);
            row.setNetValueAmount((refund ? previousNet.subtract(cumulative) : cumulative.subtract(previousNet)));
            allocationMapper.updateById(row); previousNet = cumulative;
        }
        batch.setNetValueRemaining("REVERSED".equals(batch.getStatus()) ? ZERO : batch.getNetValueTotal().subtract(previousNet));
        batchMapper.updateById(batch);
    }

    private SalonBalanceAllocation allocation(SalonMemberBalanceBatch batch, String direction, Long order, Long item,
                                              Long refund, Long source, BigDecimal p, BigDecimal g) {
        SalonBalanceAllocation row = new SalonBalanceAllocation(); row.setMemberId(batch.getMemberId()); row.setBatchId(batch.getId());
        row.setDirection(direction); row.setOrderId(order); row.setOrderItemId(item); row.setRefundId(refund); row.setSourceAllocationId(source);
        row.setPrincipalAmount(p); row.setGiftAmount(g); row.setFaceAmount(p.add(g)); row.setCreateTime(now()); return row;
    }
    private BalanceAllocation view(SalonBalanceAllocation row) { return new BalanceAllocation(row.getBatchId(), row.getFaceAmount(), row.getPrincipalAmount(), row.getGiftAmount(), row.getSourceAllocationId()); }
    private void change(SalonMemberBalanceBatch batch, int bucket, BigDecimal delta, int type, String biz, Long id, String no, String remark) {
        if (delta.signum() != 0) memberAssetService.changeBalance(batch.getMemberId(), bucket, delta, type, biz, id, no, remark);
    }
    private SalonMember lockMember(Long id) {
        SalonMember member = memberMapper.selectOne(Wrappers.<SalonMember>lambdaQuery().eq(SalonMember::getId, id).last("FOR UPDATE"));
        if (member == null) throw new BizException("会员不存在"); return member;
    }
    private SalonOrder requireOrder(Long member, Long id) {
        SalonOrder order = orderMapper.selectById(id);
        if (order == null || !Objects.equals(order.getMemberId(), member)) throw new BizException("订单与会员不一致"); return order;
    }
    private SalonMemberBalanceBatch requireBatch(Long id) {
        SalonMemberBalanceBatch batch = batchMapper.selectOne(Wrappers.<SalonMemberBalanceBatch>lambdaQuery().eq(SalonMemberBalanceBatch::getId, id).last("FOR UPDATE"));
        if (batch == null) throw new BizException("储值批次不存在"); return batch;
    }
    private List<SalonMemberBalanceBatch> batches(Long member) {
        List<Long> reserved = rechargeRefundMapper.selectList(Wrappers.<SalonRechargeRefund>lambdaQuery()
                        .eq(SalonRechargeRefund::getMemberId, member).in(SalonRechargeRefund::getStatus, "REQUESTED", "PROCESSING", "FAILED"))
                .stream().map(SalonRechargeRefund::getBatchId).toList();
        return batchMapper.selectList(Wrappers.<SalonMemberBalanceBatch>lambdaQuery().eq(SalonMemberBalanceBatch::getMemberId, member)
                .eq(SalonMemberBalanceBatch::getStatus, "ACTIVE").last("FOR UPDATE"))
                .stream().filter(batch -> !reserved.contains(batch.getId()))
                .sorted(Comparator.comparing(SalonMemberBalanceBatch::getCreateTime, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(SalonMemberBalanceBatch::getId)).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseBatch(Long batchId, Long refundId) {
        SalonMemberBalanceBatch initial = batchMapper.selectById(batchId);
        if (initial == null) throw new BizException("储值批次不存在");
        lockMember(initial.getMemberId());
        SalonMemberBalanceBatch batch = requireBatch(batchId);
        if ("REVERSED".equals(batch.getStatus())) return;
        BigDecimal principal = nz(batch.getPrincipalRemaining()), gift = nz(batch.getGiftRemaining());
        BigDecimal frozen = nz(batch.getFrozenGiftRemaining());
        SalonBalanceAllocation row = allocation(batch, "REVERSAL", null, null, refundId, null, principal, gift);
        allocationMapper.insert(row);
        batch.setPrincipalRemaining(ZERO); batch.setGiftRemaining(ZERO); batch.setFrozenGiftRemaining(ZERO);
        batch.setStatus("REVERSED"); refreshNet(batch);
        change(batch, 3, frozen.negate(), 9, "RECHARGE_REFUND", refundId, null, "退卡撤销冻结权益");
        change(batch, 1, principal.negate(), 11, "RECHARGE_REFUND", refundId, null, "退卡退回剩余本金");
        change(batch, 2, gift.negate(), 11, "RECHARGE_REFUND", refundId, null, "退卡撤销关联赠送");
    }
    private boolean scope(String json, Object value) {
        if (json == null || json.isBlank() || "[]".equals(json)) return true;
        return JSONUtil.parseArray(json).stream().anyMatch(v -> Objects.equals(String.valueOf(v), String.valueOf(value)));
    }
    private boolean flag(JSONObject policy, String key, boolean fallback) { return policy == null || policy.get(key) == null ? fallback : policy.getInt(key) == 1; }
    private JSONObject rule(String json) {
        if (json == null || json.isBlank()) return null;
        try { return JSONUtil.parseObj(json); } catch (Exception e) { throw new BizException("充值活动快照损坏，不能继续变更权益"); }
    }
    private LocalDateTime unlockAt(JSONObject policy, LocalDateTime paid) {
        if (policy == null) return null;
        return switch (policy.getStr("freezeMode", "NONE")) {
            case "DAYS" -> paid.plusDays(policy.getInt("freezeDays", 0));
            case "NEXT_MONTH" -> YearMonth.from(paid).plusMonths(1).atDay(1).atStartOfDay();
            case "UNTIL_DATE" -> date(policy.getStr("unfreezeTime"));
            default -> null;
        };
    }
    private LocalDateTime expireAt(JSONObject policy, LocalDateTime paid) {
        if (policy == null) return null;
        LocalDateTime explicit = date(policy.getStr("giftExpireTime"));
        return explicit != null ? explicit : policy.getInt("giftValidDays") == null ? null
                : paid.toLocalDate().plusDays(policy.getInt("giftValidDays")).plusDays(1).atStartOfDay();
    }
    private LocalDateTime date(String s) { return s == null || s.isBlank() ? null : LocalDateTime.parse(s.replace(' ', 'T')); }
    private LocalDateTime now() { return LocalDateTime.now(ZoneId.of("Asia/Shanghai")); }
    private BigDecimal money(BigDecimal v) { return nz(v).setScale(2, RoundingMode.UNNECESSARY); }
    private BigDecimal nz(BigDecimal v) { return v == null ? ZERO : v; }
}
