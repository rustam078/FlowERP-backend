package com.skr.erp.backup;

import java.time.LocalDateTime;

public record BackupFileResponse(String name, long sizeBytes, LocalDateTime createdAt) {
}
