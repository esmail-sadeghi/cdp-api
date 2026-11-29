package com.fwutech.oss.cdpapi.report.scheduler;

import com.fwutech.oss.cdpapi.report.model.ReportJob;
import com.fwutech.oss.cdpapi.report.repository.ReportJobRepository;
import com.fwutech.oss.cdpapi.report.service.ReportProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ReportWorkerScheduler {

    private final ReportJobRepository reportJobRepository;
    private final ReportProcessor reportProcessor;

    @Value("${cdp.reports.worker.poll-interval-ms:2000}")
    private long pollIntervalMs;

    @Scheduled(fixedDelayString = "${cdp.reports.worker.poll-interval-ms:2000}")
    public void processNextReport() {

        try {
            ReportJob job = reportJobRepository.claimNext()
                    .orElse(null);

            if (job == null) {
                return;
            }

            log.info(
                    "Starting report job. trackingCode={}, reportType={}",
                    job.trackingCode(),
                    job.reportType()
            );

            reportProcessor.process(job);

        } catch (Exception exception) {
            log.error("Error while processing report queue", exception);
        }
    }
}
