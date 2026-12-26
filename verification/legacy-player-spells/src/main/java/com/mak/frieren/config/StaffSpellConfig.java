package com.mak.frieren.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mak.frieren.FrierenMod;
import com.mak.frieren.item.StaffFlightSpell;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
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
 * Slots use this mod's spell registry ids plus its built-in flight toggle. The
 * file is editable while the game runs; /frieren staff reload applies it.
 */
public final class StaffSpellConfig {

    public static final String ZOLTRAAK = "frieren:zoltraak";
    public static final String DEFENSE = "frieren:defense";
    /** Aliases retained for code/config compatibility; these are the own API ids. */
    public static final String OWN_DEFENSE = DEFENSE;
    /** Second form of the own defensive magic: separate hexagon plates. */
    public static final String OWN_DEFENSE_HEX = "frieren:defense_hex";
    /** White and black versions in the own spell API. */
    public static final String OWN_ZOLTRAAK = ZOLTRAAK;
    public static final String OWN_BLACK_ZOLTRAAK = "frieren:black_zoltraak";
    public static final String FLOWERS = "frieren:flower_field";
    public static final String MIKHEIT = "frieren:mikheit";
    public static final String SORGANEIL = "frieren:sorganeil";
    public static final String REELSEIDEN = "frieren:reelseiden";
    public static final String JUDRAJIM = "frieren:judradjim";
    public static final String VOLLZANBEL = "frieren:vollzanbel";
    public static final String DETOX = "frieren:detox";
    public static final String DIAGNOSIS = "frieren:diagnosis";
    public static final String SHARP_WIRE = "frieren:sharp_wire";
    public static final String IDENTIFY_POISON = "frieren:identify_poison";
    public static final String THREE_SPEARS = "frieren:three_spears";
    public static final String NEPHTYR = "frieren:nephtyr";
    public static final String CATASTRAVIA = "frieren:catastravia";

    public record Slot(String id, int level, String name) {
        public String label() {
            return name == null || name.isBlank() ? id : name;
        }
    }

    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private static final String PLAYER_SLOT = "frieren:staff_slot";
    private static Config config = defaults();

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

            config.spells.removeIf(slot -> slot == null || slot.id() == null
                    || ResourceLocation.tryParse(slot.id()) == null || slot.level() < 1 || slot.level() > 100);
            boolean migrated = false;
            for (int i = 0; i < config.spells.size(); i++) {
                Slot slot = config.spells.get(i);
                String replacement = switch (slot.id()) {
                    case "frierenvoid:zoltraak" -> ZOLTRAAK;
                    case "frierenvoid:black_zoltraak" -> OWN_BLACK_ZOLTRAAK;
                    case "frierenvoid:defense" -> DEFENSE;
                    default -> null;
                };
                if (replacement != null) {
                    config.spells.set(i, new Slot(replacement, slot.level(), slot.name()));
                    migrated = true;
                }
            }
            if (config.spells.isEmpty()) config.spells = defaults().spells;
            if (config.selected < 0 || config.selected >= config.spells.size()) config.selected = 0;
            // Supply the built-in slot to older packs; the migrated list is written
            // back below, so the staff's JSON shows the same slots the game uses.
            if (config.spells.stream().noneMatch(slot -> StaffFlightSpell.isSpell(slot.id()))) {
                int insertAt = 1;
                for (int i = 0; i < config.spells.size(); i++) {
                    if (config.spells.get(i).id().equals(ZOLTRAAK)) { insertAt = i + 1; break; }
                }
                config.spells.add(insertAt, flightSlot());
                if (config.selected >= insertAt) config.selected++;
                migrated = true;
            }
            // Old and customized spell lists may predate the barrier. Append it
            // without renumbering saved slots or replacing a custom spell level.
            if (config.spells.stream().noneMatch(slot -> DEFENSE.equals(slot.id()))) {
                config.spells.add(defenseSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> FLOWERS.equals(slot.id()))) {
                config.spells.add(flowerSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> MIKHEIT.equals(slot.id()))) {
                config.spells.add(mikheitSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> SORGANEIL.equals(slot.id()))) {
                config.spells.add(sorganeilSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> REELSEIDEN.equals(slot.id()))) {
                config.spells.add(reelseidenSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> JUDRAJIM.equals(slot.id()))) {
                config.spells.add(judradjimSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> VOLLZANBEL.equals(slot.id()))) {
                config.spells.add(vollzanbelSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> DETOX.equals(slot.id()))) {
                config.spells.add(detoxSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> DIAGNOSIS.equals(slot.id()))) {
                config.spells.add(diagnosisSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> SHARP_WIRE.equals(slot.id()))) {
                config.spells.add(sharpWireSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> IDENTIFY_POISON.equals(slot.id()))) {
                config.spells.add(identifyPoisonSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> THREE_SPEARS.equals(slot.id()))) {
                config.spells.add(threeSpearsSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> NEPHTYR.equals(slot.id()))) {
                config.spells.add(nephtyrSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> CATASTRAVIA.equals(slot.id()))) {
                config.spells.add(catastraviaSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> OWN_DEFENSE.equals(slot.id()))) {
                config.spells.add(ownDefenseSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> OWN_DEFENSE_HEX.equals(slot.id()))) {
                config.spells.add(ownDefenseHexSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> OWN_ZOLTRAAK.equals(slot.id()))) {
                config.spells.add(ownZoltraakSlot());
                migrated = true;
            }
            if (config.spells.stream().noneMatch(slot -> OWN_BLACK_ZOLTRAAK.equals(slot.id()))) {
                config.spells.add(ownBlackZoltraakSlot());
                migrated = true;
            }
            if (migrated) save();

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

