package dev.packupdates;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PackUpdates {
    public static final String MOD_ID = "packupdates";
    public static final String MOD_VERSION = "1.0.0";
    public static final Logger LOGGER = LoggerFactory.getLogger("Pack Updates");

    private static final int MAX_BODY_BYTES = 8 * 1024 * 1024;
    private static final int BUFFER_BYTES = 16 * 1024;
    private static final int MAX_VERSION_LENGTH = 64;
    private static final int QUEUED_RETRIES = 3;
    private static final long QUEUED_WAIT_MS = 5000;

    private static PackUpdates instance;

    private final PackUpdatesConfig config;
    private volatile Update update;
    private boolean started;
    private boolean announced;

    private PackUpdates() {
        Path gameDirectory = Minecraft.getInstance().gameDirectory.toPath();
        config = PackUpdatesConfig.load(gameDirectory.resolve("config").resolve("packupdates.json"));
    }

    public static PackUpdates get() {
        if (instance == null) {
            instance = new PackUpdates();
        }
        return instance;
    }

    public PackUpdatesConfig config() {
        return config;
    }

    /** Starts the one check of this launch. Later calls do nothing. */
    public void start() {
        if (started) {
            return;
        }
        started = true;

        if (!config.usable()) {
            if (config.enabled() && config.problem() != null && !isUntouchedDefault()) {
                LOGGER.warn("Update check is off: {}", config.problem());
            }
            return;
        }
        Thread thread = new Thread(this::check, "Pack Updates check");
        thread.setDaemon(true);
        thread.start();
    }

    /** A config nobody has filled in yet is not worth a warning. */
    private boolean isUntouchedDefault() {
        return config.source() == PackUpdatesConfig.Source.MODRINTH && config.modrinthProject().isEmpty();
    }

    /** The newer version, or null while there is none. */
    public Update update() {
        return update;
    }

    /** True once per launch: the first time it is asked after an update was found. */
    public boolean takeChatAnnouncement() {
        if (announced || update == null || !config.chatOnJoin()) {
            return false;
        }
        announced = true;
        return true;
    }

    private void check() {
        try {
            Found found = switch (config.source()) {
                case MODRINTH -> fromModrinth();
                case CURSEFORGE -> fromCurseForge();
                case URL -> fromUrl();
            };
            if (found == null) {
                LOGGER.info("Update check: no version found");
                return;
            }

            if (Versions.isNewer(found.version, config.currentVersion())) {
                update = new Update(found.version, found.page != null ? found.page : config.downloadUrl());
                LOGGER.info("{} {} is out (this is {})", config.packName(), found.version, config.currentVersion());
            } else {
                LOGGER.info("Update check: {} is up to date", config.packName());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            LOGGER.info("Update check failed: {}", e.toString());
        }
    }

    private Found fromModrinth() throws IOException, InterruptedException {
        URI uri = URI.create("https://api.modrinth.com/v2/project/" + config.modrinthProject() + "/version");
        JsonElement root = JsonParser.parseString(fetch(uri));
        if (!root.isJsonArray()) {
            return null;
        }

        String best = null;
        Instant bestDate = null;
        for (JsonElement element : root.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject version = element.getAsJsonObject();
            if (!config.includeBeta() && !"release".equals(text(version, "version_type"))) {
                continue;
            }
            String number = text(version, "version_number");
            String date = text(version, "date_published");
            if (number == null || date == null) {
                continue;
            }
            Instant when;
            try {
                when = Instant.parse(date);
            } catch (RuntimeException e) {
                // No usable date, so there is no telling whether this version is the newest.
                continue;
            }
            if (bestDate == null || when.isAfter(bestDate)) {
                best = number;
                bestDate = when;
            }
        }
        return best == null ? null : new Found(best, null);
    }

    private Found fromCurseForge() throws IOException, InterruptedException {
        URI uri = CurseForge.widgetAddress(config.curseforgeProject());
        CurseForge.Newest newest =
                CurseForge.newest(JsonParser.parseString(fetch(uri)), config.includeBeta(), config.versionPattern());
        if (newest == null) {
            return null;
        }
        if (newest.version() == null) {
            LOGGER.info("Update check: no version found in the CurseForge file name \"{}\"; set \"versionPattern\"", newest.fileName());
            return null;
        }
        return new Found(newest.version(), config.downloadUrl() == null ? newest.page() : null);
    }

    /** The file is either JSON with "version" and maybe "url", or text with the version on its first line. */
    private Found fromUrl() throws IOException, InterruptedException {
        String body = fetch(config.versionUrl()).trim();
        if (body.startsWith("{")) {
            JsonObject json = JsonParser.parseString(body).getAsJsonObject();
            String version = text(json, "version");
            if (version == null || version.isBlank()) {
                return null;
            }
            return new Found(version.trim(), PackUpdatesConfig.webAddress(text(json, "url")));
        }

        int end = body.indexOf('\n');
        String version = (end < 0 ? body : body.substring(0, end)).trim();
        // A "<" means a web page, such as an error page, rather than a version.
        if (version.isEmpty() || version.length() > MAX_VERSION_LENGTH || version.startsWith("<")) {
            return null;
        }
        return new Found(version, null);
    }

    private String fetch(URI uri) throws IOException, InterruptedException {
        Duration timeout = Duration.ofSeconds(config.timeoutSeconds());
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .header("User-Agent", MOD_ID + "/" + MOD_VERSION)
                .GET()
                .build();
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());

        // cfwidget answers 202 while it fetches a project it does not have yet.
        for (int retry = 0; response.statusCode() == 202 && retry < QUEUED_RETRIES; retry++) {
            response.body().close();
            Thread.sleep(QUEUED_WAIT_MS);
            response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        }

        try (InputStream in = response.body()) {
            if (response.statusCode() != 200) {
                throw new IOException("HTTP " + response.statusCode() + " from " + uri.getHost());
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[BUFFER_BYTES];
            int read;
            while ((read = in.read(buffer)) > 0) {
                if (out.size() + read > MAX_BODY_BYTES) {
                    throw new IOException("answer from " + uri.getHost() + " is too large");
                }
                out.write(buffer, 0, read);
            }
            return out.toString(StandardCharsets.UTF_8);
        }
    }

    private static String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }

    private record Found(String version, URI page) {
    }

    /** The page is null if there is nowhere to send the player. */
    public record Update(String version, URI page) {
    }
}
