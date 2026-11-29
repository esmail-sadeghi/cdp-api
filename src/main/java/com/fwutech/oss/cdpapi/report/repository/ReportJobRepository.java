package com.fwutech.oss.cdpapi.report.repository;

import com.fwutech.oss.cdpapi.report.dto.ReportJobResponse;
import com.fwutech.oss.cdpapi.report.model.ReportJob;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public class ReportJobRepository {

    private final JdbcTemplate jdbcTemplate;

    public ReportJobRepository(
            @Qualifier("postgresJdbcTemplate")
            JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void create(
            String trackingCode,
            String reportType,
            String filtersJson,
            String fileName) {

        String sql = """
                INSERT INTO cdp_app.report_job (
                    tracking_code,
                    report_type,
                    status,
                    filters,
                    progress,
                    total_rows,
                    processed_rows,
                    file_name,
                    created_at,
                    updated_at
                )
                VALUES (
                    ?, ?, 'QUEUED', CAST(? AS jsonb),
                    0, 0, 0, ?, NOW(), NOW()
                )
                """;

        jdbcTemplate.update(
                sql,
                trackingCode,
                reportType,
                filtersJson,
                fileName
        );
    }

    /**
     * Atomically claims one queued job.
     * SKIP LOCKED prevents multiple workers from claiming
     * the same job.
     */
    public Optional<ReportJob> claimNext() {

        String sql = """
                WITH next_job AS (
                    SELECT id
                    FROM cdp_app.report_job
                    WHERE status = 'QUEUED'
                    ORDER BY created_at, id
                    FOR UPDATE SKIP LOCKED
                    LIMIT 1
                )
                UPDATE cdp_app.report_job job
                SET status = 'PROCESSING',
                    progress = 0,
                    processed_rows = 0,
                    started_at = NOW(),
                    updated_at = NOW()
                FROM next_job
                WHERE job.id = next_job.id
                RETURNING
                    job.id,
                    job.tracking_code,
                    job.report_type,
                    job.filters::text AS filters,
                    job.file_name
                """;

        return jdbcTemplate.query(
                sql,
                rs -> {
                    if (!rs.next()) {
                        return Optional.empty();
                    }

                    return Optional.of(
                            new ReportJob(
                                    rs.getLong("id"),
                                    rs.getString("tracking_code"),
                                    rs.getString("report_type"),
                                    rs.getString("filters"),
                                    rs.getString("file_name")
                            )
                    );
                }
        );
    }

    public void updateProgress(
            Long id,
            long totalRows,
            long processedRows) {

        int progress = totalRows == 0
                ? 0
                : (int) Math.min(
                99,
                (processedRows * 100) / totalRows
        );

        String sql = """
                UPDATE cdp_app.report_job
                SET total_rows = ?,
                    processed_rows = ?,
                    progress = ?,
                    updated_at = NOW()
                WHERE id = ?
                  AND status = 'PROCESSING'
                """;

        jdbcTemplate.update(
                sql,
                totalRows,
                processedRows,
                progress,
                id
        );
    }

    public void markReady(
            Long id,
            long totalRows,
            String filePath) {

        String sql = """
            UPDATE cdp_app.report_job
            SET status = 'READY',
                progress = 100,
                total_rows = ?,
                processed_rows = ?,
                file_path = ?,
                completed_at = NOW(),
                updated_at = NOW(),
                error_message = NULL
            WHERE id = ?
              AND status = 'PROCESSING'
            """;

        jdbcTemplate.update(
                sql,
                totalRows,
                totalRows,
                filePath,
                id
        );
    }

    public void markFailed(Long id, String errorMessage) {

        String sql = """
                UPDATE cdp_app.report_job
                SET status = 'FAILED',
                    error_message = ?,
                    completed_at = NOW(),
                    updated_at = NOW()
                WHERE id = ?
                """;

        jdbcTemplate.update(
                sql,
                errorMessage,
                id
        );
    }

    public Optional<ReportJobResponse> findResponseByTrackingCode(
            String trackingCode) {

        String sql = """
        SELECT tracking_code,
               report_type,
               status,
               progress,
               total_rows,
               processed_rows,
               file_name,
               error_message,
               created_at,
               started_at,
               completed_at
        FROM cdp_app.report_job
        WHERE tracking_code = ?
        """;

        return jdbcTemplate.query(sql, (rs, rowNum) ->
                        new ReportJobResponse(
                                rs.getString("tracking_code"),
                                rs.getString("report_type"),
                                rs.getString("status"),
                                rs.getInt("progress"),
                                rs.getLong("total_rows"),
                                rs.getLong("processed_rows"),
                                rs.getString("file_name"),
                                rs.getString("error_message"),
                                toLocalDateTime(rs.getTimestamp("created_at")),
                                toLocalDateTime(rs.getTimestamp("started_at")),
                                toLocalDateTime(rs.getTimestamp("completed_at"))
                        ),
                trackingCode
        ).stream().findFirst();
    }

    public Optional<String> findReadyFilePath(String trackingCode) {

        String sql = """
        SELECT file_path
        FROM cdp_app.report_job
        WHERE tracking_code = ?
          AND status = 'READY'
          AND file_path IS NOT NULL
        """;

        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> rs.getString("file_path"),
                trackingCode
        ).stream().findFirst();
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null
                ? null
                : timestamp.toLocalDateTime();
    }


    public java.util.List<ReportJobResponse> findHistory(int page, int size) {

        int offset = page * size;

        String sql = """
            SELECT tracking_code,
                   report_type,
                   status,
                   progress,
                   total_rows,
                   processed_rows,
                   file_name,
                   error_message,
                   created_at,
                   started_at,
                   completed_at
            FROM cdp_app.report_job
            ORDER BY created_at DESC, id DESC
            LIMIT ? OFFSET ?
            """;

        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new ReportJobResponse(
                        rs.getString("tracking_code"),
                        rs.getString("report_type"),
                        rs.getString("status"),
                        rs.getInt("progress"),
                        rs.getLong("total_rows"),
                        rs.getLong("processed_rows"),
                        rs.getString("file_name"),
                        rs.getString("error_message"),
                        toLocalDateTime(rs.getTimestamp("created_at")),
                        toLocalDateTime(rs.getTimestamp("started_at")),
                        toLocalDateTime(rs.getTimestamp("completed_at"))
                ),
                size,
                offset
        );
    }

    public long countHistory() {

        String sql = """
            SELECT COUNT(*)
            FROM cdp_app.report_job
            """;

        Long count = jdbcTemplate.queryForObject(sql, Long.class);

        return count != null ? count : 0L;
    }

}
