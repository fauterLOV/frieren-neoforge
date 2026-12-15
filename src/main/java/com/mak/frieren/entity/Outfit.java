package com.mak.frieren.entity;

import com.mak.frieren.FrierenMod;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import java.lang.reflect.Method;

public enum Outfit {
    CUSTOM("выбранный вручную наряд"), TRAVEL("обычный дорожный наряд"),
    SUMMER("лёгкое белое платье"), WINTER("тёплое пальто и шарф");

    private final String description;
    Outfit(String description) { this.description = description; }

    public enum Season {
        SPRING("весна", TRAVEL), SUMMER("лето", Outfit.SUMMER),
        AUTUMN("осень", Outfit.WINTER), WINTER("зима", Outfit.WINTER);

        public final String label;
        public final Outfit clothes;
        Season(String label, Outfit clothes) { this.label = label; this.clothes = clothes; }
        public String line() { return "frieren.line.season." + name().toLowerCase(java.util.Locale.ROOT); }
    }

    public String context(Level level, boolean auto) {
        Season now = currentSeason(level);
        String calendar = now == null ? "Сезон неизвестен." : "Сейчас " + now.label + ".";
        return calendar + " На тебе " + description + ". " + (auto && now != null
                ? "Ты сама подбираешь одежду по сезону." : "Наряд выбран отдельно от сезона.")
                + " Обычно весной ты носишь дорожный наряд, летом платье, осенью и зимой пальто. Упоминай это только к месту.";
    }

    public String answer(Level level, String text) {
        boolean askSeason = text.contains("сезон") || text.contains("время года") || text.contains("пора года");
        if (!askSeason && !text.matches("(?U).*\\b(одежд|одет|наряд|переод|плать|пальто|шарф|холодно|жарко|зам[её]рз|носишь|надела|весн|летом|лето|осен|зим)\\w*.*")
                && !text.contains("что на тебе")) return null;
        Season now = currentSeason(level);
        if (now != null && this == now.clothes) return now.line();
        if (askSeason) return now == null ? "frieren.line.season.unknown" : "frieren.line.calendar." + now.name().toLowerCase(java.util.Locale.ROOT);
        return "frieren.line.outfit." + name().toLowerCase(java.util.Locale.ROOT);
    }

    public static Outfit parse(String id) {
        try { return valueOf(id); } catch (IllegalArgumentException ignored) { return CUSTOM; }
    }

    private static Method state, season;
    private static boolean unavailable;

    /** Optional integration. No seasonal dependency on a standalone server. */
    public static Season currentSeason(Level level) {
        if (level.dimension()!=Level.OVERWORLD || unavailable || !ModList.get().isLoaded("sereneseasons")) return null;
        try {
            if (state == null) {
                state = Class.forName("sereneseasons.api.season.SeasonHelper").getMethod("getSeasonState",Level.class);
                season = Class.forName("sereneseasons.api.season.ISeasonState").getMethod("getSeason");
            }
            return Season.valueOf(((Enum<?>)season.invoke(state.invoke(null, level))).name());
        } catch (ReflectiveOperationException | LinkageError | IllegalArgumentException error) {
            unavailable = true;
            FrierenMod.LOG.warn("Season lookup unavailable", error);
            return null;
        }
    }

    /** 36 ticks (1.8 s) for the veil plus 10 ticks (0.5 s) of trailing petals. */
    public static final int PETAL_TICKS = 46;

    public static void petals(FrierenEntity f, int age) {
        if (age < 0 || age >= PETAL_TICKS) return;
        // A dense spiral of vanilla cherry petals hides the outfit swap. It fills quickly
        // around the swap at age 18, stays dense through the change, then fades out.
        double envelope;
        if (age < 6) envelope = Math.sin(Math.PI * .5 * age / 6.0);
        else if (age <= 30) envelope = 1;
        else envelope = (PETAL_TICKS - age) / (double)(PETAL_TICKS - 30);
        int count = 1 + (int)Math.ceil(envelope * 49);
        for (int i = 0; i < count; i++) {
            double h = .10 + 1.82 * frac(.61803398875 * (i + 1) + .38196601125 * age);
            double angle = Math.PI * 2 * frac(.7548776662 * (i + 1) + .5698402911 * age);
            // Most petals hug the silhouette; every fifth drifts on the outer swirl.
            double spread = frac(.41421356237 * (i + 1) + .73205080757 * age + .25);
            double r = i % 5 == 4 ? .32 + .18 * spread : .07 + .23 * Math.sqrt(spread);
            double x = Math.cos(angle), z = Math.sin(angle);
            double px = f.getX() + x * r, py = f.getY() + h, pz = f.getZ() + z * r;
            f.level().addParticle(ParticleTypes.CHERRY_LEAVES, px, py, pz, 0, 0, 0);
            if (i == count / 2 && age % 2 == 0)
                f.level().addParticle(ParticleTypes.END_ROD, px, py, pz, -z * .025, .035, x * .025);
        }
    }

    private static double frac(double value) {
        return value - Math.floor(value);
    }
}
