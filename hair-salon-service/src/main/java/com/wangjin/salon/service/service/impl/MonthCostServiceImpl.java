package com.wangjin.salon.service.service.impl;

import cn.hutool.core.util.IdUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.common.exception.BizException;
import com.wangjin.common.security.util.SecurityUtils;
import com.wangjin.salon.service.mapper.MonthCostMapper;
import com.wangjin.salon.service.model.form.MonthAdjustmentForm;
import com.wangjin.salon.service.model.form.MonthCostForm;
import com.wangjin.salon.service.model.form.CostAllocationForm;
import com.wangjin.salon.service.model.form.StoreWeightForm;
import com.wangjin.salon.service.service.MoneyAllocation;
import com.wangjin.salon.service.model.query.FinanceQuery;
import com.wangjin.salon.service.model.form.SalaryProfileForm;
import com.wangjin.salon.service.model.query.SalaryProfileQuery;
import com.wangjin.salon.service.model.query.MonthCostQuery;
import com.wangjin.salon.service.model.vo.*;
import com.wangjin.salon.service.service.FinanceService;
import com.wangjin.salon.service.service.MonthCostService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MonthCostServiceImpl implements MonthCostService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private final MonthCostMapper mapper;
    private final FinanceService finance;
    private final ObjectMapper json;

    private Long access(Long store, String period) {
        if (YearMonth.parse(period).isAfter(YearMonth.now(ZONE))) throw new BizException("不可核算未来月份");
        return storeAccess(store);
    }

    private Long storeAccess(Long store) {
        if (finance.storeOptions(null).stream().noneMatch(o -> store.equals(o.getValue()))) {
            throw new BizException("无权核算该门店");
        }
        return SecurityUtils.getTenantId();
    }

    @Override
    public List<SalaryProfileVO> profiles(SalaryProfileQuery query) {
        return mapper.profiles(storeAccess(query.getStoreId()), query.getStoreId(), query.getStaffId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createProfile(SalaryProfileForm form) {
        Long tenant = storeAccess(form.getStoreId());
        if ("HOURLY".equals(form.getMode()) && form.getRate().signum() == 0) {
            throw new BizException("时薪须大于零");
        }
        mapper.lockProfile(tenant, form.getStoreId(), form.getStaffId());
        if (!mapper.assigned(tenant, form.getStoreId(), form.getStaffId())) {
            throw new BizException("请选择本店在职员工");
        }
        form.setReason(form.getReason().trim());
        try {
            mapper.createProfile(tenant, IdUtil.getSnowflakeNextId(), form, SecurityUtils.getUserId());
        } catch (DuplicateKeyException e) {
            throw new BizException("该月已有薪酬档，请核对或先停用原档");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidProfile(SalaryProfileQuery query, Long id) {
        Long tenant = storeAccess(query.getStoreId());
        mapper.lockProfile(tenant, query.getStoreId(), query.getStaffId());
        if (mapper.voidProfile(tenant, query.getStoreId(), query.getStaffId(), id, SecurityUtils.getUserId()) != 1) {
            throw new BizException("薪酬档不存在或已停用");
        }
    }

    private void verifyProfile(Long tenant, MonthCostForm form) {
        if (form.getProfileId() == null) {
            if (form.getWorkHours() != null) throw new BizException("工时须关联时薪档");
            return;
        }
        mapper.lockProfile(tenant, form.getStoreId(), form.getStaffId());
        var profile = mapper.profiles(tenant, form.getStoreId(), form.getStaffId()).stream()
                .filter(p -> p.getVoidAt() == null && p.getEffectiveMonth().compareTo(form.getPeriod()) <= 0)
                .findFirst().filter(p -> p.getId().equals(form.getProfileId()))
                .orElseThrow(() -> new BizException("适用薪酬档已变化，请重新打开工资登记"));
        BigDecimal amount = profile.getRate();
        if ("HOURLY".equals(profile.getMode())) {
            BigDecimal hours = form.getWorkHours();
            int maxHours = YearMonth.parse(form.getPeriod()).lengthOfMonth() * 24;
            if (hours == null || hours.signum() < 0 || hours.compareTo(BigDecimal.valueOf(maxHours)) > 0) {
                throw new BizException("请输入本月有效工时");
            }
            amount = amount.multiply(hours).setScale(2, RoundingMode.HALF_UP);
        } else if (form.getWorkHours() != null) {
            throw new BizException("月薪档无需填写工时");
        }
        if (amount.compareTo(form.getAmount()) != 0 || profile.getGuarantee().compareTo(form.getGuarantee()) != 0) {
            throw new BizException("底薪或保底与薪酬档不符，请重新核对");
        }
    }

    private Long lock(Long store, String period) {
        Long tenant = access(store, period);
        mapper.lock(tenant, store, period);
        return tenant;
    }

    private static boolean submitted(List<MonthCloseVO> history) {
        return !history.isEmpty() && "PENDING".equals(history.get(0).getStatus());
    }

    private static Optional<MonthCloseVO> approved(List<MonthCloseVO> history) {
        return history.stream().filter(h -> "APPROVED".equals(h.getStatus())).findFirst();
    }

    private boolean isClosedForEdit(Long tenant, Long store, String period) {
        var history = mapper.history(tenant, store, period);
        if (submitted(history)) throw new BizException("月报正在复核，请先退回");
        return approved(history).isPresent();
    }

    @Override
    public MonthReportVO report(MonthCostQuery q) {
        Long tenant = access(q.getStoreId(), q.getPeriod());
        var history = mapper.history(tenant, q.getStoreId(), q.getPeriod());
        var last = approved(history);
        var report = calculate(tenant, q, last.isPresent());
        report.setChanged(last.isPresent() && !matches(tenant, q, last.get().getId(), report));
        report.setHistory(history);
        return report;
    }

    private static FinanceQuery periodQuery(YearMonth month) {
        if (month.isAfter(YearMonth.now(ZONE))) throw new BizException("不可核算未来月份");
        var query = new FinanceQuery();
        query.setStartDate(month.atDay(1));
        query.setEndDate(month.equals(YearMonth.now(ZONE)) ? LocalDate.now(ZONE) : month.atEndOfMonth());
        return query;
    }

    @Override
    public MonthOverviewVO overview(String period) {
        var income = finance.stores(periodQuery(YearMonth.parse(period)));
        var stores = income.stream().map(FinanceGroupVO::getEntityId).toList();
        List<MonthStoreVO> summaries = new ArrayList<>();
        if (!stores.isEmpty()) {
            Long tenant = SecurityUtils.getTenantId();
            var costs = mapper.rows(tenant, stores, period).stream().collect(Collectors.groupingBy(MonthCostVO::getStoreId));
            var adjustments = mapper.adjustments(tenant, stores, period).stream()
                    .collect(Collectors.groupingBy(MonthAdjustmentVO::getStoreId));
            var profits = mapper.closedProfits(tenant, stores, period).stream()
                    .collect(Collectors.toMap(MonthStoreVO::getStoreId, MonthStoreVO::getClosedProfit));
            for (var group : income) {
                Long store = group.getEntityId();
                var report = new MonthReportVO();
                report.setRevenue(group.getConfirmedNetRevenue());
                report.setAdjustments(adjustments.getOrDefault(store, List.of()));
                calculateCosts(report, costs.getOrDefault(store, List.of()), profits.containsKey(store));
                var row = new MonthStoreVO();
                row.setStoreId(store);
                row.setStoreName(group.getLabel());
                row.setRevenue(report.getRevenue());
                row.setPending(group.getPendingAmount());
                row.setSalaries(report.getSalaries());
                row.setExpenses(report.getExpenses());
                row.setEstimatedProfit(report.getEstimatedProfit());
                row.setClosedProfit(profits.get(store));
                int staff = (int) report.getRows().stream().filter(r -> "SALARY".equals(r.getCategory())).count();
                row.setStaffCount(staff);
                row.setExpenseCount(report.getRows().size() - staff);
                row.setPaidCount((int) report.getRows().stream().filter(r -> r.getPaidAt() != null).count());
                summaries.add(row);
            }
        }
        var overview = new MonthOverviewVO();
        overview.setStores(summaries);
        overview.setRevenue(summaries.stream().map(MonthStoreVO::getRevenue).reduce(BigDecimal.ZERO, BigDecimal::add));
        overview.setPending(summaries.stream().map(MonthStoreVO::getPending).reduce(BigDecimal.ZERO, BigDecimal::add));
        overview.setSalaries(summaries.stream().map(MonthStoreVO::getSalaries).reduce(BigDecimal.ZERO, BigDecimal::add));
        overview.setExpenses(summaries.stream().map(MonthStoreVO::getExpenses).reduce(BigDecimal.ZERO, BigDecimal::add));
        overview.setEstimatedProfit(overview.getRevenue().subtract(overview.getSalaries()).subtract(overview.getExpenses()));
        return overview;
    }

    private MonthReportVO calculate(Long tenant, MonthCostQuery q, boolean closed) {
        Long store = q.getStoreId();
        String period = q.getPeriod();
        var month = YearMonth.parse(period);
        var query = periodQuery(month);
        query.setStoreId(store);
        var summary = finance.summary(query);
        var result = new MonthReportVO();
        result.setFingerprint(summary.getFingerprint());
        result.setRevenue(summary.getConfirmedNetRevenue());
        result.setPending(summary.getPendingAmount());
        result.setAdjustments(mapper.adjustments(tenant, List.of(store), period));
        result.setIssues(mapper.issues(tenant, List.of(store), period, null));
        calculateCosts(result, mapper.rows(tenant, List.of(store), period), closed);
        result.setBlockers(blockers(month, result));
        return result;
    }

    private static void calculateCosts(MonthReportVO result, List<MonthCostVO> source, boolean closed) {
        // 关账后新入职的员工不应成为旧月漏发。迟到的历史提成仍参与核查。
        var rows = source.stream()
                .filter(r -> !closed || r.getId() != null || r.getPending() > 0 || r.getCurrentSettlementIds() != null)
                .toList();
        result.setRows(rows);
        var adjustments = result.getAdjustments().stream().filter(a -> a.getCostId() != null)
                .collect(Collectors.groupingBy(MonthAdjustmentVO::getCostId));
        BigDecimal salaries = BigDecimal.ZERO;
        BigDecimal expenses = result.getAdjustments().stream().filter(a -> a.getCostId() == null)
                .map(MonthAdjustmentVO::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        long missing = 0;
        for (var row : rows) {
            if (!"SALARY".equals(row.getCategory())) {
                expenses = expenses.add(row.getAmount());
            } else if (row.getId() == null) {
                missing++;
                salaries = salaries.add(row.getCommission());
            } else {
                payroll(row, adjustments.getOrDefault(row.getId(), List.of()));
                salaries = salaries.add(row.getGross()).add(row.getEmployer());
            }
        }
        result.setMissing(missing);
        result.setSalaries(salaries);
        result.setExpenses(expenses);
        result.setEstimatedProfit(result.getRevenue().subtract(salaries).subtract(expenses));
    }

    private static BigDecimal basePay(MonthCostVO row, BigDecimal commission) {
        return row.getAmount().add(commission).max(row.getGuarantee());
    }

    private static void payroll(MonthCostVO row, List<MonthAdjustmentVO> adjustments) {
        BigDecimal basis = row.getPaidAt() == null ? row.getCommission() : row.getPaidCommission();
        BigDecimal verified = basis;
        BigDecimal extra = BigDecimal.ZERO;
        for (var adjustment : adjustments) {
            extra = extra.add(adjustment.getAmount());
            if (adjustment.getCommission() != null) verified = adjustment.getCommission();
        }
        row.setVerifiedCommission(verified);
        row.setDifference(basePay(row, row.getCommission()).subtract(basePay(row, verified)));
        row.setAdjustment(extra);
        row.setGross(basePay(row, basis).add(row.getBonus()).add(extra));
        row.setNet(row.getGross().subtract(row.getDeduction()));
    }

    private static List<String> blockers(YearMonth month, MonthReportVO report) {
        var reasons = new ArrayList<String>();
        if (!month.isBefore(YearMonth.now(ZONE))) reasons.add("营业月尚未结束");
        if (report.getPending().signum() != 0) reasons.add("消费净收入待确认");
        if (report.getMissing() > 0) reasons.add(report.getMissing() + " 人未登记工资或待补归属");
        var staff = report.getRows().stream().filter(r -> "SALARY".equals(r.getCategory())).toList();
        long pending = staff.stream().mapToLong(MonthCostVO::getPending).sum();
        if (pending > 0) reasons.add(pending + " 条提成未月结");
        if (staff.stream().anyMatch(r -> r.getId() != null && r.getPaidAt() == null)) reasons.add("工资尚未登记发放");
        if (staff.stream().anyMatch(MonthCostServiceImpl::needsVerification)) reasons.add("发放后提成有变动，请核定差额");
        if (report.getIssues().stream().anyMatch(i -> i.getReviewTime() == null)) reasons.add("工资异议待复核");
        return reasons;
    }

    private static boolean needsVerification(MonthCostVO row) {
        return row.getPaidAt() != null && row.getVerifiedCommission().compareTo(row.getCommission()) != 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void add(MonthCostForm form) {
        Long tenant = lock(form.getStoreId(), form.getPeriod());
        boolean closed = isClosedForEdit(tenant, form.getStoreId(), form.getPeriod());
        if (closed && !"SALARY".equals(form.getCategory())) throw new BizException("已关账，请登记费用差额");
        form.setEvidence(form.getEvidence().trim());
        if ("SALARY".equals(form.getCategory())) {
            if (form.getStaffId() == null || mapper.rows(tenant, List.of(form.getStoreId()), form.getPeriod()).stream()
                    .noneMatch(r -> form.getStaffId().equals(r.getStaffId())
                            && (!closed || (r.getId() == null && r.getCurrentSettlementIds() != null)))) throw new BizException("请选择本店工资归属员工");
            verifyProfile(tenant, form);
        } else if (form.getProfileId() != null || form.getWorkHours() != null
                || form.getStaffId() != null || form.getAmount().signum() <= 0 ||
                form.getGuarantee().add(form.getBonus()).add(form.getEmployer()).add(form.getDeduction()).signum() != 0) {
            throw new BizException("费用须大于零且不可附带工资信息");
        }
        if (mapper.adjustments(tenant, List.of(form.getStoreId()), form.getPeriod()).stream()
                .anyMatch(a -> form.getEvidence().equals(a.getEvidence()))) throw new BizException("凭据编号已使用");
        try {
            mapper.add(tenant, IdUtil.getSnowflakeNextId(), form, SecurityUtils.getUserId());
        } catch (DuplicateKeyException e) {
            throw new BizException("该员工工资或凭据已登记，请先核对原记录");
        }
    }

    private Map<Long, String> allocationScope(List<Long> stores, String period, boolean lock) {
        if (YearMonth.parse(period).isAfter(YearMonth.now(ZONE))) throw new BizException("不可核算未来月份");
        Map<Long, String> names = finance.storeOptions(null).stream()
                .collect(Collectors.toMap(FinanceStoreOptionVO::getValue, FinanceStoreOptionVO::getLabel));
        if (!names.keySet().containsAll(stores)) throw new BizException("无权管理全部分摊门店");
        Long tenant = SecurityUtils.getTenantId();
        if (lock && mapper.lockStores(tenant, stores, period).size() != stores.size()) {
            throw new BizException("分摊门店已变更，请重新选择");
        }
        if (mapper.blocked(tenant, stores, period)) throw new BizException("存在已关账或送审中的门店");
        return names;
    }

    private List<CostShareVO> shares(CostAllocationForm form, boolean lock) {
        MonthCostForm cost = form.getCost();
        var parts = form.getStores().stream().sorted(Comparator.comparing(StoreWeightForm::getStoreId)).toList();
        List<Long> stores = parts.stream().map(StoreWeightForm::getStoreId).distinct().toList();
        if (stores.size() < 2 || stores.size() != parts.size() || !stores.contains(cost.getStoreId())) {
            throw new BizException("请包含当前门店并选择至少两家不同门店");
        }
        if (cost.getProfileId() != null || cost.getWorkHours() != null) throw new BizException("请使用手工总额进行跨店分摊");
        boolean salary = "SALARY".equals(cost.getCategory());
        if (salary != (cost.getStaffId() != null)) throw new BizException("请核对工资归属员工");
        if (!salary && (cost.getAmount().signum() <= 0 || cost.getGuarantee().add(cost.getBonus())
                .add(cost.getEmployer()).add(cost.getDeduction()).signum() != 0)) {
            throw new BizException("费用须大于零且不可附带工资信息");
        }
        var names = allocationScope(stores, cost.getPeriod(), lock);
        cost.setEvidence(cost.getEvidence().trim());
        if (mapper.conflict(SecurityUtils.getTenantId(), stores, cost)) {
            throw new BizException("请核对各店员工归属、已登记工资及重复凭据");
        }
        List<BigDecimal> weights = parts.stream().map(part -> BigDecimal.valueOf(part.getWeight())).toList();
        var amounts = MoneyAllocation.split(cost.getAmount(), weights);
        var guarantees = MoneyAllocation.split(cost.getGuarantee(), weights);
        var bonuses = MoneyAllocation.split(cost.getBonus(), weights);
        var deductions = MoneyAllocation.split(cost.getDeduction(), weights);
        var employers = MoneyAllocation.split(cost.getEmployer(), weights);
        List<CostShareVO> result = new ArrayList<>();
        for (int i = 0; i < stores.size(); i++) {
            if (!salary && amounts.get(i).signum() == 0) throw new BizException("每店分摊费用须至少一分");
            var share = new CostShareVO();
            share.setStoreId(stores.get(i));
            share.setStoreName(names.get(stores.get(i)));
            share.setWeight(parts.get(i).getWeight());
            share.setAmount(amounts.get(i));
            share.setGuarantee(guarantees.get(i));
            share.setBonus(bonuses.get(i));
            share.setDeduction(deductions.get(i));
            share.setEmployer(employers.get(i));
            result.add(share);
        }
        return result;
    }

    @Override
    public List<CostShareVO> preview(CostAllocationForm form) {
        return shares(form, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void allocate(CostAllocationForm form) {
        Map<Long, CostShareVO> records = new LinkedHashMap<>();
        for (var share : shares(form, true)) records.put(IdUtil.getSnowflakeNextId(), share);
        int count = mapper.insertShares(SecurityUtils.getTenantId(), IdUtil.getSnowflakeNextId(),
                form.getCost(), records, SecurityUtils.getUserId());
        if (count != records.size()) throw new BizException("分摊凭据登记不完整");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidAllocation(MonthCostQuery query, Long id) {
        Long tenant = access(query.getStoreId(), query.getPeriod());
        var stores = mapper.allocationStores(tenant, query.getStoreId(), id, query.getPeriod());
        if (stores.size() < 2) throw new BizException("未找到有效分摊凭据");
        allocationScope(stores, query.getPeriod(), true);
        if (mapper.voidAllocation(tenant, stores, id, query.getPeriod(), SecurityUtils.getUserId()) != stores.size()) {
            throw new BizException("分摊组内有凭据已发放或状态已变化");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void mark(MonthCostQuery q, Long id, boolean paid) {
        Long tenant = lock(q.getStoreId(), q.getPeriod());
        boolean closed = isClosedForEdit(tenant, q.getStoreId(), q.getPeriod());
        var row = mapper.rows(tenant, List.of(q.getStoreId()), q.getPeriod()).stream()
                .filter(r -> id.equals(r.getId())).findFirst().orElseThrow(() -> new BizException("未找到该月记录"));
        if (closed && (row.getStaffId() == null || row.getPaidAt() != null)) {
            throw new BizException("已关账，请登记差额凭据");
        }
        if (paid) {
            if (row.getStaffId() == null || row.getPending() > 0 || !YearMonth.parse(q.getPeriod()).isBefore(YearMonth.now(ZONE))) {
                throw new BizException("请在月末后核对实发与提成月结");
            }
            payroll(row, List.of());
            if (row.getNet().signum() < 0) throw new BizException("实发工资不能为负数");
        }
        if (mapper.mark(tenant, q.getStoreId(), row, SecurityUtils.getUserId(), paid) != 1) {
            throw new BizException("记录已变更或已发放");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adjust(MonthCostQuery q, MonthAdjustmentForm form) {
        Long tenant = lock(q.getStoreId(), q.getPeriod());
        boolean closed = isClosedForEdit(tenant, q.getStoreId(), q.getPeriod());
        var report = calculate(tenant, q, closed);
        var adjustment = new MonthAdjustmentVO();
        adjustment.setId(IdUtil.getSnowflakeNextId());
        adjustment.setKind(form.getKind());
        adjustment.setAmount(form.getAmount());
        adjustment.setReason(form.getReason().trim());
        adjustment.setEvidence(form.getEvidence().trim());
        adjustment.setCreateBy(SecurityUtils.getUserId());
        if (report.getRows().stream().anyMatch(r -> adjustment.getEvidence().equals(r.getEvidence()))) {
            throw new BizException("凭据编号已使用");
        }
        if ("EXPENSE".equals(form.getKind())) {
            if (!closed || form.getCostId() != null || form.getAmount().signum() == 0
                    || report.getExpenses().add(form.getAmount()).signum() < 0) throw new BizException("请核对关账后费用差额");
        } else {
            var row = report.getRows().stream().filter(r -> r.getPaidAt() != null && r.getId().equals(form.getCostId()))
                    .findFirst().orElseThrow(() -> new BizException("请选择已发放的工资单"));
            if (row.getNet().add(form.getAmount()).signum() < 0) throw new BizException("补扣后实发工资不能为负数");
            adjustment.setCostId(row.getId());
            if ("COMMISSION".equals(form.getKind())) {
                if (row.getPending() > 0 || !needsVerification(row) || row.getDifference().compareTo(form.getAmount()) != 0) {
                    throw new BizException("提成差额已变更或尚未月结，请刷新核对");
                }
                adjustment.setCommission(row.getCommission());
                adjustment.setSettlementIds(row.getCurrentSettlementIds());
            } else if (form.getAmount().signum() == 0 || needsVerification(row)) {
                throw new BizException("工资补扣不能为零，请先核定提成变动");
            }
        }
        try {
            mapper.adjust(tenant, q.getStoreId(), q.getPeriod(), adjustment);
        } catch (DuplicateKeyException e) {
            throw new BizException("调整凭据编号已使用");
        }
    }

    private String encode(MonthReportVO report) {
        try {
            return json.writeValueAsString(report);
        } catch (JsonProcessingException e) {
            throw new BizException("月报快照生成失败", e);
        }
    }

    private boolean matches(Long tenant, MonthCostQuery q, Long id, MonthReportVO current) {
        return encode(current).equals(mapper.snapshot(tenant, q.getStoreId(), q.getPeriod(), id));
    }

    @Override
    public MonthReportVO snapshot(MonthCostQuery q, Long id) {
        Long tenant = access(q.getStoreId(), q.getPeriod());
        String value = mapper.snapshot(tenant, q.getStoreId(), q.getPeriod(), id);
        if (value == null) throw new BizException("关账版本不存在");
        try {
            return json.readValue(value, MonthReportVO.class);
        } catch (JsonProcessingException e) {
            throw new BizException("月报快照读取失败", e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submit(MonthCostQuery q, String reason) {
        Long tenant = lock(q.getStoreId(), q.getPeriod());
        var history = mapper.history(tenant, q.getStoreId(), q.getPeriod());
        if (submitted(history)) throw new BizException("月报已送审");
        var last = approved(history);
        var report = calculate(tenant, q, last.isPresent());
        if (!report.getBlockers().isEmpty()) throw new BizException(String.join("，", report.getBlockers()));
        if (last.isPresent() && matches(tenant, q, last.get().getId(), report)) throw new BizException("已关账且无变更");
        int revision = history.isEmpty() ? 1 : history.get(0).getRevision() + 1;
        mapper.submit(tenant, q.getStoreId(), q.getPeriod(), IdUtil.getSnowflakeNextId(), revision,
                encode(report), reason.trim(), SecurityUtils.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void review(MonthCostQuery q, Long id, boolean approve, String reply) {
        Long tenant = lock(q.getStoreId(), q.getPeriod());
        var history = mapper.history(tenant, q.getStoreId(), q.getPeriod());
        if (!submitted(history) || !id.equals(history.get(0).getId())) throw new BizException("请刷新关账状态");
        if (approve) {
            var report = calculate(tenant, q, approved(history).isPresent());
            if (!report.getBlockers().isEmpty() || !matches(tenant, q, id, report)) {
                throw new BizException("送审后账目已变化，请退回核对后重新送审");
            }
        }
        if (mapper.review(tenant, q.getStoreId(), q.getPeriod(), id, approve ? "APPROVED" : "RETURNED",
                reply.trim(), SecurityUtils.getUserId()) != 1) throw new BizException("关账状态已变更");
    }

    @Override
    public List<MySalaryVO> salaries(String period) {
        var stores = finance.storeOptions(null).stream().map(FinanceStoreOptionVO::getValue).toList();
        if (stores.isEmpty()) return List.of();
        Long tenant = SecurityUtils.getTenantId();
        Long user = SecurityUtils.getUserId();
        var rows = mapper.salaries(tenant, stores, period, user);
        var issues = mapper.issues(tenant, stores, period, user).stream().collect(Collectors.groupingBy(SalaryIssueVO::getCostId));
        rows.forEach(row -> row.setIssues(issues.getOrDefault(row.getId(), List.of())));
        return rows;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void raiseIssue(MonthCostQuery q, Long costId, String reason) {
        Long tenant = lock(q.getStoreId(), q.getPeriod());
        if (mapper.raiseIssue(tenant, q.getStoreId(), q.getPeriod(), IdUtil.getSnowflakeNextId(), costId,
                reason.trim(), SecurityUtils.getUserId()) != 1) throw new BizException("工资单不存在或已有待处理异议");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resolve(MonthCostQuery q, Long id, String reply) {
        Long tenant = lock(q.getStoreId(), q.getPeriod());
        if (mapper.resolve(tenant, q.getStoreId(), q.getPeriod(), id, reply.trim(), SecurityUtils.getUserId()) != 1) {
            throw new BizException("工资异议不存在或已答复");
        }
    }
}
