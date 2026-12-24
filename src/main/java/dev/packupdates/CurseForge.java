package dev.packupdates;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads a CurseForge project through cfwidget, which needs no API key. */
public final class CurseForge {
    private static final Pattern VERSION_TOKEN =
            Pattern.compile("(?<![A-Za-z0-9.])[vV]?(\\d+(?:\\.\\d+)*[A-Za-z]{0,3})(?![A-Za-z0-9])");
    private static final Pattern FILE_ENDING = Pattern.compile("\\.(zip|mrpack)$", Pattern.CASE_INSENSITIVE);

    private CurseForge() {
    }

    public static URI widgetAddress(String project) {
        boolean id = !project.isEmpty() && project.chars().allMatch(Character::isDigit);
        return URI.create(id
                ? "https://api.cfwidget.com/" + project
                : "https://api.cfwidget.com/minecraft/modpacks/" + project);
    }

    /** The file uploaded last, or null if there is none. Its version is null if the file's names do not hold one. */
    public static Newest newest(JsonElement root, boolean includeBeta, Pattern pattern) {
        if (root == null || !root.isJsonObject()) {
            return null;
        }
        JsonObject project = root.getAsJsonObject();
        JsonElement files = project.get("files");
        if (files == null || !files.isJsonArray()) {
            return null;
        }

        JsonObject best = null;
        Instant bestDate = null;
        for (JsonElement element : files.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject file = element.getAsJsonObject();
            if (!includeBeta && !"release".equals(text(file, "type"))) {
                continue;
            }
            Instant when;
            try {
                when = Instant.parse(text(file, "uploaded_at"));
            } catch (RuntimeException e) {
                // No usable date, so there is no telling whether this file is the newest.
                continue;
            }
            if (bestDate == null || when.isAfter(bestDate)) {
                best = file;
                bestDate = when;
            }
        }
        if (best == null) {
            return null;
        }

        String display = text(best, "display");
        String name = text(best, "name");
        List<String> gameVersions = new ArrayList<>();
        JsonElement versions = best.get("versions");
        if (versions != null && versions.isJsonArray()) {
            for (JsonElement version : versions.getAsJsonArray()) {
                if (version.isJsonPrimitive()) {
                    gameVersions.add(version.getAsString().trim().toLowerCase(Locale.ROOT));
                }
            }
        }

        String version = versionOf(display, pattern, gameVersions);
        if (version == null) {
            version = versionOf(name, pattern, gameVersions);
        }
        return new Newest(version, display != null ? display : name, projectPage(project));
    }

    /** What the pattern finds or, without a pattern, the last version number that is not a Minecraft version. */
    public static String versionOf(String fileName, Pattern pattern, List<String> gameVersions) {
        if (fileName == null || fileName.isBlank()) {
            return null;
        }
        String text = FILE_ENDING.matcher(fileName.trim()).replaceFirst("");

        if (pattern != null) {
            Matcher matcher = pattern.matcher(text);
            if (!matcher.find()) {
                return null;
            }
            String found = matcher.groupCount() >= 1 && matcher.group(1) != null ? matcher.group(1) : matcher.group();
            return found.isBlank() ? null : found.trim();
        }

        String last = null;
        Matcher matcher = VERSION_TOKEN.matcher(text);
        while (matcher.find()) {
            String token = matcher.group(1);
            if (!gameVersions.contains(token.toLowerCase(Locale.ROOT))) {
                last = token;
            }
        }
        return last;
    }

    private static URI projectPage(JsonObject project) {
        JsonElement urls = project.get("urls");
        if (urls == null || !urls.isJsonObject()) {
            return null;
        }
        String address = text(urls.getAsJsonObject(), "curseforge");
        if (address == null) {
            return null;
        }

        URI page;
        try {
            page = new URI(address.trim());
        } catch (Exception e) {
            return null;
        }
        // The address comes from a third party, and players are sent to it: accept nothing but CurseForge itself.
        if (!"https".equalsIgnoreCase(page.getScheme()) || page.getHost() == null) {
            return null;
        }
        String host = page.getHost().toLowerCase(Locale.ROOT);
        return host.equals("curseforge.com") || host.endsWith(".curseforge.com") ? page : null;
    }

    private static String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }

    public record Newest(String version, String fileName, URI page) {
    }
}
