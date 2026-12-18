package com.fwutech.oss.cdpapi.ai.intent;

import com.fwutech.oss.cdpapi.ai.intent.InQueryIntent.PeriodRange;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class IntentExtractor {

    private final JalaliDateConverter dateConverter;

    public IntentExtractor(JalaliDateConverter dateConverter) {
        this.dateConverter = dateConverter;
    }

    private static final Pattern YEAR_PATTERN =
            Pattern.compile("(?<!\\d)(14\\d{2})(?!\\d)");

    private static final Pattern IN_PATTERN =
            Pattern.compile(
                    "(?<![a-z0-9])in(?![a-z0-9])",
                    Pattern.CASE_INSENSITIVE
            );

    private static final Pattern TRUNK_PATTERN =
            Pattern.compile("ترانک\\s+([^\\s،,.؟]+)");

    private static final Pattern DURATION_PATTERN =
            Pattern.compile("(?:بالای|بیشتر\\s+از)\\s*(\\d+)\\s*دقیقه");

    private static final String[] MONTHS = {
            "فروردین", "اردیبهشت", "خرداد", "تیر",
            "مرداد", "شهریور", "مهر", "آبان",
            "آذر", "دی", "بهمن", "اسفند"
    };

    public String normalize(String message) {
        return message == null ? "" : normalizeDigits(message.trim());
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

        return text.contains("تعداد")
                || text.contains("چند")
                || text.contains("مجموع دقایق")
                || text.contains("مجموع مدت")
                || text.contains("چند دقیقه")
                || text.contains("بالای")
                || text.contains("بیشتر از");
    }


    public InQueryIntent extract(String message) {
        String text = normalize(message).toLowerCase(Locale.ROOT);

        if (!isSupportedQuestion(text)) {
            throw new IllegalArgumentException(
                    "این سؤال در حوزه تحلیل گزارش‌های شبکه IN نیست یا فعلاً پشتیبانی نمی‌شود."
            );
        }

        InQueryIntent.Metric metric = detectMetric(text);

        return new InQueryIntent(
                metric,
                extractPeriods(text),
                extractTrunk(text),
                extractDuration(text)
        );
    }

    public List<PeriodRange> extractPeriods(String message) {
        String text = normalize(message).toLowerCase(Locale.ROOT);

        List<YearOccurrence> years = extractYears(text);
        List<MonthOccurrence> months = extractMonthOccurrences(text);

        if (years.isEmpty() && months.isEmpty()) {
            return List.of();
        }

        if (years.isEmpty()) {
            throw new IllegalArgumentException(
                    "ماه مشخص شده است، اما سال آن معلوم نیست. لطفاً سال را مشخص کنید."
            );
        }

        if (months.isEmpty()) {
            throw new IllegalArgumentException(
                    "سال مشخص شده است، اما ماه مشخص نیست. لطفاً ماه را مشخص کنید."
            );
        }

        return buildPeriods(years, months);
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
                "معیار مشخص نیست؛ تعداد مکالمات یا مجموع دقایق را مشخص کنید."
        );
    }

    private List<YearOccurrence> extractYears(String text) {
        List<YearOccurrence> result = new ArrayList<>();
        Matcher matcher = YEAR_PATTERN.matcher(text);

        while (matcher.find()) {
            result.add(new YearOccurrence(
                    Integer.parseInt(matcher.group(1)),
                    matcher.start(),
                    matcher.end()
            ));
        }

        return result;
    }

    private List<MonthOccurrence> extractMonthOccurrences(String text) {
        List<MonthOccurrence> result = new ArrayList<>();

        for (int monthIndex = 0; monthIndex < MONTHS.length; monthIndex++) {
            String monthName = MONTHS[monthIndex];
            int searchFrom = 0;

            while (true) {
                int position = text.indexOf(monthName, searchFrom);

                if (position < 0) {
                    break;
                }

                result.add(new MonthOccurrence(
                        monthIndex + 1,
                        monthName,
                        position
                ));

                searchFrom = position + monthName.length();
            }
        }

        result.sort(Comparator.comparingInt(MonthOccurrence::position));
        return result;
    }

    private List<PeriodRange> buildPeriods(
            List<YearOccurrence> years,
            List<MonthOccurrence> months) {

        if (years.isEmpty() || months.isEmpty()) {
            return List.of();
        }

        List<PeriodRange> result = new ArrayList<>();
        Set<String> addedPeriods = new LinkedHashSet<>();

        int previousYearEnd = -1;

        for (int yearIndex = 0; yearIndex < years.size(); yearIndex++) {
            YearOccurrence year = years.get(yearIndex);

            List<MonthOccurrence> assignedMonths = new ArrayList<>();

            for (MonthOccurrence month : months) {
                if (month.position() > previousYearEnd
                        && month.position() < year.start()) {
                    assignedMonths.add(month);
                }
            }

            // ماه‌های بعد از آخرین سال، به همان سال متصل می‌شوند.
            if (yearIndex == years.size() - 1) {
                for (MonthOccurrence month : months) {
                    if (month.position() > year.end()) {
                        assignedMonths.add(month);
                    }
                }
            }

            for (MonthOccurrence month : assignedMonths) {
                String key = year.value() + "-" + month.month();

                if (!addedPeriods.add(key)) {
                    continue;
                }

                JalaliDateConverter.DateRange range =
                        dateConverter.monthRange(year.value(), month.month());

                result.add(new PeriodRange(
                        year.value(),
                        month.month(),
                        month.name() + " " + year.value(),
                        range.from(),
                        range.to()
                ));
            }

            previousYearEnd = year.end();
        }

        if (result.isEmpty()) {
            throw new IllegalArgumentException(
                    "ارتباط ماه‌ها با سال‌ها مشخص نیست. لطفاً ماه و سال را واضح‌تر بنویسید."
            );
        }

        return List.copyOf(result);
    }

    private String extractTrunk(String text) {
        Matcher matcher = TRUNK_PATTERN.matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private Integer extractDuration(String text) {
        Matcher matcher = DURATION_PATTERN.matcher(text);

        if (!matcher.find()) {
            return null;
        }

        try {
            return Math.multiplyExact(
                    Integer.parseInt(matcher.group(1)),
                    60
            );
        } catch (ArithmeticException | NumberFormatException ex) {
            throw new IllegalArgumentException(
                    "مدت مکالمه واردشده معتبر نیست."
            );
        }
    }

    private String normalizeDigits(String text) {
        StringBuilder result = new StringBuilder(text.length());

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

    private record YearOccurrence(
            int value,
            int start,
            int end
    ) {}

    private record MonthOccurrence(
            int month,
            String name,
            int position
    ) {}
}
