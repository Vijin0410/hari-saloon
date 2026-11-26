package com.wangjin.salon.service.pay;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.wechat.pay.java.core.notification.NotificationParser;
import com.wechat.pay.java.core.notification.RequestParam;
import com.wechat.pay.java.service.refund.model.RefundNotification;
import com.wangjin.common.exception.BizException;
import com.wangjin.salon.service.mapper.SalonRefundPaymentMapper;
import com.wangjin.salon.service.mapper.SalonTenantPayConfigMapper;
import com.wangjin.salon.service.model.entity.SalonRefundPayment;
import com.wangjin.salon.service.model.entity.SalonTenantPayConfig;
import com.wangjin.salon.service.service.RechargeRefundService;
import com.wangjin.salon.system.util.TenantContextRunner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 微信退款结果回调处理（P6，验签 + 确认生效）。
 * <p>
 * 回调 URL 路径式携带租户标识（/{tenantId}，退款请求 notify_url 拼入），到达后切租户上下文定位商户配置，
 * NotificationParser（平台证书验签 + APIv3 key 解密）解析出 {@link RefundNotification}；
 * refund_status=SUCCESS 先保存分摊行成功再尝试整单确认（幂等）；ABNORMAL/CLOSED 标记对应渠道失败，保留原单占额待重试。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WxpayRefundNotifyService {

    private final WxpayConfigHolder configHolder;
    private final SalonTenantPayConfigMapper payConfigMapper;
    private final SalonRefundPaymentMapper refundPaymentMapper;
    private final OrderRefundConfirmExecutor confirmExecutor;
    private final RechargeRefundService rechargeRefundService;

    /**
     * 处理微信退款结果回调。
     *
     * @param tenantId     回调 URL 路径段携带的租户标识（退款请求时拼入）
     * @param requestParam 微信回调请求参数（序列号/时间戳/随机串/签名/报文体）
     * @throws BizException 验签失败/配置异常/确认失败（Controller 应答 FAIL，微信按失败重试）
     */
    public void handle(Long tenantId, RequestParam requestParam) {
        TenantContextRunner.run(tenantId, () -> doHandle(tenantId, requestParam));
    }

    private void doHandle(Long tenantId, RequestParam requestParam) {
        SalonTenantPayConfig cfg = payConfigMapper.selectOne(Wrappers.<SalonTenantPayConfig>lambdaQuery()
                .eq(SalonTenantPayConfig::getChannel, WxpayChannelService.CHANNEL)
                .eq(SalonTenantPayConfig::getEnabled, 1)
                .last("LIMIT 1"));
        if (cfg == null) {
            log.warn("微信退款回调到达但租户未启用微信渠道 tenantId={}", tenantId);
            throw new BizException("租户未启用微信支付渠道");
        }
        NotificationParser parser = new NotificationParser(configHolder.get(cfg));
        RefundNotification notify = parser.parse(requestParam, RefundNotification.class);
        String outRefundNo = notify.getOutRefundNo();
        log.info("微信退款回调解析成功 tenantId={} outRefundNo={} refundStatus={}",
                tenantId, outRefundNo,
                notify.getRefundStatus() == null ? null : notify.getRefundStatus().name());

        if (rechargeRefundService.handleVerifiedResult(outRefundNo,
                new ChannelRefundResult(notify.getRefundStatus() == null ? ChannelRefundResult.PROCESSING : switch (notify.getRefundStatus()) {
                    case SUCCESS -> ChannelRefundResult.SUCCESS;
                    case ABNORMAL, CLOSED -> ChannelRefundResult.FAILED;
                    case PROCESSING -> ChannelRefundResult.PROCESSING;
                },
                        notify.getRefundId(), notify.toString()))) return;

        SalonRefundPayment row = refundPaymentMapper.selectOne(Wrappers.<SalonRefundPayment>lambdaQuery()
                .eq(SalonRefundPayment::getChannel, WxpayChannelService.CHANNEL)
                .eq(SalonRefundPayment::getOutRefundNo, outRefundNo)
                .last("LIMIT 1"));
        if (row == null) {
            // 已处理过（幂等重试）或未知单号：应答成功避免微信无限重试
            log.info("微信退款回调无待处理分摊行（已处理或未知单号），应答成功 outRefundNo={}", outRefundNo);
            return;
        }
        if (notify.getRefundStatus() == null) {
            log.warn("微信退款回调缺少退款状态，忽略等待查单兜底 outRefundNo={}", outRefundNo);
            return;
        }
        String status = switch (notify.getRefundStatus()) {
            case SUCCESS -> ChannelRefundResult.SUCCESS;
            case ABNORMAL, CLOSED -> ChannelRefundResult.FAILED;
            case PROCESSING -> ChannelRefundResult.PROCESSING;
        };
        confirmExecutor.recordPaymentResult(row.getId(), new ChannelRefundResult(status, notify.getRefundId(), notify.toString()),
                ChannelRefundResult.FAILED.equals(status) ? "微信退款失败，请按原单号重试" : null);
        // 结果记录已提交；只有全部外部渠道行成功，才确认本地余额/积分。
        confirmExecutor.confirm(row.getRefundId());
    }
}
