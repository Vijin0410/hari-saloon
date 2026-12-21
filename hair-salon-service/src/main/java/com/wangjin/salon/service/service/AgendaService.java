package com.wangjin.salon.service.service;

import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.AgendaQuery;
import com.wangjin.salon.service.model.query.RosterQuery;
import com.wangjin.salon.service.model.vo.AgendaVO;
import com.wangjin.salon.service.model.vo.RosterVO;

public interface AgendaService {
    RosterVO month(RosterQuery query);
    void roster(RosterForm form);
    AgendaVO day(AgendaQuery query);
    void shift(ShiftForm form);
    void book(BookingForm form);
    void walkIn(WalkInForm form);
    void change(Long store, Long id, AgendaChangeForm form, String action);
    void contacted(Long store, Long id);
}
