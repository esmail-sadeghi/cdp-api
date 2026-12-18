package com.fwutech.oss.cdpapi.ai.intent;

import com.ibm.icu.util.PersianCalendar;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Calendar;

@Component
public class JalaliDateConverter {

    private static final ZoneId TEHRAN_ZONE =
            ZoneId.of("Asia/Tehran");

    private static final com.ibm.icu.util.TimeZone TEHRAN_TIME_ZONE =
            com.ibm.icu.util.TimeZone.getTimeZone("Asia/Tehran");

    public DateRange monthRange(int year, int month) {
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException(
                    "Invalid Persian month: " + month
            );
        }

        LocalDateTime from = toGregorian(year, month, 1);

        int nextYear = year;
        int nextMonth = month + 1;

        if (nextMonth > 12) {
            nextMonth = 1;
            nextYear++;
        }

        LocalDateTime to = toGregorian(nextYear, nextMonth, 1);

        return new DateRange(from, to);
    }

    private LocalDateTime toGregorian(int year, int month, int day) {
        PersianCalendar calendar =
                new PersianCalendar(TEHRAN_TIME_ZONE);

        calendar.clear();
        calendar.setLenient(false);
        calendar.set(Calendar.YEAR, year);
        calendar.set(Calendar.MONTH, month - 1);
        calendar.set(Calendar.DAY_OF_MONTH, day);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);

        long timestamp = calendar.getTimeInMillis();

        return LocalDateTime.ofInstant(
                Instant.ofEpochMilli(timestamp),
                TEHRAN_ZONE
        );
    }

    public record DateRange(
            LocalDateTime from,
            LocalDateTime to
    ) {}
}
