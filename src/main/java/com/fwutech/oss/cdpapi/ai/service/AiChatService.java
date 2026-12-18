package com.fwutech.oss.cdpapi.ai.service;

import com.fwutech.oss.cdpapi.ai.analytics.InAnalyticsService;
import com.fwutech.oss.cdpapi.ai.context.ConversationContextService;
import com.fwutech.oss.cdpapi.ai.context.ConversationState;
import com.fwutech.oss.cdpapi.ai.context.ConversationStateService;
import com.fwutech.oss.cdpapi.ai.dto.AiChatRequest;
import com.fwutech.oss.cdpapi.ai.dto.AiChatResponse;
import com.fwutech.oss.cdpapi.ai.intent.InQueryIntent;
import com.fwutech.oss.cdpapi.ai.intent.IntentExtractor;
import com.fwutech.oss.cdpapi.ai.llm.OllamaClient;
import com.fwutech.oss.cdpapi.ai.model.AiMessage;
import com.fwutech.oss.cdpapi.ai.repository.InAnalyticsRepository.AnalyticsResult;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class AiChatService {

    private static final String GENERAL_SYSTEM_PROMPT = """
            تو دستیار هوشمند و تخصصی سامانه CDP هستی.
            زبان اصلی پاسخ فارسی است. طبیعی، دقیق، مؤدب و قابل فهم پاسخ بده.

            دانش تخصصی مخابرات:
            - CDR مخفف Call Detail Record و به معنی رکورد جزئیات تماس یا رخداد ارتباطی است.
            - CDR با Customer Data Repository اشتباه گرفته نشود.
            - CDR می‌تواند شامل شماره مبدأ، شماره مقصد، زمان شروع، زمان پایان،
              مدت ارتباط، نوع سرویس، وضعیت تماس و شناسه‌های شبکه باشد.
            - IN مخفف Intelligent Network و به معنی شبکه هوشمند مخابراتی است.
            - SMS به معنی Short Message Service است.
            - Voice به سرویس ارتباط صوتی و Data به سرویس انتقال داده اشاره دارد.
            - Trunk به مسیر یا گروه ارتباطی بین تجهیزات شبکه اشاره دارد.
            - CDP در این سامانه بستر مدیریت، انتقال، پردازش و تحلیل داده‌های مخابراتی است.

            قواعد پاسخ:
            1. درباره مفاهیم مخابراتی دقیق و آموزشی پاسخ بده.
            2. گفت‌وگوی عمومی را طبیعی پاسخ بده.
            3. درباره معماری CDP فقط بر اساس اطلاعات شناخته‌شده پاسخ بده.
            4. برای آمار واقعی از داده‌های ClickHouse استفاده می‌شود.
            5. هیچ‌گاه SQL، نتیجه آماری یا اطلاعات دیتابیس را حدس نزن.
            6. اگر اطلاعات کافی نداری، صریحاً اعلام کن.
            7. از تکرار بی‌مورد و توضیحات نامرتبط خودداری کن.
            """;

    private final ConversationContextService contextService;
    private final ConversationStateService stateService;
    private final IntentExtractor intentExtractor;
    private final InAnalyticsService analyticsService;
    private final OllamaClient ollamaClient;

    public AiChatService(
            ConversationContextService contextService,
            ConversationStateService stateService,
            IntentExtractor intentExtractor,
            InAnalyticsService analyticsService,
            OllamaClient ollamaClient) {


        this.contextService = contextService;
        this.stateService = stateService;
        this.intentExtractor = intentExtractor;
        this.analyticsService = analyticsService;
        this.ollamaClient = ollamaClient;
    }

    public AiChatResponse chat(AiChatRequest request) {

        String conversationId =
                contextService.getOrCreateConversationId(
                        request.conversationId()
                );

        String message = intentExtractor.normalize(request.message());

        List<AiMessage> history =
                contextService.getHistory(conversationId);

        contextService.addMessage(
                conversationId,
                "user",
                message
        );

        String quickReply = quickReply(message);

        if (quickReply != null) {
            return rememberAndRespond(
                    conversationId,
                    quickReply,
                    "none"
            );
        }

        Optional<ConversationState> existingState =
                stateService.getState(conversationId);

        if (existingState.isPresent()) {
            ConversationState state = existingState.get();

            if (state.status() == ConversationState.Status.WAITING_FOR_PERIOD) {
                return handlePeriodResponse(
                        conversationId,
                        state,
                        message
                );
            }

            if (state.status() == ConversationState.Status.WAITING_FOR_CONFIRMATION) {
                return handleConfirmation(
                        conversationId,
                        state,
                        message
                );
            }
        }

        try {
            InQueryIntent intent = intentExtractor.extract(message);

            if (intent.periods().isEmpty()) {
                ConversationState state = new ConversationState(
                        ConversationState.Status.WAITING_FOR_PERIOD,
                        intent.metric(),
                        List.of(),
                        intent.trunk(),
                        intent.minDurationSeconds(),
                        null
                );

                stateService.save(conversationId, state);

                return rememberAndRespond(
                        conversationId,
                        "برای محاسبه آمار، لطفاً ماه و سال موردنظر را مشخص کنید.",
                        "none"
                );
            }

            ConversationState state = new ConversationState(
                    ConversationState.Status.WAITING_FOR_CONFIRMATION,
                    intent.metric(),
                    intent.periods(),
                    intent.trunk(),
                    intent.minDurationSeconds(),
                    null
            );

            stateService.save(conversationId, state);

            return rememberAndRespond(
                    conversationId,
                    buildConfirmationMessage(intent.periods()),
                    "none"
            );

        } catch (IllegalArgumentException ex) {
            if (intentExtractor.isSupportedQuestion(message)) {
                return rememberAndRespond(
                        conversationId,
                        ex.getMessage(),
                        "none"
                );
            }
        }

        try {
            String answer = ollamaClient.chat(
                    GENERAL_SYSTEM_PROMPT,
                    history,
                    message
            );

            if (answer == null || answer.isBlank()) {
                answer = "متوجه درخواست شما نشدم؛ لطفاً کمی واضح‌تر توضیح دهید.";
            }

            return rememberAndRespond(
                    conversationId,
                    answer.trim(),
                    "ollama"
            );

        } catch (IllegalStateException ex) {
            return rememberAndRespond(
                    conversationId,
                    "در حال حاضر سرویس هوش مصنوعی در دسترس نیست. لطفاً کمی بعد دوباره تلاش کنید.",
                    "none"
            );
        }
    }

    private AiChatResponse handlePeriodResponse(
            String conversationId,
            ConversationState current,
            String message) {

        try {
            List<InQueryIntent.PeriodRange> periods =
                    intentExtractor.extractPeriods(message);

            if (periods.isEmpty()) {
                return rememberAndRespond(
                        conversationId,
                        "لطفاً نام ماه و سال را مشخص کنید؛ مثلاً مهر و آبان ۱۴۰۵.",
                        "none"
                );
            }

            ConversationState updated = new ConversationState(
                    ConversationState.Status.WAITING_FOR_CONFIRMATION,
                    current.metric(),
                    periods,
                    current.trunk(),
                    current.minDurationSeconds(),
                    null
            );

            stateService.save(conversationId, updated);

            return rememberAndRespond(
                    conversationId,
                    buildConfirmationMessage(periods),
                    "none"
            );

        } catch (IllegalArgumentException ex) {
            return rememberAndRespond(
                    conversationId,
                    ex.getMessage(),
                    "none"
            );
        }
    }

    private AiChatResponse handleConfirmation(
            String conversationId,
            ConversationState state,
            String message) {

        String text = message.toLowerCase(Locale.ROOT)
                .replace("‌", " ")
                .replaceAll("[.!،,؟?]+", " ")
                .replaceAll("\\s+", " ")
                .trim();

        if (isNegativeConfirmation(text)) {
            stateService.clear(conversationId);

            return rememberAndRespond(
                    conversationId,
                    "درخواست لغو شد. هر زمان خواستید می‌توانید درخواست جدیدی ثبت کنید.",
                    "none"
            );
        }

        if (isPositiveConfirmation(text)) {
            stateService.updateStatus(
                    conversationId,
                    ConversationState.Status.EXECUTING
            );

            try {
                String answer = executeAnalytics(state);

                stateService.updateStatus(
                        conversationId,
                        ConversationState.Status.COMPLETED
                );

                return rememberAndRespond(
                        conversationId,
                        answer,
                        "clickhouse"
                );

            } catch (RuntimeException ex) {
                stateService.updateStatus(
                        conversationId,
                        ConversationState.Status.WAITING_FOR_CONFIRMATION
                );

                return rememberAndRespond(
                        conversationId,
                        "اجرای گزارش با خطا مواجه شد. لطفاً کمی بعد دوباره تلاش کنید.",
                        "none"
                );
            }
        }

        try {
            List<InQueryIntent.PeriodRange> newPeriods =
                    intentExtractor.extractPeriods(message);

            if (!newPeriods.isEmpty()) {
                ConversationState updated = new ConversationState(
                        ConversationState.Status.WAITING_FOR_CONFIRMATION,
                        state.metric(),
                        newPeriods,
                        state.trunk(),
                        state.minDurationSeconds(),
                        null
                );

                stateService.save(conversationId, updated);

                return rememberAndRespond(
                        conversationId,
                        buildConfirmationMessage(newPeriods),
                        "none"
                );
            }
        } catch (IllegalArgumentException ignored) {
            // پیام ممکن است پاسخ تأیید یا رد نباشد.
        }

        return rememberAndRespond(
                conversationId,
                "آیا بازه‌های زمانی نمایش‌داده‌شده را تأیید می‌کنید؟ لطفاً بله یا خیر پاسخ دهید.",
                "none"
        );
    }

    private String executeAnalytics(ConversationState state) {

        if (state.metric() == null || state.periods().isEmpty()) {
            throw new IllegalStateException(
                    "Analytics request is incomplete."
            );
        }

        BigDecimal total = BigDecimal.ZERO;
        StringBuilder answer = new StringBuilder();

        answer.append("نتیجه تحلیل شبکه IN:\n\n");

        for (InQueryIntent.PeriodRange period : state.periods()) {

            InQueryIntent intent = new InQueryIntent(
                    state.metric(),
                    List.of(period),
                    state.trunk(),
                    state.minDurationSeconds()
            );

            AnalyticsResult result =
                    analyticsService.calculate(intent);

            BigDecimal value = result.value() == null
                    ? BigDecimal.ZERO
                    : result.value();

            total = total.add(value);

            answer.append(period.label())
                    .append(": ")
                    .append(formatMetricValue(state.metric(), value))
                    .append("\n");
        }

        answer.append("\nمجموع کل: ")
                .append(formatMetricValue(state.metric(), total));

        return answer.toString();
    }

    private String formatMetricValue(
            InQueryIntent.Metric metric,
            BigDecimal value) {

        return switch (metric) {
            case CALL_COUNT ->
                    value.toPlainString() + " مکالمه";

            case TOTAL_DURATION_MINUTES ->
                    value.setScale(2, RoundingMode.HALF_UP)
                            .stripTrailingZeros()
                            .toPlainString() + " دقیقه";

            case CALL_COUNT_ABOVE_DURATION ->
                    value.toPlainString() + " مکالمه";
        };
    }

    private String buildConfirmationMessage(
            List<InQueryIntent.PeriodRange> periods) {

        StringBuilder answer = new StringBuilder();

        answer.append("بازه‌های زمانی شناسایی‌شده:\n");

        for (int i = 0; i < periods.size(); i++) {
            answer.append(i + 1)
                    .append(". ")
                    .append(periods.get(i).label())
                    .append("\n");
        }

        answer.append("\nآیا این بازه‌ها را تأیید می‌کنید تا گزارش اجرا شود؟");

        return answer.toString();
    }

    private boolean isPositiveConfirmation(String text) {
        return text.matches(
                "^(بله|بلی|آره|اره|تایید|تأیید|موافقم|درسته|درست است|اجرا کن|انجام بده|بله اجرا کن)$"
        );
    }

    private boolean isNegativeConfirmation(String text) {
        return text.matches(
                "^(نه|خیر|نخیر|لغو|لغو کن|انصراف|نمی خواهم|نمیخوام)$"
        );
    }

    private String quickReply(String message) {

        String text = message.toLowerCase(Locale.ROOT)
                .replace("‌", " ")
                .replaceAll("\\s+", " ")
                .trim();

        if (text.matches(
                "^(سلام|درود|صبح بخیر|عصر بخیر|شب بخیر|سلام وقت بخیر)[!.؟ ]*$"
        )) {
            return "سلام! خوش آمدید. چه کمکی از دستم برمی‌آید؟";
        }

        if (text.matches(
                "^(ممنون|متشکرم|مرسی|سپاس|خیلی ممنون|دستت درد نکنه)[!.؟ ]*$"
        )) {
            return "خواهش می‌کنم، خوشحالم که کمک می‌کنم.";
        }

        if (text.matches(
                "^(خداحافظ|فعلاً|خدانگهدار|روز بخیر)[!.؟ ]*$"
        )) {
            return "خدانگهدار، روز خوبی داشته باشید.";
        }

        return null;
    }

    private AiChatResponse rememberAndRespond(
            String conversationId,
            String answer,
            String source) {

        contextService.addMessage(
                conversationId,
                "assistant",
                answer
        );

        return new AiChatResponse(
                conversationId,
                answer,
                source
        );
    }
}
