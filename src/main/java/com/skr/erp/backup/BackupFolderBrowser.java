package com.skr.erp.backup;

import com.skr.erp.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

// Lists drives and sub-folders of the PC running the app, so the backup folder can be picked by clicking.
@Component
public class BackupFolderBrowser {

    public BackupFolderResponse browse(String path) {
        if (path == null || path.isBlank()) {
            List<String> drives = Arrays.stream(File.listRoots()).map(File::getAbsolutePath).toList();
            return new BackupFolderResponse(null, null, drives);
        }
        Path dir = Path.of(path).normalize();
        if (!dir.isAbsolute() || !Files.isDirectory(dir)) {
            throw new BusinessException("Folder not found: " + path);
        }
        Path parent = dir.getParent();
        return new BackupFolderResponse(dir.toString(), parent == null ? "" : parent.toString(), subFolders(dir));
    }

    private List<String> subFolders(Path dir) {
        try (Stream<Path> children = Files.list(dir)) {
            return children.filter(p -> Files.isDirectory(p) && isVisible(p))
                    .map(p -> p.getFileName().toString())
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        } catch (IOException e) {
            throw new BusinessException("Cannot open folder: " + dir);
        }
    }

    // Skips hidden/system folders such as $Recycle.Bin.
    private boolean isVisible(Path p) {
        try {
            String name = p.getFileName().toString();
            return !Files.isHidden(p) && !name.startsWith("$") && !name.startsWith(".");
        } catch (IOException e) {
            return false;
        }
    }
}
