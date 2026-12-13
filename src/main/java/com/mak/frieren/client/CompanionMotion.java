package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.entity.FrierenEntity;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.model.EntityModel;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.function.Function;

/** Client-only view of the companion. Never added to a level or the player list. */
final class CompanionMotion {
    static final float WALK_PREVIEW_SPEED = .54F;
    private static final ResourceLocation FRESH = ResourceLocation.parse("freshplayerport:fresh");
    private final boolean slim;
    private boolean enabled, touch, emfEnabled;
    private Mirror mirror;
    private Method modelPose, recordAnimated, apply;
    private boolean reported, emfReported, grounded;

    CompanionMotion(boolean slim) {
        this.slim = slim;
        var mods = ModList.get();
        enabled = mods != null && mods.isLoaded("freshplayerport") && mods.isLoaded("playeranimator");
        touch = enabled && mods.isLoaded("touch_n_motion");
        emfEnabled = mods != null && mods.isLoaded("entity_model_features")
                && mods.isLoaded("entity_texture_features");
    }

    boolean animate(FrierenEntity mage, FrierenModel model, float partial) {
        grounded = false;
        if (!enabled || !(mage.level() instanceof ClientLevel level)) return false;
        try {
            if (mirror == null || mirror.level() != level || !mirror.getUUID().equals(mage.getUUID())) {
                mirror = new Mirror(level, mage, slim);
            }
            mirror.sync(mage);
            boolean animatedByEmf = emfEnabled && mirror.animateFreshAnimations(model, partial);
            if (animatedByEmf) {
                if (!emfReported) {
                    FrierenMod.LOG.info("Companion Fresh Animations EMF: active (headwear bone bridged to Frieren hair locks)");
                    emfReported = true;
                }
            } else if (!mirror.animate(model, partial)) return false;
            grounded = touch && mage.onGround() && !mage.isSleeping() && !mage.isPassenger();
            if (!reported) {
                FrierenMod.LOG.info("Companion Fresh Player Port: active");
                reported = true;
            }
            return true;
        } catch (RuntimeException | LinkageError ex) {
            enabled = false;
            FrierenMod.LOG.warn("Companion Fresh layer unavailable, using vanilla movement", ex);
            return false;
        }
    }

    // Fresh Touch normally runs on the player's model matrix just before drawing.
    void ground(PoseStack pose, FrierenModel model) {
        if (!grounded) return;
        grounded = false;
        try {
            boolean first = modelPose == null;
            if (first) {
                Class<?> api = Class.forName("strm.touchnmotion.footgrounding.compat.FootGrounding");
                modelPose = api.getMethod("modelPose", AbstractClientPlayer.class, PoseStack.class);
                recordAnimated = api.getMethod("recordAnimated", UUID.class, Function.class);
                apply = api.getMethod("apply", UUID.class, Function.class);
            }
            Function<String,ModelPart> parts = name -> switch (name) {
                case "right_leg" -> model.rightLeg;
                case "left_leg" -> model.leftLeg;
                case "right_arm" -> model.rightArm;
                case "left_arm" -> model.leftArm;
                case "head" -> model.head;
                case "body", "torso" -> model.body;
                default -> null;
            };
            modelPose.invoke(null, mirror, pose);
            recordAnimated.invoke(null, mirror.getUUID(), parts);
            apply.invoke(null, mirror.getUUID(), parts);
            if (first) FrierenMod.LOG.info("Companion Fresh Touch: foot grounding active");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            touch = false;
            FrierenMod.LOG.warn("Companion Fresh Touch grounding unavailable", ex);
        }
    }

    // Isolate references to optional Player Animator classes from standalone installs.
    private static final class Mirror extends RemotePlayer {
        private final AnimationApplier fresh;
        private final PlayerSkin skin;
        private int lastWalk = -1;
        private Method emfAnimated, emfEntity, emfAnimate;
        private boolean emfFailureReported;

        Mirror(ClientLevel level, FrierenEntity mage, boolean slim) {
            super(level, new GameProfile(mage.getUUID(), "Frieren"));
            skin = new PlayerSkin(FrierenSkinLoader.current(), null, null, null,
                    slim ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE, false);
            var layer = PlayerAnimationAccess.getPlayerAssociatedData(this).get(FRESH);
            fresh = layer == null ? null : new AnimationApplier(layer);
        }

        @Override public PlayerSkin getSkin() { return skin == null ? super.getSkin() : skin; }

