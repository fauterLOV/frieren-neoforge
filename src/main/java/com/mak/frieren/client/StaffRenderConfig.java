package com.mak.frieren.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mak.frieren.FrierenMod;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Staff placement, editable at runtime.
 *
 * Values are editable in config/frieren/staff_render.json, and /frieren staff info
 * prints the live state. It exists because "the staff is crooked" can otherwise
 * only be answered with a rebuild.
 *
 * The pose is held in two separate {@link Pose} instances, one per holder. The
 * drawing code is a single path and reads whichever one it was handed, so the two
 * cannot leak into each other — and, just as important, editing the player's pose
 * no longer moves hers. Shared numbers were the reason a change made for the
 * player silently rotated Frieren's staff as well.
 */
public final class StaffRenderConfig {

    /** Length multiplier on the 2.56-block mesh. 0.85 is about two blocks. */
    public static float scale = 0.85F;

    /** How thin the shaft is drawn. */
    public static float thickness = 0.50F;

    /**
     * Where the free hand meets the shaft in third person, in blocks above the
     * grip. StaffHandFit solves the arm position against the real shaft, so this
     * is the only number needed — the old leftCastX/Y/Z guesses are cosmetic.
     */
    public static float tpLeftShaft = 0.45F;

    /**
     * Anime-style torso twist during a third-person cast, degrees. Positive
     * brings the left shoulder forward. The arms rotate and move with it, so
     * the two-handed pose stays attached instead of looking like a floating arm.
     */
    public static float tpTorsoYaw = 12.0F;

    /** Shift of the whole first-person rig in view space; negative is left. */
    public static float fpSceneX = 0.0F;

    // ------------------------------------------------------------- cast beat
    /**
     * Whether the cast beat runs at all.
     */
    public static boolean castBeat = true;

    /**
     * Three-beat catch curve for the free hand: swing past the shaft, draw back,
     * then close the wrist. Off falls back to a plain rest-to-aim lerp.
     */
    public static boolean catchCurve = true;

    /** How far past the grip the hand swings, 1 means no overshoot. */
    public static float catchWindup = 1.60F;

    /** Cast phase at which the wrist starts closing, 0..1. */
    public static float catchGripLag = 0.35F;

    /**
     * Whether we animate the player's arm at all.
     *
     * Iron's drives the same model through player-animation-lib, and two systems
     * writing rightArm.xRot fight: whichever runs last wins, and the result reads
     * as a stutter. The staff itself is ours and never conflicts, so this switch
     * only covers the arm and torso.
     */
    public static boolean castArmPose = true;

    /** Ticks swinging from rest to aimed. Too short reads as a snap. */
    public static int castRise = 8;

    /** Ticks held aimed. */
    public static int castHold = 6;

    /** Ticks returning to rest. */
    public static int castFall = 10;

    // ----------------------------------------------------------- first person
    /**
     * Draw the first-person staff in the level pass rather than the hand pass.
     *
     * player-animation-lib cancels the hand pass when its first-person mode is on,
     * which is what Iron's cast does, so the staff vanishes there. This puts it in
     * the same pass as that arm instead. Off by default; see StaffWorldPass.
     */
    public static boolean fpWorldPass = false;

    /**
     * Attach the first-person staff to the arm frame captured from the entity pass.
     *
     * player-animation-lib drives that arm and exposes no matrix; reading the posed
     * ModelPart is the only way to follow it. Off falls back to fixed offsets.
     */
    public static boolean fpFollowArm = true;

    /**
     * Draw our own first-person arm instead of letting Iron's do it.
     *
     * Vanilla's renderHand zeroes the arm's xRot before drawing, so a lifting arm
     * cannot ride on it; the part is drawn here directly, with the same skin and
     * sleeve render types vanilla uses. Needs showFirstPersonArms=false on Iron's
     * side, otherwise two arms are drawn.
     */
    public static boolean fpOwnArm = false;

