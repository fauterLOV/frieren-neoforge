package com.mak.frieren.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mak.frieren.FrierenMod;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Spell templates for the staff.
 *
 * Every slot is a plain registry id, so spells from Iron's Spells, FrierenVoid
 * and any other addon work without extra code: namespace:path. The file is
 * editable while the game runs; /frieren staff reload applies it.
 */
public final class StaffSpellConfig {

    public record Slot(String id, int level, String name) {
        public String label() {
            return name == null || name.isBlank() ? id : name;
        }
    }

    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private static Config config = new Config();

    private StaffSpellConfig() {}

    public static void load() {
        Path file = path();

        try {
            Files.createDirectories(file.getParent());

            if (!Files.exists(file)) {
                Config fresh = defaults();
                Files.writeString(file, GSON.toJson(fresh), StandardCharsets.UTF_8);
                config = fresh;
                FrierenMod.LOG.info("Staff spells written to {}", file);
                return;
            }

            try (InputStreamReader reader = new InputStreamReader(
                    Files.newInputStream(file), StandardCharsets.UTF_8)) {
                Config loaded = GSON.fromJson(reader, Config.class);
                config = loaded != null && loaded.spells != null ? loaded : defaults();
            }

            if (config.spells.isEmpty()) config = defaults();
            config.spells.removeIf(slot -> slot == null || slot.id() == null
                    || ResourceLocation.tryParse(slot.id()) == null || slot.level() < 1 || slot.level() > 100);
            if (config.selected < 0 || config.selected >= config.spells.size()) config.selected = 0;

        } catch (Exception e) {
            FrierenMod.LOG.warn("Could not read staff spells, using defaults", e);
            config = defaults();
        }
    }

    public static void reload() {
        load();
    }

    public static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve("frieren").resolve("staff_spells.json");
    }

    public static boolean enabled() {
        return config.enabled;
    }

    public static List<Slot> spells() {
        return List.copyOf(config.spells);
    }

    public static int selectedIndex() {
        return config.selected;
    }

    public static Slot current() {
        if (config.spells.isEmpty()) return null;
        int i = Math.max(0, Math.min(config.selected, config.spells.size() - 1));
        return config.spells.get(i);
    }

    public static void select(int index) {
        if (config.spells.isEmpty()) return;
        config.selected = ((index % config.spells.size()) + config.spells.size()) % config.spells.size();
        save();
    }

    public static Slot cycle() {
        if (config.spells.isEmpty()) return null;
        select(config.selected + 1);
        return current();
    }

    private static void save() {
        try {
            Files.createDirectories(path().getParent());
            Files.writeString(path(), GSON.toJson(config), StandardCharsets.UTF_8);
        } catch (Exception e) {
            FrierenMod.LOG.warn("Could not save selected staff spell", e);
        }
    }

    private static Config defaults() {
        Config c = new Config();
        c.enabled = true;
        c.selected = 0;
        c.spells = new ArrayList<>();
        c.spells.add(new Slot("frierenvoid:zoltraak", 1, "Цольтраак"));
        c.spells.add(new Slot("frierenvoid:defense", 1, "Защитная магия"));
        c.spells.add(new Slot("irons_spellbooks:fireball", 1, "Огненный шар"));
        c.spells.add(new Slot("irons_spellbooks:magic_missile", 1, "Магическая стрела"));
        c.spells.add(new Slot("irons_spellbooks:heal", 1, "Лечение"));
        return c;
    }

    private static final class Config {
        boolean enabled = true;
        int selected = 0;
        List<Slot> spells = new ArrayList<>();
    }
}
