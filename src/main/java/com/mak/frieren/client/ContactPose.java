package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.entity.FrierenEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Empty-hand gestures only. Never replay a use or attack to animate contact. */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, value = Dist.CLIENT)
public final class ContactPose {
    private static int playerId, start;
    private static Vec3 point;

    // FA+Player evaluates its arm animation after setupAnim. Keep the standard
    // bones while our reach or two-handed staff pose owns the player's arms.
    static void registerEmfCondition() {
        if (!net.neoforged.fml.ModList.get().isLoaded("entity_model_features")) return;
        try {
            var api = Class.forName("traben.entity_model_features.EMFAnimationApi");
            java.util.function.Function<Object, Boolean> posing = entity ->
                    (entity instanceof LocalPlayer local && active(local))
                    || (entity instanceof net.minecraft.world.entity.player.Player player && StaffRenderConfig.castArmPose
                        && player.getMainHandItem().is(com.mak.frieren.item.FrierenItems.STAFF.get()));
            api.getMethod("registerVanillaModelCondition", java.util.function.Function.class).invoke(null, posing);
        } catch (ReflectiveOperationException | LinkageError ex) {
            FrierenMod.LOG.warn("EMF contact pose integration unavailable", ex);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void block(PlayerInteractEvent.RightClickBlock e) {
        begin(e,e.getHitVec().getLocation());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void pet(PlayerInteractEvent.EntityInteractSpecific e) {
        if (e.getTarget() instanceof net.minecraft.world.entity.Mob mob)
            begin(e,mob.position().add(e.getLocalPos()));
    }

    private static void begin(PlayerInteractEvent e, Vec3 target) {
        if (!(e.getEntity() instanceof LocalPlayer player) || e.getHand() != InteractionHand.MAIN_HAND
                || !player.getMainHandItem().isEmpty() || player.isSpectator() || player.isUsingItem()
                || player.getEyePosition().distanceToSqr(target) > 2.25) return;
        playerId = player.getId();
        start = player.tickCount;
        point = target;
    }

    private static boolean active(LocalPlayer p) {
        return point != null && p.getId() == playerId && p.tickCount >= start && p.tickCount - start < 14
                && !p.isUsingItem() && !p.isSleeping() && p.getMainHandItem().isEmpty()
                && !p.isFallFlying() && !p.isSwimming() && !p.isPassenger();
    }

    public static void player(LocalPlayer p, PlayerModel<?> model, float partial) {
        if (!active(p)) {
            point = null;
            return;
        }
        reach(p, model, partial, point, p.tickCount - start, 1);
    }

    static void companion(FrierenEntity f, PlayerModel<?> model, float partial) {
        if (f.contactAge() < 14 && !f.hasStaffOut() && !f.isAirborne() && !f.isSleeping()
                && !f.isKneeling() && f.testPose() == FrierenEntity.TestPose.OFF)
            reach(f,model,partial,f.contactPoint(),f.contactAge(),FrierenRenderer.SCALE);
    }

    private static void reach(LivingEntity actor, PlayerModel<?> model, float partial, Vec3 target, int age, float scale) {
        float t = age + partial;
        float weight = StaffPoseMath.ease(Mth.clamp(Math.min(t / 4, (14 - t) / 6),0,1));
        float yaw = Mth.rotLerp(partial,actor.yBodyRotO,actor.yBodyRot) * Mth.DEG_TO_RAD;
        var delta = target.subtract(actor.getPosition(partial)).yRot(yaw);
        if (delta.z < -.12 || delta.lengthSqr() > 5) return;
        boolean left = actor.getMainArm() == HumanoidArm.LEFT;
        var arm = left ? model.leftArm : model.rightArm;
        float factor = 16 / scale;
        Vector3f dir = new Vector3f((float)delta.x * factor - arm.x, 24 - (float)delta.y * factor - arm.y,
                -(float)delta.z * factor - arm.z);
        if (dir.lengthSquared() < 1) return;
        var goal = new Quaternionf().rotationTo(0,1,0,dir.x,dir.y,dir.z);
        var angles = StaffPoseMath.eulerZYX(new Quaternionf().rotationZYX(arm.zRot,arm.yRot,arm.xRot).slerp(goal,weight));
        arm.setRotation(angles.x,angles.y,angles.z);
        (left ? model.leftSleeve : model.rightSleeve).copyFrom(arm);
    }
}
