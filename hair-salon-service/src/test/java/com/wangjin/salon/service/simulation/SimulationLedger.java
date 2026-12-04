package com.wangjin.salon.service.simulation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.wangjin.salon.service.model.vo.CommissionRecordVO;
import com.wangjin.salon.service.model.vo.CommissionReportVO;
import com.wangjin.salon.service.model.vo.FinanceGroupVO;
import com.wangjin.salon.service.model.vo.FinanceReportVO;
import com.wangjin.salon.service.model.vo.FinanceSummaryVO;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 模拟业务的独立预期账本。只接收场景设计的金额，不查询数据库，不从报表返回值构建预期。
 * <p>Event.metrics 使用 FinanceSummaryVO 的字段名，金额为该事件对指标的有符号贡献。
 * 例如消费记 consumptionAmount/faceAmount/grossRevenue，退款记正数 refundAmount/
 * refundFaceAmount 和负数 grossRevenue；资产变动记 principalChange/giftChange/frozenChange。
 * MEMBER 事件表示建档，ORDER/RECHARGE/REFUND 事件分别自动计数。
 * 净消费、净现金流、资产期初期末和完整净收入由此账本独立计算。
 */
public final class SimulationLedger {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final List<String> AMOUNTS = List.of(
            "consumptionAmount", "refundAmount", "rechargeAmount", "rechargeGift", "rechargeRefundAmount",
            "externalInflow", "externalRefund", "pointAmount", "faceAmount", "refundFaceAmount",
            "principalConsumed", "giftConsumed", "grossRevenue", "confirmedNetRevenue", "pendingAmount",
            "channelFee", "reconciledTransactionNet", "unreconciledAmount");
    private static final List<String> ASSETS = List.of("principal", "gift", "frozen");
    private final List<Event> events = new ArrayList<>();
    private final List<CommissionEntry> commissions = new ArrayList<>();
    private final List<Comparison> comparisons = new ArrayList<>();
    private final Set<Long> stores = new LinkedHashSet<>();

    /** 金额均为独立计算出的指标贡献；不保存任何密码、令牌或支付密钥。 */
    public record Event(LocalDateTime time, long storeId, String kind, long sourceId,
                        String sourceNo, Long memberId, Map<String, BigDecimal> metrics) {
        public Event {
            Objects.requireNonNull(time, "event time");
            Objects.requireNonNull(kind, "event kind");
            metrics = Map.copyOf(metrics == null ? Map.of() : metrics);
        }
    }

    /** 业绩及提成是已分摊金额；退款/人员调整传入负数或正数差额，不用劳动基数反推。 */
    public record CommissionEntry(LocalDate date, long storeId, Long staffId, String sourceType,
                                  long sourceId, String sourceNo, String direction,
                                  BigDecimal faceAmount, BigDecimal commissionAmount, String status) {
        public CommissionEntry {
            Objects.requireNonNull(date, "commission date");
            faceAmount = nz(faceAmount);
            commissionAmount = nz(commissionAmount);
            status = status == null ? "PENDING" : status;
        }

        public String period() { return YearMonth.from(date).toString(); }
    }

    /** delta 为 actual 减 expected，空值与零明确区分；scope 指向日期/门店/人员/单号。 */
    public record Comparison(String scope, String metric, BigDecimal expected,
                             BigDecimal actual, BigDecimal delta, boolean passed) { }

    public static EventBuilder event(LocalDateTime time, long storeId, String kind,
                                     long sourceId, String sourceNo, Long memberId) {
        return new EventBuilder(time, storeId, kind, sourceId, sourceNo, memberId);
    }

    public static final class EventBuilder {
        private final LocalDateTime time;
        private final long storeId;
        private final String kind;
        private final long sourceId;
        private final String sourceNo;
        private final Long memberId;
        private final Map<String, BigDecimal> metrics = new LinkedHashMap<>();

        private EventBuilder(LocalDateTime time, long storeId, String kind,
                             long sourceId, String sourceNo, Long memberId) {
            this.time = time; this.storeId = storeId; this.kind = kind;
            this.sourceId = sourceId; this.sourceNo = sourceNo; this.memberId = memberId;
        }

        public EventBuilder money(String metric, BigDecimal amount) {
            metrics.put(metric, Objects.requireNonNull(amount, metric)); return this;
        }

