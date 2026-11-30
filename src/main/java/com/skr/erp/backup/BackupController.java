package com.skr.erp.backup;

import com.skr.erp.audit.Audit;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

// Admin-only database backups: folder setting, backup now, list, download, delete.
@RestController
@RequestMapping("/api/backups")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class BackupController {

    private final DatabaseBackupService backupService;
    private final BackupFolderBrowser folderBrowser;

    @GetMapping("/directory")
    public Map<String, String> getDirectory() {
        return Map.of("directory", backupService.getDirectory().toString());
    }

    @Audit("Backup folder changed")
    @PutMapping("/directory")
    public Map<String, String> setDirectory(@RequestBody BackupDirectoryRequest request) {
        return Map.of("directory", backupService.setDirectory(request.directory()).toString());
    }

    @GetMapping("/folders")
    public BackupFolderResponse browseFolders(@RequestParam(required = false) String path) {
        return folderBrowser.browse(path);
    }

    @GetMapping
    public List<BackupFileResponse> list() {
        return backupService.listBackups();
    }

    @Audit("Database backup created")
    @PostMapping
    public BackupFileResponse backupNow() {
        return backupService.createBackup();
    }

    @GetMapping("/{name}/download")
    public ResponseEntity<Resource> download(@PathVariable String name) {
        Path file = backupService.resolveFile(name);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.getFileName().toString()).build().toString())
                .body(new FileSystemResource(file));
    }

    @PostMapping("/{name}/show-in-folder")
    public ResponseEntity<Void> showInFolder(@PathVariable String name) {
        backupService.showInFolder(name);
        return ResponseEntity.noContent().build();
    }

    @Audit("Database backup deleted")
    @DeleteMapping("/{name}")
    public ResponseEntity<Void> delete(@PathVariable String name) {
        backupService.deleteBackup(name);
        return ResponseEntity.noContent().build();
    }
}
