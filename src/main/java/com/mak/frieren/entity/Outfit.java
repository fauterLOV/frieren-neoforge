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

    public static void petals(FrierenEntity f, int age) {
        if (age < 0 || age >= 36) return;
        double t = age/35.0;
        double arc = Math.sin(Math.PI*t);
        // Vanilla cherry leaves drift on their own. Rotate the spawn points,
        // keeping the densest part of the spiral around the outfit swap.
        int count = 1 + (int)(arc * 3);
        for (int i=0;i<count;i++) {
            double angle = age*.44 + i*Math.PI*2/count;
            double r = .32+.25*arc + .06*Math.sin(angle*3);
            double h = .12 + Math.min(1,t*1.8)*1.45 + .23*Math.sin(angle*2-age*.3);
            if (age>=12 && age<=22) h = .15+f.getRandom().nextDouble()*1.48;
            double x = Math.cos(angle), z = Math.sin(angle);
            f.level().addParticle(ParticleTypes.CHERRY_LEAVES,
                    f.getX()+x*r,f.getY()+Math.max(.15,h),f.getZ()+z*r,0,0,0);
            if (i==0 && age%2==0) f.level().addParticle(ParticleTypes.END_ROD,
                    f.getX()+x*r,f.getY()+Math.max(.15,h),f.getZ()+z*r,-z*.015,.025,x*.015);
        }
    }
}
