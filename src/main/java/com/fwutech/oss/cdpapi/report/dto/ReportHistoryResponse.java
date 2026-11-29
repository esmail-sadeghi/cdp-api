package com.fwutech.oss.cdpapi.report.dto;

import java.util.List;

public record ReportHistoryResponse(
        List<ReportJobResponse> reports,
        long totalElements,
        int page,
        int size,
        int totalPages
) {
}
