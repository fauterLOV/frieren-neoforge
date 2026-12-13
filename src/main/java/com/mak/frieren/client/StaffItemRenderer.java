package com.mak.frieren.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Our own staff mesh, drawn as a held item.
 *
 * For builtin/entity items the game does not apply the model's display block, so
 * the transforms are applied here — copied from vanilla's item/handheld:
 * rotation [0,-90,55], translation [0,4,0.5] and scale 0.85. The mesh is 2.56
 * blocks tall, so an extra 0.78 brings it to the two blocks a staff should have.
 * Values are editable in config/frieren/staff_render.json.
 */
public class StaffItemRenderer extends BlockEntityWithoutLevelRenderer {

    /**
     * Set while her entity is being drawn. Item rendering has no entity reference,
     * so this is how the staff knows it is in the middle of a cast.
     */
    /**
     * Client-side cast clock for the player holding the staff.
     *
     * The shape lives in StaffRenderConfig (castRise/castHold/castFall) so it can
     * be changed and inspected without a rebuild: "the staff jerks" used to be a
     * question only a recompile could answer.
     */
    private static int playerCastStart = -1000;

    private static int beatRise() { return Math.max(1, StaffRenderConfig.castRise); }
    private static int beatHold() { return Math.max(0, StaffRenderConfig.castHold); }
    private static int beatFall() { return Math.max(1, StaffRenderConfig.castFall); }
    private static int beatTotal() { return beatRise() + beatHold() + beatFall(); }

    public static void beginPlayerCast() {
        if (!StaffRenderConfig.castBeat) return;

        net.minecraft.world.entity.player.Player player = Minecraft.getInstance().player;
        if (player == null) return;

        // A second click while the beat is still playing must not restart it.
        // Spamming the button is normal here: the addon refuses a new Zoltraak
        // while the previous beam is still in the air, so the player clicks
        // again and again, and every one of those clicks used to rewind the
        // animation to upright.
        if (player.tickCount - playerCastStart < beatTotal()) return;
        playerCastStart = player.tickCount;
    }

    /**
     * 0 at rest, 1 while the shaft is levelled; smooth at both ends.
     *
     * Public because the player's arm has to lift with it: her model raises the
     * arm in FrierenModel, and that is the whole reason her cast reads as aiming
     * while the player's staff — held in an arm that never moved — looked like it
     * was spinning on its own. PlayerAimPoseMixin applies the same numbers.
     */
    public static float playerCastPhase() {
        if (!StaffRenderConfig.castBeat) return 0.0F;

        net.minecraft.world.entity.player.Player player = Minecraft.getInstance().player;
        if (player == null) return 0.0F;

        int rise = beatRise();
        int hold = beatHold();
        int fall = beatFall();
        int total = rise + hold + fall;

        int elapsed = player.tickCount - playerCastStart;
        if (elapsed < 0 || elapsed >= total) return 0.0F;

        if (elapsed < rise) return elapsed / (float) rise;
        if (elapsed < rise + hold) return 1.0F;
        return (total - elapsed) / (float) fall;
    }

    /**
     * One line describing everything the staff is doing right now.
     *
     * /frieren staff info prints this. It exists because diagnosing "the staff
     * twitches" from screenshots alone took an hour of guessing at matrices; the
     * answer is almost always visible in the live numbers.
     */
    public static String describe() {
        StaffRenderConfig.ensureLoaded();

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) return "Посох: настройки рендера доступны только на клиенте";

        net.minecraft.client.player.LocalPlayer player = minecraft.player;
        int elapsed = player == null ? -1 : player.tickCount - playerCastStart;
        float phase = playerCastPhase();

        StaffModel mesh = StaffModel.peek();
        String where = mesh == null ? "ещё не загружена"
                : mesh.source() + " (" + String.format(java.util.Locale.ROOT, "%.2f", mesh.heightBlocks()) + " бл)";