        public EventBuilder money(String metric, String amount) { return money(metric, new BigDecimal(amount)); }
        public EventBuilder value(String metric, BigDecimal amount) { return money(metric, amount); }
        public EventBuilder value(String metric, String amount) { return money(metric, amount); }
        public Event build() { return new Event(time, storeId, kind, sourceId, sourceNo, memberId, metrics); }
    }

    public void add(Event event) {
        Objects.requireNonNull(event);
        events.add(event); stores.add(event.storeId());
    }

    public void add(LocalDateTime time, long storeId, String kind, long sourceId,
                    String sourceNo, Long memberId, Map<String, BigDecimal> metrics) {
        add(new Event(time, storeId, kind, sourceId, sourceNo, memberId, metrics));
    }

    public void addCommission(CommissionEntry entry) { commissions.add(Objects.requireNonNull(entry)); }
    public void registerStore(long storeId) { stores.add(storeId); }
    public List<Event> events() { return List.copyOf(events); }
    public List<CommissionEntry> commissionEntries() { return List.copyOf(commissions); }
    public List<Comparison> comparisons() { return List.copyOf(comparisons); }
    public List<Comparison> differences() { return comparisons.stream().filter(c -> !c.passed()).toList(); }

    /** 已确认的手续费后到时，场景可用新的独立预期替换原事件，不用实际报表修正预期。 */
    public void replace(Event event) {
        for (int i = 0; i < events.size(); i++) {
            Event old = events.get(i);
            if (old.kind().equals(event.kind()) && old.sourceId() == event.sourceId()) {
                events.set(i, event); stores.add(event.storeId()); return;
            }
        }
        throw new IllegalArgumentException("预期事件不存在：" + event.kind() + "/" + event.sourceId());
    }

    /** 日期两端均包含；storeId 为空表示账本内的全部门店。 */
    public Map<String, BigDecimal> expected(LocalDate start, LocalDate end, Long storeId) {
        if (start == null || end == null || end.isBefore(start)) throw new IllegalArgumentException("日期范围不正确");
        Map<String, BigDecimal> result = zeros(AMOUNTS);
        List<Event> selected = select(start, end, storeId);
        for (Event event : selected) {
            for (String metric : AMOUNTS) result.merge(metric, value(event, metric), BigDecimal::add);
        }
        result.put("orderCount", count(selected, "ORDER"));
        result.put("rechargeCount", count(selected, "RECHARGE"));
        result.put("refundCount", count(selected, "REFUND"));
        result.put("newMemberCount", count(selected, "MEMBER"));
        result.put("memberCount", BigDecimal.valueOf(selected.stream().filter(e -> "ORDER".equals(e.kind()))
                .map(Event::memberId).filter(Objects::nonNull).distinct().count()));
        result.put("netConsumption", result.get("consumptionAmount").subtract(result.get("refundAmount")));
        result.put("netCashflow", result.get("externalInflow").subtract(result.get("externalRefund")));
        result.put("netRevenue", result.get("pendingAmount").signum() == 0 ? result.get("confirmedNetRevenue") : null);
        for (String asset : ASSETS) {
            BigDecimal opening = ZERO, change = ZERO;
            for (Event event : events) {
                if (storeId != null && event.storeId() != storeId) continue;
                LocalDate date = event.time().toLocalDate();
                if (date.isBefore(start)) opening = opening.add(value(event, asset + "Change"));
                else if (!date.isAfter(end)) change = change.add(value(event, asset + "Change"));
            }
            result.put(asset + "Opening", opening); result.put(asset + "Change", change);
            result.put(asset + "Closing", opening.add(change));
        }
        for (String suffix : List.of("Opening", "Change", "Closing")) {
            result.put("available" + suffix, result.get("principal" + suffix)
                    .add(result.get("gift" + suffix)).subtract(result.get("frozen" + suffix)));
        }
        for (String nullable : List.of("platformSettleAmount", "bankSettleAmount")) {
            List<BigDecimal> amounts = selected.stream().map(e -> e.metrics().get(nullable)).filter(Objects::nonNull).toList();
            result.put(nullable, amounts.isEmpty() ? null : amounts.stream().reduce(ZERO, BigDecimal::add));
        }
        return result;
    }

