package com.rally.meeting.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "rally.livekit.auto-close.enabled", havingValue = "true", matchIfMissing = true)
public class MeetingAutoCloseScheduler {

    private static final Logger log = LoggerFactory.getLogger(MeetingAutoCloseScheduler.class);

    private final LiveKitConfigProperties liveKitConfig;
    private final MeetingService meetingService;

    public MeetingAutoCloseScheduler(LiveKitConfigProperties liveKitConfig, MeetingService meetingService) {
        this.liveKitConfig = liveKitConfig;
        this.meetingService = meetingService;
    }

    @Scheduled(fixedDelayString = "${rally.livekit.empty-check-interval-ms:10000}")
    public void closeEmptyMeetings() {
        if (!liveKitConfig.isConfigured()) {
            return;
        }
        for (UUID meetingId : meetingService.findActiveMeetingIds()) {
            try {
                meetingService.reconcileMeetingPresence(meetingId);
            } catch (Exception ex) {
                log.debug("Empty-meeting reconciliation skipped for {}: {}", meetingId, ex.getMessage());
            }
        }
    }
}
