package com.wangjin.salon.service.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.wangjin.common.exception.BizException;
import com.wangjin.common.security.util.SecurityUtils;
import com.wangjin.salon.service.converter.CommissionConverter;
import com.wangjin.salon.service.mapper.*;
import com.wangjin.salon.service.model.entity.*;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.CommissionQuery;
import com.wangjin.salon.service.model.query.MyWorkQuery;
import com.wangjin.salon.service.model.vo.*;
import com.wangjin.salon.service.service.*;
import com.wangjin.salon.system.mapper.SysUserMapper;
import com.wangjin.salon.system.model.entity.SysUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.*;
import java.time.*;
import java.util.*;

/** 提成以成交时规则、人员和劳动基数计提；退款生成原台账的反向行。 */
@Service
@RequiredArgsConstructor
public class CommissionServiceImpl implements CommissionService {
    private final SalonCommissionRuleMapper ruleMapper;
    private final SalonCommissionRecordMapper recordMapper;
    private final SalonCommissionSettlementMapper settlementMapper;
    private final SalonOrderMapper orderMapper;
    private final SalonOrderItemMapper itemMapper;
    private final SalonRefundOrderMapper refundMapper;
    private final SalonRechargeRefundMapper rechargeRefundMapper;
    private final SalonRechargeOrderMapper rechargeOrderMapper;
    private final SalonStorePermissionService storePermission;
    private final SalonRechargeActivityMapper activityMapper;
    private final SysUserMapper userMapper;
    private final OrderStaffMapper staffMapper;
    private final CommissionConverter converter;

