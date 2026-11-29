package com.fwutech.oss.cdpapi.report.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fwutech.oss.cdpapi.report.dto.CreateReportRequest;
import com.fwutech.oss.cdpapi.report.dto.ReportFilters;
import com.fwutech.oss.cdpapi.report.dto.ReportHistoryResponse;
import com.fwutech.oss.cdpapi.report.dto.ReportJobResponse;
import com.fwutech.oss.cdpapi.report.repository.ReportJobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportJobRepository reportJobRepository;
    private final ObjectMapper objectMapper;

    private static final ZoneId REPORT_TIME_ZONE =
            ZoneId.of("Asia/Tehran");

    private static final DateTimeFormatter FILE_DATE_FORMAT =
            DateTimeFormatter.ofPattern(
                    "yyyyMMdd_HHmmss",
                    Locale.ROOT
            );

    @Transactional
    public ReportJobResponse createReport(CreateReportRequest request) {

        validateRequest(request);

        LocalDateTime createdAt =
                LocalDateTime.now(REPORT_TIME_ZONE);

        String trackingCode = generateTrackingCode();

        // Normalize report type
        String reportType =
                normalizeReportType(request.reportType());

        // Generate file name
        String timestamp = createdAt.format(FILE_DATE_FORMAT);

        String trackingSuffix =
                trackingCode.replaceFirst("^RPT-", "");

        String fileName = String.format(
                Locale.ROOT,
                "RPT_%s_%s-%s.csv",
                reportType,
                timestamp,
                trackingSuffix
        );

        // Build report filters
        ReportFilters filters = new ReportFilters(
                reportType,
                request.from(),
                request.to(),
                request.callingNumber(),
                request.calledNumber(),
                request.inTrunk(),
                request.outTrunk()
        );

        String filtersJson = serializeFilters(filters);

        // Create report job
        reportJobRepository.create(
                trackingCode,
                reportType,
                filtersJson,
                fileName
        );

        return new ReportJobResponse(
                trackingCode,
                reportType,
                "QUEUED",
                0,
                0,
                0,
                fileName,
                null,
                createdAt,
                null,
                null
        );
    }

    @Transactional(readOnly = true)
    public ReportJobResponse getReportStatus(String trackingCode) {

        validateTrackingCode(trackingCode);

        return reportJobRepository
                .findResponseByTrackingCode(trackingCode)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Report job not found"
                ));
    }

    @Transactional(readOnly = true)
    public Path getReportFile(String trackingCode) {

        validateTrackingCode(trackingCode);

        Path filePath = reportJobRepository
                .findReadyFilePath(trackingCode)
                .map(Path::of)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Report is not ready for download"
                ));

        if (!Files.isRegularFile(filePath)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Report file not found"
            );
        }

        return filePath;
    }

    @Transactional(readOnly = true)
    public ReportHistoryResponse getReportHistory(
            int page,
            int size
    ) {

        if (page < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page must be zero or greater"
            );
        }

        if (size < 1 || size > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page size must be between 1 and 100"
            );
        }

        List<ReportJobResponse> reports =
                reportJobRepository.findHistory(page, size);

        long totalElements =
                reportJobRepository.countHistory();

        int totalPages = (int) Math.ceil(
                (double) totalElements / size
        );

        return new ReportHistoryResponse(
                reports,
                totalElements,
                page,
                size,
                totalPages
        );
    }

    private void validateRequest(CreateReportRequest request) {

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Report request cannot be null"
            );
        }

        if (request.reportType() == null ||
                request.reportType().isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Report type is required"
            );
        }

        if (request.from() != null &&
                request.to() != null &&
                request.from().isAfter(request.to())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Start date cannot be after end date"
            );
        }
    }

    private void validateTrackingCode(String trackingCode) {

        if (trackingCode == null || trackingCode.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Tracking code is required"
            );
        }
    }

    private String generateTrackingCode() {

        return "RPT-" +
                UUID.randomUUID()
                        .toString()
                        .replace("-", "")
                        .substring(0, 16)
                        .toUpperCase(Locale.ROOT);
    }

    private String serializeFilters(ReportFilters filters) {

        try {
            return objectMapper.writeValueAsString(filters);

        } catch (JsonProcessingException exception) {

            throw new IllegalStateException(
                    "Could not serialize report filters",
                    exception
            );
        }
    }

    private String normalizeReportType(String reportType) {

        return switch (reportType.trim().toUpperCase(Locale.ROOT)) {

            case "IN" -> "IN";

            case "INTERCITY" -> "INTERCITY";

            case "INTERNATIONAL" -> "INTERNATIONAL";

            case "AVA" -> "AVA";

            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported report type: " + reportType
            );
        };
    }
}
