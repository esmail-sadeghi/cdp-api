package com.fwutech.oss.cdpapi.ai.intent;

import java.time.LocalDateTime;
import java.util.List;

public record InQueryIntent(
        Metric metric,
        List<PeriodRange> periods,
        String trunk,
        Integer minDurationSeconds
) {

    public InQueryIntent {
        periods = periods == null ? List.of() : List.copyOf(periods);
    }

    /**
     * سازگاری با کدهای قبلی:
     * فقط وقتی دقیقاً یک بازه وجود دارد from و to برمی‌گردند.
     * برای چند بازه مستقل، این دو مقدار null هستند.
     */
    public LocalDateTime from() {
        return periods.size() == 1 ? periods.get(0).from() : null;
    }

    public LocalDateTime to() {
        return periods.size() == 1 ? periods.get(0).to() : null;
    }

    public enum Metric {
        CALL_COUNT,
        TOTAL_DURATION_MINUTES,
        CALL_COUNT_ABOVE_DURATION
    }

    public record PeriodRange(
            int year,
            int month,
            String label,
            LocalDateTime from,
            LocalDateTime to
    ) {
        public PeriodRange {
            if (year < 1300 || year > 1499) {
                throw new IllegalArgumentException("Invalid Persian year: " + year);
            }
            if (month < 1 || month > 12) {
                throw new IllegalArgumentException("Invalid Persian month: " + month);
            }
            if (from == null || to == null || !from.isBefore(to)) {
                throw new IllegalArgumentException("Invalid period range");
            }
        }
    }
}
