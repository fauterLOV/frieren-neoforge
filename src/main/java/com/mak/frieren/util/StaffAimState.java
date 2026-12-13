package com.mak.frieren.util;

import net.minecraft.world.entity.LivingEntity;
import com.google.common.collect.MapMaker;
import java.util.Map;

/** Separate, non-persistent clocks for each caster and each client/server entity. */
public final class StaffAimState {
    // Entity.equals compares only the numeric id. Client and integrated server
    // copies have the same id but different tick counters: use weak IDENTITY keys.
    private static final Map<LivingEntity, StaffAimClock> CLOCKS = new MapMaker().weakKeys().makeMap();
    private StaffAimState() {}

    public static void clear(LivingEntity entity) { CLOCKS.remove(entity); }

    public static void shot(LivingEntity entity) {
        CLOCKS.computeIfAbsent(entity, ignored -> new StaffAimClock()).shot(entity.tickCount);
    }

    public static void sustain(LivingEntity entity) {
        StaffAimClock clock = CLOCKS.get(entity);
        if (clock != null) clock.sustain(entity.tickCount);
    }

    public static float phase(LivingEntity entity) { return phase(entity, 0); }

    public static float phase(LivingEntity entity, float partial) {
        StaffAimClock clock = CLOCKS.get(entity);
        return clock == null ? 0 : clock.phase(entity.tickCount + partial);
    }
}
