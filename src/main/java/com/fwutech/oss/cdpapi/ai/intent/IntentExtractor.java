package com.fwutech.oss.cdpapi.ai.intent;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class IntentExtractor {

    private final JalaliDateConverter dateConverter;

    public IntentExtractor(JalaliDateConverter dateConverter) {
        this.dateConverter = dateConverter;
    }

    private static final Pattern YEAR_PATTERN =
            Pattern.compile("(14\\d{2})");

    private static final Pattern IN_PATTERN =
            Pattern.compile("(?<![a-z0-9])in(?![a-z0-9])",
                    Pattern.CASE_INSENSITIVE);

    private static final Pattern TRUNK_PATTERN =
            Pattern.compile("ترانک\\s+([^\\s،,.؟]+)");

    private static final Pattern DURATION_PATTERN =
            Pattern.compile("(?:بالای|بیشتر\\s+از)\\s*(\\d+)\\s*دقیقه");

    public String normalize(String message) {
        if (message == null) {
            return "";
        }

        return normalizeDigits(message.trim());
    }

    public boolean isSupportedQuestion(String message) {

        String text = normalize(message).toLowerCase(Locale.ROOT);

        if (!IN_PATTERN.matcher(text).find()) {
            return false;
        }

        boolean hasCallContext =
                text.contains("مکالمه")
                        || text.contains("مکالمات")
                        || text.contains("تماس")
                        || text.contains("تماس‌ها");

        if (!hasCallContext) {
            return false;
        }

        boolean isCountQuestion =
                text.contains("تعداد")
                        || text.contains("چند");

        boolean isDurationQuestion =
                text.contains("مجموع دقایق")
                        || text.contains("مجموع مدت")
                        || text.contains("چند دقیقه");

        boolean isThresholdQuestion =
                text.contains("بالای")
                        || text.contains("بیشتر از");

        return isCountQuestion
                || isDurationQuestion
                || isThresholdQuestion;
    }

    public InQueryIntent extract(String message) {

        String text = normalize(message).toLowerCase(Locale.ROOT);

        if (!isSupportedQuestion(text)) {
            throw new IllegalArgumentException(
                    "این سؤال در حوزه تحلیل گزارش‌های شبکه IN نیست یا فعلاً پشتیبانی نمی‌شود."
            );
        }

        InQueryIntent.Metric metric = detectMetric(text);

        Integer year = extractYear(text);
        Integer month = extractMonth(text);

        if ((year == null) != (month == null)) {
            throw new IllegalArgumentException(
                    "برای فیلتر تاریخ، هم سال و هم ماه را مشخص کنید."
            );
        }

        LocalDateTime from = null;
        LocalDateTime to = null;

        if (year != null) {
            JalaliDateConverter.DateRange range =
                    dateConverter.monthRange(year, month);

            from = range.from();
            to = range.to();
        }

        String trunk = extractTrunk(text);
        Integer minDurationSeconds = extractDuration(text);

        return new InQueryIntent(
                metric,
                from,
                to,
                trunk,
                minDurationSeconds
        );
    }

    private InQueryIntent.Metric detectMetric(String text) {

        if (text.contains("بالای") || text.contains("بیشتر از")) {
            return InQueryIntent.Metric.CALL_COUNT_ABOVE_DURATION;
        }

        if (text.contains("مجموع دقایق")
                || text.contains("مجموع مدت")
                || text.contains("چند دقیقه")) {
            return InQueryIntent.Metric.TOTAL_DURATION_MINUTES;
        }

        if (text.contains("تعداد") || text.contains("چند")) {
            return InQueryIntent.Metric.CALL_COUNT;
        }

        throw new IllegalArgumentException(
                "معیار موردنظر مشخص نیست. می‌توانید تعداد مکالمات یا مجموع دقایق را بپرسید."
        );
    }

    private Integer extractYear(String text) {

        Matcher matcher = YEAR_PATTERN.matcher(text);

        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }

        return null;
    }

    private Integer extractMonth(String text) {

        if (text.contains("فروردین")) return 1;
        if (text.contains("اردیبهشت")) return 2;
        if (text.contains("خرداد")) return 3;
        if (text.contains("تیر")) return 4;
        if (text.contains("مرداد")) return 5;
        if (text.contains("شهریور")) return 6;
        if (text.contains("مهر")) return 7;
        if (text.contains("آبان")) return 8;
        if (text.contains("آذر")) return 9;
        if (text.contains("دی")) return 10;
        if (text.contains("بهمن")) return 11;
        if (text.contains("اسفند")) return 12;

        return null;
    }

    private String extractTrunk(String text) {

        Matcher matcher = TRUNK_PATTERN.matcher(text);

        if (matcher.find()) {
            return matcher.group(1).trim();
        }

        return null;
    }

    private Integer extractDuration(String text) {

        Matcher matcher = DURATION_PATTERN.matcher(text);

        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1)) * 60;
        }

        return null;
    }

    private String normalizeDigits(String text) {

        StringBuilder result = new StringBuilder();

        for (char ch : text.toCharArray()) {
            if (ch >= '۰' && ch <= '۹') {
                result.append((char) ('0' + ch - '۰'));
            } else if (ch >= '٠' && ch <= '٩') {
                result.append((char) ('0' + ch - '٠'));
            } else {
                result.append(ch);
            }
        }

        return result.toString();
    }
}
