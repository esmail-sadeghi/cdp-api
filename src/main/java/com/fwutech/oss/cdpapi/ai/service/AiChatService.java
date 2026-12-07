package com.fwutech.oss.cdpapi.ai.service;

import com.fwutech.oss.cdpapi.ai.analytics.InAnalyticsService;
import com.fwutech.oss.cdpapi.ai.context.ConversationContextService;
import com.fwutech.oss.cdpapi.ai.dto.AiChatRequest;
import com.fwutech.oss.cdpapi.ai.dto.AiChatResponse;
import com.fwutech.oss.cdpapi.ai.intent.InQueryIntent;
import com.fwutech.oss.cdpapi.ai.intent.IntentExtractor;
import com.fwutech.oss.cdpapi.ai.repository.InAnalyticsRepository.AnalyticsResult;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

@Service
public class AiChatService {

    private final ConversationContextService contextService;
    private final IntentExtractor intentExtractor;
    private final InAnalyticsService analyticsService;

    public AiChatService(
            ConversationContextService contextService,
            IntentExtractor intentExtractor,
            InAnalyticsService analyticsService) {
        this.contextService = contextService;
        this.intentExtractor = intentExtractor;
        this.analyticsService = analyticsService;
    }

    public AiChatResponse chat(AiChatRequest request) {

        String conversationId =
                contextService.getOrCreateConversationId(
                        request.conversationId()
                );

        String message = intentExtractor.normalize(request.message());

        contextService.addMessage(conversationId, "user", message);

        String answer;

        try {
            InQueryIntent intent = intentExtractor.extract(message);

            validateIntent(intent);

            AnalyticsResult result = analyticsService.calculate(intent);

            answer = buildAnswer(intent, result);

        } catch (IllegalArgumentException ex) {
            answer = ex.getMessage();
        }

        contextService.addMessage(conversationId, "assistant", answer);

        return new AiChatResponse(
                conversationId,
                answer,
                "clickhouse"
        );
    }

    private void validateIntent(InQueryIntent intent) {

        if (intent == null || intent.metric() == null) {
            throw new IllegalArgumentException(
                    "نوع درخواست قابل تشخیص نیست."
            );
        }

        if ((intent.from() == null) != (intent.to() == null)) {
            throw new IllegalArgumentException(
                    "برای فیلتر تاریخ، نام ماه و سال را کامل مشخص کنید."
            );
        }

        if (intent.metric() ==
                InQueryIntent.Metric.CALL_COUNT_ABOVE_DURATION) {

            if (intent.minDurationSeconds() == null
                    || intent.minDurationSeconds() <= 0) {
                throw new IllegalArgumentException(
                        "مدت مکالمه موردنظر مشخص نیست."
                );
            }
        }
    }

    private String buildAnswer(
            InQueryIntent intent,
            AnalyticsResult result) {

        BigDecimal value = result.value();

        String trunkDescription =
                intent.trunk() == null
                        ? ""
                        : " روی ترانک " + intent.trunk();

        String periodDescription =
                intent.from() == null
                        ? ""
                        : " در بازه زمانی درخواستی";

        switch (intent.metric()) {

            case CALL_COUNT:
                return String.format(
                        Locale.ROOT,
                        "تعداد مکالمات شبکه IN%s%s برابر %s است.",
                        trunkDescription,
                        periodDescription,
                        value.toPlainString()
                );

            case TOTAL_DURATION_MINUTES:
                return String.format(
                        Locale.ROOT,
                        "مجموع دقایق مکالمات شبکه IN%s%s برابر %s دقیقه است.",
                        trunkDescription,
                        periodDescription,
                        value.setScale(2, RoundingMode.HALF_UP)
                                .stripTrailingZeros()
                                .toPlainString()
                );

            case CALL_COUNT_ABOVE_DURATION:
                long minutes = intent.minDurationSeconds() / 60;

                return String.format(
                        Locale.ROOT,
                        "تعداد مکالمات شبکه IN%s%s با مدت بیش از %d دقیقه برابر %s است.",
                        trunkDescription,
                        periodDescription,
                        minutes,
                        value.toPlainString()
                );

            default:
                throw new IllegalArgumentException(
                        "نوع محاسبه پشتیبانی نمی‌شود."
                );
        }
    }
}
