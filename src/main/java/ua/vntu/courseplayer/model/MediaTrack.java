package ua.vntu.courseplayer.model;

import java.nio.file.Path;

public class MediaTrack {
    private final String title;
    private final String category;
    private final String format;
    private final Path path;
    private final long sizeBytes;
    private final boolean video;

    public MediaTrack(String title, String category, String format, Path path, long sizeBytes, boolean video) {
        this.title = title;
        this.category = category;
        this.format = format;
        this.path = path;
        this.sizeBytes = sizeBytes;
        this.video = video;
    }

    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public String getFormat() { return format; }
    public Path getPath() { return path; }
    public long getSizeBytes() { return sizeBytes; }
    public boolean isVideo() { return video; }

    public String getFormattedSize() {
        double mb = sizeBytes / (1024.0 * 1024.0);
        return String.format("%.1f МБ", mb);
    }

    @Override
    public String toString() {
        String icon = video ? "🎬" : "🎵";
        return icon + " " + title + "  [" + format.toUpperCase() + ", " + getFormattedSize() + "]";
    }
}
