package com.wangjin.salon.service.pay;
import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.common.exception.BizException;
import com.wangjin.common.security.util.SecurityUtils;
import com.wangjin.salon.service.mapper.*;
import com.wangjin.salon.service.model.entity.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Objects;

/** 收件箱独立提交；业务确认失败后仍保留可重试事实。 */
@Service @RequiredArgsConstructor
public class PayInboxService {
    private final SalonPayInboxMapper inboxMapper;
    private final SalonPayTaskMapper taskMapper;
    private final SalonPayRecordMapper recordMapper;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public Long accept(SalonPayRecord supplied, PayConfirmParams params) {
        SalonPayRecord record = recordMapper.selectOne(Wrappers.<SalonPayRecord>lambdaQuery()
                .eq(SalonPayRecord::getId, supplied.getId()).eq(SalonPayRecord::getTenantId, SecurityUtils.getTenantId()).last("FOR UPDATE"));
        if (record == null || params.transactionId() == null || params.transactionId().isBlank()) throw new BizException("支付确认缺少流水或渠道交易号");
        if (!SalonPayRecord.SOURCE_REALTIME_CALLBACK.equals(params.source()) && !SalonPayRecord.SOURCE_QUERY_COMPENSATE.equals(params.source()))
            throw new BizException("支付确认只能来自已验签通知或可信查单");
        if (supplied.getMerchantAccountId() == null || supplied.getMerchantAccountId().isBlank()) throw new BizException("支付确认缺少渠道商户号");
        String eventKey = DigestUtil.sha256Hex(record.getChannel() + ":" + params.transactionId());
        SalonPayInbox existing = inboxMapper.selectOne(Wrappers.<SalonPayInbox>lambdaQuery()
                .eq(SalonPayInbox::getTenantId, record.getTenantId()).eq(SalonPayInbox::getEventKey, eventKey));
        if (existing != null) {
            if (!Objects.equals(existing.getPayRecordId(), record.getId())) throw new BizException("渠道交易号已关联其他支付流水");
            PayConfirmParams original;
            try { original = objectMapper.readValue(existing.getConfirmationJson(), PayConfirmParams.class); }
            catch (Exception e) { throw new BizException("原支付确认参数无法解析"); }
            if (!Objects.equals(original.totalFen(), params.totalFen()) || !Objects.equals(existing.getMerchantAccountId(), supplied.getMerchantAccountId()))
                throw new BizException("重复支付通知的金额或商户号与原通知不一致");
            return taskMapper.selectOne(Wrappers.<SalonPayTask>lambdaQuery().eq(SalonPayTask::getInboxId, existing.getId())
                    .eq(SalonPayTask::getTenantId, record.getTenantId())).getId();
        }
        SalonPayInbox inbox = new SalonPayInbox(); inbox.setTenantId(record.getTenantId()); inbox.setPayRecordId(record.getId());
        inbox.setChannel(record.getChannel()); inbox.setMerchantAccountId(supplied.getMerchantAccountId()); inbox.setEventKey(eventKey);
        inbox.setTransactionId(params.transactionId()); inbox.setVerifyStatus("VERIFIED"); inbox.setRawPayload(params.rawPayload());
        try { inbox.setConfirmationJson(objectMapper.writeValueAsString(params)); }
        catch (JsonProcessingException e) { throw new BizException("支付确认参数序列化失败"); }
        inbox.setStatus("PENDING"); inboxMapper.insert(inbox);
        SalonPayTask task = new SalonPayTask(); task.setTenantId(record.getTenantId()); task.setInboxId(inbox.getId());
        task.setPayRecordId(record.getId()); task.setTaskType("PAYMENT_CONFIRM"); task.setStatus("PENDING");
        task.setRetryCount(0); task.setNextRetryTime(LocalDateTime.now()); taskMapper.insert(task); return task.getId();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void failed(Long id) {
        SalonPayTask task = taskMapper.selectOne(Wrappers.<SalonPayTask>lambdaQuery().eq(SalonPayTask::getId, id)
                .eq(SalonPayTask::getTenantId, SecurityUtils.getTenantId()).last("FOR UPDATE"));
        if (task == null || "DONE".equals(task.getStatus())) return;
        int retries = (task.getRetryCount() == null ? 0 : task.getRetryCount()) + 1;
        task.setRetryCount(retries); task.setStatus(retries >= 8 ? "FAILED" : "PENDING");
        task.setNextRetryTime(LocalDateTime.now().plusMinutes(Math.min(360, 1L << Math.min(retries, 8))));
        task.setLastError("业务确认失败，请查看业务日志并核对原通知"); taskMapper.updateById(task);
        if (retries >= 8) inboxMapper.update(null, Wrappers.<SalonPayInbox>lambdaUpdate().eq(SalonPayInbox::getId, task.getInboxId())
                .eq(SalonPayInbox::getTenantId, SecurityUtils.getTenantId()).set(SalonPayInbox::getStatus, "FAILED"));
    }
}
