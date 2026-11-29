
package com.fwutech.oss.cdpapi.report.repository;

import com.fwutech.oss.cdpapi.dto.CdrResponse;
import com.fwutech.oss.cdpapi.report.dto.ReportFilters;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Repository
public class ClickHouseReportRepository {

    private final JdbcTemplate jdbcTemplate;

    public ClickHouseReportRepository(
            @Qualifier("clickHouseJdbcTemplate")
            JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final String BASE_QUERY = """
            FROM cdr
            WHERE 1 = 1
            """;

    private static final RowMapper<CdrResponse> ROW_MAPPER =
            (rs, rowNum) -> {

                Timestamp callStart = rs.getTimestamp("call_start_time");
                Timestamp callEnd = rs.getTimestamp("call_end_time");
                Timestamp ingestion = rs.getTimestamp("ingestion_time");

                return new CdrResponse(
                        rs.getString("file_id"),
                        rs.getObject("record_id", Long.class),
                        rs.getString("assignment_id"),
                        rs.getString("customer_id"),
                        rs.getString("calling_number"),
                        rs.getString("called_number"),
                        callStart != null ? callStart.toLocalDateTime() : null,
                        callEnd != null ? callEnd.toLocalDateTime() : null,
                        rs.getObject("duration", Long.class),
                        rs.getString("in_trunk"),
                        rs.getString("out_trunk"),
                        ingestion != null ? ingestion.toLocalDateTime() : null
                );
            };

    public long count(
            ReportFilters filters,
            List<String> inTrunkNames) {

        QueryParts query = buildWhereClause(filters, inTrunkNames);

        String sql = """
                SELECT COUNT(*)
                """ + BASE_QUERY + query.whereClause();

        Long result = jdbcTemplate.queryForObject(
                sql,
                Long.class,
                query.parameters().toArray()
        );

        return result != null ? result : 0L;
    }

    public List<CdrResponse> findBatch(
            ReportFilters filters,
            List<String> inTrunkNames,
            int limit,
            long offset) {

        if (limit < 1 || offset < 0) {
            throw new IllegalArgumentException(
                    "Invalid report pagination parameters"
            );
        }

        QueryParts query = buildWhereClause(filters, inTrunkNames);

        String sql = """
                SELECT
                    file_id,
                    record_id,
                    assignment_id,
                    customer_id,
                    calling_number,
                    called_number,
                    call_start_time,
                    call_end_time,
                    duration,
                    in_trunk,
                    out_trunk,
                    ingestion_time
                """ + BASE_QUERY + query.whereClause() + """
                ORDER BY call_start_time, file_id, record_id
                LIMIT ?
                OFFSET ?
                """;

        List<Object> parameters = new ArrayList<>(query.parameters());

        parameters.add(limit);
        parameters.add(offset);

        return jdbcTemplate.query(
                sql,
                ROW_MAPPER,
                parameters.toArray()
        );
    }

    private QueryParts buildWhereClause(
            ReportFilters filters,
            List<String> inTrunkNames) {

        StringBuilder where = new StringBuilder();
        List<Object> parameters = new ArrayList<>();

        if (filters == null) {
            return new QueryParts("", parameters);
        }

        // IN service filter
        if ("IN".equalsIgnoreCase(filters.reportType())) {

            List<String> normalizedTrunks = inTrunkNames == null
                    ? List.of()
                    : inTrunkNames.stream()
                    .filter(this::hasText)
                    .map(name -> name.trim().toLowerCase(Locale.ROOT))
                    .distinct()
                    .toList();

            if (normalizedTrunks.isEmpty()) {
                where.append(" AND 1 = 0");
            } else {
                String placeholders = String.join(
                        ",",
                        java.util.Collections.nCopies(
                                normalizedTrunks.size(), "?"
                        )
                );

                where.append("""
                         AND (
                            lower(in_trunk) IN (
                        """)
                        .append(placeholders)
                        .append("""
                            )
                            OR lower(out_trunk) IN (
                        """)
                        .append(placeholders)
                        .append("""
                            )
                         )
                        """);

                parameters.addAll(normalizedTrunks);
                parameters.addAll(normalizedTrunks);
            }
        }

        if (filters.from() != null) {
            where.append(" AND call_start_time >= ?");
            parameters.add(filters.from());
        }

        if (filters.to() != null) {
            where.append(" AND call_start_time <= ?");
            parameters.add(filters.to());
        }

        if (hasText(filters.callingNumber())) {
            where.append(" AND calling_number LIKE ?");
            parameters.add("%" + filters.callingNumber().trim() + "%");
        }

        if (hasText(filters.calledNumber())) {
            where.append(" AND called_number LIKE ?");
            parameters.add("%" + filters.calledNumber().trim() + "%");
        }

        if (hasText(filters.inTrunk())) {
            where.append(" AND in_trunk = ?");
            parameters.add(filters.inTrunk().trim());
        }

        if (hasText(filters.outTrunk())) {
            where.append(" AND out_trunk = ?");
            parameters.add(filters.outTrunk().trim());
        }

        return new QueryParts(where.toString(), parameters);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private record QueryParts(
            String whereClause,
            List<Object> parameters
    ) {
    }
}
