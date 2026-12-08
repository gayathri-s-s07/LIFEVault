package com.lifevault.jobs;

import com.lifevault.service.VaultNotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ExpiryReminderJob {

    private static final Logger logger = LoggerFactory.getLogger(ExpiryReminderJob.class);

    private final VaultNotificationService notificationService;

    public ExpiryReminderJob(VaultNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 5_000)
    public void createDueNotifications() {
        int created = notificationService.createDueExpiryNotifications();
        if (created > 0) {
            logger.info("Created {} document expiry notifications", created);
        }
    }
}
