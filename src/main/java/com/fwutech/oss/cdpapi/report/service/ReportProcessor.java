package com.fwutech.oss.cdpapi.report.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fwutech.oss.cdpapi.dto.CdrResponse;
import com.fwutech.oss.cdpapi.model.TrunkEntity;
import com.fwutech.oss.cdpapi.report.dto.ReportFilters;
import com.fwutech.oss.cdpapi.report.model.ReportJob;
import com.fwutech.oss.cdpapi.report.repository.ClickHouseReportRepository;
import com.fwutech.oss.cdpapi.report.repository.ReportJobRepository;
import com.fwutech.oss.cdpapi.report.service.ReportFileService.CsvReportWriter;
import com.fwutech.oss.cdpapi.service.TrunkService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@Service
public class ReportProcessor {

    private static final Logger log =
            LoggerFactory.getLogger(ReportProcessor.class);

    private final ReportJobRepository jobRepository;
    private final ClickHouseReportRepository cdrRepository;
    private final ReportFileService fileService;
    private final ObjectMapper objectMapper;
    private final TrunkService trunkService;

    private final int batchSize;

    public ReportProcessor(
            ReportJobRepository jobRepository,
            ClickHouseReportRepository cdrRepository,
            ReportFileService fileService,
            ObjectMapper objectMapper,
            TrunkService trunkService,
            @Value("${cdp.reports.worker.batch-size:2000}")
            int batchSize) {

        this.jobRepository = jobRepository;
        this.cdrRepository = cdrRepository;
        this.fileService = fileService;
        this.objectMapper = objectMapper;
        this.trunkService = trunkService;
        this.batchSize = batchSize;
    }

    public void process(ReportJob job) {

        Path generatedFile = null;

        try {
            log.info(
                    "Starting report processing. trackingCode={}",
                    job.trackingCode()
            );

            ReportFilters filters = objectMapper.readValue(
                    job.filters(),
                    ReportFilters.class
            );

            // Load active IN trunks from PostgreSQL
            List<String> inTrunkNames = List.of();

            if (filters != null
                    && "IN".equalsIgnoreCase(filters.reportType())) {

                inTrunkNames = trunkService
                        .findActiveByGroupType("IN")
                        .stream()
                        .map(TrunkEntity::getTrunkName)
                        .filter(name -> name != null && !name.isBlank())
                        .map(String::trim)
                        .distinct()
                        .toList();

                log.info(
                        "Loaded {} active IN trunks from PostgreSQL",
                        inTrunkNames.size()
                );
            }

            long totalRows = cdrRepository.count(
                    filters,
                    inTrunkNames
            );

            log.info(
                    "Report contains {} records. trackingCode={}",
                    totalRows,
                    job.trackingCode()
            );

            try (CsvReportWriter writer =
                         fileService.createWriter(job.fileName())) {

                generatedFile = writer.getFilePath();

                writer.writeHeader();

                long processedRows = 0;
                long offset = 0;

                while (offset < totalRows) {

                    List<CdrResponse> rows =
                            cdrRepository.findBatch(
                                    filters,
                                    inTrunkNames,
                                    batchSize,
                                    offset
                            );

                    if (rows.isEmpty()) {
                        break;
                    }

                    writer.writeRows(rows);

                    processedRows += rows.size();
                    offset += rows.size();

                    jobRepository.updateProgress(
                            job.id(),
                            totalRows,
                            processedRows
                    );

                    log.debug(
                            "Report progress: {}/{} - {}",
                            processedRows,
                            totalRows,
                            job.trackingCode()
                    );

                    if (rows.size() < batchSize) {
                        break;
                    }
                }

                if (processedRows != totalRows) {
                    throw new IllegalStateException(
                            "Report row count mismatch. Expected: "
                                    + totalRows
                                    + ", Processed: "
                                    + processedRows
                    );
                }

                jobRepository.markReady(
                        job.id(),
                        processedRows,
                        generatedFile.toString()
                );
            }

            log.info(
                    "Report completed successfully. trackingCode={}",
                    job.trackingCode()
            );

        } catch (Exception exception) {

            log.error(
                    "Report processing failed. trackingCode={}",
                    job.trackingCode(),
                    exception
            );

            if (generatedFile != null) {
                try {
                    Files.deleteIfExists(generatedFile);
                } catch (IOException cleanupException) {
                    log.warn(
                            "Could not delete incomplete report file: {}",
                            generatedFile,
                            cleanupException
                    );
                }
            }

            try {
                jobRepository.markFailed(
                        job.id(),
                        safeErrorMessage(exception)
                );
            } catch (Exception updateException) {
                log.error(
                        "Could not update failed report status. trackingCode={}",
                        job.trackingCode(),
                        updateException
                );
            }
        }
    }

    private String safeErrorMessage(Exception exception) {

        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            message = exception.getClass().getSimpleName();
        }

        return message.length() > 2000
                ? message.substring(0, 2000)
                : message;
    }
}
