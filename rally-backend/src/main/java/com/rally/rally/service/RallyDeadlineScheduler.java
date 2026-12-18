package com.rally.rally.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "rally.recruitment.auto-close.enabled", havingValue = "true", matchIfMissing = true)
public class RallyDeadlineScheduler {

    private static final Logger log = LoggerFactory.getLogger(RallyDeadlineScheduler.class);

    private final RallyService rallyService;

    public RallyDeadlineScheduler(RallyService rallyService) {
        this.rallyService = rallyService;
    }

    @Scheduled(fixedDelayString = "${rally.recruitment.deadline-check-interval-ms:60000}")
    public void closeExpiredRecruitments() {
        try {
            int updated = rallyService.closeExpiredRecruitmentDeadlines();
            if (updated > 0) {
                log.debug("Closed recruitment automatically on {} rally(ies) past deadline", updated);
            }
        } catch (Exception ex) {
            log.debug("Recruitment deadline sweep skipped: {}", ex.getMessage());
        }
    }
}
