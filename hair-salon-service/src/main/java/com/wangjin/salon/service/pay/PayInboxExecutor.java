package com.wangjin.salon.service.pay;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.common.exception.BizException;
import com.wangjin.common.security.util.SecurityUtils;
import com.wangjin.salon.service.mapper.*;
import com.wangjin.salon.service.model.entity.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 同事务锁任务、确认业务和标记完成；SKIP LOCKED 支持多实例补偿。 */
@Component @RequiredArgsConstructor
public class PayInboxExecutor {
    private final SalonPayInboxMapper inboxMapper;
    private final SalonPayTaskMapper taskMapper;
    private final SalonPayRecordMapper recordMapper;
    private final RechargePayConfirmExecutor rechargeExecutor;
    private final OrderPayConfirmExecutor orderExecutor;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public boolean execute(Long id) {
        SalonPayTask task = taskMapper.selectOne(Wrappers.<SalonPayTask>lambdaQuery().eq(SalonPayTask::getId, id)
                .eq(SalonPayTask::getTenantId, SecurityUtils.getTenantId()).eq(SalonPayTask::getStatus, "PENDING").last("FOR UPDATE SKIP LOCKED"));
        if (task == null) return false;
        SalonPayInbox inbox = inboxMapper.selectById(task.getInboxId());
        SalonPayRecord record = recordMapper.selectOne(Wrappers.<SalonPayRecord>lambdaQuery().eq(SalonPayRecord::getId, task.getPayRecordId())
                .eq(SalonPayRecord::getTenantId, SecurityUtils.getTenantId()).last("FOR UPDATE"));
        if (inbox == null || record == null) throw new BizException("支付补偿任务缺少原始通知或流水");
        if (!"VERIFIED".equals(inbox.getVerifyStatus())) throw new BizException("支付通知尚未完成验签");
        PayConfirmParams params;
        try { params = objectMapper.readValue(inbox.getConfirmationJson(), PayConfirmParams.class); }
        catch (Exception e) { throw new BizException("支付确认参数解析失败"); }
        if (params.totalFen() == null || record.getAmount().movePointRight(2).intValueExact() != params.totalFen()) throw new BizException("支付通知金额与原支付不一致");
        if (record.getTransactionId() != null && !record.getTransactionId().equals(params.transactionId())) throw new BizException("支付通知交易号与原支付不一致");
        if (record.getMerchantAccountId() != null && !record.getMerchantAccountId().equals(inbox.getMerchantAccountId())) throw new BizException("通知商户号与原支付不一致");
        record.setMerchantAccountId(inbox.getMerchantAccountId());
        if (SalonPayRecord.STATUS_FAILED.equals(record.getStatus())) throw new BizException("原支付已关闭，已收款通知须人工核对");
        boolean changed = false;
        if (SalonPayRecord.STATUS_PENDING.equals(record.getStatus())) {
            changed = switch (record.getBizType()) {
                case SalonPayRecord.BIZ_TYPE_RECHARGE -> rechargeExecutor.confirm(record, params);
                case SalonPayRecord.BIZ_TYPE_ORDER -> orderExecutor.confirm(record, params);
                default -> throw new BizException("不支持的支付业务类型");
            };
        }
        task.setStatus("DONE"); taskMapper.updateById(task); inbox.setStatus("DONE"); inboxMapper.updateById(inbox); return changed;
    }
}
