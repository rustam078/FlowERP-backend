package com.skr.erp.backup;

import java.util.List;

// One level of the server's folder tree; path null = list of drives.
public record BackupFolderResponse(String path, String parent, List<String> folders) {
}