    /** 汇总和趋势中的面额口径不同：汇总保留原面额，趋势/门店列扣除当期退款面额。 */
    public Map<String, BigDecimal> expectedGroup(LocalDate start, LocalDate end, Long storeId) {
        Map<String, BigDecimal> summary = expected(start, end, storeId);
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        result.put("count", summary.get("orderCount")); result.put("amount", summary.get("consumptionAmount"));
        for (String metric : List.of("refundAmount", "rechargeAmount", "grossRevenue", "confirmedNetRevenue", "netRevenue", "pendingAmount"))
            result.put(metric, summary.get(metric));
        result.put("faceAmount", summary.get("faceAmount").subtract(summary.get("refundFaceAmount")));
        return result;
    }

    public void compareSummary(String scope, LocalDate start, LocalDate end, Long storeId, FinanceSummaryVO actual) {
        compare(scope, expected(start, end, storeId), amountsOf(actual));
    }

    /** 仅比较显式选择的指标，适合暂未覆盖银行凭证等专项场景。 */
    public void compareSummary(String scope, LocalDate start, LocalDate end, Long storeId,
                               FinanceSummaryVO actual, Collection<String> metrics) {
        Map<String, BigDecimal> wanted = expected(start, end, storeId);
        wanted.keySet().retainAll(metrics);
        compare(scope, wanted, amountsOf(actual));
    }

    /** 同时核对完整汇总、每个门店和每个自然日/月；空日期也必须出现在报表中。 */
    public void compareReport(String scope, LocalDate start, LocalDate end, Long storeId, FinanceReportVO actual) {
        compareSummary(scope + "/summary", start, end, storeId, actual.getSummary());
        Map<Long, FinanceGroupVO> actualStores = new LinkedHashMap<>();
        if (actual.getStores() != null) actual.getStores().forEach(v -> actualStores.put(v.getEntityId(), v));
        Set<Long> expectedStores = storeId == null ? new LinkedHashSet<>(stores) : Set.of(storeId);
        for (Long id : expectedStores) {
            FinanceGroupVO row = actualStores.remove(id);
            compare(scope + "/store/" + id, expectedGroup(start, end, id), row == null ? Map.of() : amountsOf(row));
        }
        for (Long id : actualStores.keySet()) record(scope + "/store/" + id, "unexpectedRow", ZERO, BigDecimal.ONE);
        Map<String, FinanceGroupVO> actualTrend = new LinkedHashMap<>();
        if (actual.getTrend() != null) actual.getTrend().forEach(v -> actualTrend.put(v.getLabel(), v));
        boolean monthly = "MONTH".equals(actual.getTrendPeriod());
        LocalDate cursor = monthly ? start.withDayOfMonth(1) : start;
        while (!cursor.isAfter(end)) {
            LocalDate bucketStart = cursor.isBefore(start) ? start : cursor;
            LocalDate bucketEnd = monthly ? YearMonth.from(cursor).atEndOfMonth() : cursor;
            if (bucketEnd.isAfter(end)) bucketEnd = end;
            String label = monthly ? YearMonth.from(cursor).toString() : cursor.toString();
            FinanceGroupVO row = actualTrend.remove(label);
            compare(scope + "/trend/" + label, expectedGroup(bucketStart, bucketEnd, storeId), row == null ? Map.of() : amountsOf(row));
            cursor = monthly ? cursor.plusMonths(1) : cursor.plusDays(1);
        }
        for (String label : actualTrend.keySet()) record(scope + "/trend/" + label, "unexpectedRow", ZERO, BigDecimal.ONE);
    }

    /** root 可在确认/月结成功后标记预期状态；不会读取实际提成记录。 */
    public void markCommissionStatus(long storeId, String period, String status) {
        for (int i = 0; i < commissions.size(); i++) {
            CommissionEntry e = commissions.get(i);
            if (e.storeId() == storeId && e.period().equals(period)) commissions.set(i,
                    new CommissionEntry(e.date(), e.storeId(), e.staffId(), e.sourceType(), e.sourceId(), e.sourceNo(),
                            e.direction(), e.faceAmount(), e.commissionAmount(), status));
        }
    }

    public Map<String, BigDecimal> expectedCommission(String period, Long storeId, Long staffId) {
        List<CommissionEntry> selected = selectCommission(period, storeId, staffId);
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        result.put("faceAmount", selected.stream().map(CommissionEntry::faceAmount).reduce(ZERO, BigDecimal::add));
        result.put("commissionAmount", selected.stream().map(CommissionEntry::commissionAmount).reduce(ZERO, BigDecimal::add));
        result.put("settledAmount", selected.stream().filter(e -> "SETTLED".equals(e.status()))
                .map(CommissionEntry::commissionAmount).reduce(ZERO, BigDecimal::add));
        result.put("pendingCount", BigDecimal.valueOf(selected.stream()
                .filter(e -> !Set.of("CONFIRMED", "SETTLED").contains(e.status())).count()));
        return result;
    }