    /** Nudges our own first-person arm toward the centre of the screen, in blocks. */
    public static float fpArmX = 0.0F;
    /** Where the same hand ends up at the staff grip during a cast. */
    public static float fpArmXCast = -0.25F;
    public static float fpArmY = -0.24F;
    public static float fpArmZ = 0.0F;

    /** Extra pitch on the arm part, degrees. Positive tips the hand lower. */
    public static float fpArmPitch = 12.0F;

    /**
     * Extra pitch added to the right arm as the cast rises, degrees. This is the
     * aiming lift of the staff hand; the free hand's catch rides on top of it.
     */
    public static float fpRightAim = 22.0F;

    /**
     * Turn around the arm's own long axis, degrees. In the player model the arm
     * runs along local Y, so this is yRot: it rolls the palm without moving the
     * hand's position, which is what "поворот вокруг своей оси" needs.
     */
    public static float fpArmTwist = 0.0F;

    /**
     * Draw a second (left) hand in the same first-person pass as the staff arm.
     * It is our own draw on our own PoseStack, so no animation-mod matrix is read
     * and nothing new can conflict with them. Toggle off instantly if disliked.
     */
    public static boolean fpLeftHand = true;

    /** Mirrored-chain offsets for the left hand, in blocks. */
    public static float fpLeftX = 0.0F;
    public static float fpLeftY = 0.0F;
    public static float fpLeftZ = 0.0F;

    /**
     * Where the free hand waits just before a cast, relative to the right grip
     * in view space. Down/right keeps it out of the centre until it travels to
     * the shaft.
     */
    public static float fpLeftStowX = -0.30F;
    public static float fpLeftStowY = -0.25F;
    public static float fpLeftStowZ = 0.05F;

    /** Distance up the shaft, from the right grip, where the left hand holds. */
    public static float fpLeftShaft = 0.35F;

    /**
     * How much the staff swings toward the view direction during a cast. 1 aims
     * the gem at the crosshair; 0 keeps the fixed rest-to-cast angle only.
     */
    public static float fpStaffAim = 1.0F;

    /** Left-hand pose at rest and at cast, degrees; lerped by the cast phase. */
    public static float fpLeftRestPitch = -10.0F;
    public static float fpLeftRestYaw = 0.0F;
    public static float fpLeftRestTwist = 0.0F;
    public static float fpLeftCastPitch = -55.0F;
    public static float fpLeftCastYaw = 25.0F;
    public static float fpLeftCastTwist = 0.0F;

    /**
     * Grip point inside the animated hand, measured along the arm part's own axes.
     * The part origin is near the shoulder; the visible hand is about twelve model
     * pixels down the arm, hence the 12/16 default. These ride the same matrix as
     * the arm, so changing the view cannot make the staff slip out of the hand.
     */
    public static float fpGripX = 0.0F;
    public static float fpGripY = 12.0F / 16.0F;
    public static float fpGripZ = 0.0F;

    /**
     * Staff orientation inside the hand frame, degrees. The staff is drawn on the
     * arm's own matrix, so -90 used to send the gem into the screen; small values
     * lay the shaft along the forearm instead, which is the held pose we want.
     */
    public static float fpStaffRotX = -70.0F;
    public static float fpStaffRotY = 0.0F;
    public static float fpStaffRotZ = 0.0F;

    /**
     * Staff angle at rest, in the same hand frame. At rest the shaft stands upright
     * (like her staff in the reference); during a cast it swings to fpStaffRot*,
     * which lays it along the forearm. The two are interpolated by the cast beat.
     *
     * With the current arm chain, X=-19.4 / Z=51 makes the mesh's +Y point straight
     * up the view, i.e. a vertical staff in first person.
     */
    public static float fpStaffRestRotX = -19.4F;
    public static float fpStaffRestRotY = 0.0F;
    public static float fpStaffRestRotZ = 51.0F;

    public static float fpScale = 0.85F;
    public static float fpX = 0.0F;
    public static float fpY = 0.0F;
    public static float fpZ = -0.05F;
    public static float fpRotX = -90.0F;
    public static float fpRotY = 0.0F;
    public static float fpRotZ = 0.0F;
    public static float fpCastTilt = 0.0F;

