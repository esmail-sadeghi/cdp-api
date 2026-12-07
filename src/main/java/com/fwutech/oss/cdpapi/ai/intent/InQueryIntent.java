package com.fwutech.oss.cdpapi.ai.intent;

import java.time.LocalDateTime;

public record InQueryIntent(
        Metric metric,
        LocalDateTime from,
        LocalDateTime to,
        String trunk,
        Integer minDurationSeconds
) {
    public enum Metric {
        CALL_COUNT,
        TOTAL_DURATION_MINUTES,
        CALL_COUNT_ABOVE_DURATION
    }
}
