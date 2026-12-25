package ua.vntu.courseplayer.service;

import ua.vntu.courseplayer.model.MediaTrack;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

public class DeviceMediaScanner {

    private static final Set<String> AUDIO_EXT = Set.of("mp3", "wav", "aac", "m4a");
    private static final Set<String> VIDEO_EXT = Set.of("mp4", "m4v", "flv");

    public List<MediaTrack> scanDeviceDefaultFolders() {
        String home = System.getProperty("user.home");
        List<Path> roots = List.of(
                Paths.get(home, "Music"),
                Paths.get(home, "Downloads"),
                Paths.get(home, "Desktop"),
                Paths.get(home, "Videos"),
                Paths.get(home, "Documents")
        );
        return scanFolders(roots);
    }

    public List<MediaTrack> scanFolders(List<Path> roots) {
        Map<Path, MediaTrack> unique = new LinkedHashMap<>();

        for (Path root : roots) {
            if (root == null || !Files.exists(root) || !Files.isDirectory(root)) {
                continue;
            }
            try {
                Files.walkFileTree(root, EnumSet.of(FileVisitOption.FOLLOW_LINKS), 5, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        if (!attrs.isRegularFile()) return FileVisitResult.CONTINUE;
                        String name = file.getFileName().toString();
                        int dot = name.lastIndexOf('.');
                        if (dot <= 0) return FileVisitResult.CONTINUE;

                        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
                        boolean isVideo = VIDEO_EXT.contains(ext);
                        if (AUDIO_EXT.contains(ext) || isVideo) {
                            String title = name.substring(0, dot);
                            String category = detectCategory(file, isVideo);
                            unique.putIfAbsent(file.toAbsolutePath().normalize(),
                                    new MediaTrack(title, category, ext, file, attrs.size(), isVideo));
                        }
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException exc) {
                        return FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException ignored) {
            }
        }

        List<MediaTrack> result = new ArrayList<>(unique.values());
        result.sort(Comparator.comparing(MediaTrack::getTitle, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private String detectCategory(Path file, boolean isVideo) {
        if (isVideo) return "Відео";
        String lowerPath = file.toString().toLowerCase(Locale.ROOT);
        if (lowerPath.contains("rock")) return "Rock";
        if (lowerPath.contains("jazz")) return "Jazz";
        if (lowerPath.contains("electronic") || lowerPath.contains("edm")) return "Electronic";
        if (lowerPath.contains("classical")) return "Classical";
        if (lowerPath.contains("podcast")) return "Podcasts";
        return "Аудіо / Загальне";
    }

}
