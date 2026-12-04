package com.wangjin.salon.service;

import org.mockito.MockedStatic;
import org.mockito.Mockito;
import java.time.*;
import java.util.function.Supplier;

/** 仅在专用造数进程当前线程控制业务时间，不修改系统时钟或生产代码。 */
final class SimulationTime {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    static <T> T at(LocalDateTime time, Supplier<T> action) {
        LocalDate date = time.toLocalDate();
        Instant instant = time.atZone(ZONE).toInstant();
        try (MockedStatic<LocalDateTime> times = Mockito.mockStatic(LocalDateTime.class, Mockito.CALLS_REAL_METHODS);
             MockedStatic<LocalDate> dates = Mockito.mockStatic(LocalDate.class, Mockito.CALLS_REAL_METHODS);
             MockedStatic<Instant> instants = Mockito.mockStatic(Instant.class, Mockito.CALLS_REAL_METHODS)) {
            times.when(LocalDateTime::now).thenReturn(time);
            times.when(() -> LocalDateTime.now(ZONE)).thenReturn(time);
            dates.when(LocalDate::now).thenReturn(date);
            dates.when(() -> LocalDate.now(ZONE)).thenReturn(date);
            instants.when(Instant::now).thenReturn(instant);
            return action.get();
        }
    }
    static void run(LocalDateTime time, Runnable action) { at(time, () -> { action.run(); return null; }); }
}
