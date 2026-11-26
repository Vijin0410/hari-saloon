package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 充值活动（租户级，充 X 送 Y 档位）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salon_recharge_activity")
public class SalonRechargeActivity extends BaseTenantEntity<Long> {

    /** 草稿状态：规则尚未发布，不参与充值匹配。 */
    public static final String PUBLISH_STATUS_DRAFT = "DRAFT";
    /** 已发布状态：规则版本不可直接编辑，参与充值匹配。 */
    public static final String PUBLISH_STATUS_PUBLISHED = "PUBLISHED";
    /** 停用状态：已发布规则不再用于新充值，但历史快照仍可读取。 */
    public static final String PUBLISH_STATUS_DISABLED = "DISABLED";

    /** 活动名称（如充500送50） */
    private String name;
    /** 充值门槛（单笔充值金额>=该值可享） */
    private BigDecimal thresholdAmount;
    /** 赠送金额 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal giftAmount;
    /** 生效时间（NULL=立即生效） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime startTime;
    /** 失效时间（NULL=长期有效） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime endTime;
    /** 排序 */
    private Integer sort;
    /** 状态（1=启用 0=禁用） */
    private Integer status;
    /** 备注 */
    private String remark;

    /** 赠送模式（FIXED=固定金额，RATE=按比例）。 */
    private String giftMode;
    /** 赠送比例（RATE 模式，0.10 表示 10%）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal giftRate;
    /** 按比例赠送上限（NULL=不限制）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal giftCap;
    /** 赠送冻结模式（NONE=不冻结，DAYS=支付后按天，NEXT_MONTH=次月解冻，UNTIL_DATE=指定日期）。 */
    private String freezeMode;
    /** 赠送冻结天数（DAYS 模式）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer freezeDays;
    /** 指定解冻时间（UNTIL_DATE 模式）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime unfreezeTime;
    /** 赠送有效天数（NULL=不设置有效期）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer giftValidDays;
    /** 赠送失效时间（NULL=按有效天数或长期有效）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime giftExpireTime;
    /** 冻结期间本金是否可用（1=可用，0=不可用）。 */
    private Integer principalUsableWhenFrozen;
    /** 赠送是否允许独立使用（1=允许，0=必须与本金搭配）。 */
    private Integer giftIndependentUse;
    /** 是否临期赠送优先（1=是，0=否）。 */
    private Integer nearExpiryPriority;
    /** 赠送最低消费金额（NULL=不限制）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal minConsumeAmount;
    /** 单笔赠送使用上限（NULL=不限制）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal singleUseLimit;
    /** 周期赠送使用上限（NULL=不限制）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal periodUseLimit;
    /** 周期天数（配合 periodUseLimit）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer periodDays;
    /** 是否允许与会员折扣叠加（1=允许，0=不允许）。 */
    private Integer allowMemberDiscount;
    /** 是否允许与积分抵扣叠加（1=允许，0=不允许）。 */
    private Integer allowPoints;
    /** 是否允许与其他优惠叠加（1=允许，0=不允许）。 */
    private Integer allowOtherDiscount;
    /** 适用门店 ID 列表（JSON 数组，NULL=全部门店）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String allowedStoreIds;
    /** 适用项目/商品类型（JSON 数组，NULL=全部类型）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String allowedItemTypes;
    /** 适用项目/商品 ID 列表（JSON 数组，NULL=全部项目）。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String allowedItemIds;
    /** 发布版本号，每次发布递增。 */
    private Integer versionNo;
    /** 发布状态（DRAFT/PUBLISHED/DISABLED）。 */
    private String publishStatus;
    /** 发布时间。 */
    private LocalDateTime publishedAt;
    /** 发布人 ID。 */
    private Long publishedBy;
}
