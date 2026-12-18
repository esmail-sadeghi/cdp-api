package com.fwutech.oss.cdpapi.ai.repository;

import com.fwutech.oss.cdpapi.ai.intent.InQueryIntent;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Repository
public class InAnalyticsRepository {

    private final JdbcTemplate jdbcTemplate;

    public InAnalyticsRepository(
            @Qualifier("clickHouseJdbcTemplate") JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public AnalyticsResult calculate(
            InQueryIntent intent,
            List<String> inTrunkNames) {

        List<Object> parameters = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");

        List<String> trunks = inTrunkNames == null
                ? List.of()
                : inTrunkNames.stream()
                .filter(name -> name != null && !name.isBlank())
                .map(name -> name.trim().toLowerCase(Locale.ROOT))
                .distinct()
                .toList();

        // محدودسازی به ترانک‌های فعال گروه IN
        if (trunks.isEmpty()) {
            where.append(" AND 1 = 0");
        } else {
            String placeholders = String.join(
                    ",",
                    java.util.Collections.nCopies(trunks.size(), "?")
            );

            where.append(" AND (lower(in_trunk) IN (")
                    .append(placeholders)
                    .append(") OR lower(out_trunk) IN (")
                    .append(placeholders)
                    .append("))");

            parameters.addAll(trunks);
            parameters.addAll(trunks);
        }

        // فیلتر بازه زمانی؛ تاریخ پایان انحصاری است
        if (intent.from() != null) {
            where.append(" AND call_start_time >= ?");
            parameters.add(intent.from());
        }

        if (intent.to() != null) {
            where.append(" AND call_start_time < ?");
            parameters.add(intent.to());
        }

        // فیلتر ترانک در هر دو ستون
        if (intent.trunk() != null && !intent.trunk().isBlank()) {
            where.append(" AND (lower(in_trunk) = lower(?)")
                    .append(" OR lower(out_trunk) = lower(?))");

            parameters.add(intent.trunk().trim());
            parameters.add(intent.trunk().trim());
        }

        String sql;

        switch (intent.metric()) {

            case CALL_COUNT:
                sql = "SELECT count() AS metric_value "
                        + "FROM cdr" + where;
                break;

            case TOTAL_DURATION_MINUTES:
                sql = "SELECT ifNull(sum(duration), 0) / 60.0 "
                        + "AS metric_value FROM cdr" + where;
                break;

            case CALL_COUNT_ABOVE_DURATION:
                if (intent.minDurationSeconds() == null) {
                    throw new IllegalArgumentException(
                            "Minimum duration is required for this metric"
                    );
                }

                sql = "SELECT countIf(duration > ?) AS metric_value "
                        + "FROM cdr" + where;

                // پارامتر SELECT باید قبل از پارامترهای WHERE قرار بگیرد
                parameters.add(0, intent.minDurationSeconds());
                break;

            default:
                throw new IllegalArgumentException(
                        "Unsupported IN metric: " + intent.metric()
                );
        }

        BigDecimal value = jdbcTemplate.queryForObject(
                sql,
                (rs, rowNum) -> {
                    Object result = rs.getObject("metric_value");

                    if (result == null) {
                        return BigDecimal.ZERO;
                    }

                    return new BigDecimal(result.toString());
                },
                parameters.toArray()
        );

        return new AnalyticsResult(intent.metric(), value);
    }

    // متد قبلی حفظ شده است
    public InSummary summarize(
            List<String> inTrunkNames,
            LocalDateTime from,
            LocalDateTime to,
            String callingNumber,
            String calledNumber,
            String inTrunk,
            String outTrunk) {

        List<Object> parameters = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");

        List<String> trunks = inTrunkNames == null
                ? List.of()
                : inTrunkNames.stream()
                .filter(name -> name != null && !name.isBlank())
                .map(name -> name.trim().toLowerCase(Locale.ROOT))
                .distinct()
                .toList();

        if (trunks.isEmpty()) {
            where.append(" AND 1 = 0");
        } else {
            String placeholders = String.join(
                    ",",
                    java.util.Collections.nCopies(trunks.size(), "?")
            );

            where.append(" AND (lower(in_trunk) IN (")
                    .append(placeholders)
                    .append(") OR lower(out_trunk) IN (")
                    .append(placeholders)
                    .append("))");

            parameters.addAll(trunks);
            parameters.addAll(trunks);
        }

        if (from != null) {
            where.append(" AND call_start_time >= ?");
            parameters.add(from);
        }

        if (to != null) {
            where.append(" AND call_start_time <= ?");
            parameters.add(to);
        }

        if (callingNumber != null && !callingNumber.isBlank()) {
            where.append(" AND calling_number LIKE ?");
            parameters.add("%" + callingNumber.trim() + "%");
        }

        if (calledNumber != null && !calledNumber.isBlank()) {
            where.append(" AND called_number LIKE ?");
            parameters.add("%" + calledNumber.trim() + "%");
        }

        if (inTrunk != null && !inTrunk.isBlank()) {
            where.append(" AND in_trunk = ?");
            parameters.add(inTrunk.trim());
        }

        if (outTrunk != null && !outTrunk.isBlank()) {
            where.append(" AND out_trunk = ?");
            parameters.add(outTrunk.trim());
        }

        String sql = "SELECT count() AS total_calls, "
                + "ifNull(sum(duration), 0) AS total_duration_seconds, "
                + "ifNull(avg(duration), 0) AS average_duration_seconds, "
                + "uniqExact(calling_number) AS unique_callers "
                + "FROM cdr" + where;

        return jdbcTemplate.queryForObject(
                sql,
                (rs, rowNum) -> new InSummary(
                        rs.getLong("total_calls"),
                        rs.getLong("total_duration_seconds"),
                        rs.getDouble("average_duration_seconds"),
                        rs.getLong("unique_callers")
                ),
                parameters.toArray()
        );
    }

    public record AnalyticsResult(
            InQueryIntent.Metric metric,
            BigDecimal value
    ) {}

    public record InSummary(
            long totalCalls,
            long totalDurationSeconds,
            double averageDurationSeconds,
            long uniqueCallers
    ) {}
}
