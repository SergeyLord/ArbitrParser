package dev.sergeylord.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sergeylord.config.AppDefaults;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.function.LongConsumer;

/** GitHub Releases API: latest + скачивание zip. */
public final class GitHubReleaseClient {

    private static final String API_LATEST =
            "https://api.github.com/repos/" + AppDefaults.GITHUB_OWNER + "/"
                    + AppDefaults.GITHUB_REPO + "/releases/latest";

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public GitHubRelease fetchLatest() throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(API_LATEST))
                .timeout(Duration.ofSeconds(30))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", AppDefaults.APP_DIR_NAME + "-Updater")
                .GET()
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            throw new IOException("GitHub API HTTP " + resp.statusCode() + ": " + truncate(resp.body()));
        }
        return parseLatest(resp.body());
    }

    static GitHubRelease parseLatest(String json) throws IOException {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        String tag = text(root, "tag_name");
        String name = text(root, "name");
        if (tag.isBlank()) {
            throw new IOException("В ответе GitHub нет tag_name");
        }
        JsonArray assets = root.has("assets") && root.get("assets").isJsonArray()
                ? root.getAsJsonArray("assets")
                : new JsonArray();
        JsonObject zip = pickZipAsset(assets);
        if (zip == null) {
            throw new IOException("В релизе " + tag + " нет Windows zip (ArbitrParser-*-win-x64.zip)");
        }
        String zipName = text(zip, "name");
        String zipUrl = text(zip, "browser_download_url");
        if (zipUrl.isBlank()) {
            throw new IOException("У ассета " + zipName + " нет browser_download_url");
        }
        return new GitHubRelease(tag, name.isBlank() ? tag : name, zipName, zipUrl);
    }

    static JsonObject pickZipAsset(JsonArray assets) {
        JsonObject fallback = null;
        for (JsonElement el : assets) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject o = el.getAsJsonObject();
            String name = text(o, "name").toLowerCase();
            if (!name.endsWith(".zip")) {
                continue;
            }
            if (name.contains("win") && name.contains("arbitr")) {
                return o;
            }
            if (fallback == null && name.contains("arbitr")) {
                fallback = o;
            }
        }
        return fallback;
    }

    public void download(String url, Path target, LongConsumer bytesProgress)
            throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(10))
                .header("User-Agent", AppDefaults.APP_DIR_NAME + "-Updater")
                .header("Accept", "application/octet-stream")
                .GET()
                .build();
        HttpResponse<InputStream> resp = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (resp.statusCode() != 200) {
            throw new IOException("Скачивание HTTP " + resp.statusCode());
        }
        Files.createDirectories(target.getParent());
        long total = 0;
        try (InputStream in = resp.body();
             var out = Files.newOutputStream(target)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) >= 0) {
                if (n == 0) {
                    continue;
                }
                out.write(buf, 0, n);
                total += n;
                if (bytesProgress != null) {
                    bytesProgress.accept(total);
                }
            }
        }
        // sanity: non-empty
        if (Files.size(target) < 1_000) {
            throw new IOException("Скачанный файл слишком маленький: " + target);
        }
    }

    private static String text(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) {
            return "";
        }
        return o.get(key).getAsString().trim();
    }

    private static String truncate(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() <= 180 ? t : t.substring(0, 180) + "…";
    }
}
