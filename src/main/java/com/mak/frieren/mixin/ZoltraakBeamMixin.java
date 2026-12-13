package com.mak.frieren.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Method;

/**
 * Makes the Zoltraak leave the rendered crystal instead of the palm.
 *
 * No Minecraft types are referenced here on purpose: touching Entity in this class
 * makes the mixin subsystem load it while preparing configs, which breaks other
 * mods that attach accessors to it. Everything is done by name and reflection.
 *
 * The renderer captures one world-space gem point per entity id. That distinction
 * matters: the first-person pass runs after every entity and used to overwrite a
 * single shared slot with the player's gem, so Frieren's beam looked up the wrong
 * id, missed, and fell back to the addon's muzzle at sleeve height.
 */
@Mixin(targets = "com.frierenvoid.ZoltraakEntity", remap = false)
public abstract class ZoltraakBeamMixin {

    private static final org.slf4j.Logger LOG =
            org.slf4j.LoggerFactory.getLogger("Frieren/beam");

    /** A gem captured more than this many ticks ago is not trusted. */
    private static final int MAX_ANCHOR_AGE = 3;

    private static int gemLog;
    private static int fallbackLog;

    @Shadow
    public abstract int casterId();

    /** The beam's caster, resolved by name so this class stays Minecraft-free. */
    private Object beamCaster() throws Throwable {
        Object self = this;
        Object level = self.getClass().getMethod("level").invoke(self);
        return level.getClass().getMethod("getEntity", int.class)
                .invoke(level, this.casterId());
    }

    private static boolean isFrieren(Object caster) {
        return caster != null
                && caster.getClass().getName().equals("com.mak.frieren.entity.FrierenEntity");
    }

    private static int entityId(Object caster) throws Throwable {
        return (Integer) caster.getClass().getMethod("getId").invoke(caster);
    }

    /**
     * The crystal point captured from the same pose stack that drew the staff.
     * Returns null before the first rendered frame, when the point is stale, or
     * when it has drifted away from the caster (entity ids get reused).
     */
    private static Object gemAnchor(Object caster) throws Throwable {
        int id = entityId(caster);
        Class<?> renderer = Class.forName("com.mak.frieren.client.StaffItemRenderer");

        Object anchor = renderer.getMethod("getBeamAnchor", int.class).invoke(null, id);
        if (anchor == null) return null;

        int age = (Integer) renderer.getMethod("getBeamAnchorAge", int.class)
                .invoke(null, id);
        if (age > MAX_ANCHOR_AGE) return null;

        Class<?> vec = Class.forName("net.minecraft.world.phys.Vec3");
        Object here = caster.getClass().getMethod("position").invoke(caster);
        double away = (Double) vec.getMethod("distanceToSqr", vec).invoke(anchor, here);
        if (away >= 25.0D) return null;

        return anchor;
    }

    @Inject(method = "visualDirection(F)Lnet/minecraft/world/phys/Vec3;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void frieren$beamAtTarget(float partial, CallbackInfoReturnable<Object> cir) {
        try {
            Object self = this;
            Object caster = beamCaster();

            // Her aim is a stored world point; the addon's default is the caster's
            // view vector, which still leaves the shot pointing from the sleeve.
            if (!isFrieren(caster)) return;

            Object aim = caster.getClass().getMethod("beamAim").invoke(caster);
            if (aim == null) return;

            // This goes through our own visualOrigin injection, so the direction
            // is measured from the exact crystal the beam is drawn from.
            Object origin = self.getClass().getMethod("visualOrigin", float.class)
                    .invoke(self, partial);
            if (origin == null) return;

            Class<?> vecClass = Class.forName("net.minecraft.world.phys.Vec3");
            Object dir = vecClass.getMethod("subtract", vecClass).invoke(aim, origin);
            Object norm = vecClass.getMethod("normalize").invoke(dir);
            cir.setReturnValue(norm);
        } catch (Throwable ignored) {
            // Leave the addon's direction in place.
        }
    }

    @Inject(method = "visualOrigin(F)Lnet/minecraft/world/phys/Vec3;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void frieren$beamFromStaff(float partial, CallbackInfoReturnable<Object> cir) {
        try {
            Object caster = beamCaster();
            if (caster == null) return;

            // Any caster whose staff we actually rendered can use the gem. That
            // covers Frieren and the player holding the same staff.
            Object anchor = gemAnchor(caster);
            if (anchor != null) {
                if (++gemLog % 120 == 1) {
                    Object tip = "n/a";
                    try {
                        tip = caster.getClass().getMethod("staffTip").invoke(caster);
                    } catch (Throwable absent) {
                        // Players have no FrierenEntity.staffTip(); the gem is enough.
                    }
                    Object here = caster.getClass().getMethod("position").invoke(caster);
                    float yaw = (Float) caster.getClass().getMethod("getYRot").invoke(caster);
                    LOG.info("Zoltraak origin: caster={} id={} pos={} yaw={} gem={} staffTip={}",
                            caster.getClass().getSimpleName(), entityId(caster),
                            here, yaw, anchor, tip);
                }
                cir.setReturnValue(anchor);
                return;
            }

            // Before the first frame, or once she is off screen, the server-side
            // estimate is still better than no beam at all. Only our own entity
            // has that estimate.
            if (!isFrieren(caster)) return;

            if (++fallbackLog % 120 == 1) {
                LOG.warn("Zoltraak origin: no fresh crystal anchor id={}; using staffTip",
                        entityId(caster));
            }
            cir.setReturnValue(caster.getClass().getMethod("staffTip").invoke(caster));
        } catch (Throwable ignored) {
            // Leave the beam where the addon put it.
        }
    }
}
