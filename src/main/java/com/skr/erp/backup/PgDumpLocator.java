package com.skr.erp.backup;

import com.skr.erp.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Optional;

// Finds pg_dump: configured path, then the newest PostgreSQL install, then PATH.
@Component
public class PgDumpLocator {

    private static final String EXE = isWindows() ? "pg_dump.exe" : "pg_dump";

    private final String configuredPath;

    public PgDumpLocator(@Value("${backup.pg-dump-path:}") String configuredPath) {
        this.configuredPath = configuredPath;
    }

    public String locate() {
        if (!configuredPath.isBlank() && Files.isRegularFile(Path.of(configuredPath))) {
            return configuredPath;
        }
        return newestInstalled()
                .or(this::fromPath)
                .orElseThrow(() -> new BusinessException(
                        "pg_dump was not found. Install PostgreSQL or set backup.pg-dump-path."));
    }

    // C:\Program Files\PostgreSQL\<version>\bin\pg_dump.exe, highest version first (must be >= server).
    private Optional<String> newestInstalled() {
        File[] versions = new File(System.getenv().getOrDefault("ProgramFiles", "C:\\Program Files"), "PostgreSQL")
                .listFiles(File::isDirectory);
        if (versions == null) return Optional.empty();
        return Arrays.stream(versions)
                .sorted(Comparator.comparingInt(PgDumpLocator::versionOf).reversed())
                .map(dir -> new File(dir, "bin" + File.separator + EXE))
                .filter(File::isFile)
                .map(File::getAbsolutePath)
                .findFirst();
    }

    private Optional<String> fromPath() {
        return Arrays.stream(System.getenv().getOrDefault("PATH", "").split(File.pathSeparator))
                .map(dir -> new File(dir, EXE))
                .filter(File::isFile)
                .map(File::getAbsolutePath)
                .findFirst();
    }

    private static int versionOf(File dir) {
        try {
            return Integer.parseInt(dir.getName().split("\\.")[0]);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }
}
