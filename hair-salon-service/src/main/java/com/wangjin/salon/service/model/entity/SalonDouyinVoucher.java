package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import java.time.LocalDateTime;

@Data
@ToString(onlyExplicitlyIncluded = true)
@EqualsAndHashCode(callSuper = true)
@TableName("salon_douyin_voucher")
public class SalonDouyinVoucher extends BaseTenantEntity<Long> {
    /** 门店ID */
    private Long storeId;
    /** 抖音门店标识或演示标记 */
    private String poiId;
    /** 验券准备批次 */
    private String batchNo;
    /** 平台券标识 */
    private String certificateId;
    /** 套餐名称 */
    private String title;
    /** 平台核销流水号 */
    private String verifyId;
    /** 核销状态 */
    private String status;
    /** 发起核销时间 */
    private LocalDateTime verifiedAt;
    /** 撤销原因 */
    private String cancelReason;
    /** 撤销人ID */
    private Long cancelBy;
    /** 撤销成功时间 */
    private LocalDateTime cancelledAt;
    /** 加密保存的平台密文券码 */
    private String codeCipher;
    /** 加密保存的验券凭据 */
    private String tokenCipher;
}
