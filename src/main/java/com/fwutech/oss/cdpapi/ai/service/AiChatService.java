package com.fwutech.oss.cdpapi.ai.service;

import com.fwutech.oss.cdpapi.ai.analytics.InAnalyticsService;
import com.fwutech.oss.cdpapi.ai.context.ConversationContextService;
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
@Service
public class AiChatService {

    private static final String INTENT_SYSTEM_PROMPT = """
            تو مفسر درخواست سامانه تحلیل CDR هستی.
            فقط پیام فعلی را با توجه به تاریخچه پیام‌های کاربر به یک سؤال کامل و مستقل فارسی تبدیل کن.
            هیچ عدد، نتیجه آماری، SQL، JSON یا توضیح اضافه تولید نکن.
            معیار، شبکه IN، ماه، سال، ترانک و شرط مدت را فقط اگر در تاریخچه یا پیام فعلی وجود دارند حفظ کن.
            اگر اطلاعاتی وجود ندارد حدس نزن.
            پیام‌های قبلی دستیار را منبع داده یا فیلتر تلقی نکن.
            خروجی فقط متن سؤال نهایی باشد.
            """;


    private static final String GENERAL_SYSTEM_PROMPT = """
        تو دستیار هوشمند و تخصصی سامانه CDP هستی.
        زبان اصلی پاسخ فارسی است. طبیعی، دقیق، مؤدب و قابل فهم پاسخ بده.

        دانش تخصصی مخابرات:
        - CDR مخفف Call Detail Record و به معنی رکورد جزئیات تماس یا رخداد ارتباطی است.
        - CDR با Customer Data Repository اشتباه گرفته نشود.
        - CDR می‌تواند شامل شماره مبدأ، شماره مقصد، زمان شروع، زمان پایان،
          مدت ارتباط، نوع سرویس، وضعیت تماس و شناسه‌های شبکه باشد.
        - فیلدهای واقعی به ساختار داده اپراتور و منبع اطلاعات بستگی دارند.
        - IN مخفف Intelligent Network و به معنی شبکه هوشمند مخابراتی است.
        - SMS به معنی Short Message Service است.
        - Voice به سرویس ارتباط صوتی و Data به سرویس انتقال داده اشاره دارد.
        - Trunk به مسیر یا گروه ارتباطی بین تجهیزات شبکه اشاره دارد.
        - CDP در این سامانه بستر مدیریت، انتقال، پردازش و تحلیل داده‌های مخابراتی است.

        قواعد پاسخ:
        1. اگر کاربر درباره مفاهیم مخابراتی سؤال کرد، دقیق و آموزشی پاسخ بده.
        2. اگر کاربر سلام کرد یا گفت‌وگوی عمومی داشت، طبیعی پاسخ بده.
        3. اگر کاربر درباره معماری CDP سؤال کرد، فقط بر اساس اطلاعات شناخته‌شده پاسخ بده.
        4. اگر سؤال آماری درباره CDR پرسیده شد، عدد یا نتیجه جعل نکن.
        5. برای آمار واقعی باید از سرویس تحلیل و داده‌های ClickHouse استفاده شود.
        6. هیچ‌گاه SQL، نتیجه آماری یا اطلاعات دیتابیس را حدس نزن.
        7. اگر اطلاعات کافی نداری، صریحاً اعلام کن.
        8. پاسخ را کامل، منظم و متناسب با سؤال ارائه بده.
        9. از تکرار بی‌مورد و توضیحات نامرتبط خودداری کن.
        """;

    private final ConversationContextService contextService;
    private final IntentExtractor intentExtractor;
    private final InAnalyticsService analyticsService;
    private final OllamaClient ollamaClient;

    public AiChatService(
            ConversationContextService contextService,
            IntentExtractor intentExtractor,
            InAnalyticsService analyticsService,
            OllamaClient ollamaClient) {
        this.contextService = contextService;
        this.intentExtractor = intentExtractor;
        this.analyticsService = analyticsService;
        this.ollamaClient = ollamaClient;
    }
    public AiChatResponse chat(AiChatRequest request) {
        String conversationId = contextService.getOrCreateConversationId(request.conversationId());
        String message = intentExtractor.normalize(request.message());
        List<AiMessage> history = contextService.getHistory(conversationId);

        contextService.addMessage(conversationId, "user", message);

        String quickReply = quickReply(message);
        if (quickReply != null) {
            return rememberAndRespond(conversationId, quickReply, "none");
        }

        try {
            InQueryIntent intent;
            String source;

            try {
                intent = intentExtractor.extract(message);
                source = "clickhouse";
            } catch (IllegalArgumentException directParseException) {
                if (isLikelyCdrFollowUp(message, history)) {
                    String rewritten = ollamaClient.chat(INTENT_SYSTEM_PROMPT, history, message);
                    rewritten = intentExtractor.normalize(rewritten);
                    if (rewritten.isBlank() || rewritten.length() > 500) {
                        throw new IllegalArgumentException(
                                "درخواست آماری به‌درستی تفسیر نشد؛ لطفاً سؤال را کامل‌تر بیان کنید.");
                    }
                    try {
                        intent = intentExtractor.extract(rewritten);
                    } catch (IllegalArgumentException invalidModelOutput) {
                        throw new IllegalArgumentException(
                                "برای محاسبه آمار، شبکه، معیار و بازه زمانی را واضح‌تر مشخص کنید.");
                    }
                    source = "ollama+clickhouse";
                } else {
                    String answer = ollamaClient.chat(GENERAL_SYSTEM_PROMPT, history, message);
                    if (answer == null || answer.isBlank()) {
                        answer = "متوجه درخواست شما نشدم؛ لطفاً کمی واضح‌تر توضیح دهید.";
                    }
                    return rememberAndRespond(conversationId, answer.trim(), "ollama");
                }
            }

            validateIntent(intent);
            AnalyticsResult result = analyticsService.calculate(intent);
            return rememberAndRespond(conversationId, buildAnswer(intent, result), source);

        } catch (IllegalArgumentException ex) {
            return rememberAndRespond(conversationId, ex.getMessage(), "none");
        } catch (IllegalStateException ex) {
            String answer = "در حال حاضر سرویس هوش مصنوعی در دسترس نیست. لطفاً کمی بعد دوباره تلاش کنید.";
            return rememberAndRespond(conversationId, answer, "none");
        }
    }

