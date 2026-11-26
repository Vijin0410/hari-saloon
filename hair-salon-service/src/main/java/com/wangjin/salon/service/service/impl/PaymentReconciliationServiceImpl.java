package com.wangjin.salon.service.service.impl;

import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wangjin.common.exception.BizException;
import com.wangjin.common.security.util.SecurityUtils;
import com.wangjin.salon.service.converter.ReconciliationConverter;
import com.wangjin.salon.service.mapper.*;
import com.wangjin.salon.service.model.entity.*;
import com.wangjin.salon.service.model.form.ReconcilePaymentForm;
import com.wangjin.salon.service.model.form.ReconStatementImportForm;
import com.wangjin.salon.service.model.form.ReconcileRefundFeeForm;
import com.wangjin.salon.service.model.vo.*;
import com.wangjin.salon.service.model.query.FinanceQuery;
import com.wangjin.salon.service.service.MemberBalanceBatchService;
import com.wangjin.salon.service.service.PaymentReconciliationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** 费用确认独立于支付；账单事实、人工修订与原支付分别保留。 */
@Service
@RequiredArgsConstructor
public class PaymentReconciliationServiceImpl implements PaymentReconciliationService {
    private final SalonPayRecordMapper payRecordMapper;
    private final SalonReconAdjustmentMapper adjustmentMapper;
    private final SalonReconStatementBatchMapper batchMapper;
    private final SalonReconStatementLineMapper lineMapper;
    private final SalonRechargeOrderMapper rechargeMapper;
    private final SalonOrderMapper orderMapper;
    private final SalonRefundOrderMapper refundOrderMapper;
    private final SalonRefundPaymentMapper refundPaymentMapper;
    private final SalonStoreMapper storeMapper;
    private final SalonTenantPayConfigMapper configMapper;
    private final FinanceMapper financeMapper;
    private final MemberBalanceBatchService memberBalanceBatchService;
    private final ReconciliationConverter converter;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reconcile(Long id, ReconcilePaymentForm form) {
        SalonPayRecord record = lockPayment(id);
        Long storeId = paymentStore(record);
        assertStore(storeId);
        if (!paid(record)) throw new BizException("支付尚未成功，不能进行对账确认");
        assertAccount(record.getChannel(), form.getMerchantAccountId());
        if (!Objects.equals(record.getTransactionId(), form.getTransactionId())) throw new BizException("账单交易号与支付流水不一致");
        if (form.getStatementBatchId() != null) {
            SalonReconStatementBatch batch = requireBatch(form.getStatementBatchId());
            if (!Objects.equals(batch.getStoreId(), storeId) || !Objects.equals(batch.getChannel(), record.getChannel())
                    || !Objects.equals(batch.getMerchantAccountId(), form.getMerchantAccountId())) throw new BizException("对账批次与支付归属不一致");
        }
        validateAmounts(form.getMerchantGrossAmount(), form.getFeeAmount(), form.getMerchantAmount());
        applyConfirmation(record, storeId, form.getStatementBatchId(), null, form, "manual");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReconStatementVO importStatement(ReconStatementImportForm form) {
        assertStore(form.getStoreId());
        assertAccount(form.getChannel(), form.getMerchantAccountId());
        // PostgreSQL：锁住门店分区，串行创建相同账单日批次，避免先查后插并发竞态。
        storeMapper.selectOne(Wrappers.<SalonStore>lambdaQuery().eq(SalonStore::getId, form.getStoreId())
                .eq(SalonStore::getTenantId, tenant()).last("FOR UPDATE"));
        var ids = new HashSet<String>();
        for (var line : form.getLines()) {
            if (!ids.add(line.getTransactionId())) throw new BizException("同批账单不能重复包含渠道交易号");
            validateAmounts(line.getMerchantGrossAmount(), line.getFeeAmount(), line.getMerchantAmount());
        }
        form.getLines().sort(Comparator.comparing(ReconStatementImportForm.Line::getTransactionId));
        String hash = DigestUtil.sha256Hex(JSONUtil.toJsonStr(form));
        SalonReconStatementBatch batch = batchMapper.selectOne(Wrappers.<SalonReconStatementBatch>lambdaQuery()
                .eq(SalonReconStatementBatch::getTenantId, tenant()).eq(SalonReconStatementBatch::getStoreId, form.getStoreId())
                .eq(SalonReconStatementBatch::getChannel, form.getChannel()).eq(SalonReconStatementBatch::getMerchantAccountId, form.getMerchantAccountId())
                .eq(SalonReconStatementBatch::getStatementDate, form.getStatementDate()).last("FOR UPDATE"));
        if (batch != null) {
            if (!hash.equals(batch.getContentHash())) {
                audit(null, form.getStoreId(), batch.getId(), null, "IMPORT_CONFLICT", null, null,
                        "同一账单分区重复导入内容不同，保留原账单；新凭证：" + form.getSourceFile(), "bill", form.getSourceFile());
                batch.setErrorMessage("重复导入内容不同，已保留原账单并生成差异审计");
                batchMapper.updateById(batch);
            }
            return detail(batch);
        }
        batch = converter.toEntity(form);
        batch.setTenantId(tenant()); batch.setContentHash(hash); batch.setStatus("IMPORTED");
        batch.setTotalCount(form.getLines().size()); batch.setTotalAmount(form.getLines().stream()
                .map(ReconStatementImportForm.Line::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        batchMapper.insert(batch);
        int matched = 0;
        for (var input : form.getLines()) {
            SalonReconStatementLine line = converter.toEntity(input);
            line.setTenantId(tenant()); line.setBatchId(batch.getId()); line.setChannel(batch.getChannel());
            line.setMerchantAccountId(batch.getMerchantAccountId()); line.setTradeType("PAYMENT"); line.setTradeStatus("SUCCESS");
            line.setMatchStatus("UNMATCHED"); lineMapper.insert(line);
            SalonPayRecord payment = payRecordMapper.selectOne(Wrappers.<SalonPayRecord>lambdaQuery()
                    .eq(SalonPayRecord::getTenantId, tenant()).eq(SalonPayRecord::getChannel, batch.getChannel())
                    .eq(SalonPayRecord::getTransactionId, input.getTransactionId()).last("FOR UPDATE"));
            String difference = mismatch(payment, batch, input);
            if (difference != null) {
                line.setMatchStatus("EXCEPTION"); line.setDifferenceReason(difference);
                if (payment != null && Objects.equals(paymentStore(payment), batch.getStoreId())) {
                    line.setPayRecordId(payment.getId());
                    payment.setReconStatus("EXCEPTION"); payRecordMapper.updateById(payment);
                }
                audit(payment != null && Objects.equals(paymentStore(payment), batch.getStoreId()) ? payment : null,
                        batch.getStoreId(), batch.getId(), line.getId(), "DIFFERENCE", null, null, difference, "bill", form.getSourceFile());
            } else {
                ReconcilePaymentForm confirmation = new ReconcilePaymentForm();
                confirmation.setMerchantAccountId(batch.getMerchantAccountId()); confirmation.setTransactionId(input.getTransactionId());
                confirmation.setMerchantGrossAmount(input.getMerchantGrossAmount()); confirmation.setFeeAmount(input.getFeeAmount());
                confirmation.setMerchantAmount(input.getMerchantAmount()); confirmation.setSettleDate(input.getSettleDate());
                confirmation.setReason("规范化平台账单匹配确认"); confirmation.setEvidenceReference(form.getSourceFile());
                applyConfirmation(payment, batch.getStoreId(), batch.getId(), line.getId(), confirmation, "bill");
                line.setPayRecordId(payment.getId()); line.setMatchStatus("MATCHED"); matched++;
            }
            lineMapper.updateById(line);
        }
        batch.setMatchedCount(matched); batch.setExceptionCount(batch.getTotalCount() - matched);
        batch.setStatus(matched == batch.getTotalCount() ? "MATCHED" : "EXCEPTION"); batchMapper.updateById(batch);
        return detail(batch);
    }

    @Override
    public ReconStatementVO statementDetail(Long id) { return detail(requireBatch(id)); }

    @Override
    public List<ReconAdjustmentVO> adjustments(Long id) {
        SalonPayRecord payment = payRecordMapper.selectOne(Wrappers.<SalonPayRecord>lambdaQuery()
                .eq(SalonPayRecord::getTenantId, tenant()).eq(SalonPayRecord::getId, id));
        if (payment == null) throw new BizException("支付流水不存在");
        assertStore(paymentStore(payment));
        return converter.toAdjustments(adjustmentMapper.selectList(Wrappers.<SalonReconAdjustment>lambdaQuery()
                .eq(SalonReconAdjustment::getTenantId, tenant()).eq(SalonReconAdjustment::getPayRecordId, id)
                .orderByAsc(SalonReconAdjustment::getId)));
    }

    @Override
    public Page<ReconStatementVO> statements(FinanceQuery query) {
        Long tenantId = tenant();
        boolean all = SecurityUtils.isRoot() || SecurityUtils.getRoles().contains("TENANT_ADMIN");
        List<Long> visible = financeMapper.visibleStores(tenantId, SecurityUtils.getUserId(), all);
        if (visible == null || visible.isEmpty()) visible = List.of(-1L);
        if (query.getStoreId() != null) {
            if (!visible.contains(query.getStoreId())) throw new BizException("无权限查看该门店对账");
            visible = List.of(query.getStoreId());
        }
        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1 ? 20 : Math.min(query.getPageSize(), 100);
        var wrapper = Wrappers.<SalonReconStatementBatch>lambdaQuery().eq(SalonReconStatementBatch::getTenantId, tenantId)
                .in(SalonReconStatementBatch::getStoreId, visible).orderByDesc(SalonReconStatementBatch::getStatementDate)
                .orderByDesc(SalonReconStatementBatch::getId);
        if (query.getStartDate() != null) wrapper.ge(SalonReconStatementBatch::getStatementDate, query.getStartDate());
        if (query.getEndDate() != null) wrapper.le(SalonReconStatementBatch::getStatementDate, query.getEndDate());
        Page<SalonReconStatementBatch> source = batchMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        Page<ReconStatementVO> result = new Page<>(pageNum, pageSize, source.getTotal());
        result.setRecords(source.getRecords().stream().map(converter::toVO).toList());
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reconcileRefundFee(Long id, ReconcileRefundFeeForm form) {
        SalonRefundPayment reference = refundPaymentMapper.selectOne(Wrappers.<SalonRefundPayment>lambdaQuery()
                .eq(SalonRefundPayment::getId, id).eq(SalonRefundPayment::getTenantId, tenant()));
        if (reference == null || reference.getPayRecordId() == null) throw new BizException("退款明细未绑定原渠道支付流水");
        // 原支付先加锁：同一支付的多笔退款费返还累计不能超过原手续费。
        SalonPayRecord original = lockPayment(reference.getPayRecordId());
        SalonRefundPayment refund = refundPaymentMapper.selectOne(Wrappers.<SalonRefundPayment>lambdaQuery()
                .eq(SalonRefundPayment::getId, id).eq(SalonRefundPayment::getTenantId, tenant()).last("FOR UPDATE"));
        SalonRefundOrder order = refundOrderMapper.selectOne(Wrappers.<SalonRefundOrder>lambdaQuery()
                .eq(SalonRefundOrder::getId, refund.getRefundId()).eq(SalonRefundOrder::getTenantId, tenant()));
        if (order == null) throw new BizException("退款单不存在");
        assertStore(order.getStoreId());
        if (!SalonRefundPayment.CHANNEL_STATUS_SUCCESS.equals(refund.getChannelStatus())) throw new BizException("退款尚未成功，不能确认手续费返还");
        BigDecimal returned = form.getReturnedFeeAmount();
        if (returned == null || returned.signum() < 0 || returned.scale() > 2) throw new BizException("退款手续费返还金额必须为最多2位小数的非负数");
        if (original.getFeeAmount() == null) throw new BizException("原支付手续费待确认，请先核对原支付费用");
        BigDecimal otherReturned = refundPaymentMapper.selectList(Wrappers.<SalonRefundPayment>lambdaQuery()
                        .eq(SalonRefundPayment::getTenantId, tenant()).eq(SalonRefundPayment::getPayRecordId, original.getId())
                        .ne(SalonRefundPayment::getId, id)).stream().map(SalonRefundPayment::getReturnedFeeAmount)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (otherReturned.add(returned).compareTo(original.getFeeAmount()) > 0) throw new BizException("累计返还手续费超过原支付已确认手续费");
        if (eq(refund.getReturnedFeeAmount(), returned) && "CONFIRMED".equals(refund.getFeeStatus())) return;
        SalonReconAdjustment audit = new SalonReconAdjustment(); audit.setTenantId(tenant()); audit.setStoreId(order.getStoreId());
        audit.setPayRecordId(original.getId()); audit.setRefundPaymentId(id); audit.setAdjustmentType("REFUND_FEE");
        audit.setBeforeReturnedFeeAmount(refund.getReturnedFeeAmount()); audit.setAfterReturnedFeeAmount(returned);
        audit.setReason(form.getReason()); audit.setSource("manual"); audit.setEvidenceReference(form.getEvidenceReference()); adjustmentMapper.insert(audit);
        refund.setReturnedFeeAmount(returned); refund.setFeeReturned(returned.signum() > 0 ? 1 : 0);
        refund.setFeeStatus("CONFIRMED");
        refund.setFeeSource("manual"); refund.setFeeConfirmedAt(LocalDateTime.now()); refund.setFeeEvidenceReference(form.getEvidenceReference());
        refundPaymentMapper.updateById(refund);
    }

    private void applyConfirmation(SalonPayRecord record, Long storeId, Long batchId, Long lineId, ReconcilePaymentForm form, String source) {
        boolean same = eq(record.getFeeAmount(), form.getFeeAmount()) && eq(record.getMerchantAmount(), form.getMerchantAmount())
                && eq(record.getMerchantGrossAmount(), form.getMerchantGrossAmount()) && Objects.equals(record.getSettleDate(), form.getSettleDate())
                && Objects.equals(record.getMerchantAccountId(), form.getMerchantAccountId());
        if (same && record.getFeeStatus() != null && !"PENDING".equals(record.getFeeStatus())) {
            if (batchId != null) payRecordMapper.update(null, Wrappers.<SalonPayRecord>lambdaUpdate()
                    .eq(SalonPayRecord::getId, record.getId()).eq(SalonPayRecord::getTenantId, tenant())
                    .set(SalonPayRecord::getStatementBatchId, batchId).set(SalonPayRecord::getReconStatus, "RECONCILED")
                    .set(SalonPayRecord::getReconTime, LocalDateTime.now()));
            return;
        }
        boolean first = record.getFeeAmount() == null && record.getMerchantAmount() == null;
        audit(record, storeId, batchId, lineId, first ? "FEE_CONFIRM" : "FEE_ADJUST", form.getFeeAmount(), form.getMerchantAmount(),
                form.getReason(), source, form.getEvidenceReference());
        payRecordMapper.update(null, Wrappers.<SalonPayRecord>lambdaUpdate()
                .eq(SalonPayRecord::getId, record.getId()).eq(SalonPayRecord::getTenantId, tenant())
                .set(SalonPayRecord::getMerchantGrossAmount, form.getMerchantGrossAmount()).set(SalonPayRecord::getFeeAmount, form.getFeeAmount())
                .set(SalonPayRecord::getMerchantAmount, form.getMerchantAmount()).set(SalonPayRecord::getSettleDate, form.getSettleDate())
                .set(SalonPayRecord::getFeeSource, source).set(SalonPayRecord::getFeeStatus, "manual".equals(source) ? "MANUAL_CONFIRMED" : first ? "CONFIRMED" : "ADJUSTED")
                .set(SalonPayRecord::getFeeConfirmedAt, LocalDateTime.now()).set(SalonPayRecord::getReconStatus, "manual".equals(source) ? "PENDING" : "RECONCILED")
                .set(SalonPayRecord::getMerchantAccountId, form.getMerchantAccountId()).set(SalonPayRecord::getStatementBatchId, batchId)
                .set(SalonPayRecord::getReconTime, LocalDateTime.now()));
        if (Integer.valueOf(SalonPayRecord.BIZ_TYPE_RECHARGE).equals(record.getBizType()))
            memberBalanceBatchService.confirmNetValue(record.getBizId(), form.getMerchantAmount());
    }

    private String mismatch(SalonPayRecord payment, SalonReconStatementBatch batch, ReconStatementImportForm.Line line) {
        if (payment == null) return "渠道交易号未匹配本地支付流水";
        if (!Objects.equals(paymentStore(payment), batch.getStoreId())) return "支付流水不属于该账单门店";
        if (!Objects.equals(payment.getOutTradeNo(), line.getOutTradeNo())) return "商户订单号与本地不一致";
        if (!paid(payment)) return "渠道已支付，本地支付状态异常";
        if (!eq(payment.getAmount(), line.getAmount())) return "原支付订单金额不一致";
        if (payment.getMerchantAccountId() != null && !Objects.equals(payment.getMerchantAccountId(), batch.getMerchantAccountId())) return "渠道商户号不一致";
        if (payment.getFeeAmount() != null && (!eq(payment.getFeeAmount(), line.getFeeAmount()) || !eq(payment.getMerchantAmount(), line.getMerchantAmount())
                || !eq(payment.getMerchantGrossAmount(), line.getMerchantGrossAmount()))) return "已确认费用与账单不一致，须人工审计确认";
        return null;
    }
    private void audit(SalonPayRecord record, Long storeId, Long batchId, Long lineId, String type, BigDecimal fee, BigDecimal net, String reason, String source, String evidence) {
        SalonReconAdjustment row = new SalonReconAdjustment(); row.setTenantId(tenant()); row.setStoreId(storeId);
        row.setPayRecordId(record == null ? null : record.getId()); row.setBatchId(batchId); row.setStatementLineId(lineId);
        row.setAdjustmentType(type); row.setBeforeFeeAmount(record == null ? null : record.getFeeAmount()); row.setAfterFeeAmount(fee);
        row.setBeforeMerchantAmount(record == null ? null : record.getMerchantAmount()); row.setAfterMerchantAmount(net);
        row.setReason(reason); row.setSource(source); row.setEvidenceReference(evidence); adjustmentMapper.insert(row);
    }
    private SalonPayRecord lockPayment(Long id) {
        SalonPayRecord payment = payRecordMapper.selectOne(Wrappers.<SalonPayRecord>lambdaQuery()
                .eq(SalonPayRecord::getId, id).eq(SalonPayRecord::getTenantId, tenant()).last("FOR UPDATE"));
        if (payment == null) throw new BizException("支付流水不存在"); return payment;
    }
    private SalonReconStatementBatch requireBatch(Long id) {
        SalonReconStatementBatch batch = batchMapper.selectOne(Wrappers.<SalonReconStatementBatch>lambdaQuery()
                .eq(SalonReconStatementBatch::getId, id).eq(SalonReconStatementBatch::getTenantId, tenant()));
        if (batch == null) throw new BizException("对账批次不存在"); assertStore(batch.getStoreId()); return batch;
    }
    private ReconStatementVO detail(SalonReconStatementBatch batch) {
        ReconStatementVO result = converter.toVO(batch); result.setLines(converter.toLines(lineMapper.selectList(
                Wrappers.<SalonReconStatementLine>lambdaQuery().eq(SalonReconStatementLine::getTenantId, tenant())
                        .eq(SalonReconStatementLine::getBatchId, batch.getId()).orderByAsc(SalonReconStatementLine::getId)))); return result;
    }
    private Long paymentStore(SalonPayRecord payment) {
        if (Integer.valueOf(SalonPayRecord.BIZ_TYPE_RECHARGE).equals(payment.getBizType())) {
            SalonRechargeOrder order = rechargeMapper.selectOne(Wrappers.<SalonRechargeOrder>lambdaQuery()
                    .eq(SalonRechargeOrder::getId, payment.getBizId()).eq(SalonRechargeOrder::getTenantId, tenant()));
            return order == null ? null : order.getStoreId();
        }
        SalonOrder order = orderMapper.selectOne(Wrappers.<SalonOrder>lambdaQuery()
                .eq(SalonOrder::getId, payment.getBizId()).eq(SalonOrder::getTenantId, tenant()));
        return order == null ? null : order.getStoreId();
    }
    private void assertStore(Long storeId) {
        boolean all = SecurityUtils.isRoot() || SecurityUtils.getRoles().contains("TENANT_ADMIN");
        if (storeId == null || !financeMapper.visibleStores(tenant(), SecurityUtils.getUserId(), all).contains(storeId)) throw new BizException("无权限操作该门店对账");
    }
    private void assertAccount(String channel, String account) {
        boolean exists = configMapper.selectList(Wrappers.<SalonTenantPayConfig>lambdaQuery()
                .eq(SalonTenantPayConfig::getTenantId, tenant()).eq(SalonTenantPayConfig::getChannel, channel)).stream()
                .anyMatch(c -> Objects.equals(account, c.getMchId()) || Objects.equals(account, c.getSubMchId()));
        if (!exists) throw new BizException("渠道商户号与本租户支付配置不一致");
    }
    private void validateAmounts(BigDecimal gross, BigDecimal fee, BigDecimal net) {
        if (gross == null || fee == null || net == null || gross.signum() < 0 || fee.signum() < 0 || net.signum() < 0
                || gross.scale() > 2 || fee.scale() > 2 || net.scale() > 2 || gross.subtract(fee).compareTo(net) != 0)
            throw new BizException("商家费前所得减手续费必须等于交易净额，金额最多保留2位小数");
    }
    private Long tenant() { return SecurityUtils.getTenantId(); }
    private boolean paid(SalonPayRecord record) { return SalonPayRecord.STATUS_PAID.equals(record.getStatus()) || SalonPayRecord.STATUS_REFUNDED.equals(record.getStatus()); }
    private boolean eq(BigDecimal a, BigDecimal b) { return a == null ? b == null : b != null && a.compareTo(b) == 0; }
}