        return "Посох: scale=" + StaffRenderConfig.scale
                + " mesh=" + where
                + " rest=" + StaffRenderConfig.PLAYER.restTilt + "° cast=" + StaffRenderConfig.PLAYER.castTilt + "°"
                + " сдвиг=(" + StaffRenderConfig.PLAYER.tpX + ", " + StaffRenderConfig.PLAYER.tpY + ", "
                + StaffRenderConfig.PLAYER.tpZ + ")"
                + " | beat=" + (StaffRenderConfig.castBeat
                        ? beatRise() + "/" + beatHold() + "/" + beatFall() + " тик"
                        : "выключен")
                + " | сейчас: фаза=" + String.format(java.util.Locale.ROOT, "%.2f", phase)
                + " тик=" + elapsed
                + " | 1 лицо: scale=" + StaffRenderConfig.fpScale
                + " сдвиг=(" + StaffRenderConfig.fpX + ", " + StaffRenderConfig.fpY + ", "
                + StaffRenderConfig.fpZ + ")"
                + " поворот=(" + StaffRenderConfig.fpRotX + ", " + StaffRenderConfig.fpRotY + ", "
                + StaffRenderConfig.fpRotZ + ")"
                + " каст=" + StaffRenderConfig.fpCastTilt + "°";
    }

    /**
     * Who the staff currently being drawn belongs to, and how far into their cast
     * they are.
     *
     * This used to be three public statics — renderingFrieren, casting, castPose —
     * set by her renderer and read here. Both holders share one transform path,
     * but they shared the *state* too: anything that left a flag set made the
     * player's staff render with her pose, or the other way round. A scoped value
     * cannot leak, and the holder is cleared in a finally block.
     */
    private record Holder(boolean frieren, float phase, int entityId) {}

    private static final ThreadLocal<Holder> HOLDER = new ThreadLocal<>();

    public static void pushHolder(boolean frieren, float phase, int entityId) {
        HOLDER.set(new Holder(frieren, phase, entityId));
    }

    public static void popHolder() {
        HOLDER.remove();
    }

    /** True while her staff is the one being drawn. */
    public static boolean renderingFrieren() {
        Holder holder = HOLDER.get();
        return holder != null && holder.frieren();
    }

    /**
     * World-space centre of the gem, captured from the actual item pose.
     * The beam uses this instead of recomputing an approximate offset.
     */
    private static boolean poseReported;
    private static String lastDrawKey;
    private static int drawCount;

    private static void reportDraw(boolean frieren, ItemDisplayContext context,
                                   StaffRenderConfig.Pose shape) {
        String key = (frieren ? "frieren" : "player") + "/" + context;
        drawCount++;

        if (!key.equals(lastDrawKey) || drawCount % 60 == 0) {
            lastDrawKey = key;
            com.mak.frieren.FrierenMod.LOG.info(
                    "Staff draw: holder={} context={} camera={} animFirstPersonPass={} rest={} cast={} legacy={}",
                    frieren ? "frieren" : "player", context,
                    net.minecraft.client.Minecraft.getInstance().options.getCameraType(), firstPersonPass(),
                    shape.restTilt, shape.castTilt, shape.legacy);
        }
    }

    /** player-animation-lib's own flag; read reflectively so the mod stays optional. */
    private static String firstPersonPass() {
        try {
            Class<?> mode = Class.forName("dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode");
            return String.valueOf(mode.getMethod("isFirstPersonPass").invoke(null));
        } catch (Throwable absent) {
            return "n/a";
        }
    }

    /**
     * World-space gem centres, one per staff that was drawn.
     *
     * This used to be a single (pos, id) pair. That broke third person in a very
     * specific way: OwnFirstPersonArm runs at AFTER_ENTITIES and writes the
     * player's gem at the end of every frame. On the next frame the beam asked
     * for Frieren's id, found the player's id in the slot, and fell back to the
     * addon's palm muzzle — so the shot left her sleeve even though the crystal
     * was drawn correctly. Keeping the anchors keyed by entity makes the two
     * holders independent no matter which pass runs last.
     */
    private record BeamAnchor(net.minecraft.world.phys.Vec3 pos, long tick) {}

    private static final java.util.Map<Integer, BeamAnchor> BEAM_ANCHORS =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static net.minecraft.client.multiplayer.ClientLevel anchorLevel;

    /** Beam renderers read this only while the client level exists. */
    private static long anchorClock() {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level != anchorLevel) {
            BEAM_ANCHORS.clear();
            anchorLevel = level;
        }
        return level == null ? -1L : level.getGameTime();
    }

    private static void putBeamAnchor(net.minecraft.world.phys.Vec3 pos, int entityId) {
        if (pos == null || entityId == Integer.MIN_VALUE) return;
        long tick = anchorClock();
        BEAM_ANCHORS.put(entityId, new BeamAnchor(pos, tick));

        // Bounded: entity ids are reused, and a long session must not accumulate
        // one stale Vec3 per despawned mob.
        if (BEAM_ANCHORS.size() > 16) {
            long now = anchorClock();
            java.util.Iterator<java.util.Map.Entry<Integer, BeamAnchor>> it =
                    BEAM_ANCHORS.entrySet().iterator();
            while (it.hasNext()) {
                BeamAnchor a = it.next().getValue();
                if (now >= 0 && a.tick() >= 0 && now - a.tick() > 200L) it.remove();
            }
            while (BEAM_ANCHORS.size() > 16) {
                java.util.Iterator<java.util.Map.Entry<Integer, BeamAnchor>> oldest =
                        BEAM_ANCHORS.entrySet().iterator();
                java.util.Map.Entry<Integer, BeamAnchor> victim = oldest.next();
                long victimTick = victim.getValue().tick();
                while (oldest.hasNext()) {
                    java.util.Map.Entry<Integer, BeamAnchor> e = oldest.next();
                    long candidateTick = e.getValue().tick();
                    if (candidateTick < victimTick) {
                        victim = e;
                        victimTick = candidateTick;
                    }
                }
                BEAM_ANCHORS.remove(victim.getKey());
            }
        }
    }

    public static net.minecraft.world.phys.Vec3 getBeamAnchor(int entityId) {
        anchorClock();
        BeamAnchor anchor = BEAM_ANCHORS.get(entityId);
        return anchor == null ? null : anchor.pos();
    }

    /** Age in game ticks, so a stale anchor cannot drag a beam across the world. */
    public static int getBeamAnchorAge(int entityId) {
        anchorClock();
        BeamAnchor anchor = BEAM_ANCHORS.get(entityId);
        if (anchor == null || anchor.tick() < 0) return Integer.MAX_VALUE;
        long now = anchorClock();
        if (now < 0) return 0;
        return (int) Math.max(0L, now - anchor.tick());
    }

    /** For a caller that knows better than the gem where the shot starts. */
    public static void setBeamAnchor(net.minecraft.world.phys.Vec3 pos, int entityId) {
        putBeamAnchor(pos, entityId);
    }

    /**
     * Entity and item pose stacks are camera-relative: the renderer translates by
     * entity position minus camera position. gemWorld() therefore returns a point
     * in world axes but beside the camera, not the real world point. Adding the
     * camera position once is what makes the beam start at the rendered crystal.
     */
    private static net.minecraft.world.phys.Vec3 cameraPosition() {
        return net.minecraft.client.Minecraft.getInstance()
                .getEntityRenderDispatcher().camera.getPosition();
    }

    /** For the level pass: it draws the staff, so it owns the anchor too. */
    public static void captureAnchorFrom(PoseStack pose, int entityId) {
        putBeamAnchor(gemWorld(pose).add(cameraPosition()), entityId);
    }

    /** Overload for a caller that already has the exact camera position. */
    public static void captureAnchorFrom(PoseStack pose, int entityId,
                                          net.minecraft.world.phys.Vec3 cameraPosition) {
        putBeamAnchor(gemWorld(pose).add(cameraPosition), entityId);
    }

    private static void captureAnchor(PoseStack pose, int entityId) {
        putBeamAnchor(gemWorld(pose).add(cameraPosition()), entityId);
    }

    /** The staff being drawn belongs to this entity, or to the local player. */
    private static int holderId() {
        Holder holder = HOLDER.get();
        if (holder != null) return holder.entityId();

        var player = Minecraft.getInstance().player;
        return player == null ? Integer.MIN_VALUE : player.getId();
    }

    public StaffItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),
                Minecraft.getInstance().getEntityModels());
    }

    /** Used by BOTH the renderer and the contact solver: no duplicated chain. */
    public static StaffPoseMath.Placement placement(StaffRenderConfig.Pose shape, boolean frieren) {
        float size = StaffRenderConfig.scale * (frieren ? 1.0F / FrierenRenderer.SCALE : 1.0F);
        return new StaffPoseMath.Placement(shape.legacy, size, shape.restTilt, shape.castTilt,
                shape.castSlide, shape.tpX, shape.tpY, shape.tpZ);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                             MultiBufferSource buffer, int light, int overlay) {
        StaffRenderConfig.ensureLoaded();

        pose.pushPose();

        // One path for both holders. The only thing that differs is where the
        // cast phase comes from, and that is read from the scoped holder rather
        // than from a static the other holder could have left behind.
        Holder holder = HOLDER.get();
        boolean frieren = holder != null && holder.frieren();
        float phase = holder != null ? holder.phase() : playerCastPhase();

        boolean left = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;

        // In the inventory the staff is shown whole, tilted like a vanilla item icon.
        if (context == ItemDisplayContext.GUI || context == ItemDisplayContext.FIXED
                || context == ItemDisplayContext.GROUND) {
            pose.translate(0.5F, 0.5F, 0.5F);
            pose.mulPose(Axis.ZP.rotationDegrees(45.0F));
            pose.mulPose(Axis.YP.rotationDegrees(35.0F));
            pose.scale(0.24F, 0.24F, 0.24F);
            pose.translate(0.0F, -1.4F, 0.0F);
            StaffModel.get().renderWith(pose, buffer, light, StaffRenderConfig.thickness);
            pose.popPose();
            return;
        }

        // First person. The frame here is simply the view: +X right, +Y up,
        // -Z forward, origin at the hand (camera + 0.56, -0.52, -0.72). The
        // -0.5 that ItemRenderer adds is undone first, because our mesh is
        // built around the grip rather than around a 0..16 model cube.
        boolean firstPerson = context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;

        if (!frieren && firstPerson) {
            // The level pass owns first person when it is enabled; drawing here as
            // well would put two staffs on screen.
            if (StaffRenderConfig.fpWorldPass || StaffRenderConfig.fpOwnArm) {
                pose.popPose();
                return;
            }

            pose.translate(0.5F, 0.5F, 0.5F);

            // Nudged right and down so the shaft leaves the screen in the
            // corner instead of crossing the crosshair.
            pose.translate(StaffRenderConfig.fpX, StaffRenderConfig.fpY, StaffRenderConfig.fpZ);

            // First person leans by fpCastTilt, not castTilt. The two are not the
            // same motion: in third person the staff stays upright and the hand
            // rises, which cannot be shown here because no hand moves, so the
            // equivalent visible motion is a lean. Tying this to castTilt made the
            // staff dead still the moment castTilt went to 0.
            float fpEased = phase * phase * (3.0F - 2.0F * phase);
            pose.mulPose(Axis.ZP.rotationDegrees(StaffRenderConfig.fpRotZ));
            pose.mulPose(Axis.XP.rotationDegrees(
                    StaffRenderConfig.fpRotX + StaffRenderConfig.fpCastTilt * fpEased));
            pose.mulPose(Axis.YP.rotationDegrees(StaffRenderConfig.fpRotY));

            // The staff is 2.5 blocks long and the hand is 0.72 from the eye, so
            // at full length it fills the screen. 0.70 brings it to roughly the
            // size a vanilla sword reads at, which is what the eye expects.
            float s = StaffRenderConfig.scale * StaffRenderConfig.fpScale;
            pose.scale(s, s, s);

            // Same anchor as third person: without it the beam starts at the hand,
            // because the mixin's fallback calls staffTip(), which only her entity
            // has — for the player that lookup throws and the addon's own origin is
            // used.
            captureAnchor(pose, holderId());

            StaffModel.get().renderWith(pose, buffer, light, StaffRenderConfig.thickness);
            pose.popPose();
            return;
        }

        // Third person: her hand and the player's share one pose, because both are
        // player-model arms and the frame is literally the same.
        //
        // The game's own chain, read off ItemInHandLayer and ItemRenderer, is
        //   translateToHand -> Rx(-90) -> Ry(180) -> T(1/16, 0.125, -0.625)
        //   -> T(-0.5, -0.5, -0.5)
        // which puts mesh +Y along the arm's +Z, i.e. horizontal. That is why the
        // staff lay across the chest. Undoing the -0.5 puts the origin back at the
        // palm, and Rx(+90) turns the shaft upright again; the cast beat then
        // swings it down to level, aiming where she is looking.
        pose.translate(0.5F, 0.5F, 0.5F);
        StaffRenderConfig.Pose shape = StaffRenderConfig.of(frieren);

        // What the renderer actually sees, and from where. Logged on every context
        // change and then as a slow heartbeat: a missing line during a cast means
        // the staff is not being drawn at all, which is a different fault from
        // being drawn somewhere invisible.
        reportDraw(frieren, context, shape);

        // This exact matrix also drives StaffHandFit and the Java pose tests.
        pose.mulPose(StaffPoseMath.meshTransform(placement(shape, frieren), phase));

        // Capture the gem in world space before drawing. The matrix here already
        // includes her body transform and the wrist pose, so this is exactly where
        // the crystal appears on screen.
        if (context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            captureAnchor(pose, holderId());
        }

        StaffModel.get().renderWith(pose, buffer, light, StaffRenderConfig.thickness);

        pose.popPose();
    }

    /** Converts the gem's mesh centre through the current pose stack. */
    private static net.minecraft.world.phys.Vec3 gemWorld(PoseStack pose) {
        // Both numbers come from the mesh that is actually loaded, so a remodelled
        // staff still anchors the beam on its own crystal instead of on a constant.
        StaffModel mesh = StaffModel.get();
        float unit = mesh.unit();

        org.joml.Vector4f point = new org.joml.Vector4f(
                -2.5F * unit, mesh.gemY() * unit, 0.0F, 1.0F);
        point.mul(pose.last().pose());

        return new net.minecraft.world.phys.Vec3(point.x, point.y, point.z);
    }
}
