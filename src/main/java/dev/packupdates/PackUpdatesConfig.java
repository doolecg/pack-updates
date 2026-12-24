package dev.packupdates;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Pattern;

/** The settings in {@code config/packupdates.json}. A file that cannot be read turns the check off. */
public final class PackUpdatesConfig {
    private static final long MAX_FILE_BYTES = 16 * 1024;
    private static final int MAX_PATTERN_LENGTH = 200;
    private static final int MAX_TIMEOUT_SECONDS = 60;
    private static final Pattern MODRINTH_PROJECT = Pattern.compile("[A-Za-z0-9_.-]{1,64}");
    private static final Pattern CURSEFORGE_PROJECT = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final boolean enabled;
    private final String currentVersion;
    private final String packName;
    private final Source source;
    private final String modrinthProject;
    private final String curseforgeProject;
    private final Pattern versionPattern;
    private final String versionPatternError;
    private final URI versionUrl;
    private final URI downloadUrl;
    private final boolean includeBeta;
    private final boolean showOnTitleScreen;
    private final boolean chatOnJoin;
    private final int timeoutSeconds;
    private final String problem;

    private PackUpdatesConfig(FileLayout file) {
        enabled = file.enabled;
        currentVersion = file.currentVersion == null ? "" : file.currentVersion.trim();
        packName = file.packName == null || file.packName.isBlank() ? "the modpack" : file.packName.trim();
        source = parseSource(file.source);
        modrinthProject = file.modrinthProject == null ? "" : file.modrinthProject.trim();
        curseforgeProject = file.curseforgeProject == null ? "" : file.curseforgeProject.trim().toLowerCase(Locale.ROOT);

        Pattern pattern = null;
        String patternError = null;
        String patternText = file.versionPattern == null ? "" : file.versionPattern.trim();
        if (patternText.length() > MAX_PATTERN_LENGTH) {
            patternError = "\"versionPattern\" is longer than " + MAX_PATTERN_LENGTH + " characters";
        } else if (!patternText.isEmpty()) {
            try {
                pattern = Pattern.compile(patternText);
            } catch (RuntimeException e) {
                patternError = "\"versionPattern\" is not a valid pattern: " + e.getMessage().lines().findFirst().orElse("");
            }
        }
        versionPattern = pattern;
        versionPatternError = patternError;

        versionUrl = webAddress(file.versionUrl);
        URI download = webAddress(file.downloadUrl);
        if (download == null && source == Source.MODRINTH && MODRINTH_PROJECT.matcher(modrinthProject).matches()) {
            download = URI.create("https://modrinth.com/modpack/" + modrinthProject);
        }
        // A project id does not lead to a page on CurseForge. For those cfwidget supplies the address.
        if (download == null
                && source == Source.CURSEFORGE
                && CURSEFORGE_PROJECT.matcher(curseforgeProject).matches()
                && !curseforgeProject.chars().allMatch(Character::isDigit)) {
            download = URI.create("https://www.curseforge.com/minecraft/modpacks/" + curseforgeProject);
        }
        downloadUrl = download;

        includeBeta = file.includeBeta;
        showOnTitleScreen = file.showOnTitleScreen;
        chatOnJoin = file.chatOnJoin;
        timeoutSeconds = Math.max(1, Math.min(MAX_TIMEOUT_SECONDS, file.timeoutSeconds));
        problem = findProblem();
    }

    private String findProblem() {
        if (currentVersion.isEmpty()) {
            return "\"currentVersion\" is empty";
        }
        if (source == null) {
            return "\"source\" has to be \"modrinth\", \"curseforge\" or \"url\"";
        }
        if (source == Source.MODRINTH && !MODRINTH_PROJECT.matcher(modrinthProject).matches()) {
            return "\"modrinthProject\" has to be the project's slug or id";
        }
        if (source == Source.CURSEFORGE && !CURSEFORGE_PROJECT.matcher(curseforgeProject).matches()) {
            return "\"curseforgeProject\" has to be the project's slug (as in its CurseForge address) or its project id";
        }
        if (source == Source.CURSEFORGE && versionPatternError != null) {
            return versionPatternError;
        }
        if (source == Source.URL && versionUrl == null) {
            return "\"versionUrl\" has to start with http:// or https://";
        }
        return null;
    }