    public static int selectedIndex(Player player) {
        if (player != null) {
            var data = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
            if (data.contains(PLAYER_SLOT)) {
                int index = data.getInt(PLAYER_SLOT);
                if (index >= 0 && index < config.spells.size()) return index;
            }
        }
        return config.selected;
    }

    public static Slot current(Player player) {
        if (config.spells.isEmpty()) return null;
        return config.spells.get(selectedIndex(player));
    }

    public static void select(Player player, int index) {
        if (config.spells.isEmpty()) return;
        index = Math.floorMod(index, config.spells.size());
        if (player == null) {
            config.selected = index;
            save();
        } else {
            var data = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
            data.putInt(PLAYER_SLOT, index);
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, data);
        }
    }

    public static Slot cycle(Player player) {
        select(player, selectedIndex(player) + 1);
        return current(player);
    }

    /** Changes the level of the slot with this id and saves the config. */
    public static boolean setLevel(String id, int level) {
        for (int i = 0; i < config.spells.size(); i++) {
            Slot slot = config.spells.get(i);
            if (id.equals(slot.id())) {
                config.spells.set(i, new Slot(slot.id(), Math.max(1, Math.min(100, level)), slot.name()));
                save();
                return true;
            }
        }
        return false;
    }

    private static Slot flightSlot() {
        return new Slot(StaffFlightSpell.SPELL_ID, 1, "Полёт Фрирен");
    }

    private static Slot defenseSlot() {
        return new Slot(DEFENSE, 1, "Защитная магия");
    }

    private static Slot ownDefenseSlot() { return new Slot(OWN_DEFENSE, 1, "Защитная магия (своя)"); }

    private static Slot ownDefenseHexSlot() { return new Slot(OWN_DEFENSE_HEX, 1, "Защитная магия: хексы"); }

    private static Slot ownZoltraakSlot() { return new Slot(OWN_ZOLTRAAK, 1, "Зольтраак (свой)"); }

    private static Slot ownBlackZoltraakSlot() { return new Slot(OWN_BLACK_ZOLTRAAK, 1, "Чёрный Зольтраак"); }

    private static Slot flowerSlot() { return new Slot(FLOWERS, 1, "Цветочное поле"); }

    private static Slot mikheitSlot() { return new Slot(MIKHEIT, 1, "Микхайт"); }

    private static Slot sorganeilSlot() { return new Slot(SORGANEIL, 1, "Сорганель"); }

    private static Slot reelseidenSlot() { return new Slot(REELSEIDEN, 1, "Рейльзайден"); }

    private static Slot judradjimSlot() { return new Slot(JUDRAJIM, 1, "Джудраджильм"); }

    private static Slot vollzanbelSlot() { return new Slot(VOLLZANBEL, 1, "Фольцанбель"); }

    private static Slot detoxSlot() { return new Slot(DETOX, 1, "Детоксикация"); }

    private static Slot diagnosisSlot() { return new Slot(DIAGNOSIS, 1, "Определение болезни"); }

    private static Slot sharpWireSlot() { return new Slot(SHARP_WIRE, 1, "Острая проволока"); }

    private static Slot identifyPoisonSlot() { return new Slot(IDENTIFY_POISON, 1, "Определение яда"); }

    private static Slot threeSpearsSlot() { return new Slot(THREE_SPEARS, 1, "Три копья Богини"); }

    private static Slot nephtyrSlot() { return new Slot(NEPHTYR, 1, "Нефтир — ледяные стрелы"); }

    private static Slot catastraviaSlot() { return new Slot(CATASTRAVIA, 1, "Катастровия — светы правосудия"); }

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
        c.spells.add(new Slot(ZOLTRAAK, 1, "Зольтраак"));
        c.spells.add(flightSlot());
        c.spells.add(defenseSlot());
        c.spells.add(flowerSlot());
        c.spells.add(mikheitSlot());
        c.spells.add(sorganeilSlot());
        c.spells.add(reelseidenSlot());
        c.spells.add(judradjimSlot());
        c.spells.add(vollzanbelSlot());
        c.spells.add(detoxSlot());
        c.spells.add(diagnosisSlot());
        c.spells.add(sharpWireSlot());
        c.spells.add(identifyPoisonSlot());
        c.spells.add(threeSpearsSlot());
        c.spells.add(nephtyrSlot());
        c.spells.add(catastraviaSlot());
        c.spells.add(ownDefenseHexSlot());
        c.spells.add(ownBlackZoltraakSlot());
        return c;
    }

    private static final class Config {
        boolean enabled = true;
        int selected = 0;
        List<Slot> spells = new ArrayList<>();
    }
}