    /**
     * One holder's pose.
     *
     * restTilt: shaft angle in the hand frame. 0 lays it along the palm, 90 stands
     * it up. castTilt: where it ends at the shot. The two only make sense as a
     * pair — on the rig, `tilt = armDeg` lies the shaft level and
     * `tilt = armDeg + 90` stands it up, so the arm angle and the swing have to
     * agree or the staff drifts to a different angle by the end of the beat.
     */
    public static final class Pose {
        public float restTilt = 90.0F;
        public float castTilt = 10.0F;

        /** Arm pitch at rest, radians. Negative is forward. */
        /**
         * Draw the staff with the pre-restTilt transform, exactly as the 11:00 build
         * did: translate, roll 55, yaw -90, then the old Rz/Rx cast beat. Ignores
         * restTilt and castTilt entirely.
         *
         * Kept because that is the look the model was authored against, and it is
         * not reachable through the tilt knobs: 55 and -90 are a roll and a yaw,
         * not a pitch.
         */
        public boolean legacy = false;

        public float armBase = -0.35F;
        /** Extra pitch at the shot, radians. */
        public float armSwing = 1.00F;
        /** How far the arm swings outward, radians. */
        public float armOut = 0.12F;

        /**
         * How far the staff slides back along its own axis at the shot, in blocks.
         *
         * The hand reaches forward while the shaft slides back, so the grip ends up
         * nearer the head — visually the hand meets the ring instead of the shaft
         * hanging off the palm.
         */
        public float castSlide = 0.35F;

        /** Grip offset inside the hand frame. */
        public float tpX = 0.0F;
        public float tpY = 0.0F;
        public float tpZ = 0.0F;

        // ---- third-person free (left) hand ----
        /** Left-arm angles at rest and at the shot, radians, in the model's own axes. */
        public float leftRestX = -0.18F;
        public float leftRestY = 0.0F;
        public float leftRestZ = -0.06F;
        public float leftCastX = -0.70F;
        public float leftCastY = 1.00F;
        public float leftCastZ = -1.60F;

        /** Whether the free hand comes across to support the staff in third person. */
        public boolean leftHand = true;

        public float armX(float eased) { return armBase - armSwing * eased; }
        public float armZ(float eased) { return armOut * eased; }

        /**
         * Free-hand angles through the catch curve. The arm channels use the
         * overshooting reach; yaw uses the delayed grip so the wrist closes last.
         */
        public float leftArmX(float phase) {
            return leftRestX + (leftCastX - leftRestX) * catchReach(phase);
        }

        public float leftArmY(float phase) {
            return leftRestY + (leftCastY - leftRestY) * catchGrip(phase);
        }

        public float leftArmZ(float phase) {
            return leftRestZ + (leftCastZ - leftRestZ) * catchReach(phase);
        }

        private static float catchReach(float phase) {
            return catchCurve ? StaffCatch.reach(phase, catchWindup) : phase;
        }

        private static float catchGrip(float phase) {
            return catchCurve ? StaffCatch.grip(phase, catchGripLag) : phase;
        }
    }

    /** The player's pose: shaft level along the arm, as in her 11:00 cast. */
    public static final Pose PLAYER = new Pose();
    /** Her own pose: shaft upright, which is how she stands and casts. */
    public static final Pose FRIEREN = new Pose();

    static {
        PLAYER.restTilt = 0.0F;
        PLAYER.castTilt = -77.0F;

        FRIEREN.legacy = true;
    }

    public static Pose of(boolean frieren) {
        return frieren ? FRIEREN : PLAYER;
    }

    private StaffRenderConfig() {}

    private static boolean loaded;

