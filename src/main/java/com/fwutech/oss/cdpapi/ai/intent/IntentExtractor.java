package com.fwutech.oss.cdpapi.ai.intent;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class IntentExtractor {

    private final JalaliDateConverter dateConverter;

    public IntentExtractor(JalaliDateConverter dateConverter) {
        this.dateConverter = dateConverter;
    }

    private static final Pattern YEAR_PATTERN = Pattern.compile("(14\\d{2})");
    private static final Pattern IN_PATTERN =
            Pattern.compile("(?<![a-z0-9])in(?![a-z0-9])", Pattern.CASE_INSENSITIVE);
    private static final Pattern TRUNK_PATTERN =
            Pattern.compile("ترانک\\s+([^\\s،,.؟]+)");
    private static final Pattern DURATION_PATTERN =
            Pattern.compile("(?:بالای|بیشتر\\s+از)\\s*(\\d+)\\s*دقیقه");

    private static final String[] MONTHS = {
            "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    };
    public String normalize(String message) {
        return message == null ? "" : normalizeDigits(message.trim());
    }

    public boolean isSupportedQuestion(String message) {
        String text = normalize(message).toLowerCase(Locale.ROOT);
        if (!IN_PATTERN.matcher(text).find()) return false;

        boolean hasCallContext = text.contains("مکالمه")
                || text.contains("مکالمات")
                || text.contains("تماس")
                || text.contains("تماس‌ها");
        if (!hasCallContext) return false;

        return text.contains("تعداد") || text.contains("چند")
                || text.contains("مجموع دقایق") || text.contains("مجموع مدت")
                || text.contains("چند دقیقه") || text.contains("بالای")
                || text.contains("بیشتر از");
    }

    public InQueryIntent extract(String message) {
        String text = normalize(message).toLowerCase(Locale.ROOT);
        if (!isSupportedQuestion(text)) {
            throw new IllegalArgumentException(
                    "این سؤال در حوزه تحلیل گزارش‌های شبکه IN نیست یا فعلاً پشتیبانی نمی‌شود.");
        }

        InQueryIntent.Metric metric = detectMetric(text);
        Integer year = extractYear(text);
        List<Integer> months = extractMonths(text);

        if ((year == null) != months.isEmpty()) {
            throw new IllegalArgumentException(
                    "برای فیلتر تاریخ، هم سال و هم حداقل یک ماه را مشخص کنید.");
        }
        LocalDateTime from = null;
        LocalDateTime to = null;
        if (year != null) {
            int firstMonth = months.get(0);
            int lastMonth = months.get(months.size() - 1);
            from = dateConverter.monthRange(year, firstMonth).from();
            to = dateConverter.monthRange(year, lastMonth).to();
        }

        return new InQueryIntent(
                metric,
                from,
                to,
                extractTrunk(text),
                extractDuration(text)
        );
    }
    private InQueryIntent.Metric detectMetric(String text) {
        if (text.contains("بالای") || text.contains("بیشتر از")) {
            return InQueryIntent.Metric.CALL_COUNT_ABOVE_DURATION;
        }
        if (text.contains("مجموع دقایق") || text.contains("مجموع مدت")
                || text.contains("چند دقیقه")) {
            return InQueryIntent.Metric.TOTAL_DURATION_MINUTES;
        }
        if (text.contains("تعداد") || text.contains("چند")) {
            return InQueryIntent.Metric.CALL_COUNT;
        }
        throw new IllegalArgumentException(
                "معیار مشخص نیست؛ تعداد مکالمات یا مجموع دقایق را مشخص کنید.");
    }
    private Integer extractYear(String text) {
        Matcher matcher = YEAR_PATTERN.matcher(text);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : null;
    }

    private List<Integer> extractMonths(String text) {
        List<Integer> found = new ArrayList<>();
        for (int i = 0; i < MONTHS.length; i++) {
            if (text.contains(MONTHS[i])) found.add(i + 1);
        }
        return found;
    }

    private String extractTrunk(String text) {
        Matcher matcher = TRUNK_PATTERN.matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private Integer extractDuration(String text) {
        Matcher matcher = DURATION_PATTERN.matcher(text);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) * 60 : null;
    }

    private String normalizeDigits(String text) {
        StringBuilder result = new StringBuilder();
        for (char ch : text.toCharArray()) {
            if (ch >= '۰' && ch <= '۹') result.append((char) ('0' + ch - '۰'));
            else if (ch >= '٠' && ch <= '٩') result.append((char) ('0' + ch - '٠'));
            else result.append(ch);
        }
        return result.toString();
    }
}
