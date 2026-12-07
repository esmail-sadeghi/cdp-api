package com.fwutech.oss.cdpapi.ai.analytics;

import com.fwutech.oss.cdpapi.ai.intent.InQueryIntent;
import com.fwutech.oss.cdpapi.ai.repository.InAnalyticsRepository;
import com.fwutech.oss.cdpapi.service.TrunkService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class InAnalyticsService {

    private final InAnalyticsRepository analyticsRepository;
    private final TrunkService trunkService;

    public InAnalyticsService(
            InAnalyticsRepository analyticsRepository,
            TrunkService trunkService) {
        this.analyticsRepository = analyticsRepository;
        this.trunkService = trunkService;
    }

    public InAnalyticsRepository.AnalyticsResult calculate(
            InQueryIntent intent) {

        List<String> activeInTrunks =
                trunkService.findActiveByGroupType("IN")
                        .stream()
                        .map(trunk -> trunk.getTrunkName())
                        .filter(name -> name != null && !name.isBlank())
                        .map(String::trim)
                        .distinct()
                        .toList();

        return analyticsRepository.calculate(intent, activeInTrunks);
    }

    // حفظ قابلیت قبلی
    public InAnalyticsRepository.InSummary summarize(
            java.time.LocalDateTime from,
            java.time.LocalDateTime to,
            String callingNumber,
            String calledNumber,
            String inTrunk,
            String outTrunk) {

        List<String> activeInTrunks =
                trunkService.findActiveByGroupType("IN")
                        .stream()
                        .map(trunk -> trunk.getTrunkName())
                        .filter(name -> name != null && !name.isBlank())
                        .map(String::trim)
                        .distinct()
                        .toList();

        return analyticsRepository.summarize(
                activeInTrunks,
                from,
                to,
                callingNumber,
                calledNumber,
                inTrunk,
                outTrunk
        );
    }
}
