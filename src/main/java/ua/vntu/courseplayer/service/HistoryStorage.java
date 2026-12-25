package ua.vntu.courseplayer.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

public class HistoryStorage {

    private final Path logFile = Paths.get("media_history.csv");
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public void appendPlayed(String title, Path path) {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String encodedTitle = encoder.encodeToString(title.getBytes(StandardCharsets.UTF_8));
        String encodedPath = encoder.encodeToString(path.toString().getBytes(StandardCharsets.UTF_8));
        String entry = "v2|" + LocalDateTime.now().format(FMT) + "|" + encodedTitle + "|" + encodedPath + System.lineSeparator();
        try {
            Files.writeString(logFile, entry, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }

    public List<HistoryEntry> readAll() {
        if (!Files.exists(logFile)) return Collections.emptyList();
        try {
            List<String> lines = Files.readAllLines(logFile, StandardCharsets.UTF_8);
            Collections.reverse(lines);
            List<HistoryEntry> entries = new ArrayList<>(lines.size());
            for (String line : lines) {
                String[] fields = line.split("\\|", 4);
                if (fields.length == 4 && "v2".equals(fields[0])) {
                    try {
                        Base64.Decoder decoder = Base64.getUrlDecoder();
                        String title = new String(decoder.decode(fields[2]), StandardCharsets.UTF_8);
                        Path path = Paths.get(new String(decoder.decode(fields[3]), StandardCharsets.UTF_8));
                        entries.add(new HistoryEntry(fields[1] + " - " + title, title, path));
                    } catch (IllegalArgumentException e) {
                        entries.add(new HistoryEntry(line, line, null));
                    }
                } else {
                    int separator = line.indexOf(' ', 17);
                    String title = separator >= 0 && separator + 1 < line.length()
                            ? line.substring(separator + 1) : line;
                    entries.add(new HistoryEntry(line, title, null));
                }
            }
            return entries;
        } catch (IOException e) {
            return Collections.emptyList();
        }
    }

    public void clear() {
        try {
            Files.deleteIfExists(logFile);
        } catch (IOException ignored) {
        }
    }

    public static class HistoryEntry {
        private final String displayText;
        private final String title;
        private final Path path;

        private HistoryEntry(String displayText, String title, Path path) {
            this.displayText = displayText;
            this.title = title;
            this.path = path;
        }

        public String getTitle() {
            return title;
        }

        public Path getPath() {
            return path;
        }

        @Override
        public String toString() {
            return displayText;
        }
    }
}