        void sync(FrierenEntity f) {
            tickCount = f.tickCount;
            setPos(f.position());
            xo = f.xo; yo = f.yo; zo = f.zo;
            xOld = f.xOld; yOld = f.yOld; zOld = f.zOld;
            setDeltaMovement(f.getDeltaMovement());
            setYRot(f.getYRot()); setXRot(f.getXRot());
            xRotO = f.xRotO; yRotO = f.yRotO;
            yHeadRot = f.yHeadRot; yHeadRotO = f.yHeadRotO;
            yBodyRot = f.yBodyRot; yBodyRotO = f.yBodyRotO;
            boolean preview = f.testPose() == FrierenEntity.TestPose.WALK;
            setOnGround(preview || f.onGround());
            setSprinting(!preview && f.isSprinting()); setSwimming(f.isSwimming());
            setShiftKeyDown(f.isCrouching()); setPose(f.getPose());
            wasTouchingWater = f.isInWater();
            hurtTime = f.hurtTime;
            swinging = f.swinging; swingingArm = f.swingingArm;
            attackAnim = f.attackAnim; oAttackAnim = f.oAttackAnim;
            if (f.isSleeping()) setSleepingPos(f.getSleepingPos().orElseThrow());
            else if (isSleeping()) clearSleepingPos();
            if (preview) {
                // Inspection freezes the real mob. Supply a walking player to both
                // Fresh backends without moving the mob or changing its navigation.
                var step = getForward().scale(WALK_PREVIEW_SPEED / 4);
                setDeltaMovement(step);
                xo = xOld = getX() - step.x;
                zo = zOld = getZ() - step.z;
            }
            if (lastWalk != tickCount) {
                float speed = preview ? WALK_PREVIEW_SPEED : f.walkAnimation.speed();
                int ticks = Math.clamp(tickCount - lastWalk, 1, 4);
                for (int i = 0; i < ticks; i++) walkAnimation.update(speed, 1);
                lastWalk = tickCount;
            }
        }

        boolean animate(FrierenModel model, float partial) {
            if (fresh == null || !fresh.isActive()) return false;
            fresh.setTickDelta(partial);
            fresh.updatePart("head", model.head);
            fresh.updatePart("torso", model.body);
            fresh.updatePart("rightArm", model.rightArm);
            fresh.updatePart("leftArm", model.leftArm);
            fresh.updatePart("rightLeg", model.rightLeg);
            fresh.updatePart("leftLeg", model.leftLeg);
            return true;
        }

        /**
         * FA+Player is an EMF CEM player model, not a Player Animator clip. Ask
         * EMF to evaluate that actual resource-pack model for our player mirror,
         * then transfer its vanilla body-part transforms to Frieren's matching
         * player skeleton. Her custom cast/sit poses are kept by the caller.
         */
        boolean animateFreshAnimations(FrierenModel target, float partial) {
            try {
                if (emfAnimated == null) {
                    Class<?> api = Class.forName("traben.entity_model_features.EMFAnimationApi");
                    emfAnimated = api.getMethod("isModelAnimatedByEMF", EntityModel.class);
                    emfEntity = api.getMethod("emfEntityOf", net.minecraft.world.entity.Entity.class);
                    emfAnimate = api.getMethod("animateModelForEntity",
                            Class.forName("traben.entity_model_features.utils.EMFEntity"), EntityModel.class, boolean.class);
                }
                Object renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(this);
                if (!(renderer instanceof LivingEntityRenderer<?, ?> living)) return false;
                EntityModel<?> playerModel = living.getModel();
                if (!(playerModel instanceof net.minecraft.client.model.PlayerModel<?> player)
                        || !Boolean.TRUE.equals(emfAnimated.invoke(null, playerModel))) return false;

                float age = tickCount + partial;
                ((net.minecraft.client.model.PlayerModel) player).setupAnim(this,
                        walkAnimation.position(partial), walkAnimation.speed(partial), age,
                        net.minecraft.util.Mth.wrapDegrees(yHeadRot - yBodyRot), getXRot());
                Object emfView = emfEntity.invoke(null, this);
                if (!Boolean.TRUE.equals(emfAnimate.invoke(null, emfView, playerModel, false))) return false;
                target.copyFreshPoseFrom(player);
                return true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                if (!emfFailureReported) {
                    FrierenMod.LOG.warn("Fresh Animations EMF player model unavailable; falling back to Fresh Player Port", ex);
                    emfFailureReported = true;
                }
                return false;
            }
        }
    }
}
