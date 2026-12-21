package com.wangjin.salon.service.service.impl;

import cn.hutool.core.util.IdUtil;
import com.wangjin.common.exception.BizException;
import com.wangjin.common.security.util.SecurityUtils;
import com.wangjin.salon.service.converter.AgendaConverter;
import com.wangjin.salon.service.mapper.*;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.AgendaQuery;
import com.wangjin.salon.service.model.query.RosterQuery;
import com.wangjin.salon.service.model.vo.*;
import com.wangjin.salon.service.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AgendaServiceImpl implements AgendaService {
    private final AgendaMapper mapper;
    private final AgendaConverter converter;
    private final SalonStoreMapper stores;
    private final SalonStorePermissionService permission;
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private Long tenant(Long storeId) {
        var store = stores.selectById(storeId);
        Long t = SecurityUtils.getTenantId();
        if (t == null || SecurityUtils.getUserId() == null || store == null || !t.equals(store.getTenantId())
                || !permission.canAccessStore(storeId) || !Integer.valueOf(1).equals(store.getStatus()))
            throw new BizException("门店不可用或无权限");
        return t;
    }

    @Override
    public RosterVO month(RosterQuery query) {
        Long store = query.getStoreId(), t = tenant(store);
        var first = query.getDate().withDayOfMonth(1);
        return new RosterVO(LocalDate.now(ZONE), mapper.staff(t, store),
                mapper.month(t, store, first, first.plusMonths(1)));
    }

    private record StaffDate(Long id, LocalDate date) {}

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void roster(RosterForm form) {
        Long store = form.storeId(), t = tenant(store);
        var first = form.days().get(0).workDay().withDayOfMonth(1);
        var next = first.plusMonths(1);
        var staff = form.days().stream().map(RosterForm.Day::staffId).distinct().sorted().toList();
        var names = mapper.staff(t, store).stream().collect(Collectors.toMap(AgendaOptionVO::getId, AgendaOptionVO::getName));
        if (!names.keySet().containsAll(staff) || !mapper.lockTeam(t, staff).equals(staff))
            throw new BizException("请选择本店在职员工");
        var occupied = mapper.occupied(t, staff, first, next).stream()
                .collect(Collectors.groupingBy(r -> new StaffDate(r.getStaffId(), r.getWorkDay())));
        var seen = new HashSet<StaffDate>();
        var remove = new ArrayList<Long>();
        var insert = new ArrayList<AgendaEntryVO>();
        var today = LocalDate.now(ZONE);
        for (var day : form.days()) {
            var key = new StaffDate(day.staffId(), day.workDay());
            String label = names.get(day.staffId()) + " " + day.workDay() + " ";
            if (day.workDay().isBefore(today) || day.workDay().isBefore(first) || !day.workDay().isBefore(next)
                    || !seen.add(key)) throw new BizException(label + "不能排过去、跨月或重复的日期");
            var periods = day.periods().stream().sorted(Comparator.comparing(RosterForm.Period::startAt)).toList();
            if ("SHIFT".equals(day.kind()) == periods.isEmpty()) throw new BizException(label + "请核对班次和时间");
            String end = "";
            for (var period : periods) {
                if (period.startAt().compareTo(end) < 0 || period.startAt().compareTo(period.endAt()) >= 0)
                    throw new BizException(label + "工作时段不能重叠，结束须晚于开始");
                end = period.endAt();
            }
            var original = new ArrayList<Long>();
            for (var row : occupied.getOrDefault(key, List.of())) {
                if (!store.equals(row.getStoreId())) {
                    if (!"CLEAR".equals(day.kind()) && (periods.isEmpty() || periods.stream().anyMatch(slot ->
                            slot.startAt().compareTo(row.getEndAt()) < 0 && slot.endAt().compareTo(row.getStartAt()) > 0)))
                        throw new BizException(label + "与其他门店日程冲突");
                } else if ("BOOK".equals(row.getKind())) {
                    if (periods.stream().noneMatch(slot -> slot.startAt().compareTo(row.getStartAt()) <= 0
                            && slot.endAt().compareTo(row.getEndAt()) >= 0))
                        throw new BizException(label + row.getStartAt() + "–" + row.getEndAt() + " 已有预约或接待，请先调整");
                } else original.add(row.getId());
            }
            if (!original.stream().sorted().toList().equals(day.previous().stream().sorted().toList()))
                throw new BizException(label + "班表已更新，请刷新后重试");
            remove.addAll(original);
            if ("CLEAR".equals(day.kind())) continue;
            // 休息、请假占用整日，沿用日程的半开区间，只有 SHIFT 可提供预约。
            if (periods.isEmpty()) periods = List.of(new RosterForm.Period("00:00", "23:59"));
            for (var period : periods) insert.add(converter.roster(day, period, IdUtil.getSnowflakeNextId()));
        }
        for (int start = 0; start < remove.size(); start += 500) {
            var batch = remove.subList(start, Math.min(start + 500, remove.size()));
            if (mapper.retire(t, store, batch) != batch.size()) throw new BizException("班表已变更，请刷新");
        }
        for (int start = 0; start < insert.size(); start += 200)
            mapper.addRoster(t, store, SecurityUtils.getUserId(), insert.subList(start, Math.min(start + 200, insert.size())));
    }

    private int duration(List<AgendaOptionVO> services, Long id) {
        return services.stream().filter(x -> x.getId().equals(id)).findFirst()
                .orElseThrow(() -> new BizException("请选择已设置服务时长的有效项目")).getDuration();
    }

    private static int minutes(String time) {
        return LocalTime.parse(time).toSecondOfDay()/60;
    }

    private static String clock(int minutes) {
        return LocalTime.ofSecondOfDay(minutes*60L).toString();
    }

    @Override
    public AgendaVO day(AgendaQuery q) {
        Long store = q.getStoreId(), t = tenant(store);
        var result = new AgendaVO();
        result.setEntries(mapper.day(t,store,q.getWorkDay()));
        result.setServices(mapper.services(t));
        result.setStaff(mapper.staff(t,store));
        var slots = new LinkedHashMap<Long,List<String>>();
        result.setSlots(slots);
        result.setReception(List.of());
        if (q.getServiceId()!=null) {
            int length = bookingLength(t, store, q, result);
            result.setDuration(length);
            var now = LocalDateTime.now(ZONE);
            if (q.getWorkDay().equals(now.toLocalDate()) && q.getExcludeId() == null
                    && SecurityUtils.getPermissions().contains("biz:agenda:book")) {
                result.setReception(recommend(result, now.toLocalTime(), length));
            }
            for (var shift : result.getEntries()) {
                if (!"SHIFT".equals(shift.getKind())) continue;
                var available = slots.computeIfAbsent(shift.getStaffId(), k -> new ArrayList<>());
                for (int start=minutes(shift.getStartAt()); start+length<=minutes(shift.getEndAt()); start+=15) {
                    int at = start;
                    if (q.getWorkDay().atTime(LocalTime.ofSecondOfDay(start*60L)).isBefore(now)) continue;
                    if (result.getEntries().stream().noneMatch(r -> "BOOK".equals(r.getKind())
                            && !"CANCELLED".equals(r.getState()) && !r.getId().equals(q.getExcludeId())
                            && r.getStaffId().equals(shift.getStaffId())
                            && minutes(r.getStartAt())<at+length && minutes(r.getEndAt())>at)) available.add(clock(start));
                }
            }
        }
        if (SecurityUtils.getPermissions().contains("biz:agenda:book")) result.setNotices(mapper.notices(t,store));
        else {
            result.setNotices(List.of());
            result.getEntries().forEach(r -> {r.setPhone(null); r.setGuest(null); r.setCancelReason(null);});
        }
        return result;
    }

    private int bookingLength(Long tenant, Long store, AgendaQuery query, AgendaVO result) {
        if (query.getExcludeId() == null) return duration(result.getServices(), query.getServiceId());
        var old = mapper.entry(tenant, store, query.getExcludeId());
        if (!SecurityUtils.getPermissions().contains("biz:agenda:book") || old == null || old.isWalkIn()
                || !"BOOK".equals(old.getKind()) || !"ACTIVE".equals(old.getState())
                || !query.getServiceId().equals(old.getServiceId())) throw new BizException("请选择可调整的预约");
        return minutes(old.getEndAt()) - minutes(old.getStartAt());
    }

    static List<ReceptionVO> recommend(AgendaVO day, LocalTime now, int duration) {
        int start = now.toSecondOfDay() / 60;
        int end = start + duration;
        var schedules = day.getEntries().stream().collect(Collectors.groupingBy(AgendaEntryVO::getStaffId));
        var candidates = new ArrayList<ReceptionVO>();
        for (var staff : day.getStaff()) {
            boolean onShift = false, busy = false;
            int count = 0;
            String last = null;
            for (var entry : schedules.getOrDefault(staff.getId(), List.of())) {
                int from = minutes(entry.getStartAt()), until = minutes(entry.getEndAt());
                if ("SHIFT".equals(entry.getKind())) {
                    if ("ACTIVE".equals(entry.getState()) && from <= start && until >= end) onShift = true;
                    continue;
                }
                if ("CANCELLED".equals(entry.getState())) continue;
                if (from < end && until > start) busy = true;
                if (from <= start && (entry.isWalkIn() || "DONE".equals(entry.getState()))) {
                    count++;
                    if (last == null || last.compareTo(entry.getStartAt()) < 0) last = entry.getStartAt();
                }
            }
            if (onShift && !busy) {
                candidates.add(new ReceptionVO(staff.getId(), staff.getName(), count, last, clock(start), clock(end)));
            }
        }
        candidates.sort(Comparator.comparingInt(ReceptionVO::count)
                .thenComparing(ReceptionVO::lastStart, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(ReceptionVO::staffId));
        return candidates;
    }

    private void lock(Long t, Long staff) {
        if (mapper.lockStaff(t,staff)==null) throw new BizException("员工不存在");
    }

    private void validate(Long t, Long store, AgendaEntryVO row, Integer reservedMinutes) {
        if (mapper.staff(t,store).stream().noneMatch(x -> x.getId().equals(row.getStaffId())))
            throw new BizException("请选择本店在职员工");
        int start = minutes(row.getStartAt());
        if (row.getWorkDay().isBefore(LocalDate.now(ZONE))) throw new BizException("不能登记过去的日程");
        if ("BOOK".equals(row.getKind())) {
            int end = start + (reservedMinutes == null ? duration(mapper.services(t), row.getServiceId()) : reservedMinutes);
            if ((!row.isWalkIn() && row.getWorkDay().atTime(LocalTime.parse(row.getStartAt())).isBefore(LocalDateTime.now(ZONE)))
                    || mapper.day(t,store,row.getWorkDay()).stream().noneMatch(r -> "SHIFT".equals(r.getKind())
                    && r.getStaffId().equals(row.getStaffId()) && minutes(r.getStartAt())<=start && minutes(r.getEndAt())>=end
                    && (row.isWalkIn() || (start-minutes(r.getStartAt()))%15==0)))
                throw new BizException("请在员工可约时段内预约");
            row.setEndAt(clock(end));
        }
        if (minutes(row.getEndAt())<=start) throw new BizException("结束时间须晚于开始时间");
        if (mapper.conflicts(t,row)>0) throw new BizException("该时段已有日程，请刷新后重选");
    }

    private void insert(Long store, AgendaEntryVO row) {
        Long t=tenant(store);
        lock(t,row.getStaffId());
        if (row.isWalkIn()) {
            var now = LocalDateTime.now(ZONE);
            row.setWorkDay(now.toLocalDate());
            row.setStartAt(clock(now.toLocalTime().toSecondOfDay() / 60));
        }
        row.setId(IdUtil.getSnowflakeNextId());
        validate(t,store,row,null);
        mapper.insert(t,store,row,SecurityUtils.getUserId());
    }

    @Override @Transactional(rollbackFor=Exception.class)
    public void shift(ShiftForm form) {
        insert(form.getStoreId(),converter.shift(form));
    }

    @Override @Transactional(rollbackFor=Exception.class)
    public void book(BookingForm form) {
        insert(form.getStoreId(),converter.booking(form));
    }

    @Override @Transactional(rollbackFor=Exception.class)
    public void walkIn(WalkInForm form) {
        insert(form.getStoreId(), converter.walkIn(form));
    }

    @Override @Transactional(rollbackFor=Exception.class)
    public void change(Long store, Long id, AgendaChangeForm form, String action) {
        Long t=tenant(store);
        var row=mapper.entry(t,store,id);
        if (row==null || !row.getVersion().equals(form.getVersion()) || !"ACTIVE".equals(row.getState()))
            throw new BizException("日程已变更，请刷新");
        lock(t,row.getStaffId());
        String original=row.getWorkDay()+" "+row.getStartAt();
        if ("SHIFT".equals(row.getKind())) {
            if (!"REMOVE".equals(action) || mapper.conflicts(t,row)>0) throw new BizException("请先处理班次内的预约");
            if (row.getWorkDay().isBefore(LocalDate.now(ZONE))) throw new BizException("不能移除过去的班次");
            row.setState("REMOVED");
        } else if (!"BOOK".equals(row.getKind())) {
            throw new BizException("请前往员工排班修改值班状态");
        } else if ("MOVE".equals(action) && !row.isWalkIn()) {
            if (form.getWorkDay()==null || form.getStartAt()==null || original.equals(form.getWorkDay()+" "+form.getStartAt()))
                throw new BizException("请选择新的预约时间");
            int reservedMinutes = minutes(row.getEndAt()) - minutes(row.getStartAt());
            row.setWorkDay(form.getWorkDay());
            row.setStartAt(form.getStartAt());
            validate(t,store,row,reservedMinutes);
            row.setMessage(original+" 改至 "+row.getWorkDay()+" "+row.getStartAt()+"–"+row.getEndAt());
        } else if ("CANCEL".equals(action)) {
            row.setState("CANCELLED");
            row.setCancelReason(form.getReason());
            if (!row.isWalkIn()) row.setMessage(original+" 已取消");
        } else if ("DONE".equals(action) && !row.getWorkDay().atTime(LocalTime.parse(row.getStartAt())).isAfter(LocalDateTime.now(ZONE))) {
            row.setState("DONE");
        } else throw new BizException("日程不支持该操作或尚未到预约时间");
        if (mapper.change(t,row)!=1) throw new BizException("日程已变更，请刷新");
        if (row.getMessage()!=null) {
            row.setMessage(row.getMessage()+" · "+form.getReason());
            mapper.notifyChange(t,store,row,SecurityUtils.getUserId(),IdUtil.getSnowflakeNextId());
        }
    }

    @Override
    public void contacted(Long store, Long id) {
        if (mapper.contacted(tenant(store),store,id,SecurityUtils.getUserId())!=1)
            throw new BizException("通知已处理或不存在");
    }
}
