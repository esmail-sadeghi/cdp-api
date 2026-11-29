package com.fwutech.oss.cdpapi.report.service;

import com.fwutech.oss.cdpapi.dto.CdrResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

@Service
public class ReportFileService {

    private final Path storagePath;

    public ReportFileService(
            @Value("${cdp.reports.storage-path:./data/reports}")
            String storagePath) {

        this.storagePath = Path.of(storagePath)
                .toAbsolutePath()
                .normalize();
    }

    /**
     * Creates a CSV file and returns a writer
     * for incremental batch writing.
     */
    public CsvReportWriter createWriter(String fileName)
            throws IOException {

        Files.createDirectories(storagePath);

        Path filePath = resolveSafePath(fileName);

        BufferedWriter writer = Files.newBufferedWriter(
                filePath,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
        );

        try {
            return new CsvReportWriter(writer, filePath);
        } catch (IOException exception) {
            writer.close();
            throw exception;
        }
    }

    /**
     * Returns a validated report file path.
     */
    public Path getFilePath(String fileName) {

        return resolveSafePath(fileName);
    }

    /**
     * Prevents path traversal and access outside
     * the configured report storage directory.
     */
    private Path resolveSafePath(String fileName) {

        if (fileName == null || fileName.isBlank()) {
            throw new IllegalArgumentException(
                    "Report file name cannot be empty"
            );
        }

        Path filePath = storagePath.resolve(fileName)
                .normalize();

        if (!filePath.startsWith(storagePath)
                || filePath.equals(storagePath)) {

            throw new IllegalArgumentException(
                    "Invalid report file name"
            );
        }

        return filePath;
    }

    public class CsvReportWriter implements AutoCloseable {

        private final BufferedWriter writer;
        private final Path filePath;

        private boolean headerWritten = false;

        private CsvReportWriter(
                BufferedWriter writer,
                Path filePath) throws IOException {

            this.writer = writer;
            this.filePath = filePath;

            // UTF-8 BOM for Persian text compatibility in Excel.
            writer.write('\uFEFF');
        }

        /**
         * Writes CSV header only once.
         */
        public void writeHeader() throws IOException {

            if (headerWritten) {
                return;
            }

            String[] headers = {
                    "File ID",
                    "Record ID",
                    "Assignment ID",
                    "Customer ID",
                    "Calling Number",
                    "Called Number",
                    "Call Start Time",
                    "Call End Time",
                    "Duration",
                    "Input Trunk",
                    "Output Trunk",
                    "Ingestion Time"
            };

            writeValues(headers);

            headerWritten = true;
        }

        /**
         * Writes a batch of CDR records.
         */
        public void writeRows(List<CdrResponse> rows)
                throws IOException {

            if (rows == null || rows.isEmpty()) {
                return;
            }

            if (!headerWritten) {
                writeHeader();
            }

            for (CdrResponse row : rows) {

                if (row == null) {
                    continue;
                }

                Object[] values = {
                        row.fileId(),
                        row.recordId(),
                        row.assignmentId(),
                        row.customerId(),
                        row.callingNumber(),
                        row.calledNumber(),
                        row.callStartTime(),
                        row.callEndTime(),
                        row.duration(),
                        row.inTrunk(),
                        row.outTrunk(),
                        row.ingestionTime()
                };

                writeValues(values);
            }

            writer.flush();
        }

        /**
         * Writes one CSV row with proper separators.
         */
        private void writeValues(Object[] values)
                throws IOException {

            for (int i = 0; i < values.length; i++) {

                if (i > 0) {
                    writer.write(',');
                }

                String text = values[i] == null
                        ? ""
                        : values[i].toString();

                writer.write(escapeCsv(text));
            }

            writer.newLine();
        }

        /**
         * Escapes CSV values according to CSV rules.
         */
        private String escapeCsv(String value) {

            boolean needsQuotes =
                    value.contains(",")
                            || value.contains("\"")
                            || value.contains("\n")
                            || value.contains("\r");

            String escaped = value.replace("\"", "\"\"");

            return needsQuotes
                    ? "\"" + escaped + "\""
                    : escaped;
        }

        public Path getFilePath() {
            return filePath;
        }

        @Override
        public void close() throws IOException {
            writer.close();
        }
    }
}
