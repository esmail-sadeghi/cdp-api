package com.fwutech.oss.cdpapi.report.dto;

import java.time.LocalDateTime;

public record ReportJobResponse(
        String trackingCode,
        String reportType,
        String status,
        int progress,
        long totalRows,
        long processedRows,
        String fileName,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime startedAt,
        LocalDateTime completedAt
) {
}
