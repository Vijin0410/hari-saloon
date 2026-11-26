package com.wangjin.salon.service.model.entity;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;
/** PostgreSQL 支付确认补偿任务；不依赖内存消息队列。 */
@Data @EqualsAndHashCode(callSuper = true) @TableName("salon_pay_task")
public class SalonPayTask extends BaseTenantEntity<Long> {
    /** 支付收件箱ID。 */ private Long inboxId;
    /** 支付流水ID。 */ private Long payRecordId;
    /** 任务类型。 */ private String taskType;
    /** 任务状态（PENDING/DONE/FAILED）。 */ private String status;
    /** 失败重试次数。 */ private Integer retryCount;
    /** 下次允许重试时间。 */ private LocalDateTime nextRetryTime;
    /** 最近失败摘要（不含原始凭证）。 */ private String lastError;
}