    public void compareCommission(String scope, String period, Long storeId, Long staffId, CommissionReportVO actual) {
        compare(scope, expectedCommission(period, storeId, staffId), amountsOf(actual));
        Set<Long> employees = new LinkedHashSet<>();
        selectCommission(period, storeId, staffId).forEach(e -> employees.add(e.staffId()));
        if (actual.getRecords() != null) actual.getRecords().forEach(e -> employees.add(e.getStaffId()));
        for (Long employee : employees) {
            List<CommissionEntry> wanted = selectCommission(period, storeId, staffId).stream()
                    .filter(e -> Objects.equals(employee, e.staffId())).toList();
            List<CommissionRecordVO> found = actual.getRecords() == null ? List.of() : actual.getRecords().stream()
                    .filter(e -> Objects.equals(employee, e.getStaffId())).toList();
            record(scope + "/staff/" + employee, "faceAmount", wanted.stream().map(CommissionEntry::faceAmount).reduce(ZERO, BigDecimal::add),
                    found.stream().map(CommissionRecordVO::getFaceAmount).map(SimulationLedger::nz).reduce(ZERO, BigDecimal::add));
            record(scope + "/staff/" + employee, "commissionAmount", wanted.stream().map(CommissionEntry::commissionAmount).reduce(ZERO, BigDecimal::add),
                    found.stream().map(CommissionRecordVO::getCommissionAmount).map(SimulationLedger::nz).reduce(ZERO, BigDecimal::add));
            Set<String> sources = new LinkedHashSet<>();
            wanted.forEach(e -> sources.add(e.sourceType() + "/" + e.sourceId()));
            found.forEach(e -> sources.add(e.getSourceType() + "/" + e.getSourceId()));
            for (String source : sources) {
                List<CommissionEntry> expectedSource = wanted.stream()
                        .filter(e -> source.equals(e.sourceType() + "/" + e.sourceId())).toList();
                List<CommissionRecordVO> actualSource = found.stream()
                        .filter(e -> source.equals(e.getSourceType() + "/" + e.getSourceId())).toList();
                String sourceNo = !expectedSource.isEmpty() ? expectedSource.get(0).sourceNo()
                        : !actualSource.isEmpty() ? actualSource.get(0).getSourceNo() : "";
                String detailScope = scope + "/staff/" + employee + "/source/" + source + "/" + sourceNo;
                record(detailScope, "faceAmount", expectedSource.stream().map(CommissionEntry::faceAmount).reduce(ZERO, BigDecimal::add),
                        actualSource.stream().map(CommissionRecordVO::getFaceAmount).map(SimulationLedger::nz).reduce(ZERO, BigDecimal::add));
                record(detailScope, "commissionAmount", expectedSource.stream().map(CommissionEntry::commissionAmount).reduce(ZERO, BigDecimal::add),
                        actualSource.stream().map(CommissionRecordVO::getCommissionAmount).map(SimulationLedger::nz).reduce(ZERO, BigDecimal::add));
            }
        }
    }

    public void compare(String scope, Map<String, BigDecimal> expected, Map<String, BigDecimal> actual) {
        expected.forEach((metric, amount) -> record(scope, metric, amount, actual.get(metric)));
    }

    public void record(String scope, String metric, BigDecimal expected, BigDecimal actual) {
        boolean equal = expected == null ? actual == null : actual != null && expected.compareTo(actual) == 0;
        comparisons.add(new Comparison(scope, metric, expected, actual,
                expected == null || actual == null ? null : actual.subtract(expected), equal));
    }

    public void assertNoDifferences() {
        List<Comparison> errors = differences();
        if (!errors.isEmpty()) throw new AssertionError("模拟账本存在 " + errors.size() + " 项差异：" + errors.stream().limit(12).toList());
    }