    @Override @Transactional(rollbackFor = Exception.class)
    public Long createRule(CommissionRuleForm form) {
        if (form.getStoreId() != null) storePermission.assertStoreAccessible(form.getStoreId(), "无权限配置该门店提成");
        else if (!Boolean.TRUE.equals(storePermission.currentScope().getAllStoreScope())) throw new BizException("仅租户管理员可配置租户默认规则");
        if ("NET".equals(form.getBasis())) throw new BizException("净到账提成方案需先完成资金确认与差额审核，当前请使用劳动基数");
        if (form.getEndDate() != null && form.getEndDate().isBefore(form.getStartDate())) throw new BizException("失效日期不能早于生效日期");
        if ("PERCENT".equals(form.getMode()) && (form.getRate() == null || form.getFixedAmount() != null)) throw new BizException("百分比模式必须仅填写比例");
        if ("FIXED".equals(form.getMode()) && (form.getFixedAmount() == null || form.getRate() != null)) throw new BizException("固定金额模式必须仅填写金额");
        if ("TIERED".equals(form.getMode())) {
            if (form.getTierThreshold() == null || form.getTierThreshold().signum() <= 0 || form.getTierRate() == null
                    || form.getRate() == null || form.getFixedAmount() != null) {
                throw new BizException("请填写阶梯门槛、基础比例和超额比例");
            }
        } else if (form.getTierThreshold() != null || form.getTierRate() != null) {
            throw new BizException("仅阶梯模式可填写门槛和超额比例");
        }
        SalonCommissionRule rule = converter.form2Entity(form);
        rule.setVersionNo(1); rule.setStatus("DRAFT"); ruleMapper.insert(rule); return rule.getId();
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public void publishRule(Long id) {
        activityMapper.lockPublishing(SecurityUtils.getTenantId());
        SalonCommissionRule rule = ruleMapper.selectOne(Wrappers.<SalonCommissionRule>lambdaQuery().eq(SalonCommissionRule::getId, id).last("FOR UPDATE"));
        if (rule == null) throw new BizException("提成规则不存在");
        if (rule.getStoreId() != null) {
            storePermission.assertStoreAccessible(rule.getStoreId(), "无权限发布该门店提成");
        } else if (!Boolean.TRUE.equals(storePermission.currentScope().getAllStoreScope())) {
            throw new BizException("仅租户管理员可发布租户默认规则");
        }
        if ("PUBLISHED".equals(rule.getStatus())) return;
        for (SalonCommissionRule other : ruleMapper.selectList(Wrappers.<SalonCommissionRule>lambdaQuery().eq(SalonCommissionRule::getStatus, "PUBLISHED").eq(SalonCommissionRule::getSourceType, rule.getSourceType()))) {
            if (Objects.equals(rule.getStoreId(), other.getStoreId()) && Objects.equals(rule.getStaffId(), other.getStaffId()) && Objects.equals(rule.getItemId(), other.getItemId())
                    && (rule.getEndDate() == null || !rule.getEndDate().isBefore(other.getStartDate())) && (other.getEndDate() == null || !other.getEndDate().isBefore(rule.getStartDate()))) throw new BizException("同优先级生效规则存在冲突");
        }
        rule.setStatus("PUBLISHED"); rule.setRuleSnapshot(JSONUtil.toJsonStr(rule)); ruleMapper.updateById(rule);
    }

    @Override public List<CommissionRuleVO> rules() {
        return ruleMapper.selectList(Wrappers.<SalonCommissionRule>lambdaQuery().orderByDesc(SalonCommissionRule::getId)).stream()
                .filter(rule -> rule.getStoreId() == null || storePermission.canAccessStore(rule.getStoreId())).map(converter::rule2Vo).toList();
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public void accrueOrder(Long orderId) {
        SalonOrder order = orderMapper.selectOne(Wrappers.<SalonOrder>lambdaQuery().eq(SalonOrder::getId, orderId).last("FOR UPDATE"));
        if (order == null || order.getStatus() == SalonOrder.STATUS_PENDING || order.getStatus() == SalonOrder.STATUS_CANCELLED) return;
        if (recordMapper.selectCount(Wrappers.<SalonCommissionRecord>lambdaQuery().eq(SalonCommissionRecord::getSourceId, orderId).ne(SalonCommissionRecord::getSourceType, "RECHARGE")) > 0) return;
        LocalDate date = order.getPaidTime() == null ? today() : order.getPaidTime().toLocalDate();
        var items = itemMapper.selectList(Wrappers.<SalonOrderItem>lambdaQuery()
                .eq(SalonOrderItem::getOrderId, orderId).orderByAsc(SalonOrderItem::getId)).stream()
                .filter(item -> !Integer.valueOf(0).equals(item.getCommissionable())).toList();
        if (items.isEmpty()) return;
        var rules = activeRules(order.getStoreId(), date, List.of("SERVICE", "GOODS"));
        Set<Long> staffIds = new HashSet<>();
        for (var item : items) {
            staffIds.add(item.getStaffId());
            staffIds.add(item.getAssistantId());
        }
        staffIds.remove(null);
        Map<Long, String> names = new HashMap<>();
        if (!staffIds.isEmpty()) {
            userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                    .select(SysUser::getId, SysUser::getNickname, SysUser::getUsername)
                    .in(SysUser::getId, staffIds)).forEach(user ->
                    names.put(user.getId(), user.getNickname() == null ? user.getUsername() : user.getNickname()));
        }
        for (var item : items) {
            String type = item.getItemType() == 1 ? "SERVICE" : "GOODS";
            var rule = match(rules, type, item.getStaffId(), item.getItemId());
            BigDecimal assistant = item.getAssistantId() == null || rule == null ? BigDecimal.ZERO : nz(rule.getAssistantShare());
            BigDecimal mainShare = BigDecimal.ONE.subtract(assistant);
            BigDecimal basis = nz(item.getSubtotal());
            // 先把整行提成池取到分，再分主助。尾差留给助理，避免两人分别四舍五入。
            BigDecimal pool = rule == null ? null : calculate(rule, basis, item.getQuantity(), BigDecimal.ONE);
            BigDecimal mainAmount = pool == null ? null : money(pool.multiply(mainShare));
            BigDecimal mainFace = money(basis.multiply(mainShare));
            accrue(order.getStoreId(), type, orderId, order.getOrderNo(), item.getId(), item.getItemName(),
                    item.getStaffId(), names.get(item.getStaffId()), "MAIN", basis, mainFace, mainShare, rule, date, mainAmount);
            if (assistant.signum() > 0) {
                accrue(order.getStoreId(), type, orderId, order.getOrderNo(), item.getId(), item.getItemName(),
                        item.getAssistantId(), names.get(item.getAssistantId()), "ASSISTANT", basis,
                        basis.subtract(mainFace), assistant, rule, date, pool.subtract(mainAmount));
            }
        }
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public void accrueRecharge(SalonRechargeOrder recharge) {
        if (recordMapper.selectCount(Wrappers.<SalonCommissionRecord>lambdaQuery().eq(SalonCommissionRecord::getSourceId, recharge.getId()).eq(SalonCommissionRecord::getSourceType, "RECHARGE")) > 0) return;
        LocalDate date = recharge.getPayTime() == null ? today() : recharge.getPayTime().toLocalDate();
        Long staff = recharge.getSalesStaffId();
        var rule = match(activeRules(recharge.getStoreId(), date, List.of("RECHARGE")), "RECHARGE", staff, null);
        BigDecimal basis = nz(recharge.getPrincipalAmount());
        accrue(recharge.getStoreId(), "RECHARGE", recharge.getId(), recharge.getRechargeNo(), 0L, "会员充值",
                staff, staffName(staff), "SALES", basis, basis, BigDecimal.ONE, rule, date,
                rule == null ? null : calculate(rule, basis, 1, BigDecimal.ONE));
    }

    private void accrue(Long store, String type, Long source, String sourceNo, Long item, String itemName,
                        Long staff, String name, String role, BigDecimal basis, BigDecimal face, BigDecimal share,
                        SalonCommissionRule rule, LocalDate date, BigDecimal commission) {
        SalonCommissionRecord row = new SalonCommissionRecord();
        row.setStoreId(store); row.setSourceType(type); row.setSourceId(source); row.setSourceNo(sourceNo); row.setSourceItemId(item); row.setItemName(itemName);
        row.setStaffId(staff); row.setStaffRole(role); row.setShare(share); row.setLaborBasis(nz(basis)); row.setFaceAmount(face); row.setBusinessDate(date); row.setPeriod(YearMonth.from(date).toString());
        row.setDirection("ACCRUAL"); row.setRefundId(0L); row.setOriginalRecordId(0L);
        row.setStaffName(name == null ? "待补归属" : name);
        if (rule != null) {
            row.setRuleId(rule.getId()); row.setRuleVersion(rule.getVersionNo()); row.setRuleSnapshot(rule.getRuleSnapshot());
            if (!"NET".equals(rule.getBasis())) row.setCommissionAmount(commission);
        }
        row.setStatus(staff == null ? "NEEDS_STAFF" : rule == null ? "NEEDS_RULE" : "NET".equals(rule.getBasis()) ? "PENDING_FUNDS" : "PENDING");
        recordMapper.insert(row);
    }

    /** 确定性分币：一行一个提成池，再按主助份额分配。 */
    public static BigDecimal calculate(SalonCommissionRule rule, BigDecimal basis, Integer quantity, BigDecimal share) {
        BigDecimal pool = switch (rule.getMode()) {
            case "FIXED" -> rule.getFixedAmount().multiply(BigDecimal.valueOf(quantity == null ? 1 : quantity));
            case "TIERED" -> {
                BigDecimal first = basis.min(rule.getTierThreshold());
                yield first.multiply(rule.getRate()).add(basis.subtract(first).multiply(rule.getTierRate()));
            }
            default -> basis.multiply(rule.getRate());
        };
        return pool.multiply(share).setScale(2, RoundingMode.HALF_UP);
    }

    private List<SalonCommissionRule> activeRules(Long store, LocalDate date, List<String> types) {
        return ruleMapper.selectList(Wrappers.<SalonCommissionRule>lambdaQuery()
                .eq(SalonCommissionRule::getStatus, "PUBLISHED").in(SalonCommissionRule::getSourceType, types)
                .and(w -> w.isNull(SalonCommissionRule::getStoreId).or().eq(SalonCommissionRule::getStoreId, store))
                .le(SalonCommissionRule::getStartDate, date)
                .and(w -> w.isNull(SalonCommissionRule::getEndDate).or().ge(SalonCommissionRule::getEndDate, date)));
    }

    private SalonCommissionRule match(List<SalonCommissionRule> rules, String type, Long staff, Long item) {
        return rules.stream().filter(r -> type.equals(r.getSourceType()))
                .filter(r -> r.getStaffId() == null || Objects.equals(staff, r.getStaffId()))
                .filter(r -> r.getItemId() == null || Objects.equals(item, r.getItemId()))
                .max(Comparator.comparingInt(r -> (r.getStoreId() == null ? 0 : 100) + (r.getStaffId() == null ? 0 : 10) + (r.getItemId() == null ? 0 : 1))).orElse(null);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public void reverseRefund(Long refundId) {
        SalonRefundOrder refund = refundMapper.selectById(refundId); if (refund == null || refund.getStatus() != SalonRefundOrder.STATUS_SUCCESS) return;
        SalonOrder order = orderMapper.selectOne(Wrappers.<SalonOrder>lambdaQuery().eq(SalonOrder::getId, refund.getOrderId()).last("FOR UPDATE"));
        List<SalonCommissionRecord> originals = recordMapper.selectList(Wrappers.<SalonCommissionRecord>lambdaQuery().eq(SalonCommissionRecord::getSourceId, order.getId()).eq(SalonCommissionRecord::getDirection, "ACCRUAL").ne(SalonCommissionRecord::getSourceType, "RECHARGE").orderByAsc(SalonCommissionRecord::getId));
        List<SalonRefundOrder> successes = refundMapper.selectList(Wrappers.<SalonRefundOrder>lambdaQuery().eq(SalonRefundOrder::getOrderId, order.getId()).eq(SalonRefundOrder::getStatus, 1));
        BigDecimal totalRefund = successes.stream().map(r -> nz(r.getRefundAmount()).add(nz(r.getPointRefundAmount()))).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal face = nz(order.getReceivedAmount()).add(nz(order.getPointDeductAmount()));
        for (List<SalonCommissionRecord> pool : itemPools(originals).values()) reversePool(pool, refundId, totalRefund, face, "退款 " + refund.getRefundNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseRecharge(Long rechargeRefundId) {
        SalonRechargeRefund refund = rechargeRefundMapper.selectById(rechargeRefundId);
        if (refund == null || !"SUCCESS".equals(refund.getStatus())) return;
        SalonRechargeOrder recharge = rechargeOrderMapper.selectOne(Wrappers.<SalonRechargeOrder>lambdaQuery()
                .eq(SalonRechargeOrder::getId, refund.getRechargeOrderId()).last("FOR UPDATE"));
        if (recharge == null) throw new BizException("充值撤销缺少原充值单");
        List<SalonCommissionRecord> originals = recordMapper.selectList(Wrappers.<SalonCommissionRecord>lambdaQuery()
                .eq(SalonCommissionRecord::getSourceType, "RECHARGE").eq(SalonCommissionRecord::getSourceId, recharge.getId()).eq(SalonCommissionRecord::getDirection, "ACCRUAL"));
        if (originals.isEmpty()) return;
        BigDecimal totalRefund = rechargeRefundMapper.selectList(Wrappers.<SalonRechargeRefund>lambdaQuery()
                        .eq(SalonRechargeRefund::getRechargeOrderId, recharge.getId()).eq(SalonRechargeRefund::getStatus, "SUCCESS"))
                .stream().map(r -> nz(r.getPrincipalAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);
        reversePool(originals, rechargeRefundId, totalRefund, nz(recharge.getPrincipalAmount()), "充值撤销/退卡 " + refund.getRefundNo());
    }

    /** 先计算项目累计退款总目标，再按原台账及当前有效归属分币，已退金额作为下限。 */
    private void reversePool(List<SalonCommissionRecord> originals, Long refundId, BigDecimal refundAmount, BigDecimal paidAmount, String reason) {
        List<Long> ids = originals.stream().map(SalonCommissionRecord::getId).toList();
        List<SalonCommissionRecord> previousRows = recordMapper.selectList(Wrappers.<SalonCommissionRecord>lambdaQuery()
                .in(SalonCommissionRecord::getOriginalRecordId, ids).eq(SalonCommissionRecord::getDirection, "REFUND"));
        if (previousRows.stream().anyMatch(row -> Objects.equals(row.getRefundId(), refundId))) return;
        List<Amounts> initial = originals.stream().map(CommissionServiceImpl::amounts).toList();
        List<Amounts> previous = originals.stream().map(original -> previousRows.stream()
                .filter(row -> Objects.equals(row.getOriginalRecordId(), original.getId())).map(CommissionServiceImpl::amounts)
                .reduce(Amounts.ZERO, Amounts::add).negate()).toList();
        Amounts pool = initial.stream().reduce(Amounts.ZERO, Amounts::add);
        boolean clawback = originals.get(0).getRuleSnapshot() == null
                || JSONUtil.parseObj(originals.get(0).getRuleSnapshot()).getInt("refundClawback", 1) != 0;
        Amounts target = new Amounts(clawback ? refundTarget(pool.commission(), refundAmount, paidAmount) : BigDecimal.ZERO,
                refundTarget(pool.face(), refundAmount, paidAmount), refundTarget(pool.labor(), refundAmount, paidAmount));
        Amounts increment = target.subtract(previous.stream().reduce(Amounts.ZERO, Amounts::add)).positive();
        List<Amounts> increments = incrementalAmounts(increment, initial, previous);
        for (int i = 0; i < originals.size(); i++) {
            SalonCommissionRecord original = originals.get(i);
            Map<Long, Amounts> effective = effectiveStaffAmounts(original);
            Map<Long, Amounts> reversals = splitAmounts(increments.get(i), effective);
            reversals.forEach((staffId, amount) -> {
                if (!amount.isZero()) appendAdjustment(original, staffId, amount.negate(), "REFUND", refundId, reason);
            });
        }
    }

    private static BigDecimal refundTarget(BigDecimal original, BigDecimal refund, BigDecimal paid) {
        return paid.signum() == 0 ? original : original.multiply(refund.min(paid)).divide(paid, 2, RoundingMode.HALF_UP);
    }

    private SalonCommissionRecord copyOriginal(SalonCommissionRecord original) {
        SalonCommissionRecord row = JSONUtil.toBean(JSONUtil.toJsonStr(original), SalonCommissionRecord.class);
        row.setId(null); row.setSettlementId(null); row.setCreateTime(null); row.setUpdateTime(null); return row;
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public void correctStaff(Long orderId, String reason) {
        // 以已退款后的有效应计重分，原应计及已结算行只读；每次更正仅追加差额。
        orderMapper.selectOne(Wrappers.<SalonOrder>lambdaQuery().eq(SalonOrder::getId, orderId).last("FOR UPDATE"));
        List<SalonCommissionRecord> rows = recordMapper.selectList(Wrappers.<SalonCommissionRecord>lambdaQuery().eq(SalonCommissionRecord::getSourceId, orderId).eq(SalonCommissionRecord::getDirection, "ACCRUAL").ne(SalonCommissionRecord::getSourceType, "RECHARGE").orderByAsc(SalonCommissionRecord::getId));
        for (Map.Entry<Long, List<SalonCommissionRecord>> entry : itemPools(rows).entrySet()) {
            SalonOrderItem item = itemMapper.selectById(entry.getKey()); if (item == null) continue;
            rebalanceItem(entry.getValue(), item, reason);
        }
    }

    private void appendAdjustment(SalonCommissionRecord original, Long staffId, Amounts amount, String direction, Long refundId, String reason) {
        SalonCommissionRecord row = copyOriginal(original);
        row.setStaffId(staffId); row.setStaffName(staffName(staffId)); row.setDirection(direction);
        row.setOriginalRecordId(original.getId()); row.setRefundId(refundId);
        row.setCommissionAmount(original.getCommissionAmount() == null ? null : amount.commission());
        row.setFaceAmount(amount.face()); row.setLaborBasis(amount.labor());
        row.setReason(reason); row.setBusinessDate(today()); row.setPeriod(YearMonth.from(today()).toString());
        row.setStatus(staffId == null ? "NEEDS_STAFF" : original.getCommissionAmount() == null ? original.getStatus() : "PENDING");
        row.setSettlementId(null); recordMapper.insert(row);
    }

    private void rebalanceItem(List<SalonCommissionRecord> originals, SalonOrderItem item, String reason) {
        Map<Long, Map<Long, Amounts>> distributions = new LinkedHashMap<>();
        Amounts total = Amounts.ZERO;
        for (SalonCommissionRecord original : originals) {
            Map<Long, Amounts> effective = effectiveStaffAmounts(original);
            distributions.put(original.getId(), effective);
            total = total.add(effective.values().stream().reduce(Amounts.ZERO, Amounts::add).positive());
        }
        if (total.isZero()) return;
        SalonCommissionRecord original = originals.get(0);
        BigDecimal assistantShare = item.getAssistantId() == null || original.getRuleSnapshot() == null
                ? BigDecimal.ZERO : nz(JSONUtil.parseObj(original.getRuleSnapshot()).getBigDecimal("assistantShare"));
        assistantShare = assistantShare.max(BigDecimal.ZERO).min(BigDecimal.ONE);
        // 三项金额分别重分；业绩和劳动基数不由提成反算，零提成仍可更正归属。
        Amounts mainTarget = total.multiply(BigDecimal.ONE.subtract(assistantShare));
        Amounts assistantTarget = total.subtract(mainTarget);
        Map<Long, Amounts> quotas = new LinkedHashMap<>();
        if (!mainTarget.isZero()) quotas.put(item.getStaffId(), mainTarget);
        if (!assistantTarget.isZero()) quotas.merge(item.getAssistantId(), assistantTarget, Amounts::add);
        for (SalonCommissionRecord source : originals) {
            Map<Long, Amounts> effective = distributions.get(source.getId());
            Amounts remaining = effective.values().stream().reduce(Amounts.ZERO, Amounts::add).positive();
            Map<Long, Amounts> desired = new LinkedHashMap<>();
            for (Map.Entry<Long, Amounts> quota : quotas.entrySet()) {
                Amounts allocated = remaining.min(quota.getValue());
                if (!allocated.isZero()) desired.put(quota.getKey(), allocated);
                quota.setValue(quota.getValue().subtract(allocated));
                remaining = remaining.subtract(allocated);
            }
            appendDistributionCorrections(source, effective, desired, reason);
        }
    }

    private void appendDistributionCorrections(SalonCommissionRecord original, Map<Long, Amounts> effective, Map<Long, Amounts> desired, String reason) {
        Set<Long> owners = new LinkedHashSet<>(); owners.addAll(effective.keySet()); owners.addAll(desired.keySet());
        for (Long owner : owners) {
            Amounts delta = desired.getOrDefault(owner, Amounts.ZERO).subtract(effective.getOrDefault(owner, Amounts.ZERO));
            if (!delta.isZero()) appendAdjustment(original, owner, delta, "CORRECTION", 0L, reason);
        }
    }

    private Map<Long, Amounts> effectiveStaffAmounts(SalonCommissionRecord original) {
        Map<Long, Amounts> effective = new LinkedHashMap<>();
        effective.put(original.getStaffId(), amounts(original));
        recordMapper.selectList(Wrappers.<SalonCommissionRecord>lambdaQuery().eq(SalonCommissionRecord::getOriginalRecordId, original.getId()).in(SalonCommissionRecord::getDirection, "CORRECTION", "REFUND").orderByAsc(SalonCommissionRecord::getId))
                .forEach(row -> effective.merge(row.getStaffId(), amounts(row), Amounts::add));
        return effective;
    }

    private static Map<Long, List<SalonCommissionRecord>> itemPools(List<SalonCommissionRecord> originals) {
        Map<Long, List<SalonCommissionRecord>> items = new LinkedHashMap<>();
        for (SalonCommissionRecord original : originals) items.computeIfAbsent(original.getSourceItemId(), ignored -> new ArrayList<>()).add(original);
        return items;
    }

    private static List<Amounts> incrementalAmounts(Amounts increment, List<Amounts> initial, List<Amounts> previous) {
        List<BigDecimal> commissions = MoneyAllocation.incremental(increment.commission(), initial.stream().map(Amounts::commission).toList(), previous.stream().map(Amounts::commission).toList());
        List<BigDecimal> faces = MoneyAllocation.incremental(increment.face(), initial.stream().map(Amounts::face).toList(), previous.stream().map(Amounts::face).toList());
        List<BigDecimal> labors = MoneyAllocation.incremental(increment.labor(), initial.stream().map(Amounts::labor).toList(), previous.stream().map(Amounts::labor).toList());
        List<Amounts> result = new ArrayList<>();
        for (int i = 0; i < initial.size(); i++) result.add(new Amounts(commissions.get(i), faces.get(i), labors.get(i)));
        return result;
    }

    private static Map<Long, Amounts> splitAmounts(Amounts amount, Map<Long, Amounts> effective) {
        List<Long> owners = new ArrayList<>(effective.keySet());
        List<Amounts> weights = owners.stream().map(effective::get).map(Amounts::positive).toList();
        List<BigDecimal> commissions = MoneyAllocation.split(amount.commission(), weights.stream().map(Amounts::commission).toList());
        List<BigDecimal> faces = MoneyAllocation.split(amount.face(), weights.stream().map(Amounts::face).toList());
        List<BigDecimal> labors = MoneyAllocation.split(amount.labor(), weights.stream().map(Amounts::labor).toList());
        Map<Long, Amounts> result = new LinkedHashMap<>();
        for (int i = 0; i < owners.size(); i++) result.put(owners.get(i), new Amounts(commissions.get(i), faces.get(i), labors.get(i)));
        return result;
    }

    private static Amounts amounts(SalonCommissionRecord row) {
        return new Amounts(nz(row.getCommissionAmount()), nz(row.getFaceAmount()), nz(row.getLaborBasis()));
    }

    /** 三项金额独立守恒；labor 保持实体约定的分摊前劳动基数，不用提成金额反推。 */
    private record Amounts(BigDecimal commission, BigDecimal face, BigDecimal labor) {
        private static final Amounts ZERO = new Amounts(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        private Amounts add(Amounts other) { return new Amounts(commission.add(other.commission), face.add(other.face), labor.add(other.labor)); }
        private Amounts subtract(Amounts other) { return new Amounts(commission.subtract(other.commission), face.subtract(other.face), labor.subtract(other.labor)); }
        private Amounts negate() { return new Amounts(commission.negate(), face.negate(), labor.negate()); }
        private Amounts positive() { return new Amounts(commission.max(BigDecimal.ZERO), face.max(BigDecimal.ZERO), labor.max(BigDecimal.ZERO)); }
        private Amounts min(Amounts other) { return new Amounts(commission.min(other.commission), face.min(other.face), labor.min(other.labor)); }
        private Amounts multiply(BigDecimal share) { return new Amounts(money(commission.multiply(share)), money(face.multiply(share)), money(labor.multiply(share))); }
        private boolean isZero() { return commission.signum() == 0 && face.signum() == 0 && labor.signum() == 0; }
    }

    private String staffName(Long staffId) {
        if (staffId == null) return "待补归属";
        var user = userMapper.selectById(staffId);
        return user == null ? "待补归属" : user.getNickname() == null ? user.getUsername() : user.getNickname();
    }

    @Override
    public MyWorkReportVO myWork(MyWorkQuery query) {
        Long self = SecurityUtils.getUserId();
        Long tenant = SecurityUtils.getTenantId();
        if (self == null || self <= 0 || tenant == null) throw new BizException("请先登录并选择租户");
        if (query.getEndDate().isBefore(query.getStartDate())
                || query.getEndDate().isAfter(query.getStartDate().plusDays(365))) {
            throw new BizException("日期范围须为1至366天");
        }
        return recordMapper.myWork(query, tenant, self, storePermission.currentScope(),
                (long) (query.getPageNum() - 1) * query.getPageSize());
    }

    private Long reportSelf() {
        boolean manager = SecurityUtils.isRoot() || SecurityUtils.getRoles().stream()
                .anyMatch(r -> Set.of("TENANT_ADMIN", "STORE_MANAGER").contains(r));
        if (!manager && SecurityUtils.getUserId() == null) throw new BizException("请先登录");
        return manager ? null : SecurityUtils.getUserId();
    }

    private void checkReport(CommissionQuery query) {
        if (query.getStoreId() != null) storePermission.assertStoreAccessible(query.getStoreId(), "无权限查看该门店提成");
        if (query.getPageNum() == null || query.getPageNum() < 1 || query.getPageSize() == null
                || query.getPageSize() < 1 || query.getPageSize() > 1000) throw new BizException("分页参数不正确");
    }

    @Override public CommissionReportVO report(CommissionQuery query) {
        checkReport(query);
        var scope = storePermission.currentScope();
        Long self = reportSelf();
        CommissionReportVO report = recordMapper.summary(query, scope, self);
        report.setRecords(recordMapper.records(query, scope, self,
                (long) (query.getPageNum()-1)*query.getPageSize(), query.getPageSize(), null));
        report.setSources(recordMapper.groups(query, scope, self, "source"));
        report.setTrend(recordMapper.groups(query, scope, self, "date"));
        report.setStaff(recordMapper.groups(query, scope, self, "staff"));
        return report;
    }

    @Override public List<CommissionRecordVO> exportRecords(CommissionQuery query) {
        checkReport(query);
        var scope = storePermission.currentScope();
        Long self = reportSelf();
        List<CommissionRecordVO> rows = recordMapper.records(query, scope, self, 0, 10001, null);
        if (rows.size() > 10000) throw new BizException("导出最多10000条，请缩小筛选范围");
        return rows;
    }

    @Override public CommissionRecordVO detail(Long id) {
        var rows = recordMapper.records(new CommissionQuery(), storePermission.currentScope(), reportSelf(), 0, 1, id);
        if (rows.isEmpty()) throw new BizException("提成记录不存在或无权限查看");
        return rows.get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resolve(Long id, CommissionResolveForm form) {
        var source = recordMapper.selectById(id);
        if (source == null) throw new BizException("提成记录不存在");
        storePermission.assertStoreAccessible(source.getStoreId(), "无权限核定该门店提成");
        // 与退款、人员更正保持相同的锁顺序，防止核定期间产生新的反向行。
        if ("RECHARGE".equals(source.getSourceType())) {
            var recharge = rechargeOrderMapper.selectOne(Wrappers.<SalonRechargeOrder>lambdaQuery()
                    .eq(SalonRechargeOrder::getId, source.getSourceId()).last("FOR UPDATE"));
            if (recharge == null) throw new BizException("原充值单不存在");
        } else {
            var order = orderMapper.selectOne(Wrappers.<SalonOrder>lambdaQuery()
                    .eq(SalonOrder::getId, source.getSourceId()).last("FOR UPDATE"));
            if (order == null) throw new BizException("原消费订单不存在");
        }
        var row = recordMapper.selectOne(Wrappers.<SalonCommissionRecord>lambdaQuery()
                .eq(SalonCommissionRecord::getId, id).last("FOR UPDATE"));
        if (row == null || !"ACCRUAL".equals(row.getDirection()) || row.getSettlementId() != null
                || !Set.of("NEEDS_RULE", "NEEDS_STAFF").contains(row.getStatus())) {
            throw new BizException("仅可补录缺规则或缺人员的原始计提");
        }
        if (recordMapper.selectCount(Wrappers.<SalonCommissionRecord>lambdaQuery()
                .eq(SalonCommissionRecord::getOriginalRecordId, id)) > 0) {
            throw new BizException("已有退款或更正，请按原单整组复核");
        }
        if (row.getRuleSnapshot() != null && "NET".equals(JSONUtil.parseObj(row.getRuleSnapshot()).getStr("basis"))) {
            throw new BizException("净值待确认的提成不可人工定价");
        }
        if (row.getCommissionAmount() != null && row.getCommissionAmount().compareTo(form.getAmount()) != 0) {
            throw new BizException("已有提成金额不能改写");
        }
        if (row.getStaffId() == null) {
            var staff = staffMapper.listOptions(SecurityUtils.getTenantId(), row.getStoreId()).stream()
                    .filter(s -> form.getStaffId().equals(s.getId())).findFirst()
                    .orElseThrow(() -> new BizException("请选择本店有效员工"));
            row.setStaffId(staff.getId());
            row.setStaffName(staff.getName());
        } else if (!row.getStaffId().equals(form.getStaffId())) {
            throw new BizException("已有归属不能改写");
        }
        row.setReason("人工核定 " + row.getStatus() + " · " + SecurityUtils.getUserId() + " · " + form.getReason().trim());
        row.setCommissionAmount(form.getAmount());
        row.setStatus("PENDING");
        recordMapper.updateById(row);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public void confirm(Long id) {
        SalonCommissionRecord row = recordMapper.selectOne(Wrappers.<SalonCommissionRecord>lambdaQuery().eq(SalonCommissionRecord::getId, id).last("FOR UPDATE"));
        if (row == null) throw new BizException("提成记录不存在"); storePermission.assertStoreAccessible(row.getStoreId(), "无权限确认该门店提成");
        if (!"PENDING".equals(row.getStatus())) throw new BizException("只有资金、规则和归属齐备的待确认记录可以确认"); row.setStatus("CONFIRMED"); recordMapper.updateById(row);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public Long settle(CommissionSettlementForm form) {
        storePermission.assertStoreAccessible(form.getStoreId(), "无权限结算该门店提成"); activityMapper.lockPublishing(SecurityUtils.getTenantId());
        List<SalonCommissionRecord> rows = recordMapper.selectList(Wrappers.<SalonCommissionRecord>lambdaQuery().eq(SalonCommissionRecord::getStoreId, form.getStoreId()).eq(SalonCommissionRecord::getPeriod, form.getPeriod()).isNull(SalonCommissionRecord::getSettlementId).last("FOR UPDATE"));
        if (rows.isEmpty()) throw new BizException("暂无可结算提成"); if (rows.stream().anyMatch(r -> !"CONFIRMED".equals(r.getStatus()))) throw new BizException("该月存在待确认或待处理记录，不能月结");
        SalonCommissionSettlement settlement = new SalonCommissionSettlement(); settlement.setStoreId(form.getStoreId()); settlement.setPeriod(form.getPeriod()); settlement.setReason(form.getReason()); settlement.setStatus("SETTLED"); settlement.setRecordCount(rows.size()); settlement.setAmount(rows.stream().map(r -> nz(r.getCommissionAmount())).reduce(BigDecimal.ZERO, BigDecimal::add)); settlement.setSnapshot(JSONUtil.toJsonStr(rows)); settlementMapper.insert(settlement);
        for (SalonCommissionRecord row : rows) { row.setStatus("SETTLED"); row.setSettlementId(settlement.getId()); recordMapper.updateById(row); } return settlement.getId();
    }
    private static BigDecimal nz(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }
    private static BigDecimal money(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP); }
    private LocalDate today() { return LocalDate.now(ZoneId.of("Asia/Shanghai")); }
}
