package com.wangjin.salon.service.converter;

import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.vo.AgendaEntryVO;
import org.mapstruct.*;

@Mapper(componentModel="spring", unmappedTargetPolicy=ReportingPolicy.IGNORE)
public interface AgendaConverter {
    @Mapping(target="startAt", source="period.startAt")
    @Mapping(target="endAt", source="period.endAt")
    AgendaEntryVO roster(RosterForm.Day day, RosterForm.Period period, Long id);

    @Mapping(target="kind",constant="SHIFT")
    AgendaEntryVO shift(ShiftForm form);
    @Mapping(target="kind",constant="BOOK")
    AgendaEntryVO booking(BookingForm form);

    @Mapping(target="kind", constant="BOOK")
    @Mapping(target="walkIn", constant="true")
    @Mapping(target="guest", constant="现场散客")
    AgendaEntryVO walkIn(WalkInForm form);
}
