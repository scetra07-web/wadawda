package de.carve;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Song loading (local .lrc files or lrclib.net) and playback clock. */
final class Lyrics {
    record Line(long time, String text) {}
    record Result(String title, String lrc) {}

    static final Path FOLDER = FabricLoader.getInstance().getConfigDir().resolve("snowvisuals").resolve("lyrics");
    private static final Pattern STAMP = Pattern.compile("\\[(\\d+):(\\d+(?:[.:]\\d+)?)]");
    private static final Pattern OFFSET = Pattern.compile("\\[offset:\\s*([+-]?\\d+)]");

    static List<Line> lines = List.of();
    static String title = "";
    static boolean playing;
    private static long startedAt, pausedAt;

    static List<Result> results = List.of();
    static String status = "";

    static long position() { return playing ? System.currentTimeMillis() - startedAt : pausedAt; }

    static void toggle() {
        if (lines.isEmpty()) return;
        if (playing) pausedAt = position();
        else startedAt = System.currentTimeMillis() - pausedAt;
        playing = !playing;
    }

    static void restart() {
        if (lines.isEmpty()) return;
        pausedAt = 0;
        startedAt = System.currentTimeMillis();
        playing = true;
    }

    /** Positive values make the lyrics run ahead. */
    static void nudge(long millis) {
        startedAt -= millis;
        pausedAt = Math.max(0, pausedAt + millis);
    }

    static List<Line> parse(String lrc) {
        List<Line> out = new ArrayList<>();
        long offset = 0;
        Matcher o = OFFSET.matcher(lrc);
        if (o.find()) offset = Long.parseLong(o.group(1));
        for (String raw : lrc.split("\\R")) {
            Matcher m = STAMP.matcher(raw);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                double seconds = Double.parseDouble(m.group(2).replace(':', '.'));
                times.add(Long.parseLong(m.group(1)) * 60000 + Math.round(seconds * 1000));
                end = m.end();
            }
            String text = raw.substring(end).replaceAll("<[\\d:.]+>", "").trim();
            for (long t : times) out.add(new Line(Math.max(0, t - offset), text));
        }
        out.sort(Comparator.comparingLong(Line::time));
        return out;
    }

    /** Loads a song and leaves it paused at the start. */
    static void load(String name, String lrc) {
        List<Line> parsed = parse(lrc);
        if (parsed.isEmpty()) {
            status = "Keine Zeitstempel in der Datei";
            return;
        }
        lines = parsed;
        title = name;
        playing = false;
        pausedAt = 0;
        status = "Geladen - Play drücken, wenn der Song startet";
    }

    static List<Path> saved() {
        try {
            Files.createDirectories(FOLDER);
            try (var files = Files.list(FOLDER)) {
                return files.filter(p -> p.toString().toLowerCase().endsWith(".lrc")).sorted().toList();
            }
        } catch (IOException e) {
            return List.of();
        }
    }

    static void loadFile(Path file) {
        try {
            load(file.getFileName().toString().replaceAll("(?i)\\.lrc$", ""), Files.readString(file));
        } catch (IOException e) {
            status = "Datei nicht lesbar (UTF-8?)";
        }
    }

    static void choose(Result result) {
        load(result.title(), result.lrc());
        try {
            Files.createDirectories(FOLDER);
            String safe = result.title().replaceAll("[^\\p{L}\\p{N} ._-]", "").trim();
            if (safe.length() > 80) safe = safe.substring(0, 80);
            Files.writeString(FOLDER.resolve((safe.isEmpty() ? "song" : safe) + ".lrc"), result.lrc());
        } catch (IOException e) {
            System.err.println("Snow Visuals: " + e.getMessage());
        }
    }

    /** Searches lrclib.net in the background. Only the search text is sent. */
    static void search(String query) {
        if (query.isBlank()) return;
        status = "Suche...";
        results = List.of();
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://lrclib.net/api/search?q="
                        + URLEncoder.encode(query, StandardCharsets.UTF_8)))
                .header("User-Agent", "SnowVisuals/1.1")
                .timeout(Duration.ofSeconds(15))
                .build();
        HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .whenComplete((response, error) -> {
                    List<Result> found = new ArrayList<>();
                    String message;
                    try {
                        if (error != null || response.statusCode() != 200) throw new IOException("request failed");
                        for (JsonElement element : JsonParser.parseString(response.body()).getAsJsonArray()) {
                            var o = element.getAsJsonObject();
                            var synced = o.get("syncedLyrics");
                            if (synced == null || synced.isJsonNull()) continue;
                            int seconds = o.get("duration").getAsInt();
                            found.add(new Result(o.get("artistName").getAsString() + " - " + o.get("trackName").getAsString()
                                    + String.format(" (%d.%02d)", seconds / 60, seconds % 60), synced.getAsString()));
                            if (found.size() == 6) break;
                        }
                        message = found.isEmpty() ? "Nichts mit Zeitstempeln gefunden" : "Song anklicken";
                    } catch (Exception e) {
                        message = "Suche fehlgeschlagen";
                    }
                    String text = message;
                    Minecraft.getInstance().execute(() -> {
                        results = found;
                        status = text;
                    });
                });
    }
}
