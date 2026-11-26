package com.wangjin.salon.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.wangjin.salon.service.mapper.SalonPayInboxMapper;
import com.wangjin.salon.service.mapper.SalonPayRecordMapper;
import com.wangjin.salon.service.mapper.SalonRechargeOrderMapper;
import com.wangjin.salon.service.mapper.SalonTenantPayConfigMapper;
import com.wangjin.salon.service.model.entity.SalonPayRecord;
import com.wangjin.salon.service.model.entity.SalonRechargeOrder;
import com.wangjin.salon.service.model.entity.SalonTenantPayConfig;
import com.wangjin.salon.service.pay.ChannelQueryResult;
import com.wangjin.salon.service.pay.PayChannel;
import com.wangjin.salon.service.pay.PayConfirmDispatcher;
import com.wangjin.salon.service.pay.PayQueryCompensateService;
import com.wangjin.salon.system.service.SysTenantService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 支付查单异常和本地确认失败的补偿边界；防止已收款流水被二维码超时取消。 */
public class PayQueryCompensateServiceTest {
    private SalonPayRecordMapper records;
    private SalonRechargeOrderMapper recharges;
    private SalonPayInboxMapper inbox;
    private PayChannel channel;
    private PayConfirmDispatcher dispatcher;
    private PayQueryCompensateService service;
    private SalonPayRecord record;
    private SalonTenantPayConfig config;

    @BeforeClass public static void metadata() {
        MapperBuilderAssistant builder = new MapperBuilderAssistant(new MybatisConfiguration(), "pay-query-test");
        TableInfoHelper.initTableInfo(builder, SalonPayRecord.class);
        TableInfoHelper.initTableInfo(builder, SalonRechargeOrder.class);
    }

    @Before public void setup() {
        records = mock(SalonPayRecordMapper.class);
        recharges = mock(SalonRechargeOrderMapper.class);
        inbox = mock(SalonPayInboxMapper.class);
        channel = mock(PayChannel.class);
        dispatcher = mock(PayConfirmDispatcher.class);
        SalonTenantPayConfigMapper configs = mock(SalonTenantPayConfigMapper.class);
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        service = new PayQueryCompensateService(configs, records, recharges, List.of(channel), dispatcher,
                mock(SysTenantService.class), inbox, new TransactionTemplate(manager));
        config = new SalonTenantPayConfig(); config.setMchId("merchant-1");
        when(configs.selectOne(any())).thenReturn(config);
        when(channel.channel()).thenReturn("wxpay");
        record = new SalonPayRecord(); record.setId(1L); record.setBizType(SalonPayRecord.BIZ_TYPE_RECHARGE);
        record.setBizId(2L); record.setOutTradeNo("R-PAY-1"); record.setChannel("wxpay");
        record.setAmount(new BigDecimal("100.00")); record.setStatus(SalonPayRecord.STATUS_PENDING);
        record.setCreateTime(LocalDateTime.now().minusHours(3));
        when(records.selectList(any())).thenReturn(List.of(record));
        when(records.selectOne(any())).thenReturn(record);
        when(inbox.selectCount(any())).thenReturn(0L);
    }

    @Test public void paidButLocalConfirmationFailsKeepsPendingEvenAfterTimeout() {
        when(channel.queryByOutTradeNo(record.getOutTradeNo(), config)).thenReturn(success());
        when(dispatcher.confirm(eq(record), any())).thenThrow(new IllegalStateException("权益暂时不可用"));
        assertEquals(0, service.compensateTenant());
        verify(records, never()).update(any(), any());
        verifyNoInteractions(recharges);
    }

    @Test public void unknownQueryResultNeverCancelsAnExpiredPayment() {
        when(channel.queryByOutTradeNo(record.getOutTradeNo(), config)).thenThrow(new IllegalStateException("查询超时"));
        assertEquals(0, service.compensateTenant());
        verify(records, never()).update(any(), any());
        verifyNoInteractions(recharges, dispatcher);
    }

    @Test public void verifiedSuccessIsLeftForInboxInsteadOfQueryingAgain() {
        when(inbox.selectCount(any())).thenReturn(1L);
        assertEquals(0, service.compensateTenant());
        verify(channel, never()).queryByOutTradeNo(anyString(), any());
        verify(records, never()).update(any(), any());
        verifyNoInteractions(recharges);
    }

    @Test public void otherChannelStatesAreNotMistakenForUnpaidTimeout() {
        when(channel.queryByOutTradeNo(record.getOutTradeNo(), config))
                .thenReturn(new ChannelQueryResult("REFUND", "tx-1", null, 10000, 10000));
        service.compensateTenant();
        verify(records, never()).update(any(), any());
        verifyNoInteractions(recharges);
    }

    @Test public void successArrivingBetweenQueryAndClosePreventsCancellation() {
        when(inbox.selectCount(any())).thenReturn(0L, 1L);
        when(channel.queryByOutTradeNo(record.getOutTradeNo(), config)).thenReturn(closed());
        service.compensateTenant();
        verify(records).selectOne(any());
        verify(records, never()).update(any(), any());
        verifyNoInteractions(recharges);
    }

    @Test public void alreadyPaidRecordIsNotCancelledByStaleQuery() {
        SalonPayRecord paid = new SalonPayRecord(); paid.setId(record.getId()); paid.setStatus(SalonPayRecord.STATUS_PAID);
        when(records.selectOne(any())).thenReturn(paid);
        when(channel.queryByOutTradeNo(record.getOutTradeNo(), config)).thenReturn(closed());
        service.compensateTenant();
        verify(records, never()).update(any(), any());
        verifyNoInteractions(recharges);
    }

    @Test public void rechargeCancellationRequiresClaimingPendingPayment() {
        when(channel.queryByOutTradeNo(record.getOutTradeNo(), config)).thenReturn(closed());
        when(records.update(any(), any())).thenReturn(0);
        service.compensateTenant();
        verifyNoInteractions(recharges);
        when(records.update(any(), any())).thenReturn(1);
        service.compensateTenant();
        verify(recharges).update(any(), any());
    }

    @Test public void compensationCountOnlyIncludesNewBusinessConfirmations() {
        when(channel.queryByOutTradeNo(record.getOutTradeNo(), config)).thenReturn(success());
        when(dispatcher.confirm(eq(record), any())).thenReturn(false, true);
        assertEquals(0, service.compensateTenant());
        assertEquals(1, service.compensateTenant());
    }

    private static ChannelQueryResult success() {
        return new ChannelQueryResult("SUCCESS", "tx-1", LocalDateTime.now().minusHours(2), 10000, 10000);
    }
    private static ChannelQueryResult closed() {
        return new ChannelQueryResult("CLOSED", null, null, null, null);
    }
}
