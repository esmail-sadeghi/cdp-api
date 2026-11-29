package com.fwutech.oss.cdpapi.report.dto;

import java.time.LocalDateTime;

public record ReportFilters(
        String reportType,
        LocalDateTime from,
        LocalDateTime to,
        String callingNumber,
        String calledNumber,
        String inTrunk,
        String outTrunk
) {
}
