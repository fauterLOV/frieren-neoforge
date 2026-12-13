package com.mak.frieren.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mak.frieren.FrierenMod;
import net.neoforged.fml.loading.FMLPaths;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Every word she says lives in one plain text file you can edit:
 *
 *     config/frieren/lines.txt
 *
 * Format is "key = text", one per line, UTF-8. The file is written on first
 * launch from the lines bundled in the jar, so nothing is ever missing. Edit it
 * in any editor, then run /frieren reload in game — no restart, no rebuild.
 */
public final class FrierenText {

    private static final String BUNDLED = "/assets/frieren/lang/ru_ru_frieren.json";

    private static final String HEADER = """
            # ------------------------------------------------------------------
            #  Фрирен — всё, что она говорит.
            #
            #  Формат:   ключ = текст
            #  Строки, начинающиеся с #, не читаются.
            #  %s — подстановка (имя игрока, предмет, число). Не убирай без нужды.
            #
            #  После правки:  /frieren reload
            # ------------------------------------------------------------------

            """;

    private static Map<String, String> bundled;
    private static Map<String, String> edited = new HashMap<>();
    private static boolean loaded;

    private FrierenText() {}

    public static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("frieren").resolve("lines.txt");
    }

    public static synchronized void load() {
        if (loaded) return;
        loaded = true;

        bundled = readBundled();
        Path path = file();
        if (!Files.exists(path)) {
            writeDefaults(path);
        }
        edited = readFile(path);
        FrierenMod.LOG.info("Frieren: {} lines loaded from {}", edited.size(), path);
    }

    public static synchronized void reload() {
        loaded = false;
        bundled = null;
        edited = new HashMap<>();
        load();
    }

    /** The line for this key, or null when nobody wrote one. */
    public static String raw(String key) {
        load();
        String value = edited.get(key);
        if (value != null) return value;
        return bundled == null ? null : bundled.get(key);
    }

    public static boolean has(String key) {
        return raw(key) != null;
    }

    // ---------------------------------------------------------------- file io

    private static Map<String, String> readFile(Path path) {
        Map<String, String> map = new HashMap<>();
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String trimmed = line.strip();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;

                int split = trimmed.indexOf('=');
                if (split <= 0) continue;

                String key = trimmed.substring(0, split).strip();
                String value = trimmed.substring(split + 1).strip();
                if (!key.isEmpty()) map.put(key, value);
            }
        } catch (Exception e) {
            FrierenMod.LOG.warn("Could not read {}", path, e);
        }
        return map;
    }

    private static void writeDefaults(Path path) {
        Map<String, String> defaults = readBundled();
        if (defaults.isEmpty()) return;

        StringBuilder out = new StringBuilder(HEADER);
        for (Map.Entry<String, String> entry : new TreeMap<>(defaults).entrySet()) {
            out.append(entry.getKey()).append(" = ").append(entry.getValue()).append('\n');
        }

        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, out.toString(), StandardCharsets.UTF_8);
            FrierenMod.LOG.info("Wrote default lines to {}", path);
        } catch (Exception e) {
            FrierenMod.LOG.warn("Could not write {}", path, e);
        }
    }

    private static Map<String, String> readBundled() {
        Map<String, String> map = new HashMap<>();
        try (InputStream in = FrierenText.class.getResourceAsStream(BUNDLED)) {
            if (in == null) {
                FrierenMod.LOG.warn("Bundled lines are missing: {}", BUNDLED);
                return map;
            }
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                JsonObject obj = JsonParser.parseReader(reader).getAsJsonObject();
                for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                    if (e.getValue().isJsonPrimitive()) {
                        map.put(e.getKey(), e.getValue().getAsString());
                    }
                }
            }
        } catch (Exception e) {
            FrierenMod.LOG.warn("Could not read bundled lines", e);
        }
        return map;
    }

    /** Keys currently known, for the "what can I edit" listing. */
    public static List<String> keys() {
        load();
        List<String> all = new ArrayList<>(bundled == null ? List.of() : bundled.keySet());
        for (String key : edited.keySet()) {
            if (!all.contains(key)) all.add(key);
        }
        all.sort(String::compareTo);
        return all;
    }
}
