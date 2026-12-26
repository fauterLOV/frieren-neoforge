package com.mak.frieren.client;

import com.google.common.collect.MapMaker;
import com.mak.frieren.FrierenMod;
import com.mak.frieren.entity.FrierenEntity;
import com.mak.frieren.item.FrierenItems;
import com.mak.frieren.item.StaffMagic;
import com.mak.frieren.util.StaffAimState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.Map;

/** Tick once per client entity. Camera changes and extra render passes only sample the motion. */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, value = Dist.CLIENT)
public final class StaffMotion {
    public static final int FLIGHT_TICKS = 12;
    private static final int DRAW_TICKS = 8;
    private static final Map<LivingEntity, StaffMotion> MOTIONS = new MapMaker().weakKeys().makeMap();
    private int oldAir, air, oldDraw, draw;

    @SubscribeEvent
    public static void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity actor) || !actor.level().isClientSide()) return;
        boolean flying;
        boolean holding;
        if (actor instanceof Player player) {
            holding = actor.getMainHandItem().is(FrierenItems.STAFF.get());
            flying = holding && player.getAbilities().flying && !player.onGround();
            // Observe the synced wind-up without handling input or submitting a second cast.
            if (holding && StaffMagic.casting(player)) StaffAimState.shot(player);
            if (!holding) StaffAimState.clear(player);
        } else if (actor instanceof FrierenEntity mage) {
            flying = mage.isAirborne() || mage.testPose() == FrierenEntity.TestPose.FLY;
            holding = mage.hasStaffOut();
        } else return;
        if (!holding && !flying) {
            MOTIONS.remove(actor);
            return;
        }
        MOTIONS.computeIfAbsent(actor, ignored -> new StaffMotion()).step(flying);
    }

    void step(boolean flying) {
        oldAir = air;
        oldDraw = draw;
        air = Mth.clamp(air + (flying ? 1 : -1), 0, FLIGHT_TICKS);
        draw = Math.min(DRAW_TICKS, draw + 1);
    }

    public static float flight(LivingEntity actor, float partial) {
        StaffMotion motion = MOTIONS.get(actor);
        return motion == null ? 0 : motion.flight(partial);
    }

    float flight(float partial) {
        return StaffPoseMath.ease(Mth.lerp(Mth.clamp(partial, 0, 1), (float)oldAir, air) / FLIGHT_TICKS);
    }

    public static float draw(LivingEntity actor, float partial) {
        StaffMotion motion = MOTIONS.get(actor);
        return motion == null ? 0 : StaffPoseMath.ease(Mth.lerp(Mth.clamp(partial, 0, 1),
                (float)motion.oldDraw, motion.draw) / DRAW_TICKS);
    }
}
