package com.wangjin.salon.service.service.impl;

import com.wangjin.salon.service.model.vo.AgendaEntryVO;
import com.wangjin.salon.service.model.vo.AgendaOptionVO;
import com.wangjin.salon.service.model.vo.AgendaVO;
import com.wangjin.salon.service.model.vo.ReceptionVO;
import org.junit.Test;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ReceptionTest {
    private final AgendaVO day = new AgendaVO();

    public ReceptionTest() {
        day.setEntries(new ArrayList<>());
        day.setStaff(new ArrayList<>());
        for (long id = 1; id <= 4; id++) {
            var staff = new AgendaOptionVO();
            staff.setId(id);
            day.getStaff().add(staff);
            entry(id, "SHIFT", "ACTIVE", "09:00", "15:00");
        }
    }

    private AgendaEntryVO entry(long id, String kind, String state, String start, String end) {
        var row = new AgendaEntryVO();
        row.setStaffId(id);
        row.setKind(kind);
        row.setState(state);
        row.setStartAt(start);
        row.setEndAt(end);
        day.getEntries().add(row);
        return row;
    }

    @Test
    public void prioritizesLeastServedThenEarliestPreviousStart() {
        entry(1, "BOOK", "DONE", "09:00", "09:45");
        entry(1, "BOOK", "DONE", "10:00", "10:45");
        entry(2, "BOOK", "ACTIVE", "10:00", "10:45").setWalkIn(true);
        entry(3, "BOOK", "DONE", "09:00", "09:45");
        entry(4, "BOOK", "CANCELLED", "11:00", "11:45").setWalkIn(true);
        entry(4, "BOOK", "ACTIVE", "11:45", "12:30");
        var result = AgendaServiceImpl.recommend(day, LocalTime.of(11, 0), 45);
        assertEquals(List.of(4L, 3L, 2L, 1L), result.stream().map(ReceptionVO::staffId).toList());
        assertEquals(0, result.get(0).count());
        assertEquals("10:00", result.get(3).lastStart());
    }

    @Test
    public void requiresUninterruptedShiftAndProtectsExistingBookings() {
        entry(1, "BOOK", "ACTIVE", "14:30", "15:00");
        entry(2, "BOOK", "ACTIVE", "14:00", "14:45").setWalkIn(true);
        var result = AgendaServiceImpl.recommend(day, LocalTime.of(14, 15), 45);
        assertEquals(List.of(3L, 4L), result.stream().map(ReceptionVO::staffId).toList());
        assertEquals("15:00", result.get(0).endAt());
        assertTrue(AgendaServiceImpl.recommend(day, LocalTime.of(14, 16), 45).isEmpty());
    }
}
