package com.wangjin.salon.service.service;

import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.AgendaQuery;
import com.wangjin.salon.service.model.vo.AgendaVO;

public interface AgendaService {
    AgendaVO day(AgendaQuery query);
    void shift(ShiftForm form);
    void book(BookingForm form);
    void walkIn(WalkInForm form);
    void change(Long store, Long id, AgendaChangeForm form, String action);
    void contacted(Long store, Long id);
}
