package com.fwutech.oss.cdpapi.report.controller;

import com.fwutech.oss.cdpapi.report.dto.CreateReportRequest;
import com.fwutech.oss.cdpapi.report.dto.ReportJobResponse;
import com.fwutech.oss.cdpapi.report.service.ReportService;
import com.fwutech.oss.cdpapi.report.dto.ReportHistoryResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    /**
     * Create a new asynchronous report job.
     */
    @PostMapping
    public ResponseEntity<ReportJobResponse> createReport(
            @Valid @RequestBody CreateReportRequest request) {

        ReportJobResponse response =
                reportService.createReport(request);

        return ResponseEntity.accepted().body(response);
    }

    /**
     * Get report job status and progress.
     */
    @GetMapping("/{trackingCode}")
    public ResponseEntity<ReportJobResponse> getReportStatus(
            @PathVariable String trackingCode) {

        return ResponseEntity.ok(
                reportService.getReportStatus(trackingCode)
        );
    }

    /**
     * Download report CSV file.
     */
    @GetMapping("/{trackingCode}/download")
    public ResponseEntity<InputStreamResource> downloadReport(
            @PathVariable String trackingCode) throws IOException {

        Path filePath = reportService.getReportFile(trackingCode);

        InputStreamResource resource =
                new InputStreamResource(Files.newInputStream(filePath));

        String fileName = filePath.getFileName().toString();

        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv"))
                .contentLength(Files.size(filePath))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(fileName)
                                .build()
                                .toString()
                )
                .body(resource);
    }

    @GetMapping
    public ResponseEntity<ReportHistoryResponse> getReportHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        return ResponseEntity.ok(
                reportService.getReportHistory(page, size)
        );
    }

}
