package com.skr.erp.backup;

import com.skr.erp.entity.AppSetting;
import com.skr.erp.exception.BusinessException;
import com.skr.erp.repository.AppSettingRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class DatabaseBackupService {

    private static final Logger log = LoggerFactory.getLogger(DatabaseBackupService.class);

    static final String DIRECTORY_KEY = "BACKUP_DIRECTORY";
    private static final String EXTENSION = ".backup";
    private static final int KEEP_LATEST = 30;
    private static final long TIMEOUT_MINUTES = 30;
    private static final Pattern SAFE_NAME = Pattern.compile("[\\w.-]+\\.backup");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private final AppSettingRepository settingRepository;
    private final DataSourceProperties dataSourceProperties;
    private final PgDumpLocator pgDumpLocator;

    // Saved folder, or <home>\Documents\DatabaseBackups when none is chosen yet.
    public Path getDirectory() {
        String saved = settingRepository.findBySettingKey(DIRECTORY_KEY).map(AppSetting::getSettingValue).orElse("");
        return saved.isBlank()
                ? Path.of(System.getProperty("user.home"), "Documents", "DatabaseBackups")
                : Path.of(saved);
    }

    // Saves the backup folder after checking it is an absolute path the app can write to.
    public Path setDirectory(String directory) {
        if (directory == null || directory.isBlank() || !Path.of(directory.trim()).isAbsolute()) {
            throw new BusinessException("Choose a full folder path, e.g. D:\\Backups");
        }
        Path dir = Path.of(directory.trim()).normalize();
        ensureWritable(dir);
        AppSetting setting = settingRepository.findBySettingKey(DIRECTORY_KEY)
                .orElseGet(() -> new AppSetting(DIRECTORY_KEY, ""));
        setting.setSettingValue(dir.toString());
        settingRepository.save(setting);
        return dir;
    }

    // Dumps the whole database into <folder>\<db>_<date-time>.backup, then keeps only the latest 30.
    public synchronized BackupFileResponse createBackup() {
        DatabaseTarget db = DatabaseTarget.from(dataSourceProperties);
        Path dir = getDirectory();
        ensureWritable(dir);
        Path file = dir.resolve(db.database() + "_" + LocalDateTime.now().format(STAMP) + EXTENSION);
        runPgDump(db, file);
        pruneOldBackups();
        log.info("Database backup created: {}", file);
        return toResponse(file);
    }

    public List<BackupFileResponse> listBackups() {
        return backupFiles().map(this::toResponse).toList();
    }

    public boolean hasBackupFor(LocalDate day) {
        return backupFiles().anyMatch(f -> createdAt(f).toLocalDate().equals(day));
    }

    // Resolves a file name inside the backup folder only (no paths, no other extensions).
    public Path resolveFile(String name) {
        if (name == null || !SAFE_NAME.matcher(name).matches()) {
            throw new BusinessException("Invalid backup file name.");
        }
        Path file = getDirectory().resolve(name);
        if (!Files.isRegularFile(file)) {
            throw new BusinessException("Backup file not found.");
        }
        return file;
    }

    public void deleteBackup(String name) {
        try {
            Files.delete(resolveFile(name));
        } catch (IOException e) {
            throw new BusinessException("Could not delete the backup file.");
        }
    }

    // Opens Windows Explorer on this PC with the file selected (to share / copy it anywhere).
    public void showInFolder(String name) {
        Path file = resolveFile(name);
        try {
            new ProcessBuilder("explorer.exe", "/select," + file).start();
        } catch (IOException e) {
            throw new BusinessException("Could not open the folder on this PC.");
        }
    }

    private void runPgDump(DatabaseTarget db, Path file) {
        ProcessBuilder pb = new ProcessBuilder(pgDumpLocator.locate(), "-h", db.host(), "-p", db.port(),
                "-U", db.username(), "-d", db.database(), "-n", "public", "-F", "c", "-f", file.toString());
        pb.environment().put("PGPASSWORD", db.password() == null ? "" : db.password());
        pb.redirectErrorStream(true);
        try {
            Process process = pb.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            boolean finished = process.waitFor(TIMEOUT_MINUTES, TimeUnit.MINUTES);
            if (!finished || process.exitValue() != 0 || Files.size(file) == 0) {
                process.destroyForcibly();
                throw new IOException(output.isBlank() ? "pg_dump did not finish" : output.trim());
            }
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            deleteQuietly(file);
            log.error("Database backup failed", e);
            throw new BusinessException("Backup failed: " + e.getMessage());
        }
    }

    private void pruneOldBackups() {
        List<Path> files = backupFiles().toList();
        files.stream().skip(KEEP_LATEST).forEach(this::deleteQuietly);
    }

    // .backup files in the folder, newest first.
    private Stream<Path> backupFiles() {
        Path dir = getDirectory();
        if (!Files.isDirectory(dir)) return Stream.empty();
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(f -> Files.isRegularFile(f) && f.getFileName().toString().endsWith(EXTENSION))
                    .sorted(Comparator.comparing(this::createdAt).reversed())
                    .toList().stream();
        } catch (IOException e) {
            throw new BusinessException("Could not read the backup folder: " + dir);
        }
    }

    private void ensureWritable(Path dir) {
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new BusinessException("Could not create the folder: " + dir);
        }
        if (!Files.isWritable(dir)) {
            throw new BusinessException("The app cannot write to: " + dir);
        }
    }

    private BackupFileResponse toResponse(Path file) {
        try {
            return new BackupFileResponse(file.getFileName().toString(), Files.size(file), createdAt(file));
        } catch (IOException e) {
            throw new BusinessException("Could not read the backup file.");
        }
    }

    private LocalDateTime createdAt(Path file) {
        try {
            BasicFileAttributes attrs = Files.readAttributes(file, BasicFileAttributes.class);
            return LocalDateTime.ofInstant(attrs.lastModifiedTime().toInstant(), ZoneId.systemDefault());
        } catch (IOException e) {
            return LocalDateTime.MIN;
        }
    }

    private void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("Could not delete {}", file);
        }
    }
}