    public static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve("frieren").resolve("staff_render.json");
    }

    public static void ensureLoaded() {
        if (!loaded) {
            loaded = true;
            load();
        }
    }

    public static void load() {
        Path file = path();

        try {
            if (!Files.exists(file)) {
                writeDefault(file);
                return;
            }

            String text = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();

            scale = get(root, "scale", scale);
            thickness = get(root, "thickness", thickness);
            tpLeftShaft = get(root, "tpLeftShaft", tpLeftShaft);
            tpTorsoYaw = get(root, "tpTorsoYaw", tpTorsoYaw);
            fpSceneX = get(root, "fpSceneX", fpSceneX);

            castBeat = get(root, "castBeat", castBeat);
            catchCurve = get(root, "catchCurve", catchCurve);
            catchWindup = get(root, "catchWindup", catchWindup);
            catchGripLag = get(root, "catchGripLag", catchGripLag);
            castArmPose = get(root, "castArmPose", castArmPose);
            castRise = (int) get(root, "castRise", castRise);
            castHold = (int) get(root, "castHold", castHold);
            castFall = (int) get(root, "castFall", castFall);

            readPose(root, "player", PLAYER);
            readPose(root, "frieren", FRIEREN);

            fpWorldPass = get(root, "fpWorldPass", fpWorldPass);
            fpFollowArm = get(root, "fpFollowArm", fpFollowArm);
            fpOwnArm = get(root, "fpOwnArm", fpOwnArm);
            fpArmX = get(root, "fpArmX", fpArmX);
            fpArmXCast = get(root, "fpArmXCast", fpArmXCast);
            fpArmY = get(root, "fpArmY", fpArmY);
            fpArmZ = get(root, "fpArmZ", fpArmZ);
            fpArmPitch = get(root, "fpArmPitch", fpArmPitch);
            fpRightAim = get(root, "fpRightAim", fpRightAim);
            fpArmTwist = get(root, "fpArmTwist", fpArmTwist);
            fpLeftHand = get(root, "fpLeftHand", fpLeftHand);
            fpLeftX = get(root, "fpLeftX", fpLeftX);
            fpLeftY = get(root, "fpLeftY", fpLeftY);
            fpLeftZ = get(root, "fpLeftZ", fpLeftZ);
            fpLeftStowX = get(root, "fpLeftStowX", fpLeftStowX);
            fpLeftStowY = get(root, "fpLeftStowY", fpLeftStowY);
            fpLeftStowZ = get(root, "fpLeftStowZ", fpLeftStowZ);
            fpLeftShaft = get(root, "fpLeftShaft", fpLeftShaft);
            fpStaffAim = get(root, "fpStaffAim", fpStaffAim);
            fpLeftRestPitch = get(root, "fpLeftRestPitch", fpLeftRestPitch);
            fpLeftRestYaw = get(root, "fpLeftRestYaw", fpLeftRestYaw);
            fpLeftRestTwist = get(root, "fpLeftRestTwist", fpLeftRestTwist);
            fpLeftCastPitch = get(root, "fpLeftCastPitch", fpLeftCastPitch);
            fpLeftCastYaw = get(root, "fpLeftCastYaw", fpLeftCastYaw);
            fpLeftCastTwist = get(root, "fpLeftCastTwist", fpLeftCastTwist);
            fpGripX = get(root, "fpGripX", fpGripX);
            fpGripY = get(root, "fpGripY", fpGripY);
            fpGripZ = get(root, "fpGripZ", fpGripZ);
            fpStaffRotX = get(root, "fpStaffRotX", fpStaffRotX);
            fpStaffRotY = get(root, "fpStaffRotY", fpStaffRotY);
            fpStaffRotZ = get(root, "fpStaffRotZ", fpStaffRotZ);
            fpStaffRestRotX = get(root, "fpStaffRestRotX", fpStaffRestRotX);
            fpStaffRestRotY = get(root, "fpStaffRestRotY", fpStaffRestRotY);
            fpStaffRestRotZ = get(root, "fpStaffRestRotZ", fpStaffRestRotZ);
            fpScale = get(root, "fpScale", fpScale);
            fpX = get(root, "fpX", fpX);
            fpY = get(root, "fpY", fpY);
            fpZ = get(root, "fpZ", fpZ);
            fpRotX = get(root, "fpRotX", fpRotX);
            fpRotY = get(root, "fpRotY", fpRotY);
            fpRotZ = get(root, "fpRotZ", fpRotZ);
            fpCastTilt = get(root, "fpCastTilt", fpCastTilt);
        } catch (Exception e) {
            FrierenMod.LOG.warn("Could not read staff_render.json, keeping the current values", e);
        }
        sanitize();

        // Printed on every load so a past launch can be reconstructed from its log.
        // It could not be, and that cost this session an hour of guessing at what
        // an earlier build actually used.
        FrierenMod.LOG.info("Staff pose: player rest={} cast={} arm={}/{} | frieren rest={} cast={} arm={}/{} legacy={}/{}",
                PLAYER.restTilt, PLAYER.castTilt, PLAYER.armBase, PLAYER.armSwing,
                FRIEREN.restTilt, FRIEREN.castTilt, FRIEREN.armBase, FRIEREN.armSwing,
                PLAYER.legacy, FRIEREN.legacy);
    }

    /**
     * Safety rail for live-tuned values. A single mistyped `/frieren staff set`
     * used to be able to send an arm off-screen or stretch the staff; clamp
     * everything to a range that can still be drawn sensibly.
     */
    private static void sanitize() {
        scale = clamp(scale, 0.2F, 2.5F, "scale");
        thickness = clamp(thickness, 0.1F, 2.0F, "thickness");
        fpScale = clamp(fpScale, 0.2F, 2.5F, "fpScale");
        tpLeftShaft = clamp(tpLeftShaft, 0.0F, 1.5F, "tpLeftShaft");
        fpLeftShaft = clamp(fpLeftShaft, 0.0F, 1.5F, "fpLeftShaft");
        tpTorsoYaw = clamp(tpTorsoYaw, -60.0F, 60.0F, "tpTorsoYaw");
        fpSceneX = clamp(fpSceneX, -1.5F, 1.5F, "fpSceneX");
        fpStaffAim = clamp(fpStaffAim, 0.0F, 1.0F, "fpStaffAim");
        catchWindup = clamp(catchWindup, 1.0F, 2.0F, "catchWindup");
        catchGripLag = clamp(catchGripLag, 0.0F, 0.95F, "catchGripLag");
        fpArmPitch = clamp(fpArmPitch, -180.0F, 180.0F, "fpArmPitch");
        fpArmTwist = clamp(fpArmTwist, -360.0F, 360.0F, "fpArmTwist");
        fpRightAim = clamp(fpRightAim, -180.0F, 180.0F, "fpRightAim");
        fpStaffRotX = clamp(fpStaffRotX, -360.0F, 360.0F, "fpStaffRotX");
        fpStaffRotY = clamp(fpStaffRotY, -360.0F, 360.0F, "fpStaffRotY");
        fpStaffRotZ = clamp(fpStaffRotZ, -360.0F, 360.0F, "fpStaffRotZ");
        fpStaffRestRotX = clamp(fpStaffRestRotX, -360.0F, 360.0F, "fpStaffRestRotX");
        fpStaffRestRotY = clamp(fpStaffRestRotY, -360.0F, 360.0F, "fpStaffRestRotY");
        fpStaffRestRotZ = clamp(fpStaffRestRotZ, -360.0F, 360.0F, "fpStaffRestRotZ");
        fpLeftRestPitch = clamp(fpLeftRestPitch, -180.0F, 180.0F, "fpLeftRestPitch");
        fpLeftRestYaw = clamp(fpLeftRestYaw, -180.0F, 180.0F, "fpLeftRestYaw");
        fpLeftRestTwist = clamp(fpLeftRestTwist, -180.0F, 180.0F, "fpLeftRestTwist");
        fpLeftCastPitch = clamp(fpLeftCastPitch, -180.0F, 180.0F, "fpLeftCastPitch");
        fpLeftCastYaw = clamp(fpLeftCastYaw, -180.0F, 180.0F, "fpLeftCastYaw");
        fpLeftCastTwist = clamp(fpLeftCastTwist, -180.0F, 180.0F, "fpLeftCastTwist");
        fpRotX = clamp(fpRotX, -360.0F, 360.0F, "fpRotX");
        fpRotY = clamp(fpRotY, -360.0F, 360.0F, "fpRotY");
        fpRotZ = clamp(fpRotZ, -360.0F, 360.0F, "fpRotZ");
        fpCastTilt = clamp(fpCastTilt, -360.0F, 360.0F, "fpCastTilt");
        fpX = clamp(fpX, -3.0F, 3.0F, "fpX");
        fpY = clamp(fpY, -3.0F, 3.0F, "fpY");
        fpZ = clamp(fpZ, -3.0F, 3.0F, "fpZ");
        sanitizePose(PLAYER);
        sanitizePose(FRIEREN);

        fpArmX = clamp(fpArmX, -1.5F, 1.5F, "fpArmX");
        fpArmXCast = clamp(fpArmXCast, -1.5F, 1.5F, "fpArmXCast");
        fpArmY = clamp(fpArmY, -1.5F, 1.5F, "fpArmY");
        fpArmZ = clamp(fpArmZ, -1.5F, 1.5F, "fpArmZ");
        fpLeftX = clamp(fpLeftX, -1.5F, 1.5F, "fpLeftX");
        fpLeftY = clamp(fpLeftY, -1.5F, 1.5F, "fpLeftY");
        fpLeftZ = clamp(fpLeftZ, -1.5F, 1.5F, "fpLeftZ");
        fpLeftStowX = clamp(fpLeftStowX, -1.5F, 1.5F, "fpLeftStowX");
        fpLeftStowY = clamp(fpLeftStowY, -1.5F, 1.5F, "fpLeftStowY");
        fpLeftStowZ = clamp(fpLeftStowZ, -1.5F, 1.5F, "fpLeftStowZ");
        fpGripX = clamp(fpGripX, -1.5F, 1.5F, "fpGripX");
        fpGripY = clamp(fpGripY, -1.5F, 1.5F, "fpGripY");
        fpGripZ = clamp(fpGripZ, -1.5F, 1.5F, "fpGripZ");

        castRise = (int) clamp(castRise, 1, 200, "castRise");
        castHold = (int) clamp(castHold, 0, 400, "castHold");
        castFall = (int) clamp(castFall, 1, 200, "castFall");
    }

    private static void sanitizePose(Pose p) {
        p.restTilt = clamp(p.restTilt, -360.0F, 360.0F, "restTilt");
        p.castTilt = clamp(p.castTilt, -360.0F, 360.0F, "castTilt");
        p.armBase = clamp(p.armBase, -3.14F, 3.14F, "armBase");
        p.armSwing = clamp(p.armSwing, -3.14F, 3.14F, "armSwing");
        p.armOut = clamp(p.armOut, -3.14F, 3.14F, "armOut");
        p.castSlide = clamp(p.castSlide, -1.5F, 1.5F, "castSlide");
        p.tpX = clamp(p.tpX, -1.5F, 1.5F, "tpX");
        p.tpY = clamp(p.tpY, -1.5F, 1.5F, "tpY");
        p.tpZ = clamp(p.tpZ, -1.5F, 1.5F, "tpZ");
        p.leftRestX = clamp(p.leftRestX, -3.14F, 3.14F, "leftRestX");
        p.leftRestY = clamp(p.leftRestY, -3.14F, 3.14F, "leftRestY");
        p.leftRestZ = clamp(p.leftRestZ, -3.14F, 3.14F, "leftRestZ");
        p.leftCastX = clamp(p.leftCastX, -3.14F, 3.14F, "leftCastX");
        p.leftCastY = clamp(p.leftCastY, -3.14F, 3.14F, "leftCastY");
        p.leftCastZ = clamp(p.leftCastZ, -3.14F, 3.14F, "leftCastZ");
    }

    private static float clamp(float value, float min, float max, String name) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            FrierenMod.LOG.warn("Staff pose: {} was not finite, reset to {}", name, min);
            return min;
        }
        if (value < min || value > max) {
            FrierenMod.LOG.warn("Staff pose: {} clamped from {} to [{}, {}]", name, value, min, max);
            return Math.max(min, Math.min(max, value));
        }
        return value;
    }

    private static void readPose(JsonObject root, String key, Pose pose) {
        if (!root.has(key) || !root.get(key).isJsonObject()) return;

        JsonObject section = root.getAsJsonObject(key);
        pose.restTilt = get(section, "restTilt", pose.restTilt);
        pose.castTilt = get(section, "castTilt", pose.castTilt);
        pose.legacy = get(section, "legacy", pose.legacy);
        pose.armBase = get(section, "armBase", pose.armBase);
        pose.armSwing = get(section, "armSwing", pose.armSwing);
        pose.armOut = get(section, "armOut", pose.armOut);
        pose.castSlide = get(section, "castSlide", pose.castSlide);
        pose.tpX = get(section, "tpX", pose.tpX);
        pose.tpY = get(section, "tpY", pose.tpY);
        pose.tpZ = get(section, "tpZ", pose.tpZ);
        pose.leftHand = get(section, "leftHand", pose.leftHand);
        pose.leftRestX = get(section, "leftRestX", pose.leftRestX);
        pose.leftRestY = get(section, "leftRestY", pose.leftRestY);
        pose.leftRestZ = get(section, "leftRestZ", pose.leftRestZ);
        pose.leftCastX = get(section, "leftCastX", pose.leftCastX);
        pose.leftCastY = get(section, "leftCastY", pose.leftCastY);
        pose.leftCastZ = get(section, "leftCastZ", pose.leftCastZ);
    }

    private static float get(JsonObject root, String key, float fallback) {
        try {
            return root.has(key) ? root.get(key).getAsFloat() : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    private static boolean get(JsonObject root, String key, boolean fallback) {
        try {
            return root.has(key) ? root.get(key).getAsBoolean() : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    public static void save() {
        try {
            sanitize();
            writeDefault(path());
        } catch (Exception e) {
            FrierenMod.LOG.warn("Could not write staff_render.json", e);
        }
    }

    private static void writeDefault(Path file) throws Exception {
        Files.createDirectories(file.getParent());

        Files.writeString(file, """
                {
                  "// ": "Staff placement. Edit, then run /frieren reload.",
                  "// player": "the local player's staff",
                  "// frieren": "her staff — separate on purpose, so tuning one cannot move the other",
                  "scale": %s,
                  "thickness": %s,
                  "tpLeftShaft": %s,
                  "tpTorsoYaw": %s,
                  "fpSceneX": %s,

                  "castBeat": %s,
                  "catchCurve": %s,
                  "catchWindup": %s,
                  "catchGripLag": %s,
                  "castArmPose": %s,
                  "castRise": %s,
                  "castHold": %s,
                  "castFall": %s,

                  "player": {
                    "legacy": %s,
                    "restTilt": %s,
                    "castTilt": %s,
                    "armBase": %s,
                    "armSwing": %s,
                    "armOut": %s,
                    "castSlide": %s,
                    "tpX": %s,
                    "tpY": %s,
                    "tpZ": %s,
                    "leftHand": %s,
                    "leftRestX": %s,
                    "leftRestY": %s,
                    "leftRestZ": %s,
                    "leftCastX": %s,
                    "leftCastY": %s,
                    "leftCastZ": %s
                  },

                  "frieren": {
                    "legacy": %s,
                    "restTilt": %s,
                    "castTilt": %s,
                    "armBase": %s,
                    "armSwing": %s,
                    "armOut": %s,
                    "castSlide": %s,
                    "tpX": %s,
                    "tpY": %s,
                    "tpZ": %s,
                    "leftHand": %s,
                    "leftRestX": %s,
                    "leftRestY": %s,
                    "leftRestZ": %s,
                    "leftCastX": %s,
                    "leftCastY": %s,
                    "leftCastZ": %s
                  },

                  "fpWorldPass": %s,
                  "fpFollowArm": %s,
                  "fpOwnArm": %s,
                  "fpArmX": %s,
                  "fpArmXCast": %s,
                  "fpArmY": %s,
                  "fpArmZ": %s,
                  "fpArmPitch": %s,
                  "fpRightAim": %s,
                  "fpArmTwist": %s,
                  "fpLeftHand": %s,
                  "fpLeftX": %s,
                  "fpLeftY": %s,
                  "fpLeftZ": %s,
                  "fpLeftStowX": %s,
                  "fpLeftStowY": %s,
                  "fpLeftStowZ": %s,
                  "fpLeftShaft": %s,
                  "fpStaffAim": %s,
                  "fpLeftRestPitch": %s,
                  "fpLeftRestYaw": %s,
                  "fpLeftRestTwist": %s,
                  "fpLeftCastPitch": %s,
                  "fpLeftCastYaw": %s,
                  "fpLeftCastTwist": %s,
                  "fpGripX": %s,
                  "fpGripY": %s,
                  "fpGripZ": %s,
                  "fpStaffRotX": %s,
                  "fpStaffRotY": %s,
                  "fpStaffRotZ": %s,
                  "fpStaffRestRotX": %s,
                  "fpStaffRestRotY": %s,
                  "fpStaffRestRotZ": %s,
                  "fpScale": %s,
                  "fpX": %s,
                  "fpY": %s,
                  "fpZ": %s,
                  "fpRotX": %s,
                  "fpRotY": %s,
                  "fpRotZ": %s,
                  "fpCastTilt": %s
                }
                """.formatted(
                scale, thickness, tpLeftShaft, tpTorsoYaw, fpSceneX,
                castBeat, catchCurve, catchWindup, catchGripLag,
                castArmPose, castRise, castHold, castFall,
                PLAYER.legacy, PLAYER.restTilt, PLAYER.castTilt, PLAYER.armBase, PLAYER.armSwing,
                PLAYER.armOut, PLAYER.castSlide, PLAYER.tpX, PLAYER.tpY, PLAYER.tpZ,
                PLAYER.leftHand, PLAYER.leftRestX, PLAYER.leftRestY, PLAYER.leftRestZ,
                PLAYER.leftCastX, PLAYER.leftCastY, PLAYER.leftCastZ,
                FRIEREN.legacy, FRIEREN.restTilt, FRIEREN.castTilt, FRIEREN.armBase, FRIEREN.armSwing,
                FRIEREN.armOut, FRIEREN.castSlide, FRIEREN.tpX, FRIEREN.tpY, FRIEREN.tpZ,
                FRIEREN.leftHand, FRIEREN.leftRestX, FRIEREN.leftRestY, FRIEREN.leftRestZ,
                FRIEREN.leftCastX, FRIEREN.leftCastY, FRIEREN.leftCastZ,
                fpWorldPass, fpFollowArm, fpOwnArm, fpArmX, fpArmXCast,
                fpArmY, fpArmZ, fpArmPitch, fpRightAim, fpArmTwist,
                fpLeftHand, fpLeftX, fpLeftY, fpLeftZ,
                fpLeftStowX, fpLeftStowY, fpLeftStowZ, fpLeftShaft, fpStaffAim,
                fpLeftRestPitch, fpLeftRestYaw, fpLeftRestTwist,
                fpLeftCastPitch, fpLeftCastYaw, fpLeftCastTwist,
                fpGripX, fpGripY, fpGripZ, fpStaffRotX, fpStaffRotY, fpStaffRotZ,
                fpStaffRestRotX, fpStaffRestRotY, fpStaffRestRotZ,
                fpScale, fpX, fpY, fpZ, fpRotX, fpRotY, fpRotZ, fpCastTilt),
                StandardCharsets.UTF_8);
    }
}