    /** 输出目录由调用方选择，通常放在被 Git 忽略的 target/simulation 下。 */
    public void export(Path directory) throws IOException {
        Files.createDirectories(directory);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).enable(SerializationFeature.INDENT_OUTPUT);
        mapper.writeValue(directory.resolve("expected-events.json").toFile(), events);
        mapper.writeValue(directory.resolve("expected-commissions.json").toFile(), commissions);
        mapper.writeValue(directory.resolve("comparisons.json").toFile(), comparisons);
        mapper.writeValue(directory.resolve("differences.json").toFile(), differences());
        StringBuilder eventCsv = new StringBuilder("\ufefftime,storeId,kind,sourceId,sourceNo,memberId,metrics\n");
        for (Event e : events.stream().sorted(Comparator.comparing(Event::time)).toList()) {
            csv(eventCsv, e.time(), e.storeId(), e.kind(), e.sourceId(), e.sourceNo(), e.memberId(), mapper.writeValueAsString(e.metrics()));
        }
        Files.writeString(directory.resolve("expected-events.csv"), eventCsv, StandardCharsets.UTF_8);
        StringBuilder comparisonCsv = new StringBuilder("\ufeffscope,metric,expected,actual,delta,passed\n");
        for (Comparison c : comparisons) csv(comparisonCsv, c.scope(), c.metric(), c.expected(), c.actual(), c.delta(), c.passed());
        Files.writeString(directory.resolve("comparisons.csv"), comparisonCsv, StandardCharsets.UTF_8);
        StringBuilder commissionCsv = new StringBuilder("\ufeffdate,period,storeId,staffId,sourceType,sourceId,sourceNo,direction,faceAmount,commissionAmount,status\n");
        for (CommissionEntry e : commissions) csv(commissionCsv, e.date(), e.period(), e.storeId(), e.staffId(), e.sourceType(), e.sourceId(), e.sourceNo(), e.direction(), e.faceAmount(), e.commissionAmount(), e.status());
        Files.writeString(directory.resolve("expected-commissions.csv"), commissionCsv, StandardCharsets.UTF_8);
    }

    private List<Event> select(LocalDate start, LocalDate end, Long storeId) {
        return events.stream().filter(e -> storeId == null || e.storeId() == storeId)
                .filter(e -> !e.time().toLocalDate().isBefore(start) && !e.time().toLocalDate().isAfter(end)).toList();
    }

    private List<CommissionEntry> selectCommission(String period, Long storeId, Long staffId) {
        return commissions.stream().filter(e -> period == null || period.equals(e.period()))
                .filter(e -> storeId == null || e.storeId() == storeId)
                .filter(e -> staffId == null || Objects.equals(e.staffId(), staffId)).toList();
    }

    private static BigDecimal count(List<Event> selected, String kind) { return BigDecimal.valueOf(selected.stream().filter(e -> kind.equals(e.kind())).count()); }
    private static BigDecimal value(Event event, String metric) { return nz(event.metrics().get(metric)); }
    private static BigDecimal nz(BigDecimal value) { return value == null ? ZERO : value; }
    private static Map<String, BigDecimal> zeros(List<String> keys) {
        Map<String, BigDecimal> values = new LinkedHashMap<>(); keys.forEach(k -> values.put(k, ZERO)); return values;
    }

    /** 只读取 actual 的数字字段作比较，不参与任何预期计算。 */
    private static Map<String, BigDecimal> amountsOf(Object value) {
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        if (value == null) return amounts;
        for (var method : value.getClass().getMethods()) {
            String name = method.getName();
            if (!name.startsWith("get") || name.length() <= 3 || method.getParameterCount() != 0) continue;
            Class<?> type = method.getReturnType();
            if (!Number.class.isAssignableFrom(type)) continue;
            try {
                Number number = (Number) method.invoke(value);
                amounts.put(Character.toLowerCase(name.charAt(3)) + name.substring(4),
                        number == null ? null : number instanceof BigDecimal decimal ? decimal : new BigDecimal(number.toString()));
            } catch (IllegalAccessException | InvocationTargetException e) {
                throw new IllegalStateException("不能读取报表实际字段 " + name, e);
            }
        }
        return amounts;
    }

    private static void csv(StringBuilder target, Object... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) target.append(',');
            String text = values[i] == null ? "" : values[i].toString();
            // 阻止将来修改的场景备注在 Excel 打开时被当成公式执行；数值负号保留。
            if (!(values[i] instanceof Number) && !text.isEmpty() && "=+@".indexOf(text.charAt(0)) >= 0) text = "'" + text;
            target.append('"').append(text.replace("\"", "\"\"")).append('"');
        }
        target.append('\n');
    }
}
