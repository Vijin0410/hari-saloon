package com.wangjin.salon.service.service;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.CommissionQuery;
import com.wangjin.salon.service.model.query.MyWorkQuery;
import com.wangjin.salon.service.model.vo.*;
import com.wangjin.salon.service.model.entity.SalonRechargeOrder;
import java.util.List;
public interface CommissionService {
    Long createRule(CommissionRuleForm form);
    void publishRule(Long id);
    List<CommissionRuleVO> rules();
    void accrueOrder(Long orderId);
    void accrueRecharge(SalonRechargeOrder recharge);
    void reverseRefund(Long refundId);
    /** 充值撤销/退卡成功后按原充值销售归属回冲提成。 */
    void reverseRecharge(Long rechargeRefundId);
    void correctStaff(Long orderId, String reason);
    MyWorkReportVO myWork(MyWorkQuery query);
    CommissionReportVO report(CommissionQuery query);
    List<CommissionRecordVO> exportRecords(CommissionQuery query);
    CommissionRecordVO detail(Long id);
    void resolve(Long id, CommissionResolveForm form);
    void confirm(Long recordId);
    Long settle(CommissionSettlementForm form);
}
