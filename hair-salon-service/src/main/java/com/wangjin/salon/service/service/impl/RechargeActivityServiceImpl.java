package com.wangjin.salon.service.service.impl;

import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wangjin.common.exception.BizException;
import com.wangjin.common.security.util.SecurityUtils;
import com.wangjin.salon.service.converter.RechargeActivityConverter;
import com.wangjin.salon.service.mapper.SalonRechargeActivityMapper;
import com.wangjin.salon.service.mapper.SalonRechargeActivityVersionMapper;
import com.wangjin.salon.service.mapper.SalonStoreMapper;
import com.wangjin.salon.service.mapper.SalonServiceItemMapper;
import com.wangjin.salon.service.mapper.SalonGoodsMapper;
import com.wangjin.salon.service.model.entity.SalonRechargeActivityVersion;
import com.wangjin.salon.service.model.entity.SalonRechargeActivity;
import com.wangjin.salon.service.model.form.RechargeActivityForm;
import com.wangjin.salon.service.model.query.RechargeActivityPageQuery;
import com.wangjin.salon.service.model.vo.RechargeActivityOptionVO;
import com.wangjin.salon.service.model.vo.RechargeActivityPageVO;
import com.wangjin.salon.service.model.vo.RechargeActivityDetailVO;
import com.wangjin.salon.service.service.RechargeActivityService;
import com.wangjin.salon.service.service.SalonStorePermissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RechargeActivityServiceImpl extends ServiceImpl<SalonRechargeActivityMapper, SalonRechargeActivity> implements RechargeActivityService {

    private final RechargeActivityConverter rechargeActivityConverter;
    private final SalonRechargeActivityVersionMapper versionMapper;
    private final SalonStorePermissionService storePermissionService;
    private final SalonStoreMapper storeMapper;
    private final SalonServiceItemMapper serviceItemMapper;
    private final SalonGoodsMapper goodsMapper;

    @Override
    public Page<RechargeActivityPageVO> getPage(RechargeActivityPageQuery query) {
        Page<SalonRechargeActivity> page = this.page(
                new Page<>(query.getPageNum(), query.getPageSize()),
                Wrappers.<SalonRechargeActivity>lambdaQuery()
                        .like(StrUtil.isNotBlank(query.getName()), SalonRechargeActivity::getName, query.getName())
                        .eq(query.getStatus() != null, SalonRechargeActivity::getStatus, query.getStatus())
                        .orderByAsc(SalonRechargeActivity::getSort));
        Page<RechargeActivityPageVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(rechargeActivityConverter::entity2PageVo).toList());
        return result;
    }

    @Override
    public RechargeActivityDetailVO getForm(Long id) {
        SalonRechargeActivity entity = this.getById(id);
        Assert.notNull(entity, "充值活动不存在");
        assertExistingScopeAccessible(entity);
        return rechargeActivityConverter.entity2DetailVo(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long save(RechargeActivityForm form) {
        assertTimeWindow(form);
        normalizeAndValidate(form);
        assertScopeAccessible(form);
        SalonRechargeActivity entity = rechargeActivityConverter.form2Entity(form);
        if (entity.getStatus() == null) {
            entity.setStatus(0);
        }
        entity.setPublishStatus(SalonRechargeActivity.PUBLISH_STATUS_DRAFT);
        entity.setVersionNo(1);
        this.save(entity);
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean update(Long id, RechargeActivityForm form) {
        assertTimeWindow(form);
        SalonRechargeActivity current = this.getById(id);
        Assert.notNull(current, "充值活动不存在");
        assertExistingScopeAccessible(current);
        if (SalonRechargeActivity.PUBLISH_STATUS_PUBLISHED.equals(current.getPublishStatus())) {
            throw new BizException("已发布活动不可直接修改，请复制为新版本");
        }
        normalizeAndValidate(form);
        assertScopeAccessible(form);
        SalonRechargeActivity entity = rechargeActivityConverter.form2Entity(form);
        entity.setId(id);
        entity.setPublishStatus(SalonRechargeActivity.PUBLISH_STATUS_DRAFT);
        entity.setVersionNo(current.getVersionNo() == null ? 1 : current.getVersionNo());
        return this.updateById(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean publish(Long id) {
        baseMapper.lockPublishing(SecurityUtils.getTenantId());
        SalonRechargeActivity entity = this.getOne(Wrappers.<SalonRechargeActivity>lambdaQuery()
                .eq(SalonRechargeActivity::getId, id).last("FOR UPDATE"));
        Assert.notNull(entity, "充值活动不存在");
        assertExistingScopeAccessible(entity);
        if (SalonRechargeActivity.PUBLISH_STATUS_PUBLISHED.equals(entity.getPublishStatus())) return true;
        normalizeAndValidate(entity);
        assertNoConflict(entity);
        entity.setStatus(1);
        entity.setPublishStatus(SalonRechargeActivity.PUBLISH_STATUS_PUBLISHED);
        entity.setVersionNo(entity.getVersionNo() == null ? 1 : entity.getVersionNo() + 1);
        entity.setPublishedAt(LocalDateTime.now());
        entity.setPublishedBy(currentUserId());
        boolean updated = this.updateById(entity);
        SalonRechargeActivityVersion version = new SalonRechargeActivityVersion();
        version.setActivityId(id);
        version.setVersionNo(entity.getVersionNo());
        version.setRuleSnapshot(JSONUtil.toJsonStr(entity));
        versionMapper.insert(version);
        return updated;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean disable(Long id) {
        SalonRechargeActivity entity = this.getById(id);
        Assert.notNull(entity, "充值活动不存在");
        assertExistingScopeAccessible(entity);
        entity.setStatus(0);
        entity.setPublishStatus(SalonRechargeActivity.PUBLISH_STATUS_DISABLED);
        return this.updateById(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean delete(String ids) {
        Assert.isTrue(StrUtil.isNotBlank(ids), "删除ID不能为空");
        List<Long> idList = Arrays.stream(ids.split(",")).map(Long::parseLong).toList();
        List<SalonRechargeActivity> activities = this.listByIds(idList);
        for (SalonRechargeActivity activity : activities) {
            assertExistingScopeAccessible(activity);
            if (SalonRechargeActivity.PUBLISH_STATUS_PUBLISHED.equals(activity.getPublishStatus())) {
                throw new BizException("已发布活动请先停用，不能直接删除");
            }
        }
        return this.removeByIds(idList);
    }

    @Override
    public List<RechargeActivityOptionVO> options() {
        return this.listEffective().stream().map(rechargeActivityConverter::entity2OptionVo).toList();
    }

    @Override
    public SalonRechargeActivity matchBest(BigDecimal amount) {
        return matchBest(amount, null);
    }

    @Override
    public SalonRechargeActivity matchBest(BigDecimal amount, Long storeId) {
        return this.listEffective().stream()
                .filter(a -> inScope(a.getAllowedStoreIds(), storeId))
                .filter(a -> amount.compareTo(a.getThresholdAmount()) >= 0)
                .max(Comparator.comparing(SalonRechargeActivity::getThresholdAmount)
                        .thenComparing(a -> a.getGiftAmount() == null ? BigDecimal.ZERO : a.getGiftAmount()))
                .orElse(null);
    }

    private boolean inScope(String json, Long storeId) {
        if (json == null || json.isBlank() || "[]".equals(json)) return true;
        if (storeId == null) return false;
        return JSONUtil.parseArray(json).stream().anyMatch(v -> String.valueOf(storeId).equals(String.valueOf(v)));
    }

    /** 生效中活动：启用且当前时间在窗口内（start 空=立即，end 空=长期） */
    private List<SalonRechargeActivity> listEffective() {
        LocalDateTime now = LocalDateTime.now();
        return this.list(Wrappers.<SalonRechargeActivity>lambdaQuery()
                .eq(SalonRechargeActivity::getStatus, 1)
                .eq(SalonRechargeActivity::getPublishStatus, SalonRechargeActivity.PUBLISH_STATUS_PUBLISHED)
                .and(w -> w.isNull(SalonRechargeActivity::getStartTime).or().le(SalonRechargeActivity::getStartTime, now))
                .and(w -> w.isNull(SalonRechargeActivity::getEndTime).or().gt(SalonRechargeActivity::getEndTime, now))
                .orderByAsc(SalonRechargeActivity::getSort));
    }

    private void assertTimeWindow(RechargeActivityForm form) {
        if (form.getStartTime() != null && form.getEndTime() != null
                && !form.getEndTime().isAfter(form.getStartTime())) {
            throw new BizException("失效时间必须晚于生效时间");
        }
    }

    private void normalizeAndValidate(RechargeActivityForm form) {
        if (form.getGiftMode() == null || form.getGiftMode().isBlank()) {
            form.setGiftMode("FIXED");
        }
        if (form.getFreezeMode() == null || form.getFreezeMode().isBlank()) {
            form.setFreezeMode("NONE");
        }
        validateGiftValues(form.getGiftMode(), form.getGiftAmount(), form.getGiftRate(), form.getGiftCap());
        validateScope(form.getAllowedStoreIds(), "适用门店");
        validateScope(form.getAllowedItemIds(), "适用项目");
        validateScope(form.getAllowedItemTypes(), "适用类型");
        if (form.getGiftValidDays() != null && form.getGiftExpireTime() != null) {
            throw new BizException("赠送有效天数与固定失效时间只能选择一种");
        }
        if (form.getUnfreezeTime() != null && form.getGiftExpireTime() != null
                && !form.getGiftExpireTime().isAfter(form.getUnfreezeTime())) {
            throw new BizException("赠送失效时间必须晚于解冻时间");
        }
        validateRule(form.getGiftMode(), form.getGiftRate(), form.getGiftCap(), form.getFreezeMode(),
                form.getFreezeDays(), form.getUnfreezeTime(), form.getPeriodUseLimit(), form.getPeriodDays());
        if (form.getPrincipalUsableWhenFrozen() == null) form.setPrincipalUsableWhenFrozen(1);
        if (form.getGiftIndependentUse() == null) form.setGiftIndependentUse(1);
        if (form.getNearExpiryPriority() == null) form.setNearExpiryPriority(1);
        if (form.getAllowMemberDiscount() == null) form.setAllowMemberDiscount(1);
        if (form.getAllowPoints() == null) form.setAllowPoints(1);
        if (form.getAllowOtherDiscount() == null) form.setAllowOtherDiscount(1);
    }

    private void normalizeAndValidate(SalonRechargeActivity entity) {
        if (entity.getGiftMode() == null) entity.setGiftMode("FIXED");
        if (entity.getFreezeMode() == null) entity.setFreezeMode("NONE");
        validateGiftValues(entity.getGiftMode(), entity.getGiftAmount(), entity.getGiftRate(), entity.getGiftCap());
        validateRule(entity.getGiftMode(), entity.getGiftRate(), entity.getGiftCap(), entity.getFreezeMode(),
                entity.getFreezeDays(), entity.getUnfreezeTime(), entity.getPeriodUseLimit(), entity.getPeriodDays());
    }

    private void validateGiftValues(String mode, BigDecimal amount, BigDecimal rate, BigDecimal cap) {
        if ("FIXED".equals(mode)) {
            if (amount == null || amount.signum() <= 0) throw new BizException("赠送金额必须大于0");
            if (rate != null || cap != null) throw new BizException("固定赠送不能填写比例或比例上限");
        } else if ("RATE".equals(mode) && amount != null) {
            throw new BizException("按比例赠送不能同时填写固定赠送金额");
        }
    }

    private void validateScope(String json, String name) {
        if (json == null || json.isBlank()) return;
        try {
            if (!JSONUtil.isTypeJSONArray(json)) throw new BizException(name + "必须为ID数组");
            for (Object value : JSONUtil.parseArray(json)) {
                if (!String.valueOf(value).matches("[1-9]\\d{0,18}")) throw new BizException(name + "必须为有效ID数组");
            }
        } catch (Exception ex) {
            throw new BizException(name + "必须为有效ID数组");
        }
    }

    private void assertScopeAccessible(RechargeActivityForm form) {
        List<Long> stores = idList(form.getAllowedStoreIds());
        if (!storePermissionService.currentScope().getAllStoreScope() && stores.isEmpty()) {
            throw new BizException("门店管理员必须指定有权限的适用门店");
        }
        for (Long storeId : stores) {
            if (storeMapper.selectById(storeId) == null) throw new BizException("适用门店不存在或不属于当前租户");
            storePermissionService.assertStoreAccessible(storeId, "无权限配置该活动门店");
        }
        for (Long itemId : idList(form.getAllowedItemIds())) {
            if (serviceItemMapper.selectById(itemId) == null && goodsMapper.selectById(itemId) == null) {
                throw new BizException("适用项目不存在或不属于当前租户");
            }
        }
        if (idList(form.getAllowedItemTypes()).stream().anyMatch(type -> type != 1L && type != 2L)) {
            throw new BizException("适用类型仅支持服务与商品");
        }
    }

    private void assertExistingScopeAccessible(SalonRechargeActivity activity) {
        if (Boolean.TRUE.equals(storePermissionService.currentScope().getAllStoreScope())) return;
        List<Long> stores = idList(activity.getAllowedStoreIds());
        if (stores.isEmpty()) throw new BizException("仅租户管理员可操作租户通用活动");
        for (Long storeId : stores) storePermissionService.assertStoreAccessible(storeId, "无权限操作该活动门店");
    }

    private List<Long> idList(String json) {
        if (json == null || json.isBlank()) return List.of();
        return JSONUtil.parseArray(json).stream().map(value -> Long.valueOf(String.valueOf(value))).distinct().toList();
    }

    private void validateRule(String giftMode, BigDecimal giftRate, BigDecimal giftCap, String freezeMode,
                              Integer freezeDays, LocalDateTime unfreezeTime, BigDecimal periodLimit, Integer periodDays) {
        if (!"FIXED".equals(giftMode) && !"RATE".equals(giftMode)) throw new BizException("赠送模式不正确");
        if ("FIXED".equals(giftMode) && (giftRate != null && giftRate.signum() > 0)) throw new BizException("固定赠送模式不能填写赠送比例");
        if ("RATE".equals(giftMode) && (giftRate == null || giftRate.signum() <= 0 || giftRate.compareTo(BigDecimal.ONE) > 0)) {
            throw new BizException("赠送比例须大于0且不超过100%");
        }
        if ("RATE".equals(giftMode) && (giftCap != null && giftCap.signum() == 0)) throw new BizException("赠送上限必须大于0");
        if (giftCap != null && giftCap.signum() < 0) throw new BizException("赠送上限不能为负数");
        if (!List.of("NONE", "DAYS", "NEXT_MONTH", "UNTIL_DATE").contains(freezeMode)) throw new BizException("冻结模式不正确");
        if ("DAYS".equals(freezeMode) && (freezeDays == null || freezeDays < 1)) throw new BizException("按天冻结时冻结天数必须大于0");
        if ("UNTIL_DATE".equals(freezeMode) && unfreezeTime == null) throw new BizException("指定日期解冻时必须填写解冻时间");
        if ((periodLimit == null) != (periodDays == null)) throw new BizException("周期使用上限和周期天数必须同时填写");
        if (periodDays != null && periodDays < 1) throw new BizException("周期天数必须大于0");
    }

    private void assertNoConflict(SalonRechargeActivity entity) {
        List<SalonRechargeActivity> active = this.list(Wrappers.<SalonRechargeActivity>lambdaQuery()
                .eq(SalonRechargeActivity::getStatus, 1)
                .eq(SalonRechargeActivity::getPublishStatus, SalonRechargeActivity.PUBLISH_STATUS_PUBLISHED)
                .ne(SalonRechargeActivity::getId, entity.getId())
                .eq(SalonRechargeActivity::getThresholdAmount, entity.getThresholdAmount()));
        boolean conflict = active.stream().anyMatch(other -> windowsOverlap(entity, other)
                && scopesOverlap(entity.getAllowedStoreIds(), other.getAllowedStoreIds()));
        if (conflict) throw new BizException("同一门店与生效时间内存在相同门槛的活动，请调整规则");
    }

    private boolean windowsOverlap(SalonRechargeActivity a, SalonRechargeActivity b) {
        return (a.getEndTime() == null || b.getStartTime() == null || a.getEndTime().isAfter(b.getStartTime()))
                && (b.getEndTime() == null || a.getStartTime() == null || b.getEndTime().isAfter(a.getStartTime()));
    }

    private boolean scopesOverlap(String a, String b) {
        if (a == null || a.isBlank() || "[]".equals(a) || b == null || b.isBlank() || "[]".equals(b)) return true;
        List<String> first = JSONUtil.parseArray(a).stream().map(String::valueOf).toList();
        return JSONUtil.parseArray(b).stream().map(String::valueOf).anyMatch(first::contains);
    }

    private Long currentUserId() {
        Long userId = SecurityUtils.getUserId();
        return userId == null ? 0L : userId;
    }
}
