package ua.vntu.courseplayer.service;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

public class AlbumStorage {

    private final Path storageFile = Paths.get("media_albums.properties");
    private Map<String, AlbumData> albums = new HashMap<>();

    public void load() throws IOException {
        Properties properties = new Properties();
        if (Files.exists(storageFile)) {
            try (Reader reader = Files.newBufferedReader(storageFile, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        }

        Map<String, AlbumData> loaded = new HashMap<>();
        Base64.Decoder decoder = Base64.getUrlDecoder();
        try {
            for (String key : properties.stringPropertyNames()) {
                if (key.startsWith("album.")) {
                    String name = decode(decoder, key.substring("album.".length()));
                    loaded.putIfAbsent(normalize(name), new AlbumData(name, new HashSet<>()));
                }
            }
            for (String key : properties.stringPropertyNames()) {
                if (!key.startsWith("track.")) continue;
                String[] values = key.substring("track.".length()).split("\\.", 2);
                if (values.length != 2) throw new IllegalArgumentException("Invalid album track");
                String albumName = decode(decoder, values[0]);
                String path = decode(decoder, values[1]);
                AlbumData album = loaded.computeIfAbsent(normalize(albumName),
                        ignored -> new AlbumData(albumName, new HashSet<>()));
                album.trackPaths.add(Paths.get(path).toAbsolutePath().normalize());
            }
        } catch (IllegalArgumentException ex) {
            throw new IOException("Не вдалося прочитати список альбомів.", ex);
        }
        albums = loaded;
    }

    public List<String> getAlbumNames() {
        return albums.values().stream()
                .map(album -> album.name)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.toList());
    }

    public Set<Path> getTrackPaths(String albumName) {
        AlbumData album = albums.get(normalize(albumName));
        return album == null ? Set.of() : new HashSet<>(album.trackPaths);
    }

    public void createAlbum(String albumName) throws IOException {
        createAlbum(albumName, List.of());
    }

    public void createAlbum(String albumName, List<Path> trackPaths) throws IOException {
        String name = albumName.trim();
        if (name.isEmpty()) throw new IllegalArgumentException("Вкажіть назву альбому.");
        String key = normalize(name);
        if (albums.containsKey(key)) throw new IllegalArgumentException("Альбом із такою назвою вже існує.");

        Map<String, AlbumData> updated = copyAlbums();
        Set<Path> normalizedPaths = trackPaths.stream()
                .map(path -> path.toAbsolutePath().normalize())
                .collect(Collectors.toSet());
        updated.put(key, new AlbumData(name, normalizedPaths));
        persist(updated);
        albums = updated;
    }

    public void addTracks(String albumName, List<Path> trackPaths) throws IOException {
        Map<String, AlbumData> updated = copyAlbums();
        AlbumData album = updated.get(normalize(albumName));
        if (album == null) throw new IllegalArgumentException("Вибраний альбом більше не існує.");
        for (Path path : trackPaths) {
            album.trackPaths.add(path.toAbsolutePath().normalize());
        }
        persist(updated);
        albums = updated;
    }

    public void removeTracks(String albumName, List<Path> trackPaths) throws IOException {
        Map<String, AlbumData> updated = copyAlbums();
        AlbumData album = updated.get(normalize(albumName));
        if (album == null) throw new IllegalArgumentException("Вибраний альбом більше не існує.");
        for (Path path : trackPaths) {
            album.trackPaths.remove(path.toAbsolutePath().normalize());
        }
        persist(updated);
        albums = updated;
    }

    private Map<String, AlbumData> copyAlbums() {
        Map<String, AlbumData> copy = new HashMap<>();
        for (Map.Entry<String, AlbumData> entry : albums.entrySet()) {
            copy.put(entry.getKey(), new AlbumData(entry.getValue().name,
                    new HashSet<>(entry.getValue().trackPaths)));
        }
        return copy;
    }

    private void persist(Map<String, AlbumData> albumsToSave) throws IOException {
        Properties properties = new Properties();
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        for (AlbumData album : albumsToSave.values()) {
            String encodedName = encode(encoder, album.name);
            properties.setProperty("album." + encodedName, "true");
            for (Path path : album.trackPaths) {
                properties.setProperty("track." + encodedName + "."
                        + encode(encoder, path.toString()), "true");
            }
        }
        try (Writer writer = Files.newBufferedWriter(storageFile, StandardCharsets.UTF_8)) {
            properties.store(writer, "User-created albums");
        }
    }

    private static String normalize(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    private static String encode(Base64.Encoder encoder, String value) {
        return encoder.encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String decode(Base64.Decoder decoder, String value) {
        return new String(decoder.decode(value), StandardCharsets.UTF_8);
    }

    private static class AlbumData {
        private final String name;
        private final Set<Path> trackPaths;

        private AlbumData(String name, Set<Path> trackPaths) {
            this.name = name;
            this.trackPaths = trackPaths;
        }
    }
}
