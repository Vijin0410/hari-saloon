package com.wangjin.salon.service.service;

import com.wangjin.salon.service.model.form.ReconcilePaymentForm;
import com.wangjin.salon.service.model.form.ReconStatementImportForm;
import com.wangjin.salon.service.model.form.ReconcileRefundFeeForm;
import com.wangjin.salon.service.model.vo.ReconStatementVO;
import com.wangjin.salon.service.model.vo.ReconAdjustmentVO;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wangjin.salon.service.model.query.FinanceQuery;
import java.util.List;

/** 支付成功后的费用与实际到账确认服务。 */
public interface PaymentReconciliationService {
    /**
     * 幂等确认一笔支付流水的账单费用；支付权益已成功时不受待对账状态阻塞。
     *
     * @param payRecordId 本地支付流水ID
     * @param form 账单确认字段
     */
    void reconcile(Long payRecordId, ReconcilePaymentForm form);
    /** 按商户、账单日、门店分区幂等导入规范化交易账单。 */
    ReconStatementVO importStatement(ReconStatementImportForm form);
    /** 查看账单匹配及差异。 */
    ReconStatementVO statementDetail(Long id);
    /** 查看支付费用修订审计。 */
    List<ReconAdjustmentVO> adjustments(Long payRecordId);
    /** 按现有财务日期/门店范围查询对账批次。 */
    Page<ReconStatementVO> statements(FinanceQuery query);
    /** 确认一条退款分摊明细的实际手续费返还，不变更顾客退款权益。 */
    void reconcileRefundFee(Long refundPaymentId, ReconcileRefundFeeForm form);
}
