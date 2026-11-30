package com.skr.erp.backup;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.LocalDate;

// Makes one automatic backup per day: checks every hour (and shortly after start) whether today's exists.
@Configuration
@EnableScheduling
@RequiredArgsConstructor
public class DailyBackupJob {

    private static final Logger log = LoggerFactory.getLogger(DailyBackupJob.class);

    private final DatabaseBackupService backupService;

    @Scheduled(initialDelayString = "${backup.daily.initial-delay-ms:120000}", fixedDelayString = "${backup.daily.interval-ms:3600000}")
    public void backupOncePerDay() {
        try {
            if (!backupService.hasBackupFor(LocalDate.now())) {
                backupService.createBackup();
            }
        } catch (RuntimeException e) {
            log.warn("Daily database backup skipped: {}", e.getMessage());
        }
    }
}