    public boolean usable() {
        return enabled && problem == null;
    }

    public boolean enabled() {
        return enabled;
    }

    /** Why the check cannot run, or null if it can. */
    public String problem() {
        return problem;
    }

    public String currentVersion() {
        return currentVersion;
    }

    public String packName() {
        return packName;
    }

    public Source source() {
        return source;
    }

    public String modrinthProject() {
        return modrinthProject;
    }

    public String curseforgeProject() {
        return curseforgeProject;
    }

    public Pattern versionPattern() {
        return versionPattern;
    }

    public URI versionUrl() {
        return versionUrl;
    }

    public URI downloadUrl() {
        return downloadUrl;
    }

    public boolean includeBeta() {
        return includeBeta;
    }

    public boolean showOnTitleScreen() {
        return showOnTitleScreen;
    }

    public boolean chatOnJoin() {
        return chatOnJoin;
    }

    public int timeoutSeconds() {
        return timeoutSeconds;
    }

    static PackUpdatesConfig load(Path file) {
        if (!Files.isRegularFile(file)) {
            writeDefaults(file);
            return new PackUpdatesConfig(new FileLayout());
        }
        FileLayout layout = read(file);
        if (layout == null) {
            layout = new FileLayout();
            layout.enabled = false;
        }
        return new PackUpdatesConfig(layout);
    }

    private static FileLayout read(Path file) {
        try {
            if (Files.size(file) > MAX_FILE_BYTES) {
                PackUpdates.LOGGER.warn("{} is too large to be a settings file, update check is off", file.getFileName());
                return null;
            }
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                FileLayout layout = GSON.fromJson(reader, FileLayout.class);
                if (layout == null) {
                    throw new IOException("the file is empty");
                }
                return layout;
            }
        } catch (IOException | RuntimeException e) {
            PackUpdates.LOGGER.warn("Could not read {}, update check is off: {}", file.getFileName(), e.toString());
            return null;
        }
    }

    private static void writeDefaults(Path file) {
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(new FileLayout(), writer);
            }
        } catch (IOException | RuntimeException e) {
            PackUpdates.LOGGER.warn("Could not create {}: {}", file.getFileName(), e.toString());
        }
    }

    private static Source parseSource(String text) {
        if (text == null) {
            return null;
        }
        return switch (text.trim().toLowerCase(Locale.ROOT)) {
            case "modrinth" -> Source.MODRINTH;
            case "curseforge" -> Source.CURSEFORGE;
            case "url" -> Source.URL;
            default -> null;
        };
    }

    /** The text as an address, or null if it is not one for http or https. */
    static URI webAddress(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            URI uri = new URI(text.trim());
            String scheme = uri.getScheme();
            if (scheme != null
                    && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    && uri.getHost() != null) {
                return uri;
            }
        } catch (Exception e) {
            // Not an address at all: handled below, the same as one of another kind.
        }
        return null;
    }

    public enum Source {
        MODRINTH,
        CURSEFORGE,
        URL
    }

    /** The file as Gson reads and writes it. An option missing from the file keeps the value given here. */
    private static final class FileLayout {
        boolean enabled = true;
        String currentVersion = "1.0.0";
        String packName = "";
        String source = "modrinth";
        String modrinthProject = "";
        String curseforgeProject = "";
        String versionPattern = "";
        String versionUrl = "";
        String downloadUrl = "";
        boolean includeBeta = false;
        boolean showOnTitleScreen = true;
        boolean chatOnJoin = true;
        int timeoutSeconds = 10;
    }
}