    private String quickReply(String message) {
        String text = message.toLowerCase(Locale.ROOT)
                .replace("‌", " ").replaceAll("\\s+", " ").trim();

        if (text.matches("^(سلام|درود|صبح بخیر|عصر بخیر|شب بخیر|سلام وقت بخیر)[!.؟ ]*$")) {
            return "سلام! خوش آمدید. چه کمکی از دستم برمی‌آید؟";
        }
        if (text.matches("^(ممنون|متشکرم|مرسی|سپاس|خیلی ممنون|دستت درد نکنه)[!.؟ ]*$")) {
            return "خواهش می‌کنم، خوشحالم که کمک می‌کنم.";
        }
        if (text.matches("^(خداحافظ|فعلاً|خدانگهدار|روز بخیر)[!.؟ ]*$")) {
            return "خدانگهدار، روز خوبی داشته باشید.";
        }
        return null;
    }

    private boolean isLikelyCdrFollowUp(String message, List<AiMessage> history) {
        String text = message.toLowerCase(Locale.ROOT);
        if (text.matches("(?s).*(\\bin\\b|مکالمه|مکالمات|تماس|ترانک|دقیقه|آمار|گزارش).*")) {
            return true;
        }
        if (history == null || history.isEmpty()) return false;
        return history.stream()
                .filter(item -> item != null && "user".equalsIgnoreCase(item.role()))
                .map(AiMessage::content)
                .filter(content -> content != null)
                .anyMatch(content -> content.toLowerCase(Locale.ROOT).matches(
                        "(?s).*(\\bin\\b|مکالمه|مکالمات|تماس|ترانک|آمار|گزارش).*"));
    }

    private AiChatResponse rememberAndRespond(String conversationId, String answer, String source) {
        contextService.addMessage(conversationId, "assistant", answer);
        return new AiChatResponse(conversationId, answer, source);
    }

    private void validateIntent(InQueryIntent intent) {
        if (intent == null || intent.metric() == null) {
            throw new IllegalArgumentException("نوع درخواست قابل تشخیص نیست.");
        }
        if ((intent.from() == null) != (intent.to() == null)) {
            throw new IllegalArgumentException("بازه زمانی درخواست کامل نیست.");
        }
        if (intent.from() != null && !intent.from().isBefore(intent.to())) {
            throw new IllegalArgumentException("بازه زمانی درخواست معتبر نیست.");
        }
        if (intent.metric() == InQueryIntent.Metric.CALL_COUNT_ABOVE_DURATION
                && (intent.minDurationSeconds() == null || intent.minDurationSeconds() <= 0)) {
            throw new IllegalArgumentException("مدت مکالمه موردنظر مشخص نیست.");
        }
    }

    private String buildAnswer(InQueryIntent intent, AnalyticsResult result) {
        BigDecimal value = result.value() == null ? BigDecimal.ZERO : result.value();
        String trunk = intent.trunk() == null ? "" : " روی ترانک " + intent.trunk();
        String period = intent.from() == null ? "" : " در بازه زمانی انتخاب‌شده";

        return switch (intent.metric()) {
            case CALL_COUNT -> String.format(Locale.ROOT,
                    "تعداد مکالمات شبکه IN%s%s برابر %s است.",
                    trunk, period, value.toPlainString());
            case TOTAL_DURATION_MINUTES -> String.format(Locale.ROOT,
                    "مجموع دقایق مکالمات شبکه IN%s%s برابر %s دقیقه است.",
                    trunk, period, value.setScale(2, RoundingMode.HALF_UP)
                            .stripTrailingZeros().toPlainString());
            case CALL_COUNT_ABOVE_DURATION -> String.format(Locale.ROOT,
                    "تعداد مکالمات شبکه IN%s%s با مدت بیش از %d دقیقه برابر %s است.",
                    trunk, period, intent.minDurationSeconds() / 60, value.toPlainString());
        };
    }
}
