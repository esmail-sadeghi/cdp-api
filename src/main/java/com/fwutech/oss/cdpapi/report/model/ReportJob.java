package com.fwutech.oss.cdpapi.report.model;

public record ReportJob(
        Long id,
        String trackingCode,
        String reportType,
        String filters,
        String fileName
) {
}
