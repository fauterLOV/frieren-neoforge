package com.mak.frieren.verify;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.entity.Outfit;
import com.mak.frieren.client.StaffItemRenderer;
import com.mak.frieren.client.StaffMotion;
import com.mak.frieren.client.StaffTeleportClient;
import com.mak.frieren.compat.DefenseMagic;
import com.mak.frieren.config.StaffSpellConfig;
import com.mak.frieren.entity.FrierenEntities;
import com.mak.frieren.entity.FrierenEntity;
import com.mak.frieren.entity.FrierenEntity.TestPose;
import com.mak.frieren.entity.FrierenSpawnData;
import com.mak.frieren.entity.FrierenSpawner;
import com.mak.frieren.item.FrierenItems;
import com.mak.frieren.item.StaffFlightSpell;
import com.mak.frieren.util.StaffAimState;
import com.mojang.blaze3d.platform.NativeImage;
import com.mak.frieren.mana.FrierenMana;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.phys.Vec3;

/** Only compiled by verify_client.ps1. Captures Minecraft's colour buffer, never the desktop. */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, value = Dist.CLIENT)
public final class StaffClientSmoke {
    private record View(String name, TestPose pose, float yaw, float pitch, float aim) {
        View(String name, TestPose pose, float yaw, float pitch) {
            this(name, pose, yaw, pitch, Float.NaN);
        }
        boolean tracking() { return Float.isFinite(aim); }
    }
    private static final View[] VIEWS = {
            new View("sit-front", TestPose.SIT, 180, 20), new View("sit-side", TestPose.SIT, 95, 20),
            new View("stand", TestPose.STAND, 180, 14), new View("walk", TestPose.WALK, 118, 14),
            new View("hair-back", TestPose.STAND, 0, 14), new View("hair-side", TestPose.STAND, 90, 14),
            new View("fly", TestPose.FLY, 145, 5), new View("cast", TestPose.CAST, 105, 14),
            new View("cast-front", TestPose.CAST, 181, 14), new View("cast-side", TestPose.CAST, 91, 14),
            new View("cast-other", TestPose.CAST, -115, 14),
            new View("petals", TestPose.STAND, 180, 14),
            new View("flowers", TestPose.STAND, 180, 14),
            new View("season-spring", TestPose.STAND, 180, 14),
            new View("season-summer", TestPose.STAND, 180, 14),
            new View("season-autumn", TestPose.STAND, 180, 14),
            new View("season-winter", TestPose.STAND, 180, 14),
            new View("cast-up", TestPose.OFF, 90, 10, -31),
            new View("cast-level", TestPose.OFF, 90, 10, 0),
            new View("cast-down", TestPose.OFF, 90, 10, 25),
            new View("cast-air", TestPose.OFF, 105, 5, 26),
            new View("off", TestPose.OFF, 180, 14),
            new View("sleep", TestPose.OFF, 180, 17),
            new View("wake", TestPose.OFF, 180, 14),
            new View("work-case-held", TestPose.OFF, 0, 23),
            new View("work-case-left", TestPose.OFF, 0, 0),
            new View("work-case-staff", TestPose.OFF, 0, 0),
            new View("work-case-offhand", TestPose.OFF, 0, 0),
            new View("work-case-placed", TestPose.OFF, 0, 23),
            new View("work-case-menu", TestPose.OFF, 0, 23),
            new View("work-chest", TestPose.OFF, 0, 20),
            new View("work-mimic", TestPose.OFF, 0, 14),
            new View("work-rescue", TestPose.OFF, 0, 14),
            new View("work-treasure", TestPose.OFF, 0, 16),
            new View("work-shut", TestPose.OFF, 0, 16),
            new View("work-trap", TestPose.STAND, 0, 12),
            new View("work-dark", TestPose.STAND, 0, 12),
            new View("work-escape", TestPose.STAND, 0, 12),
            new View("work-timeout", TestPose.STAND, 0, 12),
            new View("work-tab", TestPose.OFF, 0, 14),
            new View("player-block", TestPose.OFF, 0, 12),
            new View("player-door", TestPose.OFF, 0, 12),
            new View("player-pet", TestPose.OFF, 0, 12),
            new View("mage-block", TestPose.OFF, 0, 14),
            new View("mage-pet", TestPose.OFF, 0, 14),
            new View("mage-door", TestPose.OFF, 0, 14)
    };
    private static final String RUN = System.getProperty("frieren.clientSmoke");
    private static final boolean WITH_CASE = RUN != null && Files.isRegularFile(Path.of(RUN,"config/frieren/packs/Briefcase_Bundle_backport.zip"));
    private static final boolean MOVEMENT_ONLY = Boolean.getBoolean("frieren.movementOnly");
    private static final boolean AIM_ONLY = Boolean.getBoolean("frieren.aimOnly");
    private static final boolean BENCH = Boolean.getBoolean("frieren.benchmark");
    /** -Dfrieren.spellsOnly=true skips poses, flight, suitcase and movement and runs only the spell probes. */
    private static final boolean SPELLS_ONLY = Boolean.getBoolean("frieren.spellsOnly");
    /** An isolated arena and only the two fire/lightning probes, with their real staff input path. */
    private static final boolean FIRE_LIGHTNING_ONLY = Boolean.getBoolean("frieren.fireLightningOnly");
    private static int fireLightningStage, fireLightningWait;
    private static volatile boolean fireLightningReady;
    private static volatile Vec3 fireLightningSpot;
    /** Poses and materials only: no useItem, spell packets, damage, or cast FX. */
    private static final boolean STAFF_REVIEW_ONLY = Boolean.getBoolean("frieren.staffReviewOnly");
    private static final String[] STAFF_REVIEW_VIEWS = {"companion-nameplate", "companion-side",
            "player-fp-idle", "player-tp-idle-right", "player-tp-idle-left", "player-fp-aim",
            "player-tp-aim-right", "player-tp-aim-left", "companion-aim-side"};
    private static int staffReviewView, staffReviewWait, staffReviewCaptured;
    private static volatile boolean staffReviewReady;
    private static boolean staffReviewRequested;
    private static volatile Vec3 staffReviewSpot;
    private static final long WINDOW = 12_000_000_000L;
    private static final long[] frames = new long[100000];
    private static long benchStart, previousFrame;
    private static int frameCount;
    private static volatile int beamId = -1;
    private static int aimViews;
    private static volatile Vec3 fixtureEye;
    private static int targetId = -1;
    private static final AtomicInteger shots = new AtomicInteger();
    private static final long started = System.nanoTime();
    private static volatile int actorId = -1, ready = -1;
    private static volatile int shieldId = -1;
    private static volatile Throwable serverFailure;
    private static int stage, age, captured;
    private static float minStride = Float.POSITIVE_INFINITY, maxStride = Float.NEGATIVE_INFINITY;
    private static int legSwaps, previousLeg;
    private static float minLeft = 1, maxLeft = -1, minRight = 1, maxRight = -1, maxLag;
    private static boolean requested, finished, confirmed;
    private static float minimumAim = 1;
    private static int seriesTicks;
    private static double floorY;
    private static volatile float lastMana;
    private static int shotsBeforeFlight;
    private static String pending;
    private static String extraFrame;
    private static boolean manaHudLogged;
    private static boolean manaHudShot;
    private static int defenseStage;
    private static int defenseWait;
    private static volatile boolean defenseActive;
    private static volatile float defenseRemaining;
    private static volatile boolean defenseRead;
    private static volatile String defenseInfo = "";
    private static int defenseSpheresBefore;
    private static int defenseFlashesBefore;
    private static int defenseShardsBefore;
    private static int defenseBarriersBefore;
    private static double defenseRatioHit;
    private static int defensePlatesBefore;
    private static int zoltraakStage;
    private static int zoltraakWait;
    private static volatile int zoltraakMob = -1;
    private static volatile boolean zoltraakRead;
    private static volatile String zoltraakInfo = "";
    private static int zoltraakCirclesBefore;
    private static int zoltraakBeamsBefore;
    private static int zoltraakLensesBefore;
    private static int zoltraakImpactsBefore;
    private static ItemStack original;
    private static volatile int animalId;
    private static volatile BlockPos contact;
    private static int contactFrames;
    private static int shiftFrames;
    private static int jumpFrames, jumps, landings;
    private static boolean airborne;
    /** Jumps counted before the current jump's key press, so a low frame rate cannot fake a miss. */
    private static int jumpsBeforePress;
    private static float socketError;
    private static float standingEye, standingBody;
    private static int renderedAt = -1;
    private static float bodyPitch, shoulderY, supportY;
    private static boolean crouchModel;
    private static float reachX, reachZ;
    private static float playerAxisError;
    private static int groundViews, flightViews;
    private static int sorganeilStaffStage;
    private static int sorganeilStaffWait;
    private static volatile boolean sorganeilStaffBound;
    private static volatile boolean sorganeilStaffRead;
    private static volatile boolean sorganeilAimReady;
    private static volatile String sorganeilAimInfo = "";
    private static volatile int sorganeilMobId = -1;
    private static volatile String sorganeilStaffInfo = "";
    private static int reelseidenStage;
    private static int reelseidenWait;
    private static volatile boolean reelseidenHit;
    private static volatile boolean reelseidenBlocksCut;
    private static volatile float reelseidenHealth = -1F;
    private static volatile int reelseidenMobId = -1;
    private static volatile long reelseidenBlockA;
    private static volatile long reelseidenBlockB;
    private static volatile String reelseidenInfo = "";
    private static boolean reelseidenSlicedSeen;
    private static int reelseidenSlashesBefore;
    private static int reelseidenHalvesBefore;
    private static int reelseidenFragmentsBefore;
    private static int judradjimStage;
    private static int judradjimWait;
    private static volatile int judradjimMobA = -1;
    private static volatile int judradjimMobB = -1;
    private static volatile boolean judradjimHits;
    private static volatile boolean judradjimRead;
    private static volatile String judradjimInfo = "";
    private static volatile float judradjimHealthBeforeA = -1F;
    private static volatile float judradjimHealthBeforeB = -1F;
    private static int judradjimBoltsBefore;
    private static int judradjimVisualAge = -1;
    private static boolean judradjimShotA, judradjimShotB;
    private static int vollzanbelStage;
    private static int vollzanbelWait;
    private static volatile int vollzanbelMobA = -1;
    private static volatile int vollzanbelMobB = -1;
    private static volatile boolean vollzanbelHits;
    private static volatile boolean vollzanbelSetupReady, vollzanbelRead;
    private static volatile String vollzanbelInfo = "";
    private static int vollzanbelPuffsBefore;
    private static int vollzanbelTonguesBefore;
    private static int vollzanbelStreaksBefore;
    private static int vollzanbelOrbsBefore;
    private static int vollzanbelVisualAge = -1;
    private static boolean vollzanbelShotA, vollzanbelShotB;
    private static int detoxStage;
    private static int detoxWait;
    private static volatile boolean detoxCured;
    private static volatile boolean detoxSetupReady;
    private static volatile boolean detoxRead;
    private static volatile String detoxInfo = "";
    private static int detoxGlowsBefore;
    private static int detoxAurasBefore;
    private static int detoxRingsBefore;
    private static int detoxSparksBefore;
    private static int diagnosisStage;
    private static int diagnosisWait;
    private static volatile int diagnosisMob = -1;
    private static volatile boolean diagnosisLabeled;
    private static volatile String diagnosisInfo = "";
    private static int diagnosisOrbsBefore;
    private static int diagnosisGlowsBefore;
    private static int sharpWireStage;
    private static int sharpWireWait;
    private static volatile int sharpWireMob = -1;
    private static volatile double sharpWireSpotY = Double.NaN;
    private static volatile boolean sharpWireHung;
    private static volatile String sharpWireInfo = "";
    private static int sharpWireWiresBefore;
    private static int sharpWireCoilsBefore;
    private static int sharpWireGlintsBefore;
    private static double sharpWireHandY0 = Double.NaN;
    private static double sharpWireHandY1 = Double.NaN;
    private static double sharpWireFeet0 = Double.NaN;
    private static volatile boolean sharpWirePullReady;
    private static volatile double sharpWirePull = Double.NaN;
    private static volatile double sharpWirePullY = Double.NaN;
    private static volatile double sharpWireFeetTaut = Double.NaN;
    private static int identifyPoisonStage;
    private static int identifyPoisonWait;
    private static volatile int identifyPoisonMob = -1;
    private static volatile boolean identifyPoisonLabeled;
    private static volatile String identifyPoisonInfo = "";
    private static int identifyPoisonGlowsBefore;
    private static int identifyPoisonRingsBefore;
    private static int identifyPoisonSparksBefore;
    private static int threeSpearsStage;
    private static int threeSpearsWait;
    private static volatile int threeSpearsMob = -1;
    private static volatile double threeSpearsHp = -1;
    private static volatile String threeSpearsInfo = "";
    private static int threeSpearsSpearsBefore;
    private static int threeSpearsGlowsBefore;
    private static int threeSpearsBurstsBefore;
    private static volatile boolean threeSpearsDone;
    private static boolean threeSpearsShotA;
    private static boolean threeSpearsShotB;
    private static int nephtyrStage;
    private static int nephtyrWait;
    private static volatile int nephtyrMob = -1;
    private static volatile double nephtyrHp = -1;
    private static volatile String nephtyrInfo = "";
    private static int nephtyrBladesBefore;
    private static int nephtyrGlowsBefore;
    private static int nephtyrShattersBefore;
    private static int nephtyrShardsBefore;
    private static volatile boolean nephtyrDone;
    private static boolean nephtyrShotA;
    private static boolean nephtyrShotB;
    private static int catastraviaStage;
    private static int catastraviaWait;
    private static volatile int catastraviaMob = -1;
    private static volatile double catastraviaHp = -1;
    private static volatile String catastraviaInfo = "";
    private static int catastraviaStarsBefore;
    private static int catastraviaArrowsBefore;
    private static int catastraviaBurstsBefore;
    private static int catastraviaRingsBefore;
    private static int catastraviaSparksBefore;
    private static volatile boolean catastraviaDone;
    private static boolean catastraviaShotA;
    private static boolean catastraviaShotB;
    private static boolean catastraviaShotC;
    private static int mikheitStage;
    private static int mikheitWait;
    private static int mikheitSealsBefore;
    private static volatile int mikheitLabels;
    private static volatile String mikheitInfo = "";
    private static BlockPos mikheitChestPos;
    private static int teleportSealsBefore = -1;
    private static int flowersWavesBefore = -1;
    private static int flowersPetalsBefore = -1;

    // Animation mods can restore model parts after a draw. Observe the arm during the render.
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void playerRendered(net.neoforged.neoforge.client.event.RenderPlayerEvent.Post event) {
        if (RUN == null || finished || event.getEntity() != Minecraft.getInstance().player) return;
        if (stage == VIEWS.length || stage == VIEWS.length + 2 || stage == VIEWS.length + 6) {
            var model = event.getRenderer().getModel();
            renderedAt = event.getEntity().tickCount;
            bodyPitch = model.body.xRot;
            crouchModel = model.crouching;
            shoulderY = model.rightArm.y;
            supportY = model.leftArm.y;
            if (extraFrame != null && (extraFrame.startsWith("direction-") || extraFrame.startsWith("flight-direction-"))) {
                try {
                    var field = StaffItemRenderer.class.getDeclaredField("THIRD_PERSON_POSE");
                    field.setAccessible(true);
                    var held = (org.joml.Matrix4f)((ThreadLocal<?>)field.get(null)).get();
                    var hand = new com.mojang.blaze3d.vertex.PoseStack();
                    model.translateToHand(net.minecraft.world.entity.HumanoidArm.RIGHT, hand);
                    var actual = hand.last().pose().rotateX(-(float)Math.PI / 2).rotateY((float)Math.PI)
                            .translate(1/16F,.125F,-.625F).mul(held).transformDirection(new org.joml.Vector3f(0,1,0)).normalize();
                    // Compare against the player's actual view, independently of the posed head.
                    var player = event.getEntity();
                    float bodyYaw = net.minecraft.util.Mth.rotLerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot);
                    actual.mul(-1, -1, 1).rotateY((float)Math.toRadians(180 - bodyYaw));
                    var look = player.getViewVector(event.getPartialTick());
                    playerAxisError = actual.distance((float)look.x, (float)look.y, (float)look.z);
                } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            }
            var body = new com.mojang.blaze3d.vertex.PoseStack();
            model.body.translateAndRotate(body);
            var inverse = new org.joml.Matrix4f(body.last().pose()).invert();
            socketError = 0;
            for (var arm : java.util.List.of(model.rightArm, model.leftArm)) {
                var socket = inverse.transformPosition(new org.joml.Vector3f(arm.x,arm.y,arm.z).div(16F)).mul(16F);
                socketError = Math.max(socketError, socket.distance(arm == model.rightArm ? -5F : 5F, arm.getInitialPose().y, 0));
            }
            return;
        }
        if (stage >= VIEWS.length || !VIEWS[stage].name.startsWith("player-")) return;
        var arm = event.getRenderer().getModel().rightArm;
        reachX = arm.xRot;
        reachZ = arm.zRot;
    }
    private static volatile int mimicId;
    private static boolean chestSeen;
    private static BlockPos station;

    private static com.mak.frieren.entity.CofferMimic placeMimic(ServerPlayer player, BlockPos pos) {
        var world = player.serverLevel();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.MIMIC_EGG.get()));
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atBottomCenterOf(pos),
                net.minecraft.core.Direction.UP, pos.below(), false);
        var ctx = new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        if (!FrierenItems.MIMIC_EGG.get().useOn(ctx).consumesAction()) throw new AssertionError("egg rejected");
        var mobs = world.getEntitiesOfClass(com.mak.frieren.entity.CofferMimic.class, new net.minecraft.world.phys.AABB(pos));
        if (mobs.size()!=1 || !mobs.getFirst().isPersistenceRequired() || !world.isEmptyBlock(pos))
            throw new AssertionError("egg did not place one persistent mob " + mobs);
        mimicId = mobs.getFirst().getId();
        return mobs.getFirst();
    }

    private static void workFixture(ServerPlayer player, FrierenEntity f, String action) throws Exception {
        var world = player.serverLevel();
        contact = player.blockPosition().south(3);
        if (action.equals("work-case-held")) {
            var bag = new ItemStack(FrierenItems.SUITCASE.get());
            var contents = net.minecraft.core.NonNullList.withSize(40, ItemStack.EMPTY);
            contents.set(39,new ItemStack(net.minecraft.world.item.Items.AMETHYST_SHARD,7));
            bag.set(net.minecraft.core.component.DataComponents.CONTAINER,net.minecraft.world.item.component.ItemContainerContents.fromItems(contents));
            player.setItemInHand(InteractionHand.MAIN_HAND,bag);
            bag.use(world,player,InteractionHand.MAIN_HAND);
            return;
        }
        if (action.equals("work-case-left")) return;
        if (action.equals("work-case-staff")) {
            StaffSpellConfig.select(player, 0);
            FrierenMana.set(player, 100F);
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(FrierenItems.STAFF.get()));
            return;
        }
        if (action.equals("work-case-offhand")) {
            player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            player.getOffhandItem().use(world,player,InteractionHand.OFF_HAND);
            return;
        }
        if (action.equals("work-case-placed")) {
            world.setBlockAndUpdate(contact.below(),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            world.setBlockAndUpdate(contact,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atBottomCenterOf(contact),net.minecraft.core.Direction.UP,contact.below(),false);
            var use = new net.minecraft.world.item.context.UseOnContext(player,InteractionHand.OFF_HAND,hit);
            if (!use.getItemInHand().useOn(use).consumesAction()) throw new AssertionError("case placement");
            return;
        }
        if (action.equals("work-case-menu")) {
            var hit = new net.minecraft.world.phys.BlockHitResult(contact.getCenter(),net.minecraft.core.Direction.NORTH,contact,false);
            if (!world.getBlockState(contact).useWithoutItem(world,player,hit).consumesAction()) throw new AssertionError("case UI");
            return;
        }
        if (action.equals("work-treasure")) {
            station = contact;
            world.setBlockAndUpdate(station, Blocks.CHEST.defaultBlockState());
            var box = (net.minecraft.world.level.block.entity.ChestBlockEntity)world.getBlockEntity(station);
            box.setLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON);
            world.setBlockAndUpdate(station.west(2), Blocks.CHEST.defaultBlockState());
            f.moveTo(player.getX()-4,player.getY(),player.getZ()+2,-90,0);
            return;
        }
        if (action.equals("work-shut")) return;
        if (action.equals("work-trap")) {
            var box = (net.minecraft.world.level.block.entity.ChestBlockEntity)world.getBlockEntity(station);
            var home = (net.minecraft.world.level.block.entity.ChestBlockEntity)world.getBlockEntity(station.west(2));
            if (box.getLootTable() == null || !box.getPersistentData().getBoolean("frieren_inspected")
                    || home.getPersistentData().getBoolean("frieren_inspected") || player.containerMenu != player.inventoryMenu)
                throw new AssertionError("treasure inspection changed loot, home or menu");
            box.setLootTable(null);
            world.setBlockAndUpdate(station,Blocks.AIR.defaultBlockState());
            world.setBlockAndUpdate(station.west(2),Blocks.AIR.defaultBlockState());
            f.moveTo(player.getX()-4,player.getY(),player.getZ()+3,-90,0);
            // Isolate Shift and timeout from the companion rescuing her injured owner.
            f.setNoAi(true);
            f.setTestPose(TestPose.STAND);
            var trap = placeMimic(player,station);
            player.interactOn(trap,InteractionHand.MAIN_HAND);
            if (player.getVehicle()!=trap || !trap.open()) throw new AssertionError("player capture");
            return;
        }
        if (action.equals("work-escape") || action.equals("work-dark")) return;
        if (action.equals("work-timeout")) {
            var trap = (com.mak.frieren.entity.CofferMimic)world.getEntity(mimicId);
            if (trap.open() || trap.isVehicle() || trap.disguised() || player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)) throw new AssertionError("shift escape");
            trap.discard();
            player.setShiftKeyDown(false);
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.BLINDNESS, 500, 1));
            var second = placeMimic(player,station);
            player.interactOn(second,InteractionHand.MAIN_HAND);
            if (player.getVehicle()!=second) throw new AssertionError("second capture");
            return;
        }
        if (action.equals("work-tab")) {
            f.setTestPose(TestPose.OFF);
            f.setNoAi(false);
            var trap = (com.mak.frieren.entity.CofferMimic)world.getEntity(mimicId);
            if (trap.open() || trap.isVehicle()) throw new AssertionError("timed release");
            var previous = player.getEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
            if (previous == null || previous.getAmplifier() != 1) throw new AssertionError("prior blindness removed");
            player.removeEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
            trap.discard();
            player.teleportTo(world,station.getX()+.5,station.getY(),station.getZ()-2.5,0,14);
            player.setGameMode(GameType.CREATIVE);
            return;
        }
        if (action.equals("work-rescue")) {
            var mimic = (com.mak.frieren.entity.CofferMimic)world.getEntity(mimicId);
            if (!f.isSwallowed() || !mimic.open()) throw new AssertionError("capture not synced");
            var tag = new net.minecraft.nbt.CompoundTag();
            f.addAdditionalSaveData(tag);
            if (tag.getBoolean("NoAI")) throw new AssertionError("capture left persistent NoAI");
            mimic.mobInteract(player, InteractionHand.MAIN_HAND);
            mimic.discard();
            return;
        }
        if (action.equals("work-mimic")) {
            var box = (net.minecraft.world.level.block.entity.ChestBlockEntity)world.getBlockEntity(contact);
            if (box.getItem(0).getCount()!=3 || player.containerMenu != player.inventoryMenu)
                throw new AssertionError("chest contents or menu changed");
            box.clearContent();
        }
        world.setBlockAndUpdate(contact,Blocks.AIR.defaultBlockState());
        world.setBlockAndUpdate(contact.east(),Blocks.AIR.defaultBlockState());
        f.getNavigation().stop();
        f.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        f.moveTo(player.getX()-2.5, player.getY(), player.getZ()+3, -90, 0);
        f.setOnGround(true);
        player.setYRot(0); player.setXRot(20);
        if (action.equals("work-mimic")) {
            placeMimic(player,contact);
            return;
        }
        if (action.equals("work-chest")) {
            var ai = com.mak.frieren.ai.FrierenAi.settings();
            if (ai.enabled) throw new AssertionError("unexpected external AI in fixture");
            com.mak.frieren.ai.FrierenAi.pauseUntil(java.time.LocalDate.now().plusDays(1));
            com.mak.frieren.ai.FrierenAi.reload();
            if (!com.mak.frieren.ai.FrierenAi.paused()) throw new AssertionError("AI pause not persisted");
            com.mak.frieren.ai.FrierenAi.pauseUntil(null);
            if (com.mak.frieren.ai.FrierenAi.paused()) throw new AssertionError("AI resume failed");
            player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND,WITH_CASE ? new ItemStack(FrierenItems.SUITCASE.get()) : ItemStack.EMPTY);
            world.setBlockAndUpdate(contact,Blocks.CHEST.defaultBlockState());
            ((net.minecraft.world.level.block.entity.ChestBlockEntity)world.getBlockEntity(contact))
                    .setItem(0,new ItemStack(net.minecraft.world.item.Items.BOOK,3));
        }
        if (!f.requestChest(player)) throw new AssertionError("order rejected " + action + " " + player.pick(5,1,false));
        if (f.requestChest(player)) throw new AssertionError("duplicate order accepted");
    }

    private static void fixture(ServerPlayer player, FrierenEntity f, String name) {
        var world = player.serverLevel();
        var origin = player.blockPosition();
        var old = world.getEntity(animalId);
        if (old instanceof net.minecraft.world.entity.animal.Sheep) old.discard();
        for (int x=-2;x<=2;x++) for (int z=1;z<=6;z++) for (int y=0;y<=2;y++)
            world.setBlockAndUpdate(origin.offset(x,y,z),Blocks.AIR.defaultBlockState());
        boolean mage = name.startsWith("mage-");
        contact = mage ? origin.south(3) : origin.south();
        f.setNoAi(!mage);
        f.getNavigation().stop();
        f.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        f.moveTo(player.getX()+(mage ? -.8 : 5),player.getY(),player.getZ()+3,-90,0);
        f.setYBodyRot(-90); f.setYHeadRot(-90);
        if (name.endsWith("block")) {
            if (mage) world.setBlockAndUpdate(contact.below(),Blocks.DIRT.defaultBlockState());
            world.setBlockAndUpdate(contact,mage ? Blocks.POPPY.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());
        } else if (name.endsWith("pet")) {
            var sheep = net.minecraft.world.entity.EntityType.SHEEP.create(world);
            sheep.moveTo(contact.getX()+.5,contact.getY(),contact.getZ()+.5,90,0);
            sheep.setNoAi(true);
            world.addFreshEntity(sheep);
            animalId = sheep.getId();
        } else {
            if (mage) {
                for (int x=-5;x<=5;x++) for(int y=0;y<3;y++) if(x!=0)
                    world.setBlockAndUpdate(contact.offset(x,y,0),Blocks.GLASS.defaultBlockState());
                f.moveTo(player.getX(),player.getY(),player.getZ()+5,180,0);
                f.setYBodyRot(180); f.setYHeadRot(180);
            }
            var door = Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING,net.minecraft.core.Direction.SOUTH);
            world.setBlock(contact,door,18);
            world.setBlockAndUpdate(contact.above(),door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        }
    }

    private static String key(Component component) {
        return component.getContents() instanceof TranslatableContents text ? text.getKey() : "";
    }

    /** QuickPlay opens exactly one disposable server-world copy in this test process. */
    private static void confirmExperiment(Minecraft mc) throws java.io.IOException {
        if (confirmed || requested || mc.level != null || mc.screen == null || mc.getOverlay() != null) return;
        String title = key(mc.screen.getTitle());
        String action;
        if (mc.screen instanceof BackupConfirmScreen && title.equals("selectWorld.backupQuestion.experimental")) {
            action = "selectWorld.backupJoinSkipButton"; // The seed is preserved in the server workspace.
        } else if (mc.screen instanceof ConfirmScreen && title.equals("selectWorld.warning.experimental.title")) {
            action = "gui.yes";
        } else return;
        Path run = Path.of(RUN).toRealPath();
        Path world = run.resolve("saves/verification-world");
        if (!run.getFileName().toString().startsWith("frieren-client-")
                || !run.equals(mc.gameDirectory.toPath().toRealPath()) || !world.toRealPath().equals(world)
                || !Files.isRegularFile(world.resolve("level.dat"))) throw new AssertionError("wrong QuickPlay directory");
        for (var child : mc.screen.children()) {
            if (child instanceof Button button && button.active && button.visible && action.equals(key(button.getMessage()))) {
                confirmed = true;
                FrierenMod.LOG.info("CLIENT_AUTO_CONFIRM: {} in {}", title, world);
                button.onPress();
                return;
            }
        }
    }

    @SubscribeEvent
    public static void joined(EntityJoinLevelEvent event) {
        if (RUN != null && requested && !event.getLevel().isClientSide()
                && event.getEntity().getClass().getName().equals("com.frierenvoid.ZoltraakEntity")) {
            shots.incrementAndGet();
            if (AIM_ONLY) beamId = event.getEntity().getId();
        }
    }

    private static void previewSkin(Minecraft mc) throws java.io.IOException {
        Path file = Path.of(RUN, "preview-player.png");
        if (!Files.isRegularFile(file)) return;
        var skin = mc.player.getSkin();
        if (skin.model() != PlayerSkin.Model.SLIM) throw new AssertionError("preview requires slim Dev model");
        try (var input = Files.newInputStream(file)) {
            var image = NativeImage.read(input);
            if (image.getWidth() != 64 || image.getHeight() != 64) throw new AssertionError("expected 64x64 skin");
            mc.getTextureManager().register(skin.texture(), new DynamicTexture(image));
            FrierenMod.LOG.info("CLIENT_PROBE: local slim preview skin applied");
        }
    }

    private static void prepare(ServerPlayer player, int index) throws Exception {
        var world = player.serverLevel();
        if (index == 0) {
            int x = player.getBlockX(), z = player.getBlockZ(), y = world.getMaxBuildHeight() - 48;
            if (BENCH) {
                x = 8; z = 8;
                y = world.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z) + 5;
                world.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false,world.getServer());
            }
            // Keep the casts below eye level clear of the platform. This copy of
            // the disposable server world can still contain its damage-test drops.
            if (AIM_ONLY) {
                var area = new net.minecraft.world.phys.AABB(x-24,y-10,z-24,x+24,y+16,z+24);
                world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,area)
                        .forEach(net.minecraft.world.entity.Entity::discard);
            }
            for (int i = -8; i <= 8; i++) for (int j = -8; j <= 10; j++) {
                world.setBlockAndUpdate(new BlockPos(x+i, y-1, z+j),
                        (AIM_ONLY && i < -1 ? Blocks.AIR : Blocks.SMOOTH_STONE).defaultBlockState());
            }
            world.setDayTime(6000);
            world.setWeatherParameters(6000, 0, false, false);
            player.setGameMode(BENCH ? GameType.CREATIVE : GameType.SURVIVAL);
            player.teleportTo(world, x+.5, y, z+.5, 0, 20);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            FrierenEntity f = FrierenEntities.FRIEREN.get().create(world);
            if (!f.seasonalOutfit()) throw new AssertionError("wardrobe should start in auto mode");
            f.chooseOutfit(Outfit.CUSTOM,false);
            if (WITH_CASE) f.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(FrierenItems.SUITCASE.get()));
            f.setNoAi(true);
            f.setNoGravity(true);
            f.moveTo(x+.5, y, z+3.5, 180, 0);
            if (!world.addFreshEntity(f)) throw new AssertionError("spawn");
            // A saved companion in the server fixture would otherwise replace
            // the test actor at the next periodic duplicate check.
            FrierenSpawnData.get(world).remember(f.getUUID(), null);
            FrierenSpawner.dedupe(world);
            actorId = f.getId();
        }
        FrierenEntity f = (FrierenEntity) world.getEntity(actorId);
        if (index == VIEWS.length) {
            if (!MOVEMENT_ONLY) for (int x=-5;x<=5;x++) for (int y=0;y<3;y++) world.setBlockAndUpdate(contact.offset(x,y,0),Blocks.AIR.defaultBlockState());
            f.discard();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
            if (WITH_CASE) player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(FrierenItems.SUITCASE.get()));
            FrierenMana.set(player, 100F);
        } else {
            View v = BENCH ? VIEWS[3] : VIEWS[index];
            if (v.name.startsWith("work-")) {
                workFixture(player,f,v.name);
                ready = index;
                return;
            }
            if (v.name.startsWith("player-") || v.name.startsWith("mage-")) {
                fixture(player,f,v.name);
                ready = index;
                return;
            }
            if (v.name.equals("sleep")) {
                var foot = player.blockPosition().south(3);
                var bed = Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.EAST);
                world.setBlock(foot, bed, 2 | 16);
                world.setBlockAndUpdate(foot.east(), bed.setValue(net.minecraft.world.level.block.BedBlock.PART,
                        net.minecraft.world.level.block.state.properties.BedPart.HEAD));
                f.setOwnerUuid(player.getUUID());
                f.setNoAi(false);
                f.setNoGravity(false);
                f.moveTo(player.getX()-4, player.getY(), player.getZ()+3, -90, 0);
                world.setDayTime(18000);
                ready = index;
                return;
            }
            if (v.name.equals("wake")) {
                world.setDayTime(6000);
                ready = index;
                return;
            }
            boolean airCast = v.name.equals("cast-air");
            double shift = v.name.equals("cast") ? .65 : 0;
            f.moveTo(player.getX() + shift, player.getY() + (v.pose == TestPose.FLY || airCast ? .5 : 0),
                    player.getZ() + (v.pose == TestPose.SIT ? 2.55 : 3.25), v.yaw, 0);
            f.setTestPose(v.pose);
            if (v.name.startsWith("season-") && net.neoforged.fml.ModList.get().isLoaded("sereneseasons")) {
                String name = v.name.substring(7);
                var server = world.getServer();
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"season set mid_" + name);
                var season = Outfit.currentSeason(world);
                if (season==null || !season.name().equalsIgnoreCase(name)) throw new AssertionError("season lookup " + name);
                if (name.equals("spring") && !f.chooseOutfit(Outfit.CUSTOM,true)) throw new AssertionError("auto rejected");
                if (!f.seasonalOutfit()) throw new AssertionError("auto lost");
                var key = season.clothes.answer(world,"почему ты так одета?");
                if (!key.equals("frieren.line.season."+name) || !com.mak.frieren.util.FrierenLang.has(key)
                        || !season.clothes.context(world,true).contains(season.label)) throw new AssertionError("season dialogue " + key);
                f.setOnGround(true);
                f.setNoGravity(false);
            }
            if (v.name.equals("petals")) {
                f.setOnGround(true);
                f.setNoGravity(false);
                if (!f.chooseOutfit(com.mak.frieren.entity.Outfit.WINTER,false)) throw new AssertionError("wardrobe");
            }
            if (v.name.equals("flowers")) {
                for (int dx=-6;dx<=6;dx++) for (int dz=-6;dz<=6;dz++)
                    world.setBlockAndUpdate(player.blockPosition().offset(dx,-1,dz),Blocks.GRASS_BLOCK.defaultBlockState());
                var slots = StaffSpellConfig.spells();
                StaffSpellConfig.select(player,slots.indexOf(slots.stream().filter(s->StaffSpellConfig.FLOWERS.equals(s.id())).findFirst().orElseThrow()));
                FrierenMana.set(player, 100);
                player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(FrierenItems.STAFF.get()));
                player.getMainHandItem().use(world,player,InteractionHand.MAIN_HAND);
                player.stopUsingItem();
                player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                StaffSpellConfig.select(player,0);
            }
            if (v.name.equals("cast-up")) {
                f.setNoGravity(true);
                for (int dx=-6;dx<=6;dx++) for (int dz=-6;dz<=6;dz++) {
                    var at=player.blockPosition().offset(dx,0,dz);
                    if(world.getBlockState(at).is(net.minecraft.tags.BlockTags.SMALL_FLOWERS)) world.removeBlock(at,false);
                    world.setBlockAndUpdate(at.below(),Blocks.SMOOTH_STONE.defaultBlockState());
                }
            }
            if (v.tracking() || v.name.equals("off")) {
                // A target below the platform must remain visible to the combat selector.
                if (!AIM_ONLY) for (int x=-8;x< -1;x++) for (int z=1;z<=4;z++)
                    world.setBlockAndUpdate(player.blockPosition().offset(x,-1,z),
                            (v.tracking() ? Blocks.AIR : Blocks.SMOOTH_STONE).defaultBlockState());
                if (AIM_ONLY) {
                    var previous = world.getEntity(beamId);
                    if (previous != null) previous.discard();
                    var oldTarget = world.getEntity(targetId);
                    if (oldTarget != null) oldTarget.discard();
                    beamId = -1;
                }
                // Freeze flight in this fixture while exercising the ordinary (non-test) cast path.
                var flying = FrierenEntity.class.getDeclaredField("FLYING");
                flying.setAccessible(true);
                @SuppressWarnings("unchecked")
                var flag = (net.minecraft.network.syncher.EntityDataAccessor<Boolean>) flying.get(null);
                f.getEntityData().set(flag, airCast);
                var tick = FrierenEntity.class.getDeclaredField("lastCastTick");
                tick.setAccessible(true);
                if (v.tracking()) {
                    tick.setInt(f, f.tickCount);
                    // A fixed target at a known elevation exercises aimAt and the
                    // regular server -> client rotation path without moving the camera.
                    var target = net.minecraft.world.entity.EntityType.ZOMBIE.create(world);
                    double y = f.getEyeY() - target.getEyeHeight() - 9 * Math.tan(Math.toRadians(v.aim));
                    target.moveTo(f.getX() - 9 * Math.sin(Math.toRadians(v.yaw)), y,
                            f.getZ() + 9 * Math.cos(Math.toRadians(v.yaw)), 0, 0);
                    if (AIM_ONLY) {
                        target.setNoAi(true);
                        target.setNoGravity(true);
                        target.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
                        if (!world.addFreshEntity(target)) throw new AssertionError("spawn aim target");
                        targetId = target.getId();
                    }
                    f.setTarget(target);
                    fixtureEye = target.getEyePosition();
                    var cooldown = FrierenEntity.class.getDeclaredField("spellCooldown");
                    cooldown.setAccessible(true);
                    cooldown.setInt(f, AIM_ONLY ? 12 : 200);
                } else f.setTarget(null);
                f.setYHeadRot(v.yaw);
                f.setYBodyRot(v.yaw);
            }
        }
        ready = index;
    }

    private static void flightSetup(ServerPlayer player, int phase) {
        var world = player.serverLevel();
        var data = FrierenMana.handle(player);
        if (phase == 5) {
            ItemStack saved = player.getOffhandItem();
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(FrierenItems.FLIGHT_SCROLL.get()));
            FrierenItems.FLIGHT_SCROLL.get().use(world, player, InteractionHand.OFF_HAND);
            if (WITH_CASE) player.setItemInHand(InteractionHand.OFF_HAND, saved);
            if (!StaffFlightSpell.learned(player)) throw new AssertionError("could not learn flight");
            StaffSpellConfig.select(player, 1);
            if (!StaffFlightSpell.isSpell(StaffSpellConfig.current(player).id())) throw new AssertionError("wrong flight slot");
            data.setMana(100);
        } else if (phase == 6) {
            if (!StaffFlightSpell.active(player) || player.onGround() || !player.getAbilities().flying)
                throw new AssertionError("server did not sustain hover");
            lastMana = data.getMana();
            StaffSpellConfig.select(player, 0);
        } else if (phase == 7) {
            if (!StaffFlightSpell.active(player)) throw new AssertionError("casting ended flight");
            StaffSpellConfig.select(player, 1);
        } else if (phase == 8) {
            data.setMana(100);
            StaffSpellConfig.select(player, 2);
        } else if (phase == 9) {
            if (!com.mak.frieren.item.Defense.isActive(player)) throw new AssertionError("missing player barrier");
            var mage = FrierenEntities.FRIEREN.get().create(world);
            if (WITH_CASE) mage.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(FrierenItems.SUITCASE.get()));
            mage.moveTo(player.getX() + 1.0, player.getY(), player.getZ() + 6.45, 141, 0);
            mage.setNoAi(true);
            mage.setNoGravity(true);
            if (!world.addFreshEntity(mage)) throw new AssertionError("companion spawn");
            actorId = mage.getId();
            var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(world);
            zombie.moveTo(mage.getX()-1.6, mage.getY(), mage.getZ()-2, 0, 0);
            float hp = mage.getHealth();
            mage.hurt(world.damageSources().mobAttack(zombie), 5);
            zombie.discard();
            if (!DefenseMagic.active(mage) || mage.getHealth() != hp) throw new AssertionError("failed automatic shield");
            // DefenseMagic is a server-owned ward, not a proxy entity. Keep the
            // companion id so the later hit probe can resolve the living caster.
            shieldId = mage.getId();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        } else if (phase == 10) {
            var mage = world.getEntity(actorId);
            if (mage != null) mage.discard();
            var staff = new ItemStack(FrierenItems.STAFF.get());
            staff.setDamageValue(15);
            staff.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Sirius"));
            player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        }
        ready = VIEWS.length + phase;
    }

    // Start casting before pressing Shift: initiating use while sneaking cycles spells.
    private static void shiftProbe(Minecraft mc, int t) {
        mc.options.keyShift.setDown(t >= 12 && t < 34);
        CameraType camera = t < 6 || t >= 12 && t < 23 || t >= 34 && t < 44
                ? CameraType.FIRST_PERSON : t >= 28 && t < 34 ? CameraType.THIRD_PERSON_BACK : CameraType.THIRD_PERSON_FRONT;
        mc.options.setCameraType(camera);
        String shot = switch (t) {
            case 5 -> "fp-before";
            case 11 -> "tp-before";
            case 22 -> "fp-down";
            case 27 -> "tp-down";
            case 33 -> "back-down";
            case 43 -> "fp-after";
            case 49 -> "tp-after";
            default -> null;
        };
        if (shot != null) extraFrame = "shift-" + (stage == VIEWS.length ? "rest-" : "cast-") + shot;
    }

    // Check the live pipeline: Iris can silently fall back to vanilla after compilation errors.
    private static void checkShader(String frame) throws ReflectiveOperationException {
        String expected = System.getProperty("frieren.expectedShader", "");
        if (expected.isEmpty()) return;
        Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
        Object instance = api.getMethod("getInstance").invoke(null);
        Object current = Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPackName").invoke(null);
        if (!expected.equals(current) || !Boolean.TRUE.equals(api.getMethod("isShaderPackInUse").invoke(instance)))
            throw new AssertionError("Inactive shader at " + frame + ": expected " + expected + ", got " + current);
        if (frame.equals("scrolls") || frame.equals("work-tab") || frame.equals("tp-aim")) FrierenMod.LOG.info("SHADER_PASS: {} at {}", current, frame);
    }

    private static void checkShift(Minecraft mc, String name) throws ReflectiveOperationException {
        checkShader(name);
        var player = mc.player;
        boolean down = name.endsWith("-down"), casting = name.startsWith("shift-cast-");
        boolean fp = name.contains("-fp-");
        var camera = mc.options.getCameraType();
        if (fp != camera.isFirstPerson() || (camera == CameraType.THIRD_PERSON_BACK) != name.contains("-back-"))
            throw new AssertionError("wrong camera " + name);
        if (!player.getMainHandItem().is(FrierenItems.STAFF.get()) || player.isCrouching() != down
                || player.isShiftKeyDown() != down || !player.onGround() || player.isUsingItem() != casting
                || Math.abs(StaffAimState.phase(player) - (casting ? 1 : 0)) > .001f)
            throw new AssertionError("wrong pose, held staff or aim " + name);
        float eye = player.getEyeHeight();
        if (name.endsWith("fp-before")) standingEye = eye;
        if (Math.abs(standingEye - eye - (down ? .35f : 0)) > .02f) throw new AssertionError("eye height " + name + " " + eye);
        int id = player.getId();
        var gem = StaffItemRenderer.getBeamAnchor(id);
        if (gem == null || !Double.isFinite(gem.lengthSqr()) || StaffItemRenderer.getBeamAnchorAge(id) > 1)
            throw new AssertionError("missing rendered crystal " + name);
        if (!fp) {
            checkSockets(player.tickCount, name);
            if (name.endsWith("tp-before")) standingBody = bodyPitch;
            if (renderedAt != player.tickCount || crouchModel != down || !Float.isFinite(bodyPitch + shoulderY + supportY)
                    || (down ? bodyPitch - standingBody < .25f : Math.abs(bodyPitch - standingBody) > .08f))
                throw new AssertionError("third person model " + name + " crouch=" + crouchModel + " pitch=" + bodyPitch);
        }
        FrierenMod.LOG.info("SHIFT_FRAME: {} eye={} body={} shoulders={}/{}", name, eye, fp ? null : bodyPitch,
                fp ? null : shoulderY, fp ? null : supportY);
        ++shiftFrames;
    }

    private static void checkSockets(int tick, String name) {
        if (renderedAt != tick || !Float.isFinite(socketError) || socketError > .15F)
            throw new AssertionError("detached shoulder " + name + " error=" + socketError + " tick=" + tick + "/" + renderedAt);
    }

    private static void jumpProbe(Minecraft mc, int t) {
        boolean combined = t >= 26;
        int step = t % 26;
        mc.options.setCameraType(combined ? CameraType.THIRD_PERSON_BACK : CameraType.THIRD_PERSON_FRONT);
        mc.options.keyShift.setDown(combined && step < 21);
        if (step == 5) jumpsBeforePress = jumps;
        mc.options.keyJump.setDown(step == 6 || step == 7);
        if (step >= 4 && step <= 24)
            extraFrame = "jump-" + (stage == VIEWS.length ? "rest-" : "cast-") + (combined ? "shift-" : "solo-") + step;
    }

    private static void checkJump(Minecraft mc, String name) throws ReflectiveOperationException {
        checkShader(name);
        var player = mc.player;
        checkSockets(player.tickCount, name);
        int step = Integer.parseInt(name.substring(name.lastIndexOf('-') + 1));
        boolean down = name.contains("-shift-") && step <= 21;
        // LocalPlayer computes its crouching pose before sampling fresh keyboard input.
        boolean releaseTick = name.contains("-shift-") && (step == 21 || step == 22);
        if (mc.options.getCameraType().isFirstPerson() || crouchModel != player.isCrouching()
                || (!releaseTick && (crouchModel != down || player.isShiftKeyDown() != down))
                || !player.getMainHandItem().is(FrierenItems.STAFF.get()) || player.isUsingItem() != name.startsWith("jump-cast-")
                || StaffMotion.flight(player, 0) != 0 || StaffItemRenderer.getBeamAnchorAge(player.getId()) > 1)
            throw new AssertionError("wrong jump pose " + name + " crouch=" + crouchModel + " shift=" + player.isShiftKeyDown());
        if (airborne == player.onGround()) {
            airborne = !airborne;
            if (airborne) ++jumps; else ++landings;
        }
        // At low frame rates a whole jump can finish between steps 7 and 12;
        // the jump still happened as long as one was observed after the press.
        if ((step == 4 || step == 24) && airborne || step == 12 && !airborne && jumps == jumpsBeforePress)
            throw new AssertionError("missed jump or landing " + name);
        ++jumpFrames;
    }

    private static void teleport(Minecraft mc, int phase) throws ReflectiveOperationException {
        var binding = StaffTeleportClient.TELEPORT;
        var stack = mc.player.getMainHandItem();
        mc.options.setCameraType(phase < 12 ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
        ++age;
        if (phase == 10 && age == 8) {
            if (!java.util.Arrays.asList(mc.options.keyMappings).contains(binding)
                    || binding.getKey().getValue() != org.lwjgl.glfw.GLFW.GLFW_KEY_H)
                throw new AssertionError("missing H key");
            original = stack.copy();
            if (original.getDamageValue() != 15) throw new AssertionError("wrong test staff");
            teleportSealsBefore = StaffTeleportClient.sealsDrawn;
            binding.setDown(true);
            KeyMapping.click(binding.getKey());
        }
        if (phase == 10 && age >= 9 && age < 14) KeyMapping.click(binding.getKey());
        if (phase == 10 && age == 13) pending = "teleport-away";
        if (phase == 11) {
            if (age < 13) KeyMapping.click(binding.getKey());
            if (age == 13) binding.setDown(false);
            if (age == 17) {
                if (!stack.isEmpty()) throw new AssertionError("dismissal failed or repeated while held");
                var overlay = net.minecraft.client.gui.Gui.class.getDeclaredField("overlayMessageString");
                overlay.setAccessible(true);
                var msg = (Component)overlay.get(mc.gui);
                if (msg == null || !msg.getString().contains("[" + binding.getTranslatedKeyMessage().getString() + "]"))
                    throw new AssertionError("missing recall hint: " + msg);
                mc.options.hideGui = false;
                pending = "teleport-stored";
            }
        }
        if (phase == 12 && age == 1) {
            binding.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(org.lwjgl.glfw.GLFW.GLFW_KEY_J));
            KeyMapping.resetMapping();
            var tooltip = new java.util.ArrayList<Component>();
            original.getItem().appendHoverText(original, net.minecraft.world.item.Item.TooltipContext.of(mc.level),
                    tooltip, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
            if (tooltip.stream().noneMatch(line -> line.getString().contains("[" + binding.getTranslatedKeyMessage().getString() + "]")))
                throw new AssertionError("tooltip did not follow key rebind");
            KeyMapping.click(binding.getKey());
        }
        if (phase == 12 && age >= 5 && !stack.isEmpty()) pending = "teleport-return";
        if (phase == 13 && age == 2) extraFrame = "teleport-catch";
        if (phase == 13 && age >= 14) {
            if (!ItemStack.matches(stack, original) || mc.player.getInventory().countItem(FrierenItems.STAFF.get()) != 1)
                throw new AssertionError("recall changed the item or the count");
            int seals = StaffTeleportClient.sealsDrawn - teleportSealsBefore;
            if (seals <= 0) throw new AssertionError("teleport seal visual was not drawn");
            FrierenMod.LOG.info("TELEPORT_CLIENT_PASS: held H, empty hand, hint, rebound key, recall and components, seals={}", seals);
            pending = "teleport-finished";
        }
        if (age > 60) throw new AssertionError("teleport timeout " + phase);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (RUN == null || finished || pending != null || extraFrame != null) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            confirmExperiment(mc);
            if (mc.player != null && mc.player.containerMenu instanceof com.mak.frieren.luggage.SuitcaseMenu menu
                    && mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> && ready==stage) {
                if (menu.slots.size()!=76) throw new AssertionError("case slot count");
                if (++age>100) throw new AssertionError("case sync timeout");
                if (menu.getSlot(39).getItem().getCount()!=7 || age<8) return;
                boolean held = VIEWS[stage].name.equals("work-case-held");
                if (held==menu.getSlot(67+mc.player.getInventory().selected).mayPickup(mc.player)) throw new AssertionError("case hotbar lock");
                if (VIEWS[stage].name.equals("work-case-menu")) {
                    // Frame the open model beside the inventory instead of behind it.
                    mc.player.setYRot(age<=14 ? -32 : 0);
                    if (age==14) extraFrame="case-open";
                    if (age<20) return;
                    var state=mc.level.getBlockState(contact);
                    if (!state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)) throw new AssertionError("closed lid with open menu");
                    var faces=mc.getBlockRenderer().getBlockModel(state).getQuads(null,null,net.minecraft.util.RandomSource.create(42));
                    for (String key : List.of("case_open_front","case_open_back")) {
                        if (faces.stream().noneMatch(q -> q.getSprite().contents().name().getPath().endsWith(key))) throw new AssertionError("missing open case "+key);
                    }
                    FrierenMod.LOG.info("SUITCASE_CLIENT_PASS: both hands, open lid, placed menu, last slot and hotbar lock");
                }
                pending = VIEWS[stage].name;
                return;
            }
            if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen
                    && stage > 0 && stage <= VIEWS.length && VIEWS[stage-1].name.equals("work-tab")) {
                mc.setScreen(null);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                var id = mc.player.getUUID();
                mc.getSingleplayerServer().execute(() -> mc.getSingleplayerServer().getPlayerList().getPlayer(id).setGameMode(GameType.SURVIVAL));
            }
            if (mc.player != null && mc.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen
                    && stage < VIEWS.length && VIEWS[stage].name.equals("work-chest")) {
                if (mc.player.containerMenu.getSlot(0).getItem().getCount() != 3) return;
                chestSeen = true;
                mc.player.closeContainer();
            }
            if (mc.player == null || mc.level == null || mc.screen != null || mc.getOverlay() != null) return;
            var server = mc.getSingleplayerServer();
            if (server == null || !server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize()
                    .equals(Path.of(RUN, "saves", "verification-world").toAbsolutePath().normalize())) {
                throw new AssertionError("wrong test world");
            }
            if (serverFailure != null) throw new AssertionError(serverFailure);
            if (STAFF_REVIEW_ONLY) {
                staffReviewProbe(mc);
                return;
            }
            if (FIRE_LIGHTNING_ONLY) {
                fireLightningProbe(mc);
                return;
            }
            if (SPELLS_ONLY && stage == 0 && ready == -1) {
                // Jump straight to the spell-probe phase (phase 14): creative mode, staff probes, scrolls.
                stage = VIEWS.length + 14;
                ready = stage;
                age = 0;
            }
            if (stage==0 && !BENCH && mc.getWindow().getWidth()<100) {
                org.lwjgl.glfw.GLFW.glfwRestoreWindow(mc.getWindow().getWindow());
                return;
            }
            if (stage <= VIEWS.length && ready != stage) {
                if (!requested || ready == stage - 1) {
                    requested = true;
                    ready = -2;
                    int index = stage;
                    var uuid = mc.player.getUUID();
                    server.execute(() -> {
                        try { prepare(server.getPlayerList().getPlayer(uuid), index); }
                        catch (Throwable t) { serverFailure = t; }
                    });
                }
                return;
            }
            if (BENCH) {
                if (!(mc.level.getEntity(actorId) instanceof FrierenEntity f) || f.testPose()!=TestPose.WALK) return;
                if (benchStart == 0) {
                    benchStart = System.nanoTime() + 2 * WINDOW;
                    FrierenMod.LOG.info("BENCH_SCENE: {}x{} gpu={} view={} sim={} vsync={} maxFPS={} pos={}",
                            mc.getWindow().getWidth(),mc.getWindow().getHeight(),org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER),
                            mc.options.renderDistance().get(),mc.options.simulationDistance().get(),mc.options.enableVsync().get(),mc.options.framerateLimit().get(),mc.player.position());
                }
                double t = (System.nanoTime()-benchStart) * 2 * Math.PI / WINDOW;
                mc.player.setYRot((float)(24 * Math.sin(t)));
                mc.player.setXRot((float)(10 + 6 * Math.sin(2*t)));
                mc.options.hideGui = true;
                return;
            }
            // The Mikheit probe aims by itself for a few ticks; the Sharp Wire probe looks up and down to pull
            // the thread. Do not snap the view back while either of them controls the aim.
            boolean keepAim = stage - VIEWS.length == 14
                    && ((mikheitStage >= 2 && mikheitStage <= 4) || (sharpWireStage >= 2 && sharpWireStage <= 10)
                    || (sorganeilStaffStage >= 2 && sorganeilStaffStage <= 5)
                    || (judradjimStage >= 2 && judradjimStage <= 5)
                    || (vollzanbelStage >= 2 && vollzanbelStage <= 5)
                    || (zoltraakStage >= 1 && zoltraakStage <= 3));
            if (!keepAim) {
                mc.player.setYRot(0);
                mc.player.setXRot(stage < VIEWS.length ? VIEWS[stage].pitch : 0);
            }
            mc.options.hideGui = true;
            if (stage < VIEWS.length) {
                if (!(mc.level.getEntity(actorId) instanceof FrierenEntity f) || f.testPose() != VIEWS[stage].pose) return;
                boolean airCast = VIEWS[stage].name.equals("cast-air");
                String action = VIEWS[stage].name;
                if (action.startsWith("season-") && net.neoforged.fml.ModList.get().isLoaded("sereneseasons")) {
                    if (++age<145) return;
                    Outfit expected = switch(action) {
                        case "season-spring" -> Outfit.TRAVEL;
                        case "season-summer" -> Outfit.SUMMER;
                        default -> Outfit.WINTER;
                    };
                    if (f.outfit()!=expected) throw new AssertionError(action + " got " + f.outfit());
                    FrierenMod.LOG.info("OUTFIT_PASS: {} -> {} and dialogue", action, expected);
                    pending=action;
                    return;
                }
                if (action.equals("petals")) {
                    if (++age==4) extraFrame="petals-start";
                    if (age==11) extraFrame="petals-building";
                    if (age==20) extraFrame="petals-swap";
                    if (age==29) extraFrame="petals-dense";
                    if (age==39) extraFrame="petals-tail";
                    if (age<58) return;
                    if (f.outfit()!=com.mak.frieren.entity.Outfit.WINTER) throw new AssertionError("winter skin not synced");
                    pending=action;
                    return;
                }
                if (action.equals("flowers")) {
                    if (++age==1) {
                        flowersWavesBefore=com.mak.frieren.client.FlowerFieldVisuals.wavesDrawn;
                        flowersPetalsBefore=com.mak.frieren.client.FlowerFieldVisuals.petalsDrawn;
                    }
                    if (age==15) extraFrame="flowers-mid";
                    if (age<52) return;
                    if (!mc.level.getBlockState(mc.player.blockPosition().south(5)).is(net.minecraft.tags.BlockTags.SMALL_FLOWERS)) throw new AssertionError("field edge not synced");
                    int waves=com.mak.frieren.client.FlowerFieldVisuals.wavesDrawn-flowersWavesBefore;
                    int petals=com.mak.frieren.client.FlowerFieldVisuals.petalsDrawn-flowersPetalsBefore;
                    if (waves<=0) throw new AssertionError("flower field wave ring was not drawn");
                    if (petals<=0) throw new AssertionError("flower field petals were not drawn");
                    FrierenMod.LOG.info("FLOWERS_FX_PASS: bloom wave rings={} petals={} active={}",
                            waves, petals, com.mak.frieren.client.FlowerFieldVisuals.activeFields());
                    pending=action;
                    return;
                }
                if (action.startsWith("work-")) {
                    if (action.startsWith("work-case-")) {
                        if (++age>100) throw new AssertionError("case timeout "+action);
                        if (action.equals("work-case-left") || action.equals("work-case-staff")) {
                            boolean staff = action.equals("work-case-staff");
                            if (!staff && age==1) KeyMapping.click(mc.options.keySwapOffhand.getKey());
                            if ((!staff && age<12) || !mc.player.getOffhandItem().is(FrierenItems.SUITCASE.get())) return;
                            if (staff && !mc.player.getMainHandItem().is(FrierenItems.STAFF.get())) return;
                            if (staff) {
                                // Keep HUD on in first person so F1 cannot mask offhand rendering bugs.
                                mc.options.hideGui = !mc.options.getCameraType().isFirstPerson();
                                if (age==4) extraFrame="case-draw-fp";
                                if (age==12) extraFrame="case-left-fp";
                                if (age==24) extraFrame="case-raise-fp";
                                if (age==28) extraFrame="case-aim-fp";
                                if (age==29) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                                mc.options.keyUse.setDown(age>=20 && age<41);
                                if (age==34 || age==40) {
                                    if (StaffAimState.phase(mc.player)<.99F || shots.get()==0)
                                        throw new AssertionError("no confirmed cast with suitcase");
                                    extraFrame = age==34 ? "case-cast-front" : "case-cast-fp";
                                    FrierenMod.LOG.info("PLAYER_FP_CASE_PASS: {} phase={} staff={} offhand={}",extraFrame,
                                            StaffAimState.phase(mc.player),mc.player.getMainHandItem(),mc.player.getOffhandItem());
                                }
                                if (age==35) mc.options.setCameraType(CameraType.FIRST_PERSON);
                                if (age==76) extraFrame="case-lower-fp";
                                if (age==82) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                                if (age<85 || StaffAimState.phase(mc.player)>0) return;
                                FrierenMod.LOG.info("SUITCASE_CAST_PASS: cast, release and return with suitcase in offhand");
                            }
                            pending = action;
                            return;
                        }
                        if (!action.equals("work-case-placed") || age<12) return;
                        var state = mc.level.getBlockState(contact);
                        if (!state.is(com.mak.frieren.luggage.Suitcase.BLOCK.get())) throw new AssertionError("case missing");
                        var model = mc.getBlockRenderer().getBlockModel(state);
                        var item = mc.getItemRenderer().getModel(new ItemStack(FrierenItems.SUITCASE.get()),mc.level,mc.player,0);
                        for (var baked : List.of(model,item)) {
                            var faces = baked.getQuads(null,null,net.minecraft.util.RandomSource.create(42));
                            if (faces.isEmpty() || faces.stream().anyMatch(q -> q.getSprite().contents().name().getPath().equals("missingno")))
                                throw new AssertionError("missing suitcase model or texture");
                            if (Files.isRegularFile(Path.of(RUN,"config/frieren/packs/Briefcase_Bundle_backport.zip"))) {
                                for (var face : faces) {
                                    var sprite = face.getSprite().contents();
                                    if (!sprite.name().toString().equals("frieren:block/travel_case") || sprite.width()!=32 || sprite.height()!=32)
                                        throw new AssertionError("expected original 32x32 case layout on every face");
                                }
                            }
                        }
                        if (net.minecraft.client.resources.language.I18n.get("item.minecraft.bundle").equals("Briefcase"))
                            throw new AssertionError("vanilla bundle renamed");
                        pending = action;
                        return;
                    }
                    if (++age > 330) throw new AssertionError(action+" timeout "+f.position()+" "+f.intent()+" "+f.contactAge());
                    if (age == 50 || age == 100) FrierenMod.LOG.info("CLIENT_PROBE: {} {} {} contact={} block={}",action, f.position(),f.intent(),f.contactAge(), mc.level.getBlockState(contact));
                    if (action.equals("work-chest") && !chestSeen) return;
                    else if (action.equals("work-mimic") && (!f.isSwallowed() || age < 40)) return;
                    else if (action.equals("work-rescue")) {
                        if (age < 14 || f.isSwallowed() || f.isNoAi()) return;
                        FrierenMod.LOG.info("COMPANION_WORK_PASS: chest menu, capture, rescue, local AI pause/resume");
                    } else if (action.equals("work-treasure") || action.equals("work-shut")) {
                        if (!(mc.level.getBlockEntity(station) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity box)) return;
                        if (action.equals("work-treasure") ? box.getOpenNess(1) < .9 : box.getOpenNess(1) > .01) return;
                    } else if (action.equals("work-trap")) {
                        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                        if (age < 16 || !(mc.player.getVehicle() instanceof com.mak.frieren.entity.CofferMimic m) || !m.open()) return;
                    } else if (action.equals("work-dark")) {
                        mc.options.setCameraType(CameraType.FIRST_PERSON);
                        if (age < 6) return;
                        if (!mc.player.isPassenger() || !mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS))
                            throw new AssertionError("missing blindness during capture");
                    } else if (action.equals("work-escape")) {
                        mc.options.keyShift.setDown(age < 6);
                        if (age < 18 || mc.player.isPassenger() || mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)) return;
                    } else if (action.equals("work-timeout")) {
                        if (age == 80 && !mc.player.isPassenger()) throw new AssertionError("early escape");
                        if (age < 210 || mc.player.isPassenger()) return;
                    } else if (action.equals("work-tab")) {
                        if (!mc.player.isCreative()) return;
                        scrolls(mc);
                        FrierenMod.LOG.info("MIMIC_PASS: tab, persistent egg, automatic inspection, untouched loot, player dismount and timeout");
                    }
                    pending = action;
                    return;
                }
                if (action.equals("walk")) {
                    if (++age <= 16) return;
                    if (age <= 96) {
                        extraFrame = "step-" + (age - 16);
                        return;
                    }
                    FrierenMod.LOG.info("WALK_RANGE: min={} max={} swaps={} hairL={} hairR={} lag={}",
                            minStride,maxStride,legSwaps,maxLeft-minLeft,maxRight-minRight,maxLag);
                    if (minStride > -.42F || maxStride < .42F || legSwaps < 5)
                        throw new AssertionError("walk did not alternate legs for at least three cycles");
                    if (!(maxLeft-minLeft > .09F && maxRight-minRight > .09F && maxLag > .005F))
                        throw new AssertionError("hair bones are not swaying independently");
                    pending = action;
                    return;
                }
                if (action.startsWith("player-") || action.startsWith("mage-")) {
                    boolean player = action.startsWith("player-");
                    mc.options.setCameraType(player ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
                    if (++age > 190) throw new AssertionError(action+" timeout " + f.position()+" "+f.contactAge()+" "+f.intent());
                    if (player && age == 9) {
                        reachX = reachZ = 0;
                        FrierenMod.LOG.info("CLIENT_PROBE: {} at {} hand={} target={}",action,mc.player.position(),mc.player.getMainHandItem(),contact);
                        if (action.endsWith("pet")) {
                            var sheep = mc.level.getEntity(animalId);
                            mc.gameMode.interactAt(mc.player,sheep,new net.minecraft.world.phys.EntityHitResult(sheep,sheep.position().add(0,1,-.4)),InteractionHand.MAIN_HAND);
                        } else {
                            mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,new net.minecraft.world.phys.BlockHitResult(
                                    contact.getCenter().add(.2,.44,-.5),net.minecraft.core.Direction.NORTH,contact,false));
                        }
                    }
                    // A contact from the previous view can still be playing while the next
                    // fixture is syncing. Require a fresh gesture for the new target.
                    if (player ? age < 14 : f.contactAge() < 4 || f.contactAge() > 10) return;
                    if (action.equals("mage-block") && !contact.equals(BlockPos.containing(f.contactPoint()))) return;
                    if (action.endsWith("door")) {
                        var door = mc.level.getBlockState(contact);
                        if (!door.is(Blocks.OAK_DOOR) || !door.getValue(net.minecraft.world.level.block.DoorBlock.OPEN)) return;
                    }
                    if (action.endsWith("pet")) {
                        if (!(mc.level.getEntity(animalId) instanceof net.minecraft.world.entity.animal.Sheep sheep)) return;
                        if (sheep.getHealth()!=sheep.getMaxHealth()) throw new AssertionError("animal harmed: " + sheep.getHealth());
                        if (!player && !sheep.getBoundingBox().inflate(.1).contains(f.contactPoint())) return;
                    }
                    if (action.endsWith("block") && !mc.level.getBlockState(contact).is(player ? Blocks.OAK_PLANKS : Blocks.POPPY)) throw new AssertionError("changed block");
                    var actor = player ? (net.minecraft.world.entity.LivingEntity) mc.player : f;
                    var renderer = (LivingEntityRenderer<?,?>)mc.getEntityRenderDispatcher().getRenderer(actor);
                    var model = (net.minecraft.client.model.PlayerModel<?>)renderer.getModel();
                    float x = player ? reachX : model.rightArm.xRot, z = player ? reachZ : model.rightArm.zRot;
                    if (player && age == 14) FrierenMod.LOG.info("CLIENT_PROBE: {} rendered={} {} final={} {}",action,x,z,model.rightArm.xRot,model.rightArm.zRot);
                    if (Math.abs(x) < .4f && Math.abs(z)<.4f) return;
                    FrierenMod.LOG.info("CONTACT_PASS: {} rotX={} rotZ={}",action,x,z);
                    ++contactFrames;
                    pending = action;
                    return;
                }
                if (VIEWS[stage].name.equals("sleep") || VIEWS[stage].name.equals("wake")) {
                    boolean sleep = VIEWS[stage].name.equals("sleep");
                    if (++age > 200) throw new AssertionError("bed state: " + f.position() + " " + f.intent());
                    if (age < 12 || f.isSleeping() != sleep) return;
                    var head = mc.player.blockPosition().south(3).east();
                    var state = mc.level.getBlockState(head);
                    if (!state.is(Blocks.RED_BED) || state.getValue(net.minecraft.world.level.block.BedBlock.OCCUPIED) != sleep) return;
                    if (sleep && (!f.getSleepingPos().orElseThrow().equals(head) || f.hasStaffOut())) throw new AssertionError("bed alignment/staff");
                    if (sleep && age < 65) return;
                    pending = VIEWS[stage].name;
                    return;
                }
                if (VIEWS[stage].tracking()) {
                    if (AIM_ONLY) {
                        if (++age > 85) throw new AssertionError("missing beam " + action + " id=" + beamId + " pitch=" + f.getXRot());
                        var beam = mc.level.getEntity(beamId);
                        if (beam == null || f.castPose() < .999F || !f.hasStaffOut() || f.isAirborne()!=airCast) return;
                        if (!(boolean)beam.getClass().getMethod("fired").invoke(beam)) return;
                        pending = action;
                        return;
                    }
                    if (f.isAirborne() != airCast || !f.hasStaffOut()) return;
                    if (age == 0) StaffAimState.shot(f);
                    if (age >= 11 && f.castPose() < .999F) throw new AssertionError("cast did not reach full pose");
                    if (age >= 16 && Math.abs(f.getXRot() - VIEWS[stage].aim) > 2.9F)
                        throw new AssertionError("wrong pitch " + f.getXRot() + " in " + VIEWS[stage].name);
                }
                if (++age < (stage == 0 ? 40 : VIEWS[stage].name.equals("off") ? 42 : VIEWS[stage].tracking() ? 17 : 12)) return;
                if (VIEWS[stage].name.equals("off") && f.isCastingNow()) throw new AssertionError("cast did not settle");
                if (stage == 0) {
                    previewSkin(mc);
                    var renderer = mc.getEntityRenderDispatcher().getRenderer(f);
                    if (!(renderer instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?> living)
                            || !(living.getModel() instanceof com.mak.frieren.client.FrierenModel frierenModel)
                            || !frierenModel.hasElfFeatures()) {
                        throw new AssertionError("missing articulated elf ears or twin tails");
                    }
                    FrierenMod.LOG.info("ELF_FEATURES_PASS: pointed ears and two original-style hair locks with independent physics baked");
                    Path skinReference = Path.of(System.getProperty("frieren.modelSkinReference", ""));
                    Path atlasReference = Path.of(System.getProperty("frieren.modelAtlasReference", ""));
                    if (Files.isRegularFile(skinReference) && Files.isRegularFile(atlasReference)) {
                        int differingPixels = com.mak.frieren.client.FrierenHairAtlas.compare(skinReference, atlasReference);
                        if (differingPixels != 0) throw new AssertionError("v6 atlas differs by " + differingPixels + " pixels");
                        FrierenMod.LOG.info("ELF_ATLAS_PASS: v6 UV atlas matches the configured skin pixel-for-pixel");
                    }
                    var field = LivingEntityRenderer.class.getDeclaredField("layers");
                    field.setAccessible(true);
                    var layers = (List<?>) field.get(renderer);
                    if (layers.stream().filter(ItemInHandLayer.class::isInstance).count() != 1
                            || layers.stream().filter(CustomHeadLayer.class::isInstance).count() != 1)
                        throw new AssertionError("duplicated or missing hand/head layer");
                }
                if (f.hasStaffOut() && StaffItemRenderer.getBeamAnchorAge(actorId) > 2) return;
                pending = VIEWS[stage].name;
                return;
            }
            int phase = stage - VIEWS.length;
            if (phase < 9 && !mc.player.getMainHandItem().is(FrierenItems.STAFF.get())) return;
            if (phase >= 5 && phase <= 10 && ready != stage) {
                mc.options.keyUse.setDown(false);
                if (ready == stage - 1 && !mc.player.isUsingItem()) {
                    ready = -2;
                    var uuid = mc.player.getUUID();
                    if (phase == 5) {
                        floorY = mc.player.getY();
                        shotsBeforeFlight = shots.get();
                    }
                    server.execute(() -> {
                        try { flightSetup(server.getPlayerList().getPlayer(uuid), phase); }
                        catch (Throwable t) { serverFailure = t; }
                    });
                } else if (phase == 5 && ready == VIEWS.length) ready = stage - 1;
                return;
            }
            if (phase == 14) {
                if (age++ == 0) {
                    var uuid = mc.player.getUUID();
                    server.execute(() -> {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        sp.setGameMode(GameType.CREATIVE);
                        com.mak.frieren.item.SpellKnowledge.learnAll(sp);
                    });
                } else if (mc.player.isCreative()) {
                    // Own mana HUD: the synced pool must reach the client and the bar must be drawn once.
                    if (!manaHudLogged) {
                        mc.options.hideGui = false;
                        if (com.mak.frieren.client.ClientMana.ready() && com.mak.frieren.client.ManaHud.drawn > 0) {
                            float shownMana = com.mak.frieren.client.ManaHud.lastShownMana;
                            float shownMax = com.mak.frieren.client.ManaHud.lastShownMax;
                            if (Math.abs(com.mak.frieren.client.ClientMana.max - 150.0F) > 0.01F
                                    || Math.abs(shownMax - 150.0F) > 0.01F || shownMana < 0.0F)
                                throw new AssertionError("own mana HUD values wrong: synced "
                                        + com.mak.frieren.client.ClientMana.mana + "/"
                                        + com.mak.frieren.client.ClientMana.max + " shown " + shownMana + "/" + shownMax);
                            manaHudLogged = true;
                            manaHudShot = true;
                            FrierenMod.LOG.info("MANA_HUD_PASS: own mana hud synced mana={} max={} drawn={} shown={}/{}",
                                    com.mak.frieren.client.ClientMana.mana, com.mak.frieren.client.ClientMana.max,
                                    com.mak.frieren.client.ManaHud.drawn, shownMana, shownMax);
                            extraFrame = "mana-hud";
                        }
                        return;
                    }
                    if (manaHudShot) {
                        mc.options.hideGui = true;
                        manaHudShot = false;
                    }
                    if (sorganeilStaffStage < 6) {
                        sorganeilStaffProbe(mc);
                        return;
                    }
                    if (reelseidenStage < 6) {
                        reelseidenStaffProbe(mc);
                        return;
                    }
                    if (judradjimStage < 6) {
                        judradjimStaffProbe(mc);
                        return;
                    }
                    if (vollzanbelStage < 6) {
                        vollzanbelStaffProbe(mc);
                        return;
                    }
                    if (detoxStage < 6) {
                        detoxStaffProbe(mc);
                        return;
                    }
                    if (diagnosisStage < 6) {
                        diagnosisStaffProbe(mc);
                        return;
                    }
                    if (sharpWireStage < 11) {
                        sharpWireStaffProbe(mc);
                        return;
                    }
                    if (identifyPoisonStage < 6) {
                        identifyPoisonStaffProbe(mc);
                        return;
                    }
                    if (threeSpearsStage < 6) {
                        threeSpearsStaffProbe(mc);
                        return;
                    }
                    if (nephtyrStage < 6) {
                        nephtyrStaffProbe(mc);
                        return;
                    }
                    if (catastraviaStage < 6) {
                        catastraviaStaffProbe(mc);
                        return;
                    }
                    if (mikheitStage < 6) {
                        mikheitStaffProbe(mc);
                        return;
                    }
                    if (defenseStage < 12) {
                        defenseStaffProbe(mc);
                        return;
                    }
                    if (zoltraakStage < 14) {
                        zoltraakStaffProbe(mc);
                        return;
                    }
                    scrolls(mc);
                    pending = "scrolls";
                }
                return;
            }
            if (phase >= 10) {
                if (phase == 10 && mc.player.getMainHandItem().isEmpty()) return;
                teleport(mc, phase);
                return;
            }
            mc.options.setCameraType(phase == 2 || phase == 5 && age >= 21 || phase == 6 && age >= 13
                    ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
            if (phase == 9) mc.player.setXRot(4);
            mc.options.keyUse.setDown(phase == 1 || phase == 2 || phase == 6
                    || ((phase == 5 || phase == 7 || phase == 8) && age < 9));
            float aim = StaffAimState.phase(mc.player);
            ++age;
            if (phase == 0 && age == 4) extraFrame = "fp-draw";
            if (phase == 0 && age >= 16 && age <= 64) shiftProbe(mc, age - 15);
            if (phase == 2 && age <= 49) shiftProbe(mc, age);
            if (phase == 0 && age >= 66 && age < 118) jumpProbe(mc, age - 66);
            if (phase == 2 && age >= 51 && age < 103) jumpProbe(mc, age - 51);
            int directionTick = phase == 2 ? age - 104 : phase == 6 ? age - 16 : -1;
            if (directionTick >= 0 && directionTick < 40) {
                int view = directionTick / 8;
                float heading = new float[]{-55, 55, 0, 0, 0}[view];
                mc.player.setYRot(heading);
                mc.player.setYHeadRot(heading);
                mc.player.setXRot(new float[]{0, 0, -40, 40, 0}[view]);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (directionTick % 8 == 7) {
                    playerAxisError = Float.NaN;
                    extraFrame = (phase == 6 ? "flight-direction-" : "direction-")
                            + new String[]{"left","right","up","down","level"}[view];
                }
            }
            if (phase == 5 && (age == 7 || age == 19)) {
                float flight = StaffMotion.flight(mc.player, 0);
                if (age == 7 ? !(flight > 0 && flight < 1) : flight != 1)
                    throw new AssertionError("flight transition at " + age + " = " + flight);
                extraFrame = age == 7 ? "fp-takeoff" : "fp-hover";
            }
            if (phase == 6 && age == 6) extraFrame = "fp-hover-lift";
            if (phase == 6 && age == 12) extraFrame = "fp-hover-cast";
            if (phase == 7 && age == 7) {
                float flight = StaffMotion.flight(mc.player, 0);
                if (!(flight > 0 && flight < 1)) throw new AssertionError("landing skipped: " + flight);
                extraFrame = "fp-landing";
            }
            if (phase >= 5 && (age == 5 || age == 20 || age == 40)) {
                FrierenMod.LOG.info("CLIENT_PROBE: phase={} t={} height={} velocity={} grounded={} using={} staffFlight={} mayFly={} flying={}",
                        phase, age, mc.player.getY() - floorY, mc.player.getDeltaMovement().y,
                        mc.player.onGround(), mc.player.isUsingItem(), StaffFlightSpell.active(mc.player),
                        mc.player.mayFly(), mc.player.getAbilities().flying);
            }
            if (phase == 0 && age >= 123) pending = "fp-rest";
            if (phase == 1 && aim == 1 && shots.get() > 0 && age >= 12) pending = "fp-aim";
            if (phase == 2) {
                minimumAim = Math.min(minimumAim, aim);
                seriesTicks++;
                if (aim == 1 && shots.get() >= 2 && age >= 148) {
                    FrierenMod.LOG.info("CLIENT_PROBE: held series {} ticks, minimum aim={}", seriesTicks, minimumAim);
                    if (minimumAim < .999F) throw new AssertionError("aim dropped between confirmed shots: " + minimumAim);
                    pending = "tp-aim";
                }
            }
            if (phase == 3 && age >= 4 && !mc.player.isUsingItem() && aim == 1) pending = "fp-hold";
            if (phase == 4 && age >= 40 && aim == 0 && !mc.player.isUsingItem()) pending = "fp-released";
            if (phase == 5 && age >= 30 && !mc.player.isUsingItem() && StaffFlightSpell.active(mc.player)
                    && mc.player.getAbilities().flying && mc.player.getY() > floorY + .05 && aim == 0) {
                FrierenMod.LOG.info("CLIENT_PROBE: hovered {} blocks above platform", mc.player.getY() - floorY);
                pending = "tp-hover";
            }
            if (phase == 6 && age >= 59 && shots.get() > shotsBeforeFlight && aim == 1
                    && StaffFlightSpell.active(mc.player) && mc.player.getAbilities().flying) {
                FrierenMod.LOG.info("CLIENT_PROBE: mana at end of hover {}, cast while flying", lastMana);
                pending = "tp-hover-cast";
            }
            if (phase == 7 && age >= 45 && !mc.player.isUsingItem() && !StaffFlightSpell.active(mc.player)
                    && !mc.player.mayFly() && !mc.player.getAbilities().flying && mc.player.onGround() && aim == 0) pending = "fp-landed";
            if (phase == 8 && age >= 16 && aim == 0 && !mc.player.isUsingItem()
                    && mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(5),
                            e -> e.getClass().getName().equals("com.frierenvoid.DefenseEntity")).size() == 1) pending = "fp-defense";
            if (phase == 9 && age == 24) {
                var uuid = mc.player.getUUID();
                server.execute(() -> {
                    try {
                        var guard = server.getPlayerList().getPlayer(uuid).serverLevel().getEntity(shieldId);
                        if (!(guard instanceof net.minecraft.world.entity.LivingEntity living)
                                || !DefenseMagic.intercept(living, 1)) {
                            throw new AssertionError("missing ward contact");
                        }
                    } catch (Throwable t) { serverFailure = t; }
                });
            }
            if (phase == 9 && age >= 27 && mc.level.getEntity(actorId) instanceof FrierenEntity mage
                    && mage.isDefending() && mage.hasStaffOut() && mc.level.getEntity(shieldId) != null) pending = "companion-defense";
            if (age > 170) throw new AssertionError("stage=" + stage + " aim=" + aim + " shots=" + shots);
        } catch (Throwable t) { fail(mc, t); }
    }

    private static void staffReviewProbe(Minecraft mc) {
        mc.options.keyUse.setDown(false);
        mc.options.keyAttack.setDown(false);
        mc.options.keyShift.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.hideGui = false; // The companion nameplate must be observable.
        var server=mc.getSingleplayerServer();
        var uuid=mc.player.getUUID();
        if(staffReviewView>=STAFF_REVIEW_VIEWS.length) {
            if(staffReviewCaptured!=STAFF_REVIEW_VIEWS.length) return;
            finished=true;
            FrierenMod.LOG.info("STAFF_REVIEW_PASS: {} real-renderer frames, zero spell input",staffReviewCaptured);
            mc.stop();
            return;
        }
        int view=staffReviewView;
        boolean companion=view<2 || view==8;
        boolean aimed=view>=5;
        float yaw=switch(view) {case 3,6 -> -48F; case 4,7 -> 48F; default -> 0F;};
        if(!staffReviewRequested) {
            staffReviewRequested=true; staffReviewReady=false; staffReviewWait=0;
            server.execute(()->{
                try {
                    var sp=server.getPlayerList().getPlayer(uuid);
                    var world=sp.serverLevel();
                    if(staffReviewSpot==null) {
                        int x=sp.getBlockX(),z=sp.getBlockZ(),y=world.getMaxBuildHeight()-48;
                        staffReviewSpot=new Vec3(x+.5,y,z+.5);
                        for(int dx=-10;dx<=10;dx++) for(int dz=-10;dz<=10;dz++) {
                            world.setBlockAndUpdate(new BlockPos(x+dx,y-1,z+dz),Blocks.SMOOTH_STONE.defaultBlockState());
                            for(int dy=0;dy<=4;dy++) world.setBlockAndUpdate(new BlockPos(x+dx,y+dy,z+dz),Blocks.AIR.defaultBlockState());
                        }
                        world.setDayTime(6000); world.setWeatherParameters(6000,0,false,false);
                        world.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false,server);
                        var area=new net.minecraft.world.phys.AABB(x-16,y-4,z-16,x+16,y+10,z+16);
                        world.getEntities(sp,area,e->!(e instanceof net.minecraft.world.entity.player.Player))
                                .forEach(net.minecraft.world.entity.Entity::discard);
                        var f=FrierenEntities.FRIEREN.get().create(world);
                        // Load the saved travel outfit before the frozen pose. A wardrobe
                        // transition requires normal AI ticks and leaves petals in the shot.
                        var saved = f.saveWithoutId(new net.minecraft.nbt.CompoundTag());
                        saved.putString("Outfit", Outfit.TRAVEL.name());
                        saved.putBoolean("SeasonalOutfit", false);
                        f.load(saved);
                        f.setNoAi(true); f.setNoGravity(true);
                        f.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(FrierenItems.STAFF.get()));
                        f.moveTo(x+.5,y,z+3.3,180,0);
                        if(!world.addFreshEntity(f)) throw new AssertionError("staff review companion spawn");
                        FrierenSpawnData.get(world).remember(f.getUUID(),null); FrierenSpawner.dedupe(world);
                        actorId=f.getId();
                    }
                    var p=staffReviewSpot;
                    sp.setGameMode(GameType.CREATIVE);
                    sp.teleportTo(world,p.x,p.y,p.z,yaw,companion?10F:0F);
                    sp.setItemInHand(InteractionHand.MAIN_HAND,companion?ItemStack.EMPTY:new ItemStack(FrierenItems.STAFF.get()));
                    sp.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
                    sp.stopUsingItem(); sp.getAbilities().flying=false; sp.onUpdateAbilities();
                    var f=(FrierenEntity)world.getEntity(actorId);
                    f.moveTo(p.x+(companion?0:8),p.y,p.z+(companion?3.05:6),view==1||view==8?90:180,0);
                    f.setYHeadRot(f.getYRot()); f.yBodyRot=f.getYRot();
                    f.setTestPose(view==8?TestPose.CAST:TestPose.STAND);
                    StaffAimState.clear(sp); if(aimed&&!companion) StaffAimState.shot(sp);
                    staffReviewReady=true;
                } catch(Throwable t) {serverFailure=t;}
            });
            return;
        }
        if(!staffReviewReady || mc.level.getEntity(actorId)==null || staffReviewSpot==null) return;
        if(companion != mc.player.getMainHandItem().isEmpty()) return;
        mc.player.setYRot(yaw); mc.player.yRotO=yaw;
        mc.player.setYHeadRot(yaw); mc.player.yHeadRotO=yaw;
        mc.player.yBodyRot=mc.player.yBodyRotO=0;
        mc.player.setXRot(companion?10F:0F); mc.player.xRotO=mc.player.getXRot();
        boolean first=companion || view==2 || view==5;
        mc.options.setCameraType(first?CameraType.FIRST_PERSON:CameraType.THIRD_PERSON_FRONT);
        mc.options.fov().set(first?70:55);
        if(aimed&&!companion) {
            if(staffReviewWait==0) StaffAimState.shot(mc.player); else StaffAimState.sustain(mc.player);
        } else StaffAimState.clear(mc.player);
        server.execute(()->{
            var sp=server.getPlayerList().getPlayer(uuid); if(sp==null)return;
            sp.yBodyRot=sp.yBodyRotO=0;
            if(aimed&&!companion) StaffAimState.sustain(sp); else StaffAimState.clear(sp);
        });
        if(++staffReviewWait<32 || extraFrame!=null) return;
        if(aimed&&!companion && StaffAimState.phase(mc.player)<.99F) throw new AssertionError("review aim not held");
        if(staffReviewCaptured==view) extraFrame="staff-review-"+STAFF_REVIEW_VIEWS[view];
        else {staffReviewView++;staffReviewRequested=false;}
    }

    private static void checkStaffReviewFrame(Minecraft mc,String frame) {
        boolean companion=frame.contains("companion-");
        var actor=companion?mc.level.getEntity(actorId):mc.player;
        if(actor==null)throw new AssertionError("review actor missing");
        if(!companion && (!mc.player.getMainHandItem().is(FrierenItems.STAFF.get()) || mc.player.isUsingItem()))
            throw new AssertionError("staff review must be pose-only");
        var gem=StaffItemRenderer.getBeamAnchor(actor.getId());
        if(gem==null || !Double.isFinite(gem.lengthSqr()) || StaffItemRenderer.getBeamAnchorAge(actor.getId())>2)
            throw new AssertionError("staff review missing rendered gem: "+frame);
        if(companion && (actor.isCustomNameVisible() || actor.hasCustomName()))
            throw new AssertionError("default nameplate must work without a name tag");
        if(companion && ((FrierenEntity)actor).outfit()!=Outfit.TRAVEL)
            throw new AssertionError("expected the current travel outfit");
        FrierenMod.LOG.info("STAFF_REVIEW_FRAME: {} camera={} gem={} mesh={} texture={} aim={} using={}",frame,
                mc.options.getCameraType(),gem,com.mak.frieren.client.StaffModel.get().source(),
                com.mak.frieren.client.StaffModel.get().texture(),StaffAimState.phase(mc.player),mc.player.isUsingItem());
        staffReviewCaptured++;
    }

    /**
     * Real client input path for a staff slot spell: the server selects the Sorganeil
     * slot on the real player and hands them a staff, the client aims at the companion
     * and calls the same useItem() the right-click calls, which sends ServerboundUseItemPacket.
     */
    private static void sorganeilStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (sorganeilStaffStage) {
            case 0 -> {
                sorganeilAimReady = false;
                var spot = mc.player.position();
                var look = mc.player.getLookAngle();
                var flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
                var at = spot.add(flat.x * 2.5, 0, flat.z * 2.5);
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,
                                sp.getBoundingBox().inflate(8), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.SORGANEIL.equals(slots.get(i).id())) StaffSpellConfig.select(sp, i);
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        var pos = net.minecraft.core.BlockPos.containing(at.x, spot.y, at.z);
                        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
                        level.setBlockAndUpdate(pos.above(2), Blocks.AIR.defaultBlockState());
                        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
                        var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                        zombie.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                        zombie.setNoAi(true);
                        zombie.setNoGravity(true);
                        level.addFreshEntity(zombie);
                        sorganeilMobId = zombie.getId();
                    } catch (Throwable t) { serverFailure = t; }
                });
                sorganeilStaffStage = 1;
            }
            case 1 -> {
                // Wait until the zombie and the staff slot have reached the client before aiming.
                if (mc.level.getEntity(sorganeilMobId) == null) return;
                sorganeilStaffStage = 2;
                sorganeilStaffWait = 0;
            }
            case 2 -> {
                // Wait until the server confirms the same full-body view predicate
                // used by the spell instead of assuming a fixed packet delay.
                if (mc.level.getEntity(sorganeilMobId) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                }
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var mob = server.overworld().getEntity(sorganeilMobId);
                        if (sp != null && mob instanceof net.minecraft.world.entity.LivingEntity le) {
                            sp.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                                    le.getBoundingBox().getCenter());
                            sp.yHeadRot = sp.getYRot();
                            sp.yBodyRot = sp.getYRot();
                            var to = le.getBoundingBox().getCenter().subtract(sp.getEyePosition());
                            var look = sp.getViewVector(1F);
                            sorganeilAimReady = com.mak.frieren.item.Sorganeil.fullView(sp, le, server.overworld());
                            sorganeilAimInfo = "fullView=" + sorganeilAimReady + " dot=" + look.dot(to.normalize())
                                    + " yaw=" + sp.getYRot() + " pitch=" + sp.getXRot()
                                    + " eye=" + sp.getEyePosition() + " target=" + le.getBoundingBox().getCenter();
                        }
                    } catch (Throwable t) { serverFailure = t; }
                });
                if (++sorganeilStaffWait < 100 && !sorganeilAimReady) return;
                if (!sorganeilAimReady) {
                    throw new AssertionError("Sorganeil aim never reached server full-view predicate for probe target: " + sorganeilAimInfo);
                }
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                sorganeilStaffStage = 3;
            }
            case 3 -> {
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var mob = server.overworld().getEntity(sorganeilMobId);
                        sorganeilStaffBound = mob != null && com.mak.frieren.item.Sorganeil.isBound(mob);
                        sorganeilStaffInfo = "mob=" + (mob != null) + " dist=" + (mob == null ? -1 : sp.distanceTo(mob))
                                + " fullView=" + (mob instanceof net.minecraft.world.entity.LivingEntity le
                                        && com.mak.frieren.item.Sorganeil.fullView(sp, le, server.overworld()))
                                + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id())
                                + " hand=" + sp.getMainHandItem().getItem();
                    } catch (Throwable t) { serverFailure = t; }
                });
                sorganeilStaffStage = 4;
                sorganeilStaffWait = 0;
            }
            case 4 -> {
                // Wait for the use packet to be handled, then read the bind state once more.
                if (++sorganeilStaffWait < 10) return;
                sorganeilStaffRead = false;
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var mob = server.overworld().getEntity(sorganeilMobId);
                        sorganeilStaffBound = mob != null && com.mak.frieren.item.Sorganeil.isBound(mob);
                        sorganeilStaffInfo = "mob=" + (mob != null) + " dist=" + (mob == null ? -1 : sp.distanceTo(mob))
                                + " fullView=" + (mob instanceof net.minecraft.world.entity.LivingEntity le
                                        && com.mak.frieren.item.Sorganeil.fullView(sp, le, server.overworld()))
                                + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id())
                                + " hand=" + sp.getMainHandItem().getItem();
                        sorganeilStaffRead = true;
                    } catch (Throwable t) { serverFailure = t; }
                });
                sorganeilStaffStage = 5;
            }
            case 5 -> {
                if (!sorganeilStaffRead) return;
                boolean marked = sorganeilMobId >= 0 && com.mak.frieren.client.SorganeilVisuals.isMarked(sorganeilMobId);
                FrierenMod.LOG.info("SORGANEIL_STAFF_PASS: staff slot cast bound={} mob visual marked={} rings={} {}",
                        sorganeilStaffBound, marked, com.mak.frieren.client.SorganeilVisuals.ringsDrawn, sorganeilStaffInfo);
                if (!sorganeilStaffBound) throw new AssertionError("staff right-click did not bind the mob: " + sorganeilStaffInfo);
                if (!marked) throw new AssertionError("bound mob has no Sorganeil visual marker: " + sorganeilStaffInfo);
                sorganeilStaffStage = 6;
            }
            default -> { }
        }
    }

    /**
     * Real client input path for the Reelseiden staff slot: the server selects the
     * slot and hands the real player a staff, the client aims at a zombie three
     * blocks ahead and calls the same useItem() the right-click calls, then waits
     * for the cut packet and the world-space ribbon pass to draw it.
     */
    private static void reelseidenStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (reelseidenStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                var spot = mc.player.position();
                var look = mc.player.getLookAngle();
                var flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
                var at = spot.add(flat.x * 4.6, 0, flat.z * 4.6);
                reelseidenSlashesBefore = com.mak.frieren.client.ReelseidenVisuals.slashesDrawn;
                reelseidenSlicedSeen = false;
                reelseidenHalvesBefore = com.mak.frieren.client.ReelseidenSlices.halvesDrawn;
                reelseidenFragmentsBefore = com.mak.frieren.client.ReelseidenSlices.fragmentsDrawn;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.REELSEIDEN.equals(slots.get(i).id())) StaffSpellConfig.select(sp, i);
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        // Clear the zombie left bound by the Sorganeil probe and any loose items
                        // from earlier scenarios so they do not sit on the cut.
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,
                                sp.getBoundingBox().inflate(8), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        var pos = net.minecraft.core.BlockPos.containing(at.x, spot.y, at.z);
                        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
                        level.setBlockAndUpdate(pos.above(2), Blocks.AIR.defaultBlockState());
                        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
                        var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                        zombie.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                        zombie.setNoAi(true);
                        zombie.setNoGravity(true);
                        zombie.setHealth(6.0F); // 12 damage kills it, so the model must split
                        level.addFreshEntity(zombie);
                        reelseidenMobId = zombie.getId();
                        // Two oak planks on the ray: the cut must break them and throw fragments.
                        var eye = sp.getEyePosition();
                        var dir = zombie.getBoundingBox().getCenter().subtract(eye).normalize();
                        var b1 = net.minecraft.core.BlockPos.containing(eye.add(dir.scale(2.4)));
                        var b2 = net.minecraft.core.BlockPos.containing(eye.add(dir.scale(3.3)));
                        level.setBlockAndUpdate(b1, Blocks.OAK_PLANKS.defaultBlockState());
                        level.setBlockAndUpdate(b2, Blocks.OAK_PLANKS.defaultBlockState());
                        reelseidenBlockA = b1.asLong();
                        reelseidenBlockB = b2.asLong();
                    } catch (Throwable t) { serverFailure = t; }
                });
                reelseidenStage = 1;
            }
            case 1 -> reelseidenStage = 2; // hand and slot reach the client
            case 2 -> {
                if (mc.level.getEntity(reelseidenMobId) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                }
                reelseidenStage = 3; // one tick for the new rotation to reach the server
            }
            case 3 -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                reelseidenStage = 4;
            }
            case 4 -> {
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var level = server.overworld();
                        var mob = level.getEntity(reelseidenMobId);
                        reelseidenHit = mob instanceof net.minecraft.world.entity.LivingEntity le && !le.isAlive();
                        reelseidenHealth = mob instanceof net.minecraft.world.entity.LivingEntity le ? le.getHealth() : -1F;
                        reelseidenBlocksCut = level.getBlockState(net.minecraft.core.BlockPos.of(reelseidenBlockA)).isAir()
                                && level.getBlockState(net.minecraft.core.BlockPos.of(reelseidenBlockB)).isAir();
                        reelseidenInfo = "mob=" + (mob != null) + " dist=" + (mob == null ? -1 : sp.distanceTo(mob))
                                + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id())
                                + " hand=" + sp.getMainHandItem().getItem()
                                + " blocksCut=" + reelseidenBlocksCut
                                + " mana=" + FrierenMana.current(sp);
                    } catch (Throwable t) { serverFailure = t; }
                });
                reelseidenStage = 5;
                reelseidenWait = 0;
            }
            case 5 -> {
                // The slice marker disappears once the corpse is removed or the halves finish,
                // so remember whether it was seen on any tick of the wait.
                if (com.mak.frieren.client.ReelseidenSlices.isSliced(reelseidenMobId)) reelseidenSlicedSeen = true;
                // The client slice packet and the entity death update can arrive on
                // adjacent ticks. Keep observing through most of the 18-tick slice
                // lifetime instead of treating a late packet as a failed render.
                if (++reelseidenWait < 16) {
                    // Capture the cut mid-flight for visual review.
                    if (reelseidenWait == 6) extraFrame = "reelseiden-cut";
                    return;
                }
                int drawn = com.mak.frieren.client.ReelseidenVisuals.slashesDrawn - reelseidenSlashesBefore;
                int halves = com.mak.frieren.client.ReelseidenSlices.halvesDrawn - reelseidenHalvesBefore;
                int fragments = com.mak.frieren.client.ReelseidenSlices.fragmentsDrawn - reelseidenFragmentsBefore;
                boolean sliced = reelseidenSlicedSeen || com.mak.frieren.client.ReelseidenSlices.isSliced(reelseidenMobId);
                boolean fx = drawn > 0;
                FrierenMod.LOG.info("REELSEIDEN_STAFF_PASS: staff slot cast killed={} health={} sliced={} halves={} fragments={} blocksCut={} fx={} slashes={} embers={} {}",
                        reelseidenHit, reelseidenHealth, sliced, halves, fragments, reelseidenBlocksCut, fx, drawn,
                        com.mak.frieren.client.ReelseidenVisuals.embersDrawn, reelseidenInfo);
                if (!reelseidenHit) throw new AssertionError("staff right-click did not kill the mob: " + reelseidenInfo);
                if (!reelseidenBlocksCut) throw new AssertionError("cut did not break the blocks on the line: " + reelseidenInfo);
                if (!fx) throw new AssertionError("Reelseiden cut was not drawn: " + reelseidenInfo);
                if (halves <= 0) throw new AssertionError("sliced mob was not drawn as two halves: " + reelseidenInfo);
                if (fragments <= 0) throw new AssertionError("cut blocks produced no fragments: " + reelseidenInfo);
                if (!sliced) throw new AssertionError("sliced mob has no slice marker: " + reelseidenInfo);
                reelseidenStage = 6;
            }
            default -> { }
        }
    }

    /** A separate scenario: it never marks unrelated spell probes as passed. */
    private static void fireLightningProbe(Minecraft mc) throws java.io.IOException {
        var server = mc.getSingleplayerServer();
        var uuid = mc.player.getUUID();
        mc.options.keyUse.setDown(false);
        mc.options.keyShift.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.hideGui = true;
        switch (fireLightningStage) {
            case 0 -> {
                stage = VIEWS.length + 14;
                requested = true;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        int x = sp.getBlockX(), z = sp.getBlockZ();
                        int y = level.getMaxBuildHeight() - 48;
                        for (int dx = -16; dx <= 16; dx++) for (int dz = -16; dz <= 16; dz++) {
                            var floor = new BlockPos(x + dx, y - 1, z + dz);
                            level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
                            for (int dy = 1; dy <= 5; dy++) {
                                level.setBlockAndUpdate(floor.above(dy), Blocks.AIR.defaultBlockState());
                            }
                        }
                        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING)
                                .set(false, server);
                        level.setDayTime(6000);
                        level.setWeatherParameters(6000, 0, false, false);
                        sp.setGameMode(GameType.CREATIVE);
                        sp.teleportTo(level, x + 0.5, y, z + 0.5, 0, 0);
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        sp.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                        com.mak.frieren.item.SpellKnowledge.learnAll(sp);
                        fireLightningSpot = sp.position();
                        fireLightningReady = true;
                    } catch (Throwable t) { serverFailure = t; }
                });
                fireLightningStage = 1;
            }
            case 1 -> {
                if (++fireLightningWait > 200) throw new AssertionError("focused arena did not sync");
                if (!fireLightningReady || !mc.player.isCreative()
                        || !mc.player.getMainHandItem().is(FrierenItems.STAFF.get())
                        || mc.player.position().distanceToSqr(fireLightningSpot) > 0.1) return;
                previewSkin(mc);
                mc.player.setYRot(0);
                mc.player.setXRot(0);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                fireLightningWait = 0;
                fireLightningStage = 2;
            }
            case 2 -> {
                judradjimStaffProbe(mc);
                if (judradjimStage == 6) fireLightningStage = 3;
            }
            case 3 -> {
                if (++fireLightningWait < 15) return;
                mc.player.setYRot(0);
                mc.player.setXRot(0);
                fireLightningStage = 4;
            }
            case 4 -> {
                vollzanbelStaffProbe(mc);
                if (vollzanbelStage != 6) return;
                finished = true;
                FrierenMod.LOG.info("FIRE_LIGHTNING_CLIENT_PASS: {} captured frames; real staff casts, damage, level V footprint and render layers", captured);
                mc.stop();
            }
            default -> throw new AssertionError("unknown fire/lightning scenario stage");
        }
    }

    /**
     * Real client input path for the Judradjim staff slot: the server selects the
     * slot and hands the real player a staff, the client aims at two zombies in
     * front and calls the same useItem() the right-click calls, then waits for
     * the arc packet and the lightning pass to draw the fan.
     */
    private static void judradjimStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (judradjimStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                judradjimRead = false;
                judradjimHits = false;
                judradjimInfo = "";
                judradjimWait = 0;
                judradjimVisualAge = -1;
                judradjimShotA = judradjimShotB = false;
                var spot = mc.player.position();
                var look = mc.player.getLookAngle();
                var flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
                var atA = spot.add(flat.x * 3.4, 0, flat.z * 3.4);
                var atB = spot.add(flat.x * 4.8, 0, flat.z * 4.8);
                judradjimBoltsBefore = com.mak.frieren.client.JudradjimVisuals.boltsDrawn;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.JUDRAJIM.equals(slots.get(i).id())) StaffSpellConfig.select(sp, i);
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        clearSpellTargets(level, sp, com.mak.frieren.item.Judradjim.RANGE
                                + com.mak.frieren.item.Judradjim.CHAIN_RADIUS + 2);
                        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        // Keep the targets out of generated terrain and prevent a fall or
                        // suffocation tick from changing health before the cast arrives.
                        for (Vec3 at : new Vec3[]{atA, atB}) {
                            var pos = net.minecraft.core.BlockPos.containing(at.x, spot.y, at.z);
                            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                            level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
                            level.setBlockAndUpdate(pos.above(2), Blocks.AIR.defaultBlockState());
                            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
                        }
                        var za = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                        var zb = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                        za.setPos(atA.x, spot.y, atA.z);
                        zb.setPos(atB.x, spot.y, atB.z);
                        za.setNoAi(true);
                        zb.setNoAi(true);
                        za.setNoGravity(true);
                        zb.setNoGravity(true);
                        za.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
                                new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
                        zb.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
                                new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
                        za.setHealth(20.0F);
                        zb.setHealth(20.0F);
                        judradjimHealthBeforeA = za.getHealth();
                        judradjimHealthBeforeB = zb.getHealth();
                        level.addFreshEntity(za);
                        level.addFreshEntity(zb);
                        judradjimMobA = za.getId();
                        judradjimMobB = zb.getId();
                    } catch (Throwable t) { serverFailure = t; }
                });
                judradjimStage = 1;
            }
            case 1 -> {
                // Wait for the synchronized targets before aiming; the saved world
                // can take more than one client tick to deliver both entities.
                if (!mc.player.getMainHandItem().is(FrierenItems.STAFF.get())
                        || mc.level.getEntity(judradjimMobA) == null || mc.level.getEntity(judradjimMobB) == null) {
                    if (++judradjimWait > 100) throw new AssertionError("Judradjim targets or staff did not sync");
                    return;
                }
                judradjimWait = 0;
                judradjimStage = 2;
            }
            case 2 -> {
                if (mc.level.getEntity(judradjimMobA) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                }
                if (++judradjimWait < 6) return;
                judradjimWait = 0;
                judradjimStage = 3;
            }
            case 3 -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                judradjimStage = 4;
            }
            case 4 -> {
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var level = server.overworld();
                        var a = level.getEntity(judradjimMobA);
                        var b = level.getEntity(judradjimMobB);
                        float ha = a instanceof net.minecraft.world.entity.LivingEntity le ? le.getHealth() : -1F;
                        float hb = b instanceof net.minecraft.world.entity.LivingEntity le ? le.getHealth() : -1F;
                        judradjimHits = ha >= 0F && hb >= 0F
                                && ha < judradjimHealthBeforeA - 0.01F
                                && hb < judradjimHealthBeforeB - 0.01F;
                        judradjimInfo = "a=" + ha + "/" + judradjimHealthBeforeA
                                + " b=" + hb + "/" + judradjimHealthBeforeB
                                + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id())
                                + " hand=" + sp.getMainHandItem().getItem();
                        judradjimRead = true;
                    } catch (Throwable t) { serverFailure = t; }
                });
                judradjimStage = 5;
                judradjimWait = 0;
            }
            case 5 -> {
                if (com.mak.frieren.client.JudradjimVisuals.boltsDrawn > judradjimBoltsBefore) {
                    if (judradjimVisualAge < 0) judradjimVisualAge = 0;
                    else judradjimVisualAge++;
                    if (!judradjimShotA && com.mak.frieren.client.JudradjimVisuals.activeCasts() > 0) {
                        extraFrame = "judradjim-fan";
                        judradjimShotA = true;
                    } else if (!judradjimShotB && judradjimVisualAge >= 2
                            && com.mak.frieren.client.JudradjimVisuals.activeCasts() > 0) {
                        mc.player.setYRot(mc.player.getYRot() + 70F);
                        mc.player.setYHeadRot(mc.player.getYRot());
                        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                        extraFrame = "judradjim-profile";
                        judradjimShotB = true;
                    }
                }
                if (++judradjimWait < 8 || judradjimWait < 100 && (!judradjimRead
                        || com.mak.frieren.client.JudradjimVisuals.boltsDrawn == judradjimBoltsBefore)) {
                    return;
                }
                if (!judradjimRead) throw new AssertionError("Judradjim server result timed out: " + judradjimInfo);
                int bolts = com.mak.frieren.client.JudradjimVisuals.boltsDrawn - judradjimBoltsBefore;
                boolean fx = bolts > 0;
                FrierenMod.LOG.info("JUDRADJIM_STAFF_PASS: staff slot cast hits={} fx={} bolts={} casts={} {}",
                        judradjimHits, fx, bolts, com.mak.frieren.client.JudradjimVisuals.castsDrawn, judradjimInfo);
                if (!judradjimHits) throw new AssertionError("staff right-click did not strike both zombies: " + judradjimInfo);
                if (!fx) throw new AssertionError("Judradjim arcs were not drawn: " + judradjimInfo);
                if (FIRE_LIGHTNING_ONLY && (!judradjimShotA || !judradjimShotB))
                    throw new AssertionError("Judradjim live first/third-person frames were not captured");
                judradjimStage = 6;
            }
            default -> { }
        }
    }

    /**
     * Real client input path for the Vollzanbel staff slot: the server selects the
     * slot, sets it to level V (the widest cone) and hands the real player a staff,
     * the client aims at two tough zombies in front and calls the same useItem()
     * the right-click calls, then waits for the torrent packet and the level pass
     * to draw the scaled cone. The packet must carry the level V footprint.
     */
    private static void vollzanbelStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (vollzanbelStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                vollzanbelSetupReady = vollzanbelRead = vollzanbelHits = false;
                vollzanbelInfo = "";
                vollzanbelWait = 0;
                vollzanbelVisualAge = -1;
                vollzanbelShotA = vollzanbelShotB = false;
                var spot = mc.player.position();
                var look = mc.player.getLookAngle();
                var flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
                var atA = spot.add(flat.x * 3.4, 0, flat.z * 3.4);
                var atB = spot.add(flat.x * 6.0, 0, flat.z * 6.0);
                vollzanbelPuffsBefore = com.mak.frieren.client.VollzanbelVisuals.puffsDrawn;
                vollzanbelTonguesBefore = com.mak.frieren.client.VollzanbelVisuals.tonguesDrawn;
                vollzanbelStreaksBefore = com.mak.frieren.client.VollzanbelVisuals.streaksDrawn;
                vollzanbelOrbsBefore = com.mak.frieren.client.VollzanbelVisuals.orbsDrawn;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.VOLLZANBEL.equals(slots.get(i).id())) StaffSpellConfig.select(sp, i);
                        }
                        if (!StaffSpellConfig.setLevel(StaffSpellConfig.VOLLZANBEL, 5))
                            throw new AssertionError("missing Vollzanbel staff slot");
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        // Level V reaches beyond the old radius-10 zombie cleanup.
                        // Remove every eligible fixture creature, otherwise a third
                        // survivor can make a correct targets=3 packet fail the probe.
                        clearSpellTargets(level, sp, com.mak.frieren.item.Vollzanbel.reach(5) + 2);
                        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        // Keep both targets in open space on a stable floor so terrain
                        // clipping or a gravity tick cannot remove one from the cone.
                        for (Vec3 at : new Vec3[]{atA, atB}) {
                            var pos = net.minecraft.core.BlockPos.containing(at.x, spot.y, at.z);
                            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                            level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
                            level.setBlockAndUpdate(pos.above(2), Blocks.AIR.defaultBlockState());
                            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
                        }
                        var za = toughZombie(level, atA, spot.y);
                        var zb = toughZombie(level, atB, spot.y);
                        vollzanbelMobA = za.getId();
                        vollzanbelMobB = zb.getId();
                        vollzanbelSetupReady = true;
                    } catch (Throwable t) { serverFailure = t; }
                });
                vollzanbelStage = 1;
            }
            case 1 -> {
                if (!vollzanbelSetupReady || !mc.player.getMainHandItem().is(FrierenItems.STAFF.get())
                        || mc.level.getEntity(vollzanbelMobA) == null || mc.level.getEntity(vollzanbelMobB) == null) {
                    if (++vollzanbelWait > 100) throw new AssertionError("Vollzanbel targets or staff did not sync");
                    return;
                }
                vollzanbelWait = 0;
                vollzanbelStage = 2;
            }
            case 2 -> {
                if (mc.level.getEntity(vollzanbelMobA) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                }
                if (++vollzanbelWait < 6) return;
                vollzanbelWait = 0;
                vollzanbelStage = 3;
            }
            case 3 -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                vollzanbelStage = 4;
            }
            case 4 -> {
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var level = server.overworld();
                        var a = level.getEntity(vollzanbelMobA);
                        var b = level.getEntity(vollzanbelMobB);
                        float ha = a instanceof net.minecraft.world.entity.LivingEntity le ? le.getHealth() : -1F;
                        float hb = b instanceof net.minecraft.world.entity.LivingEntity le ? le.getHealth() : -1F;
                        vollzanbelHits = Math.abs(ha - 40.0F) < 0.01F && Math.abs(hb - 40.0F) < 0.01F;
                        vollzanbelInfo = "a=" + ha + " b=" + hb
                                + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id())
                                + " level=" + (StaffSpellConfig.current(sp) == null ? -1 : StaffSpellConfig.current(sp).level());
                        vollzanbelRead = true;
                    } catch (Throwable t) { serverFailure = t; }
                });
                vollzanbelStage = 5;
                vollzanbelWait = 0;
            }
            case 5 -> {
                if (com.mak.frieren.client.VollzanbelVisuals.tonguesDrawn > vollzanbelTonguesBefore) {
                    if (vollzanbelVisualAge < 0) vollzanbelVisualAge = 0;
                    else vollzanbelVisualAge++;
                    if (!vollzanbelShotA && com.mak.frieren.client.VollzanbelVisuals.activeCasts() > 0) {
                        extraFrame = "vollzanbel-torrent";
                        vollzanbelShotA = true;
                    } else if (!vollzanbelShotB && vollzanbelVisualAge >= 5
                            && com.mak.frieren.client.VollzanbelVisuals.activeCasts() > 0) {
                        // The packet is in world space, so turning the player shows the
                        // whole cone in profile for the comparison frame.
                        float yaw = mc.player.getYRot() + 70F;
                        mc.player.setYRot(yaw);
                        mc.player.setYHeadRot(yaw);
                        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                        extraFrame = "vollzanbel-cone";
                        vollzanbelShotB = true;
                    }
                }
                if (++vollzanbelWait < 18 || vollzanbelWait < 100 && (!vollzanbelRead
                        || com.mak.frieren.client.VollzanbelVisuals.tonguesDrawn == vollzanbelTonguesBefore)) {
                    return;
                }
                if (!vollzanbelRead) throw new AssertionError("Vollzanbel server result timed out: " + vollzanbelInfo);
                int puffs = com.mak.frieren.client.VollzanbelVisuals.puffsDrawn - vollzanbelPuffsBefore;
                int tongues = com.mak.frieren.client.VollzanbelVisuals.tonguesDrawn - vollzanbelTonguesBefore;
                int streaks = com.mak.frieren.client.VollzanbelVisuals.streaksDrawn - vollzanbelStreaksBefore;
                int orbs = com.mak.frieren.client.VollzanbelVisuals.orbsDrawn - vollzanbelOrbsBefore;
                // The packet must carry the level V footprint: reach 13.8, tan(40°), tan(30°), scale 13.8/9.
                boolean scaled = Math.abs(com.mak.frieren.client.VollzanbelVisuals.lastReach - 13.8F) < 0.01F
                        && Math.abs(com.mak.frieren.client.VollzanbelVisuals.lastTanH - (float) Math.tan(Math.toRadians(40))) < 0.005F
                        && Math.abs(com.mak.frieren.client.VollzanbelVisuals.lastTanV - (float) Math.tan(Math.toRadians(30))) < 0.005F
                        && Math.abs(com.mak.frieren.client.VollzanbelVisuals.lastScale - 13.8F / 9.0F) < 0.005F
                        && com.mak.frieren.client.VollzanbelVisuals.lastTargets == 2;
                boolean drawn = puffs > 0 && tongues > 0 && streaks > 0 && orbs > 0;
                FrierenMod.LOG.info("VOLLZANBEL_STAFF_PASS: staff slot cast hits={} fx={} scaled={} puffs={} tongues={} streaks={} orbs={} reach={} tanH={} tanV={} scale={} targets={} {}",
                        vollzanbelHits, drawn, scaled, puffs, tongues, streaks, orbs,
                        com.mak.frieren.client.VollzanbelVisuals.lastReach,
                        com.mak.frieren.client.VollzanbelVisuals.lastTanH,
                        com.mak.frieren.client.VollzanbelVisuals.lastTanV,
                        com.mak.frieren.client.VollzanbelVisuals.lastScale,
                        com.mak.frieren.client.VollzanbelVisuals.lastTargets, vollzanbelInfo);
                if (!vollzanbelHits) throw new AssertionError("staff right-click did not scorch both zombies: " + vollzanbelInfo);
                if (!drawn) throw new AssertionError("Vollzanbel torrent was not drawn: " + vollzanbelInfo);
                if (!scaled) throw new AssertionError("Vollzanbel FX did not use the level V footprint: " + vollzanbelInfo);
                if (FIRE_LIGHTNING_ONLY && (!vollzanbelShotA || !vollzanbelShotB))
                    throw new AssertionError("Vollzanbel live first/third-person frames were not captured");
                vollzanbelStage = 6;
            }
            default -> { }
        }
    }

    /**
     * Real client input path for the Detoxification staff slot: the server selects
     * the slot, sets it to level III and gives the real player a staff, then poisons
     * the player. The client calls the same useItem() the right-click calls and the
     * test waits for the mint aura pass: poison must be gone, the ground ring must
     * carry the level III radius (6 blocks) and every visual layer must have drawn.
     */
    private static void detoxStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (detoxStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                detoxSetupReady = false;
                detoxRead = false;
                detoxCured = false;
                detoxInfo = "";
                detoxWait = 0;
                detoxGlowsBefore = com.mak.frieren.client.DetoxVisuals.glowsDrawn;
                detoxAurasBefore = com.mak.frieren.client.DetoxVisuals.aurasDrawn;
                detoxRingsBefore = com.mak.frieren.client.DetoxVisuals.ringsDrawn;
                detoxSparksBefore = com.mak.frieren.client.DetoxVisuals.sparksDrawn;
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.DETOX.equals(slots.get(i).id())) StaffSpellConfig.select(sp, i);
                        }
                        StaffSpellConfig.setLevel(StaffSpellConfig.DETOX, 3);
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        sp.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.POISON, 400, 1));
                        detoxInfo = "setup slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id())
                                + " level=" + (StaffSpellConfig.current(sp) == null ? -1 : StaffSpellConfig.current(sp).level())
                                + " poison=" + sp.hasEffect(net.minecraft.world.effect.MobEffects.POISON);
                        detoxSetupReady = true;
                    } catch (Throwable t) { serverFailure = t; }
                });
                detoxStage = 1;
            }
            case 1 -> {
                // Do not send the click until the server setup has completed and
                // both the staff and poison effect have reached the client.
                if (!detoxSetupReady || !mc.player.getMainHandItem().is(FrierenItems.STAFF.get())
                        || !mc.player.hasEffect(net.minecraft.world.effect.MobEffects.POISON)) {
                    if (++detoxWait > 100) throw new AssertionError("Detox setup did not sync: " + detoxInfo
                            + " hand=" + mc.player.getMainHandItem().getItem()
                            + " clientPoison=" + mc.player.hasEffect(net.minecraft.world.effect.MobEffects.POISON));
                    return;
                }
                detoxWait = 0;
                detoxStage = 2;
            }
            case 2 -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                detoxStage = 3;
            }
            case 3 -> {
                detoxStage = 4;
                detoxWait = 0;
            }
            case 4 -> {
                // Integrated-server tasks can run before the use-item packet from
                // the same client tick. Poll until the cast has actually cleared
                // poison, while retaining the latest server-side diagnostic.
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        boolean poisoned = sp.hasEffect(net.minecraft.world.effect.MobEffects.POISON);
                        var slot = StaffSpellConfig.current(sp);
                        detoxInfo = "poisoned=" + poisoned + " slot=" + (slot == null ? "null" : slot.id())
                                + " level=" + (slot == null ? -1 : slot.level());
                        if (!poisoned) {
                            detoxCured = true;
                            detoxRead = true;
                        }
                    } catch (Throwable t) { serverFailure = t; }
                });
                if (++detoxWait == 4) extraFrame = "detox-aura";
                if (detoxWait < 14 || !detoxRead && detoxWait < 80) {
                    return;
                }
                int glows = com.mak.frieren.client.DetoxVisuals.glowsDrawn - detoxGlowsBefore;
                int auras = com.mak.frieren.client.DetoxVisuals.aurasDrawn - detoxAurasBefore;
                int rings = com.mak.frieren.client.DetoxVisuals.ringsDrawn - detoxRingsBefore;
                int sparks = com.mak.frieren.client.DetoxVisuals.sparksDrawn - detoxSparksBefore;
                boolean fx = glows > 0 && auras > 0 && rings > 0 && sparks > 0;
                boolean scaled = Math.abs(com.mak.frieren.client.DetoxVisuals.lastRadius - 6.0F) < 0.01F
                        && com.mak.frieren.client.DetoxVisuals.lastTargets >= 1;
                FrierenMod.LOG.info("DETOX_STAFF_PASS: staff slot cast cured={} fx={} scaled={} glows={} auras={} rings={} sparks={} radius={} targets={} {}",
                        detoxCured, fx, scaled, glows, auras, rings, sparks,
                        com.mak.frieren.client.DetoxVisuals.lastRadius, com.mak.frieren.client.DetoxVisuals.lastTargets, detoxInfo);
                if (!detoxCured) throw new AssertionError("staff right-click did not lift the poison: " + detoxInfo);
                if (!fx) throw new AssertionError("Detoxification aura was not drawn: " + detoxInfo);
                if (!scaled) throw new AssertionError("Detoxification FX did not carry the level III radius: " + detoxInfo);
                detoxStage = 6;
            }
            default -> { }
        }
    }

    /**
     * Real client input path for the Diagnosis staff slot: the server selects the
     * slot, hands the real player a staff and puts a poisoned, weakened creeper
     * four blocks ahead. The client aims at it, calls the same useItem() the
     * right-click calls, and the test waits for the label above the patient and
     * the lime-green orb pass.
     */
    private static void diagnosisStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (diagnosisStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                var spot = mc.player.position();
                var look = mc.player.getLookAngle();
                var flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
                var at = spot.add(flat.x * 4.0, 0, flat.z * 4.0);
                diagnosisOrbsBefore = com.mak.frieren.client.DiagnosisVisuals.orbsDrawn;
                diagnosisGlowsBefore = com.mak.frieren.client.DiagnosisVisuals.glowsDrawn;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.DIAGNOSIS.equals(slots.get(i).id())) StaffSpellConfig.select(sp, i);
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Creeper.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        var mob = net.minecraft.world.entity.EntityType.CREEPER.create(level);
                        mob.setPos(at.x, spot.y, at.z);
                        mob.setNoAi(true);
                        mob.setNoGravity(true); // stays on the aim line even on uneven spawn terrain
                        level.addFreshEntity(mob);
                        mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.POISON, 400, 1));
                        mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.WEAKNESS, 600, 0));
                        diagnosisMob = mob.getId();
                    } catch (Throwable t) { serverFailure = t; }
                });
                diagnosisStage = 1;
            }
            case 1 -> diagnosisStage = 2; // hand and slot reach the client
            case 2 -> {
                if (mc.level.getEntity(diagnosisMob) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                    // lookAt() updates the client entity immediately, but the integrated server only
                    // learns the new view through a normal movement packet. Set the server-side view
                    // as well so this synthetic one-tick probe exercises the same target as the client.
                    server.execute(() -> {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var serverMob = server.overworld().getEntity(diagnosisMob);
                        if (sp != null && serverMob instanceof net.minecraft.world.entity.LivingEntity le) {
                            sp.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                                    le.getBoundingBox().getCenter());
                        }
                    });
                    // The integrated server may process the queued task after the
                    // following synthetic use packet. Apply the same view directly
                    // as a deterministic fallback for this in-process probe.
                    var serverPlayer = server.getPlayerList().getPlayer(uuid);
                    if (serverPlayer != null) {
                        var serverMob = server.overworld().getEntity(diagnosisMob);
                        if (serverMob instanceof net.minecraft.world.entity.LivingEntity le) {
                            serverPlayer.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                                    le.getBoundingBox().getCenter());
                        }
                    }
                }
                diagnosisStage = 3; // one tick for the new rotation to reach the server
            }
            case 3 -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                diagnosisStage = 4;
            }
            case 4 -> {
                if (++diagnosisWait < 4) return; // let the use packet reach the server
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var mob = level.getEntity(diagnosisMob);
                        if (mob instanceof net.minecraft.world.entity.LivingEntity le) {
                            int labels = level.getEntitiesOfClass(net.minecraft.world.entity.Display.TextDisplay.class,
                                    le.getBoundingBox().inflate(3.0D),
                                    e -> e.getTags().contains(com.mak.frieren.item.Mikheit.LABEL_TAG)).size();
                            diagnosisLabeled = labels > 0;
                            diagnosisInfo = "mob=" + le.getType().toShortString()
                                    + " labels=" + labels
                                    + " ill=" + le.hasEffect(net.minecraft.world.effect.MobEffects.POISON)
                                    + " weakness=" + le.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS)
                                    + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id());
                        }
                    } catch (Throwable t) { serverFailure = t; }
                });
                diagnosisStage = 5;
                diagnosisWait = 0;
            }
            case 5 -> {
                if (++diagnosisWait < 14) {
                    if (diagnosisWait == 4) extraFrame = "diagnosis-orb";
                    return;
                }
                int orbs = com.mak.frieren.client.DiagnosisVisuals.orbsDrawn - diagnosisOrbsBefore;
                int glows = com.mak.frieren.client.DiagnosisVisuals.glowsDrawn - diagnosisGlowsBefore;
                boolean fx = orbs > 0 && glows > 0 && com.mak.frieren.client.DiagnosisVisuals.lastIll;
                FrierenMod.LOG.info("DIAGNOSIS_STAFF_PASS: staff slot reading labeled={} fx={} orbs={} glows={} lastIll={} {}",
                        diagnosisLabeled, fx, orbs, glows, com.mak.frieren.client.DiagnosisVisuals.lastIll, diagnosisInfo);
                if (!diagnosisLabeled) throw new AssertionError("diagnosis label did not appear above the patient: " + diagnosisInfo);
                if (!fx) throw new AssertionError("Diagnosis orb was not drawn as an illness reading: " + diagnosisInfo);
                diagnosisStage = 6;
            }
            default -> { }
        }
    }

    /** Staff slot casts Three Spears on a zombie four blocks ahead; the client must draw three golden spears and their bursts. */
    private static void threeSpearsStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (threeSpearsStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                var spot = mc.player.position();
                var look = mc.player.getLookAngle();
                var flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
                var at = spot.add(flat.x * 4.0, 0, flat.z * 4.0);
                threeSpearsSpearsBefore = com.mak.frieren.client.ThreeSpearsVisuals.spearsDrawn;
                threeSpearsGlowsBefore = com.mak.frieren.client.ThreeSpearsVisuals.glowsDrawn;
                threeSpearsBurstsBefore = com.mak.frieren.client.ThreeSpearsVisuals.burstsDrawn;
                threeSpearsDone = false;
                threeSpearsShotA = false;
                threeSpearsShotB = false;
                threeSpearsWait = 0;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.THREE_SPEARS.equals(slots.get(i).id())) {
                                StaffSpellConfig.setLevel(StaffSpellConfig.THREE_SPEARS, 1);
                                StaffSpellConfig.select(sp, i);
                            }
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Creeper.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        level.getEntitiesOfClass(net.minecraft.world.entity.Display.TextDisplay.class,
                                sp.getBoundingBox().inflate(12),
                                e -> e.getTags().contains(com.mak.frieren.item.Mikheit.LABEL_TAG))
                                .forEach(net.minecraft.world.entity.Entity::discard);
                        var mob = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                        mob.setPos(at.x, spot.y, at.z);
                        mob.setNoAi(true);
                        mob.setNoGravity(true); // stays on the aim line even on uneven spawn terrain
                        var maxHp = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                        if (maxHp != null) maxHp.setBaseValue(40.0);
                        mob.setHealth(40.0F);
                        level.addFreshEntity(mob);
                        threeSpearsMob = mob.getId();
                    } catch (Throwable t) { serverFailure = t; }
                });
                threeSpearsStage = 1;
            }
            case 1 -> threeSpearsStage = 2; // hand and slot reach the client
            case 2 -> {
                if (mc.level.getEntity(threeSpearsMob) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                }
                threeSpearsStage = 3; // one tick for the new rotation to reach the server
            }
            case 3 -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                threeSpearsStage = 4;
            }
            case 4 -> {
                if (++threeSpearsWait < 4) return; // let the use packet reach the server
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var mob = level.getEntity(threeSpearsMob);
                        if (mob instanceof net.minecraft.world.entity.LivingEntity le) {
                            threeSpearsHp = le.getHealth();
                            threeSpearsInfo = "mob=" + le.getType().toShortString()
                                    + " hp=" + String.format(java.util.Locale.ROOT, "%.1f", le.getHealth())
                                    + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id());
                        }
                    } catch (Throwable t) { serverFailure = t; }
                });
                threeSpearsStage = 5;
                threeSpearsWait = 0;
            }
            case 5 -> {
                threeSpearsWait++;
                // Time the screenshots and the final read from the volley's own age on the client, so a late
                // packet or a lagging integrated server cannot catch the spell at the wrong moment.
                long born = com.mak.frieren.client.ThreeSpearsVisuals.lastBorn;
                long age = born >= 0 ? mc.level.getGameTime() - born : -1;
                if (!threeSpearsShotA && age >= 5) {
                    threeSpearsShotA = true;
                    extraFrame = "three-spears";
                } else if (!threeSpearsShotB && age >= 8) {
                    threeSpearsShotB = true;
                    extraFrame = "three-spears-burst";
                }
                if (threeSpearsWait % 2 == 0 || threeSpearsWait > 80) {
                    final int waited = threeSpearsWait;
                    final long seenAge = age;
                    server.execute(() -> {
                        try {
                            var level = server.overworld();
                            boolean idle = com.mak.frieren.item.ThreeSpears.activeVolleys() == 0;
                            if ((idle && seenAge >= 12) || waited > 100) {
                                var mob = level.getEntity(threeSpearsMob);
                                if (mob instanceof net.minecraft.world.entity.LivingEntity le) {
                                    threeSpearsHp = le.getHealth();
                                    var sp = server.getPlayerList().getPlayer(uuid);
                                    threeSpearsInfo = "mob=" + le.getType().toShortString()
                                            + " hp=" + String.format(java.util.Locale.ROOT, "%.1f", le.getHealth())
                                            + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id());
                                }
                                threeSpearsDone = true;
                            }
                        } catch (Throwable t) { serverFailure = t; }
                    });
                }
                if (!threeSpearsDone) return;
                int spears = com.mak.frieren.client.ThreeSpearsVisuals.spearsDrawn - threeSpearsSpearsBefore;
                int glows = com.mak.frieren.client.ThreeSpearsVisuals.glowsDrawn - threeSpearsGlowsBefore;
                int bursts = com.mak.frieren.client.ThreeSpearsVisuals.burstsDrawn - threeSpearsBurstsBefore;
                boolean fx = spears > 0 && glows > 0 && bursts > 0
                        && Math.abs(com.mak.frieren.client.ThreeSpearsVisuals.lastScale - 1.0F) < 0.001F
                        && com.mak.frieren.client.ThreeSpearsVisuals.lastLevel == 1
                        && com.mak.frieren.client.ThreeSpearsVisuals.lastTicks == 26;
                FrierenMod.LOG.info("THREE_SPEARS_STAFF_PASS: staff slot cast fx={} spears={} glows={} bursts={} scale={} level={} ticks={} dist={} hp={} {}",
                        fx, spears, glows, bursts, com.mak.frieren.client.ThreeSpearsVisuals.lastScale,
                        com.mak.frieren.client.ThreeSpearsVisuals.lastLevel, com.mak.frieren.client.ThreeSpearsVisuals.lastTicks,
                        String.format(java.util.Locale.ROOT, "%.2f", com.mak.frieren.client.ThreeSpearsVisuals.lastDistance),
                        String.format(java.util.Locale.ROOT, "%.1f", threeSpearsHp), threeSpearsInfo);
                if (!fx) throw new AssertionError("Three Spears volley was not drawn: " + threeSpearsInfo);
                if (threeSpearsHp > 28.01) throw new AssertionError("three spears did not deal 12 damage: " + threeSpearsInfo);
                threeSpearsStage = 6;
            }
            default -> { }
        }
    }

    /** Staff slot casts Nephtyr on a zombie four blocks ahead; the client must draw the hovering ice swarm, the blades and their shatters. */
    private static void nephtyrStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (nephtyrStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                var spot = mc.player.position();
                var look = mc.player.getLookAngle();
                var flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
                var at = spot.add(flat.x * 4.0, 0, flat.z * 4.0);
                nephtyrBladesBefore = com.mak.frieren.client.NephtyrVisuals.bladesDrawn;
                nephtyrGlowsBefore = com.mak.frieren.client.NephtyrVisuals.glowsDrawn;
                nephtyrShattersBefore = com.mak.frieren.client.NephtyrVisuals.shattersDrawn;
                nephtyrShardsBefore = com.mak.frieren.client.NephtyrVisuals.shardsDrawn;
                nephtyrDone = false;
                nephtyrShotA = false;
                nephtyrShotB = false;
                nephtyrWait = 0;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.NEPHTYR.equals(slots.get(i).id())) {
                                StaffSpellConfig.setLevel(StaffSpellConfig.NEPHTYR, 1);
                                StaffSpellConfig.select(sp, i);
                            }
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Creeper.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        level.getEntitiesOfClass(net.minecraft.world.entity.Display.TextDisplay.class,
                                sp.getBoundingBox().inflate(12),
                                e -> e.getTags().contains(com.mak.frieren.item.Mikheit.LABEL_TAG))
                                .forEach(net.minecraft.world.entity.Entity::discard);
                        var mob = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                        mob.setPos(at.x, spot.y, at.z);
                        mob.setNoAi(true);
                        mob.setNoGravity(true); // stays on the aim line even on uneven spawn terrain
                        var maxHp = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                        if (maxHp != null) maxHp.setBaseValue(40.0);
                        mob.setHealth(40.0F);
                        level.addFreshEntity(mob);
                        nephtyrMob = mob.getId();
                    } catch (Throwable t) { serverFailure = t; }
                });
                nephtyrStage = 1;
            }
            case 1 -> nephtyrStage = 2; // hand and slot reach the client
            case 2 -> {
                if (mc.level.getEntity(nephtyrMob) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                }
                nephtyrStage = 3; // one tick for the new rotation to reach the server
            }
            case 3 -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                nephtyrStage = 4;
            }
            case 4 -> {
                if (++nephtyrWait < 4) return; // let the use packet reach the server
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var mob = level.getEntity(nephtyrMob);
                        if (mob instanceof net.minecraft.world.entity.LivingEntity le) {
                            nephtyrHp = le.getHealth();
                            nephtyrInfo = "mob=" + le.getType().toShortString()
                                    + " hp=" + String.format(java.util.Locale.ROOT, "%.1f", le.getHealth())
                                    + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id());
                        }
                    } catch (Throwable t) { serverFailure = t; }
                });
                nephtyrStage = 5;
                nephtyrWait = 0;
            }
            case 5 -> {
                nephtyrWait++;
                // Time the screenshots and the final read from the swarm's own age on the client, so a late
                // packet or a lagging integrated server cannot catch the spell at the wrong moment.
                long born = com.mak.frieren.client.NephtyrVisuals.lastBorn;
                long age = born >= 0 ? mc.level.getGameTime() - born : -1;
                // The ring of blades gathers around the caster, so the swarm frame is taken from behind her.
                mc.options.setCameraType(age >= 1 && age < 12 ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
                if (!nephtyrShotA && age >= 3) {
                    nephtyrShotA = true;
                    extraFrame = "nephtyr-swarm";
                } else if (!nephtyrShotB && age >= 15) {
                    nephtyrShotB = true;
                    extraFrame = "nephtyr-impact";
                }
                if (nephtyrWait % 2 == 0 || nephtyrWait > 80) {
                    final int waited = nephtyrWait;
                    final long seenAge = age;
                    server.execute(() -> {
                        try {
                            var level = server.overworld();
                            boolean idle = com.mak.frieren.item.Nephtyr.activeVolleys() == 0;
                            if ((idle && seenAge >= 24) || waited > 100) {
                                var mob = level.getEntity(nephtyrMob);
                                if (mob instanceof net.minecraft.world.entity.LivingEntity le) {
                                    nephtyrHp = le.getHealth();
                                    var sp = server.getPlayerList().getPlayer(uuid);
                                    nephtyrInfo = "mob=" + le.getType().toShortString()
                                            + " hp=" + String.format(java.util.Locale.ROOT, "%.1f", le.getHealth())
                                            + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id());
                                }
                                nephtyrDone = true;
                            }
                        } catch (Throwable t) { serverFailure = t; }
                    });
                }
                if (!nephtyrDone) return;
                int blades = com.mak.frieren.client.NephtyrVisuals.bladesDrawn - nephtyrBladesBefore;
                int glows = com.mak.frieren.client.NephtyrVisuals.glowsDrawn - nephtyrGlowsBefore;
                int shatters = com.mak.frieren.client.NephtyrVisuals.shattersDrawn - nephtyrShattersBefore;
                int shards = com.mak.frieren.client.NephtyrVisuals.shardsDrawn - nephtyrShardsBefore;
                boolean fx = blades > 0 && glows > 0 && shatters > 0 && shards > 0
                        && Math.abs(com.mak.frieren.client.NephtyrVisuals.lastScale - 1.0F) < 0.001F
                        && com.mak.frieren.client.NephtyrVisuals.lastLevel == 1
                        && com.mak.frieren.client.NephtyrVisuals.lastTicks == 30;
                FrierenMod.LOG.info("NEPHTYR_STAFF_PASS: staff slot cast fx={} blades={} glows={} shatters={} shards={} scale={} level={} ticks={} dist={} hp={} {}",
                        fx, blades, glows, shatters, shards, com.mak.frieren.client.NephtyrVisuals.lastScale,
                        com.mak.frieren.client.NephtyrVisuals.lastLevel, com.mak.frieren.client.NephtyrVisuals.lastTicks,
                        String.format(java.util.Locale.ROOT, "%.2f", com.mak.frieren.client.NephtyrVisuals.lastDistance),
                        String.format(java.util.Locale.ROOT, "%.1f", nephtyrHp), nephtyrInfo);
                if (!fx) throw new AssertionError("Nephtyr swarm was not drawn: " + nephtyrInfo);
                if (nephtyrHp > 28.01) throw new AssertionError("nephtyr did not deal 12 damage: " + nephtyrInfo);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                nephtyrStage = 6;
            }
            default -> { }
        }
    }

    /** Staff slot casts Catastravia on a zombie four blocks ahead; the client must draw the star ring, the arrows of light, the bursts and the rings. */
    private static void catastraviaStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (catastraviaStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                var spot = mc.player.position();
                var look = mc.player.getLookAngle();
                var flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
                var at = spot.add(flat.x * 4.0, 0, flat.z * 4.0);
                catastraviaStarsBefore = com.mak.frieren.client.CatastraviaVisuals.starsDrawn;
                catastraviaArrowsBefore = com.mak.frieren.client.CatastraviaVisuals.arrowsDrawn;
                catastraviaBurstsBefore = com.mak.frieren.client.CatastraviaVisuals.burstsDrawn;
                catastraviaRingsBefore = com.mak.frieren.client.CatastraviaVisuals.ringsDrawn;
                catastraviaSparksBefore = com.mak.frieren.client.CatastraviaVisuals.sparksDrawn;
                catastraviaDone = false;
                catastraviaShotA = false;
                catastraviaShotB = false;
                catastraviaShotC = false;
                catastraviaWait = 0;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.CATASTRAVIA.equals(slots.get(i).id())) {
                                StaffSpellConfig.setLevel(StaffSpellConfig.CATASTRAVIA, 1);
                                StaffSpellConfig.select(sp, i);
                            }
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Creeper.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        level.getEntitiesOfClass(net.minecraft.world.entity.Display.TextDisplay.class,
                                sp.getBoundingBox().inflate(12),
                                e -> e.getTags().contains(com.mak.frieren.item.Mikheit.LABEL_TAG))
                                .forEach(net.minecraft.world.entity.Entity::discard);
                        var mob = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                        mob.setPos(at.x, spot.y, at.z);
                        mob.setNoAi(true);
                        mob.setNoGravity(true); // stays on the aim line even on uneven spawn terrain
                        var maxHp = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                        if (maxHp != null) maxHp.setBaseValue(40.0);
                        mob.setHealth(40.0F);
                        level.addFreshEntity(mob);
                        catastraviaMob = mob.getId();
                    } catch (Throwable t) { serverFailure = t; }
                });
                catastraviaStage = 1;
            }
            case 1 -> catastraviaStage = 2; // hand and slot reach the client
            case 2 -> {
                if (mc.level.getEntity(catastraviaMob) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                }
                catastraviaStage = 3; // one tick for the new rotation to reach the server
            }
            case 3 -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                catastraviaStage = 4;
            }
            case 4 -> {
                if (++catastraviaWait < 4) return; // let the use packet reach the server
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var mob = level.getEntity(catastraviaMob);
                        if (mob instanceof net.minecraft.world.entity.LivingEntity le) {
                            catastraviaHp = le.getHealth();
                            catastraviaInfo = "mob=" + le.getType().toShortString()
                                    + " hp=" + String.format(java.util.Locale.ROOT, "%.1f", le.getHealth())
                                    + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id());
                        }
                    } catch (Throwable t) { serverFailure = t; }
                });
                catastraviaStage = 5;
                catastraviaWait = 0;
            }
            case 5 -> {
                catastraviaWait++;
                // Time the screenshots and the final read from the barrage's own age on the client, so a late
                // packet or a lagging integrated server cannot catch the spell at the wrong moment.
                long born = com.mak.frieren.client.CatastraviaVisuals.lastBorn;
                long age = born >= 0 ? mc.level.getGameTime() - born : -1;
                // The star ring hangs above the caster, so the first frame is taken from behind her.
                mc.options.setCameraType(age >= 1 && age < 10 ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
                if (!catastraviaShotA && age >= 3) {
                    catastraviaShotA = true;
                    extraFrame = "catastravia-stars";
                } else if (!catastraviaShotB && age >= 11) {
                    catastraviaShotB = true;
                    extraFrame = "catastravia-impact";
                } else if (!catastraviaShotC && age >= 17) {
                    catastraviaShotC = true;
                    extraFrame = "catastravia-burst";
                }
                if (catastraviaWait % 2 == 0 || catastraviaWait > 80) {
                    final int waited = catastraviaWait;
                    final long seenAge = age;
                    server.execute(() -> {
                        try {
                            var level = server.overworld();
                            boolean idle = com.mak.frieren.item.Catastravia.activeVolleys() == 0;
                            if ((idle && seenAge >= 22) || waited > 100) {
                                var mob = level.getEntity(catastraviaMob);
                                if (mob instanceof net.minecraft.world.entity.LivingEntity le) {
                                    catastraviaHp = le.getHealth();
                                    var sp = server.getPlayerList().getPlayer(uuid);
                                    catastraviaInfo = "mob=" + le.getType().toShortString()
                                            + " hp=" + String.format(java.util.Locale.ROOT, "%.1f", le.getHealth())
                                            + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id());
                                }
                                catastraviaDone = true;
                            }
                        } catch (Throwable t) { serverFailure = t; }
                    });
                }
                if (!catastraviaDone) return;
                int stars = com.mak.frieren.client.CatastraviaVisuals.starsDrawn - catastraviaStarsBefore;
                int arrows = com.mak.frieren.client.CatastraviaVisuals.arrowsDrawn - catastraviaArrowsBefore;
                int bursts = com.mak.frieren.client.CatastraviaVisuals.burstsDrawn - catastraviaBurstsBefore;
                int rings = com.mak.frieren.client.CatastraviaVisuals.ringsDrawn - catastraviaRingsBefore;
                int sparks = com.mak.frieren.client.CatastraviaVisuals.sparksDrawn - catastraviaSparksBefore;
                boolean fx = stars > 0 && arrows > 0 && bursts > 0 && rings > 0 && sparks > 0
                        && Math.abs(com.mak.frieren.client.CatastraviaVisuals.lastScale - 1.0F) < 0.001F
                        && com.mak.frieren.client.CatastraviaVisuals.lastLevel == 1
                        && com.mak.frieren.client.CatastraviaVisuals.lastTicks == 28
                        && com.mak.frieren.client.CatastraviaVisuals.lastArrows == 5
                        && Math.abs(com.mak.frieren.client.CatastraviaVisuals.lastRadius - 2.2F) < 0.01F;
                FrierenMod.LOG.info("CATASTRAVIA_STAFF_PASS: staff slot cast fx={} stars={} arrows={} bursts={} rings={} sparks={} scale={} level={} ticks={} arrowsN={} radius={} dist={} hp={} {}",
                        fx, stars, arrows, bursts, rings, sparks, com.mak.frieren.client.CatastraviaVisuals.lastScale,
                        com.mak.frieren.client.CatastraviaVisuals.lastLevel, com.mak.frieren.client.CatastraviaVisuals.lastTicks,
                        com.mak.frieren.client.CatastraviaVisuals.lastArrows, com.mak.frieren.client.CatastraviaVisuals.lastRadius,
                        String.format(java.util.Locale.ROOT, "%.2f", com.mak.frieren.client.CatastraviaVisuals.lastDistance),
                        String.format(java.util.Locale.ROOT, "%.1f", catastraviaHp), catastraviaInfo);
                if (!fx) throw new AssertionError("Catastravia barrage was not drawn: " + catastraviaInfo);
                if (catastraviaHp > 20.01) throw new AssertionError("catastravia did not deal 20 damage: " + catastraviaInfo);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                catastraviaStage = 6;
            }
            default -> { }
        }
    }

    /** Staff slot casts Identify Poison on a poisoned zombie four blocks ahead; the client must draw the cyan reading glow. */
    private static void identifyPoisonStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (identifyPoisonStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                var spot = mc.player.position();
                var look = mc.player.getLookAngle();
                var flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
                var at = spot.add(flat.x * 4.0, 0, flat.z * 4.0);
                identifyPoisonGlowsBefore = com.mak.frieren.client.IdentifyPoisonVisuals.glowsDrawn;
                identifyPoisonRingsBefore = com.mak.frieren.client.IdentifyPoisonVisuals.ringsDrawn;
                identifyPoisonSparksBefore = com.mak.frieren.client.IdentifyPoisonVisuals.sparksDrawn;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.IDENTIFY_POISON.equals(slots.get(i).id())) StaffSpellConfig.select(sp, i);
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Creeper.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        // Clear earlier reading labels so the frame shows only this cast's label.
                        level.getEntitiesOfClass(net.minecraft.world.entity.Display.TextDisplay.class,
                                sp.getBoundingBox().inflate(12),
                                e -> e.getTags().contains(com.mak.frieren.item.Mikheit.LABEL_TAG))
                                .forEach(net.minecraft.world.entity.Entity::discard);
                        // A creeper rather than a zombie: the undead cannot be poisoned.
                        var mob = net.minecraft.world.entity.EntityType.CREEPER.create(level);
                        mob.setPos(at.x, spot.y, at.z);
                        mob.setNoAi(true);
                        mob.setNoGravity(true); // stays on the aim line even on uneven spawn terrain
                        level.addFreshEntity(mob);
                        mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.POISON, 400, 1));
                        mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.WEAKNESS, 600, 0));
                        identifyPoisonMob = mob.getId();
                    } catch (Throwable t) { serverFailure = t; }
                });
                identifyPoisonStage = 1;
            }
            case 1 -> identifyPoisonStage = 2; // hand and slot reach the client
            case 2 -> {
                if (mc.level.getEntity(identifyPoisonMob) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                }
                identifyPoisonStage = 3; // one tick for the new rotation to reach the server
            }
            case 3 -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                identifyPoisonStage = 4;
            }
            case 4 -> {
                if (++identifyPoisonWait < 4) return; // let the use packet reach the server
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var mob = level.getEntity(identifyPoisonMob);
                        if (mob instanceof net.minecraft.world.entity.LivingEntity le) {
                            int labels = level.getEntitiesOfClass(net.minecraft.world.entity.Display.TextDisplay.class,
                                    le.getBoundingBox().inflate(3.0D),
                                    e -> e.getTags().contains(com.mak.frieren.item.Mikheit.LABEL_TAG)).size();
                            identifyPoisonLabeled = labels > 0;
                            identifyPoisonInfo = "mob=" + le.getType().toShortString()
                                    + " labels=" + labels
                                    + " poison=" + le.hasEffect(net.minecraft.world.effect.MobEffects.POISON)
                                    + " weakness=" + le.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS)
                                    + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id());
                        }
                    } catch (Throwable t) { serverFailure = t; }
                });
                identifyPoisonStage = 5;
                identifyPoisonWait = 0;
            }
            case 5 -> {
                if (++identifyPoisonWait < 14) {
                    if (identifyPoisonWait == 4) extraFrame = "identify-poison";
                    return;
                }
                int glows = com.mak.frieren.client.IdentifyPoisonVisuals.glowsDrawn - identifyPoisonGlowsBefore;
                int rings = com.mak.frieren.client.IdentifyPoisonVisuals.ringsDrawn - identifyPoisonRingsBefore;
                int sparks = com.mak.frieren.client.IdentifyPoisonVisuals.sparksDrawn - identifyPoisonSparksBefore;
                boolean fx = glows > 0 && rings > 0 && sparks > 0 && com.mak.frieren.client.IdentifyPoisonVisuals.lastPoisoned;
                FrierenMod.LOG.info("IDENTIFY_POISON_STAFF_PASS: staff slot reading labeled={} fx={} glows={} rings={} sparks={} lastPoisoned={} {}",
                        identifyPoisonLabeled, fx, glows, rings, sparks,
                        com.mak.frieren.client.IdentifyPoisonVisuals.lastPoisoned, identifyPoisonInfo);
                if (!identifyPoisonLabeled) throw new AssertionError("identify poison label did not appear above the patient: " + identifyPoisonInfo);
                if (!fx) throw new AssertionError("Identify Poison glow was not drawn as a venom reading: " + identifyPoisonInfo);
                identifyPoisonStage = 6;
            }
            default -> { }
        }
    }

    /** Staff slot casts Sharp Wire; the client must draw a direct, grounded tether and follow the caster's hand. */
    private static void sharpWireStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (sharpWireStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                var spot = mc.player.position();
                var look = mc.player.getLookAngle();
                var flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
                var at = spot.add(flat.x * 4.0, 0, flat.z * 4.0);
                sharpWireWiresBefore = com.mak.frieren.client.SharpWireVisuals.wiresDrawn;
                sharpWireCoilsBefore = com.mak.frieren.client.SharpWireVisuals.coilsDrawn;
                sharpWireGlintsBefore = com.mak.frieren.client.SharpWireVisuals.glintsDrawn;
                sharpWireSpotY = spot.y;
                sharpWireHandY0 = Double.NaN;
                sharpWireHandY1 = Double.NaN;
                sharpWireFeet0 = Double.NaN;
                sharpWirePullReady = false;
                sharpWirePull = Double.NaN;
                sharpWirePullY = Double.NaN;
                sharpWireFeetTaut = Double.NaN;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        StaffSpellConfig.setLevel(StaffSpellConfig.SHARP_WIRE, 1);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.SHARP_WIRE.equals(slots.get(i).id())) StaffSpellConfig.select(sp, i);
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Creeper.class,
                                sp.getBoundingBox().inflate(12), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,
                                sp.getBoundingBox().inflate(12), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        var mob = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                        mob.setPos(at.x, spot.y, at.z);
                        mob.setNoAi(true);
                        mob.setNoGravity(true);
                        var attr = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                        if (attr != null) attr.setBaseValue(40.0);
                        mob.setHealth(40.0F);
                        level.addFreshEntity(mob);
                        sharpWireMob = mob.getId();
                    } catch (Throwable t) { serverFailure = t; }
                });
                sharpWireStage = 1;
            }
            case 1 -> sharpWireStage = 2; // hand and slot reach the client
            case 2 -> {
                if (mc.level.getEntity(sharpWireMob) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                }
                sharpWireStage = 3; // one tick for the new rotation to reach the server
            }
            case 3 -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                sharpWireStage = 4;
                sharpWireWait = 0;
            }
            case 4 -> {
                if (++sharpWireWait < 4) return; // let the use packet reach the server
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var mob = level.getEntity(sharpWireMob);
                        if (mob instanceof net.minecraft.world.entity.LivingEntity le) {
                            sharpWireHung = com.mak.frieren.item.SharpWire.isTethered(le);
                            sharpWireInfo = "mob=" + le.getType().toShortString() + " bound=" + sharpWireHung
                                    + " dy=" + String.format(java.util.Locale.ROOT, "%.3f", le.getY() - sharpWireSpotY)
                                    + " effect=" + le.hasEffect(com.mak.frieren.effect.FrierenEffects.SHARP_WIRE);
                        }
                    } catch (Throwable t) { serverFailure = t; }
                });
                sharpWireStage = 5;
                sharpWireWait = 0;
            }
            case 5 -> {
                // Capture the initial grounded tether before forcing a controlled stretch.
                sharpWireWait++;
                if (sharpWireWait < 5) return;
                sharpWireFeet0 = com.mak.frieren.client.SharpWireVisuals.lastFeetY;
                sharpWireHandY0 = com.mak.frieren.client.SharpWireVisuals.lastHandY;
                extraFrame = "sharp-wire";
                sharpWireStage = 6;
                sharpWireWait = 0;
            }
            case 6 -> {
                if (++sharpWireWait < 3) return;
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var mob = server.overworld().getEntity(sharpWireMob);
                        if (sp != null && mob instanceof net.minecraft.world.entity.LivingEntity le) {
                            Vec3 offset = le.position().subtract(sp.position());
                            Vec3 away = new Vec3(offset.x, 0, offset.z).normalize();
                            le.setPos(le.getX() + away.x * 1.4D, le.getY(), le.getZ() + away.z * 1.4D);
                            le.setDeltaMovement(Vec3.ZERO);
                            com.mak.frieren.item.SharpWire.tick(server);
                            Vec3 toward = new Vec3(sp.getX() - le.getX(), 0, sp.getZ() - le.getZ()).normalize();
                            sharpWirePull = le.getDeltaMovement().dot(toward);
                            sharpWirePullY = le.getDeltaMovement().y;
                            sharpWireFeetTaut = le.getY();
                            sharpWireInfo = "tethered=" + com.mak.frieren.item.SharpWire.isTethered(le)
                                    + " pull=" + String.format(java.util.Locale.ROOT, "%.3f", sharpWirePull)
                                    + " dy=" + String.format(java.util.Locale.ROOT, "%.3f", sharpWirePullY)
                                    + " noAi=" + (le instanceof net.minecraft.world.entity.Mob m && m.isNoAi());
                            sharpWirePullReady = true;
                        }
                    } catch (Throwable t) { serverFailure = t; }
                });
                sharpWireStage = 7;
                sharpWireWait = 0;
            }
            case 7 -> {
                if (!sharpWirePullReady) {
                    if (++sharpWireWait > 100) throw new AssertionError("server did not measure tether pull: " + sharpWireInfo);
                    return;
                }
                // Looking up moves the hand anchor but must not create lift on the target.
                if (mc.level.getEntity(sharpWireMob) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter().add(0, 12.0, 0));
                }
                sharpWireWait++;
                if (sharpWireWait < 6) return;
                sharpWireFeetTaut = com.mak.frieren.client.SharpWireVisuals.lastFeetY;
                sharpWireHandY1 = com.mak.frieren.client.SharpWireVisuals.lastHandY;
                extraFrame = "sharp-wire-taut";
                sharpWireStage = 10;
                sharpWireWait = 0;
            }
            default -> { }
        }
        if (sharpWireStage != 10) return;
        if (++sharpWireWait < 3) return; // let the pulse frame render before reporting
        int wires = com.mak.frieren.client.SharpWireVisuals.wiresDrawn - sharpWireWiresBefore;
        int coils = com.mak.frieren.client.SharpWireVisuals.coilsDrawn - sharpWireCoilsBefore;
        int glints = com.mak.frieren.client.SharpWireVisuals.glintsDrawn - sharpWireGlintsBefore;
        double handDy = sharpWireHandY1 - sharpWireHandY0;
        boolean handFollowed = Math.abs(handDy) > 0.15
                && com.mak.frieren.client.SharpWireVisuals.lastCasterId == mc.player.getId();
        boolean fx = wires > 0 && coils > 0 && glints > 0;
        FrierenMod.LOG.info("SHARP_WIRE_STAFF_PASS: staff slot fx={} handFollowed={} wires={} coils={} glints={} len={} scale={} level={} ticks={} caster={} handDy={} feet0={} feetTaut={} pull={} pullY={} feetY={} anchorY={} active={} {}",
                fx, handFollowed, wires, coils, glints, com.mak.frieren.client.SharpWireVisuals.lastLength,
                com.mak.frieren.client.SharpWireVisuals.lastScale,
                com.mak.frieren.client.SharpWireVisuals.lastLevel, com.mak.frieren.client.SharpWireVisuals.lastTicks,
                com.mak.frieren.client.SharpWireVisuals.lastCasterId,
                String.format(java.util.Locale.ROOT, "%.2f", handDy),
                String.format(java.util.Locale.ROOT, "%.2f", sharpWireFeet0 - sharpWireSpotY),
                String.format(java.util.Locale.ROOT, "%.2f", sharpWireFeetTaut - sharpWireSpotY),
                String.format(java.util.Locale.ROOT, "%.3f", sharpWirePull),
                String.format(java.util.Locale.ROOT, "%.3f", sharpWirePullY),
                com.mak.frieren.client.SharpWireVisuals.lastFeetY, com.mak.frieren.client.SharpWireVisuals.lastAnchorY,
                com.mak.frieren.client.SharpWireVisuals.activeWires(), sharpWireInfo);
        if (!sharpWireHung) throw new AssertionError("staff did not tether the zombie: " + sharpWireInfo);
        if (!fx) throw new AssertionError("wire visuals were not drawn: wires=" + wires + " coils=" + coils + " glints=" + glints);
        if (!handFollowed) throw new AssertionError("thread did not stay in the caster's hand: handDy=" + handDy
                + " caster=" + com.mak.frieren.client.SharpWireVisuals.lastCasterId + " me=" + mc.player.getId());
        if (Math.abs(com.mak.frieren.client.SharpWireVisuals.lastScale - 1.0F) > 0.001F
                || com.mak.frieren.client.SharpWireVisuals.lastLevel != 1
                || com.mak.frieren.client.SharpWireVisuals.lastTicks != 60
                || com.mak.frieren.client.SharpWireVisuals.lastLength < 3.0F)
            throw new AssertionError("wire geometry from server wrong: len=" + com.mak.frieren.client.SharpWireVisuals.lastLength
                    + " scale=" + com.mak.frieren.client.SharpWireVisuals.lastScale
                    + " level=" + com.mak.frieren.client.SharpWireVisuals.lastLevel
                    + " ticks=" + com.mak.frieren.client.SharpWireVisuals.lastTicks);
        if (!(Math.abs(sharpWireFeet0 - sharpWireSpotY) < 0.2))
            throw new AssertionError("cast must leave the zombie grounded: feet0=" + sharpWireFeet0
                    + " spotY=" + sharpWireSpotY);
        if (!(Math.abs(sharpWireFeetTaut - sharpWireSpotY) < 0.2))
            throw new AssertionError("taut wire or looking up moved the zombie vertically: feetTaut=" + sharpWireFeetTaut
                    + " spotY=" + sharpWireSpotY);
        if (!(sharpWirePull > 0.01D && Math.abs(sharpWirePullY) < 1.0E-6D))
            throw new AssertionError("taut wire must pull horizontally without lift: pull=" + sharpWirePull
                    + " vertical=" + sharpWirePullY);
        double feet = com.mak.frieren.client.SharpWireVisuals.lastFeetY;
        double anchor = com.mak.frieren.client.SharpWireVisuals.lastAnchorY;
        if (!(anchor - feet > 1.2 && anchor - feet < 1.8))
            throw new AssertionError("wire anchor should wrap the upper torso: anchorY=" + anchor + " feetY=" + feet);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        sharpWireStage = 11;
    }

    /** Remove prior disposable actors throughout the tested spell footprint. */
    private static void clearSpellTargets(net.minecraft.server.level.ServerLevel level,
                                          ServerPlayer caster, double radius) {
        level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                caster.getBoundingBox().inflate(radius),
                target -> target != caster && !(target instanceof net.minecraft.world.entity.player.Player))
                .forEach(net.minecraft.world.entity.Entity::discard);
    }

    /** A zombie with 60 health so the level V torrent (20 damage) leaves a readable health value. */
    private static net.minecraft.world.entity.monster.Zombie toughZombie(net.minecraft.server.level.ServerLevel level, Vec3 at, double y) {
        var z = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
        z.setPos(at.x, y, at.z);
        z.setNoAi(true);
        z.setNoGravity(true);
        z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
                new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
        var attr = z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (attr != null) attr.setBaseValue(60.0D);
        z.setHealth(60.0F);
        level.addFreshEntity(z);
        return z;
    }

    /**
     * Real client input path for the Mikheit staff slot: the server selects the
     * slot, hands the player a staff and puts a filled chest within reach. The
     * client aims at the chest, calls the same useItem() the right-click calls,
     * then waits for the analysis packet, the floating label and the seal pass.
     */
    private static void mikheitStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (mikheitStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                var spot = mc.player.position();
                var look = mc.player.getLookAngle();
                var flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
                var target = BlockPos.containing(spot.x + flat.x * 2.7, spot.y, spot.z + flat.z * 2.7);
                mikheitChestPos = target;
                mikheitSealsBefore = com.mak.frieren.client.MikheitVisuals.sealsDrawn;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.MIKHEIT.equals(slots.get(i).id())) StaffSpellConfig.select(sp, i);
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        // Clear leftovers of the earlier probes and give the chest solid ground.
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,
                                sp.getBoundingBox().inflate(8), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        for (int dy = 0; dy <= 2; dy++) level.setBlockAndUpdate(target.above(dy), Blocks.AIR.defaultBlockState());
                        level.setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
                        level.setBlockAndUpdate(target, Blocks.CHEST.defaultBlockState());
                        if (level.getBlockEntity(target) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity box) {
                            box.setItem(0, new ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE, 3));
                            box.setItem(1, new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 5));
                        }
                    } catch (Throwable t) { serverFailure = t; }
                });
                mikheitStage = 1;
            }
            case 1 -> mikheitStage = 2; // hand and slot reach the client
            case 2 -> {
                mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                        new Vec3(mikheitChestPos.getX() + 0.5, mikheitChestPos.getY() + 0.62, mikheitChestPos.getZ() + 0.5));
                mikheitStage = 3; // one tick for the new rotation to reach the server
            }
            case 3 -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                mikheitStage = 4;
            }
            case 4 -> {
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var labels = level.getEntitiesOfClass(net.minecraft.world.entity.Display.TextDisplay.class,
                                new net.minecraft.world.phys.AABB(mikheitChestPos).inflate(5),
                                e -> e.isAlive() && e.getTags().contains(com.mak.frieren.item.Mikheit.LABEL_TAG));
                        mikheitLabels = labels.size();
                        mikheitInfo = "labels=" + mikheitLabels
                                + " slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id())
                                + " hand=" + sp.getMainHandItem().getItem();
                    } catch (Throwable t) { serverFailure = t; }
                });
                mikheitStage = 5;
                mikheitWait = 0;
            }
            case 5 -> {
                if (++mikheitWait < 8) {
                    if (mikheitWait == 3) extraFrame = "mikheit-seal";
                    return;
                }
                int seals = com.mak.frieren.client.MikheitVisuals.sealsDrawn - mikheitSealsBefore;
                boolean fx = seals > 0;
                FrierenMod.LOG.info("MIKHEIT_STAFF_PASS: staff slot cast labels={} fx={} seals={} {}",
                        mikheitLabels, fx, seals, mikheitInfo);
                if (mikheitLabels <= 0) throw new AssertionError("staff right-click did not analyze the chest: " + mikheitInfo);
                if (!fx) throw new AssertionError("Mikheit seal was not drawn: " + mikheitInfo);
                mikheitStage = 6;
            }
            default -> { }
        }
    }

    /**
     * Staff slot casts the own defensive magic on the real client: the server
     * raises the barrier, a zombie hit cracks it, a second blow shatters it.
     * Frames: defense-barrier, defense-crack, defense-shatter.
     */
    private static void defenseStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (defenseStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                defenseBarriersBefore = com.mak.frieren.client.DefenseVisuals.barriersDrawn;
                defenseSpheresBefore = com.mak.frieren.client.DefenseVisuals.spheresDrawn;
                defenseFlashesBefore = com.mak.frieren.client.DefenseVisuals.flashesDrawn;
                defenseShardsBefore = com.mak.frieren.client.DefenseVisuals.shardsDrawn;
                defenseRead = false;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.OWN_DEFENSE.equals(slots.get(i).id())) {
                                StaffSpellConfig.setLevel(StaffSpellConfig.OWN_DEFENSE, 1);
                                StaffSpellConfig.select(sp, i);
                            }
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,
                                sp.getBoundingBox().inflate(10), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        defenseInfo = "slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id());
                    } catch (Throwable t) { serverFailure = t; }
                });
                defenseStage = 1;
                defenseWait = 0;
            }
            case 1 -> {
                if (++defenseWait < 2) return;
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                defenseStage = 2;
                defenseWait = 0;
            }
            case 2 -> {
                if (++defenseWait < 4) return;
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        defenseActive = com.mak.frieren.item.Defense.isActive(sp);
                        defenseRemaining = com.mak.frieren.item.Defense.remaining(sp);
                        defenseInfo = defenseInfo + " active=" + defenseActive + " remaining=" + defenseRemaining
                                + " hand=" + sp.getMainHandItem().getItem();
                    } catch (Throwable t) { serverFailure = t; }
                });
                defenseStage = 3;
                defenseWait = 0;
            }
            case 3 -> {
                // Wait until the barrier sphere is on screen and drawn.
                defenseWait++;
                boolean shown = com.mak.frieren.client.DefenseVisuals.activeWards() > 0
                        && com.mak.frieren.client.DefenseVisuals.barriersDrawn > defenseBarriersBefore
                        && com.mak.frieren.client.DefenseVisuals.spheresDrawn > defenseSpheresBefore;
                if (!shown && defenseWait < 40) return;
                extraFrame = "defense-barrier";
                defenseStage = 4;
                defenseWait = 0;
            }
            case 4 -> {
                // Let the barrier frame render, then hit the caster with a zombie for 15 damage.
                if (++defenseWait < 3) return;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                        zombie.setPos(sp.getX(), sp.getY(), sp.getZ() + 1.5);
                        zombie.setNoAi(true);
                        level.addFreshEntity(zombie);
                        var container = new net.neoforged.neoforge.common.damagesource.DamageContainer(
                                level.damageSources().mobAttack(zombie), 15F);
                        var hit = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(sp, container);
                        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(hit);
                        defenseRemaining = com.mak.frieren.item.Defense.remaining(sp);
                        defenseInfo = defenseInfo + " hit15=" + defenseRemaining + " canceled=" + hit.isCanceled();
                        zombie.discard();
                    } catch (Throwable t) { serverFailure = t; }
                });
                defenseStage = 5;
                defenseWait = 0;
            }
            case 5 -> {
                defenseWait++;
                float ratio = com.mak.frieren.client.DefenseVisuals.lastRatio;
                boolean hit = com.mak.frieren.client.DefenseVisuals.hitPackets > 0 && ratio < 0.9F && ratio > 0.1F;
                if (!hit && defenseWait < 40) return;
                defenseRatioHit = ratio;
                extraFrame = "defense-crack";
                defenseStage = 6;
                defenseWait = 0;
            }
            case 6 -> {
                // Let the cracked frame render, then deliver the overpowering blow.
                if (++defenseWait < 3) return;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                        zombie.setPos(sp.getX(), sp.getY(), sp.getZ() + 1.5);
                        zombie.setNoAi(true);
                        level.addFreshEntity(zombie);
                        var container = new net.neoforged.neoforge.common.damagesource.DamageContainer(
                                level.damageSources().mobAttack(zombie), 30F);
                        var hit = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(sp, container);
                        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(hit);
                        boolean activeAfter = com.mak.frieren.item.Defense.isActive(sp);
                        defenseInfo = defenseInfo + " shatterOverflow=" + hit.getAmount() + " activeAfter=" + activeAfter;
                        zombie.discard();
                    } catch (Throwable t) { serverFailure = t; }
                });
                defenseStage = 7;
                defenseWait = 0;
            }
            case 7 -> {
                defenseWait++;
                boolean down = !com.mak.frieren.client.DefenseVisuals.isActive(mc.player.getId())
                        && com.mak.frieren.client.DefenseVisuals.lastRatio == 0.0F;
                if (!down && defenseWait < 40) return;
                extraFrame = "defense-shatter";
                defenseStage = 8;
                defenseWait = 0;
            }
            case 8 -> {
                if (++defenseWait < 4) return;
                int barriers = com.mak.frieren.client.DefenseVisuals.barriersDrawn - defenseBarriersBefore;
                int spheres = com.mak.frieren.client.DefenseVisuals.spheresDrawn - defenseSpheresBefore;
                int flashes = com.mak.frieren.client.DefenseVisuals.flashesDrawn - defenseFlashesBefore;
                int shards = com.mak.frieren.client.DefenseVisuals.shardsDrawn - defenseShardsBefore;
                boolean fx = barriers > 0 && spheres > 0 && flashes > 0 && shards > 0;
                if (!defenseActive) throw new AssertionError("staff did not raise the own barrier: " + defenseInfo);
                if (!fx) throw new AssertionError("barrier visuals missing: barriers=" + barriers + " spheres=" + spheres
                        + " flashes=" + flashes + " shards=" + shards);
                if (Math.abs(com.mak.frieren.client.DefenseVisuals.lastRadius - 1.35F) > 0.01F
                        || com.mak.frieren.client.DefenseVisuals.lastLevel != 1
                        || com.mak.frieren.client.DefenseVisuals.lastTicks != 80)
                    throw new AssertionError("barrier geometry from server wrong: radius="
                            + com.mak.frieren.client.DefenseVisuals.lastRadius
                            + " level=" + com.mak.frieren.client.DefenseVisuals.lastLevel
                            + " ticks=" + com.mak.frieren.client.DefenseVisuals.lastTicks);
                if (!(defenseRatioHit > 0.55F && defenseRatioHit < 0.7F))
                    throw new AssertionError("15 damage on 40 capacity should leave ratio 0.625, got " + defenseRatioHit);
                defensePlatesBefore = com.mak.frieren.client.DefenseVisuals.platesDrawn;
                // Now the second anime form: separate hexagon shields, cast from the staff slot.
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        com.mak.frieren.item.Defense.clearCooldown(sp);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.OWN_DEFENSE_HEX.equals(slots.get(i).id())) {
                                StaffSpellConfig.setLevel(StaffSpellConfig.OWN_DEFENSE_HEX, 1);
                                StaffSpellConfig.select(sp, i);
                            }
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                    } catch (Throwable t) { serverFailure = t; }
                });
                defenseStage = 9;
                defenseWait = 0;
            }
            case 9 -> {
                if (++defenseWait < 3) return;
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                defenseStage = 10;
                defenseWait = 0;
            }
            case 10 -> {
                defenseWait++;
                boolean shown = com.mak.frieren.client.DefenseVisuals.lastForm == 1
                        && com.mak.frieren.client.DefenseVisuals.activeWards() > 0
                        && com.mak.frieren.client.DefenseVisuals.platesDrawn > defensePlatesBefore;
                if (!shown && defenseWait < 40) return;
                extraFrame = "defense-hexes";
                defenseStage = 11;
                defenseWait = 0;
            }
            case 11 -> {
                if (++defenseWait < 4) return;
                int plates = com.mak.frieren.client.DefenseVisuals.platesDrawn - defensePlatesBefore;
                FrierenMod.LOG.info("DEFENSE_STAFF_PASS: staff slot cast barrier={} fx=true barriers={} spheres={} flashes={} shards={} radius={} level={} ticks={} ratioHit={} hexForm={} plates={} {}",
                        defenseActive,
                        com.mak.frieren.client.DefenseVisuals.barriersDrawn - defenseBarriersBefore,
                        com.mak.frieren.client.DefenseVisuals.spheresDrawn - defenseSpheresBefore,
                        com.mak.frieren.client.DefenseVisuals.flashesDrawn - defenseFlashesBefore,
                        com.mak.frieren.client.DefenseVisuals.shardsDrawn - defenseShardsBefore,
                        com.mak.frieren.client.DefenseVisuals.lastRadius, com.mak.frieren.client.DefenseVisuals.lastLevel,
                        com.mak.frieren.client.DefenseVisuals.lastTicks,
                        String.format(java.util.Locale.ROOT, "%.2f", defenseRatioHit),
                        com.mak.frieren.client.DefenseVisuals.lastForm == 1, plates, defenseInfo);
                if (com.mak.frieren.client.DefenseVisuals.lastForm != 1 || plates <= 0)
                    throw new AssertionError("hex form visuals missing: form="
                            + com.mak.frieren.client.DefenseVisuals.lastForm + " plates=" + plates);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                defenseStage = 12;
            }
            default -> { }
        }
    }

    /**
     * Staff slot casts the own Zoltraak at the real client: level III white
     * (five rune circles, five curved beams) and level I black. Frames:
     * zoltraak-circles, zoltraak-fire, zoltraak-impact, zoltraak-black.
     */
    private static void zoltraakStaffProbe(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        switch (zoltraakStage) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                zoltraakCirclesBefore = com.mak.frieren.client.ZoltraakVisuals.circlesDrawn;
                zoltraakBeamsBefore = com.mak.frieren.client.ZoltraakVisuals.beamsDrawn;
                zoltraakLensesBefore = com.mak.frieren.client.ZoltraakVisuals.lensesDrawn;
                zoltraakImpactsBefore = com.mak.frieren.client.ZoltraakVisuals.impactsDrawn;
                zoltraakRead = false;
                server.execute(() -> {
                    try {
                        var level = server.overworld();
                        var sp = server.getPlayerList().getPlayer(uuid);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.OWN_ZOLTRAAK.equals(slots.get(i).id())) {
                                StaffSpellConfig.setLevel(StaffSpellConfig.OWN_ZOLTRAAK, 3);
                                StaffSpellConfig.select(sp, i);
                            }
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,
                                sp.getBoundingBox().inflate(12), e -> true).forEach(net.minecraft.world.entity.Entity::discard);
                        var look = sp.getViewVector(1F);
                        var flat = new Vec3(look.x, 0, look.z).normalize();
                        var mob = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                        mob.setPos(sp.getX() + flat.x * 4.5, sp.getY(), sp.getZ() + flat.z * 4.5);
                        mob.setNoAi(true);
                        var attr = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                        if (attr != null) attr.setBaseValue(60.0);
                        mob.setHealth(60.0F);
                        level.addFreshEntity(mob);
                        zoltraakMob = mob.getId();
                        zoltraakInfo = "slot=" + (StaffSpellConfig.current(sp) == null ? "null" : StaffSpellConfig.current(sp).id())
                                + " level=" + (StaffSpellConfig.current(sp) == null ? -1 : StaffSpellConfig.current(sp).level());
                    } catch (Throwable t) { serverFailure = t; }
                });
                zoltraakStage = 1;
                zoltraakWait = 0;
            }
            case 1 -> {
                if (++zoltraakWait < 3) return;
                if (mc.level.getEntity(zoltraakMob) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                }
                zoltraakStage = 2;
            }
            case 2 -> {
                if (++zoltraakWait < 2) return;
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                zoltraakStage = 3;
                zoltraakWait = 0;
            }
            case 3 -> {
                zoltraakWait++;
                boolean shown = com.mak.frieren.client.ZoltraakVisuals.circlesDrawn > zoltraakCirclesBefore
                        && com.mak.frieren.client.ZoltraakVisuals.lastLevel == 3;
                if (!shown && zoltraakWait < 30) return;
                extraFrame = "zoltraak-circles";
                zoltraakStage = 4;
                zoltraakWait = 0;
            }
            case 4 -> {
                zoltraakWait++;
                boolean firing = com.mak.frieren.client.ZoltraakVisuals.beamsDrawn > zoltraakBeamsBefore
                        && com.mak.frieren.client.ZoltraakVisuals.impactsDrawn > zoltraakImpactsBefore;
                if (!firing && zoltraakWait < 40) return;
                extraFrame = "zoltraak-fire";
                zoltraakStage = 5;
                zoltraakWait = 0;
            }
            case 5 -> {
                if (++zoltraakWait < 2) return;
                extraFrame = "zoltraak-impact";
                zoltraakStage = 6;
                zoltraakWait = 0;
            }
            case 6 -> {
                if (++zoltraakWait < 4) return;
                int circles = com.mak.frieren.client.ZoltraakVisuals.circlesDrawn - zoltraakCirclesBefore;
                int beams = com.mak.frieren.client.ZoltraakVisuals.beamsDrawn - zoltraakBeamsBefore;
                int lenses = com.mak.frieren.client.ZoltraakVisuals.lensesDrawn - zoltraakLensesBefore;
                int impacts = com.mak.frieren.client.ZoltraakVisuals.impactsDrawn - zoltraakImpactsBefore;
                if (circles <= 0 || beams <= 0 || lenses <= 0 || impacts <= 0)
                    throw new AssertionError("zoltraak visuals missing: circles=" + circles + " beams=" + beams
                            + " lenses=" + lenses + " impacts=" + impacts + " " + zoltraakInfo);
                if (com.mak.frieren.client.ZoltraakVisuals.lastBeams != 5
                        || com.mak.frieren.client.ZoltraakVisuals.lastLevel != 3
                        || com.mak.frieren.client.ZoltraakVisuals.lastDark
                        || Math.abs(com.mak.frieren.client.ZoltraakVisuals.lastScale - 1.3F) > 0.01F)
                    throw new AssertionError("zoltraak geometry from server wrong: beams="
                            + com.mak.frieren.client.ZoltraakVisuals.lastBeams + " level="
                            + com.mak.frieren.client.ZoltraakVisuals.lastLevel + " scale="
                            + com.mak.frieren.client.ZoltraakVisuals.lastScale + " dark="
                            + com.mak.frieren.client.ZoltraakVisuals.lastDark);
                zoltraakInfo = zoltraakInfo + " whiteCircles=" + circles + " whiteBeams=" + beams
                        + " lenses=" + lenses + " impacts=" + impacts;
                zoltraakCirclesBefore = com.mak.frieren.client.ZoltraakVisuals.circlesDrawn;
                zoltraakBeamsBefore = com.mak.frieren.client.ZoltraakVisuals.beamsDrawn;
                // Now Qual's black Zoltraak at level I through the staff slot.
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        com.mak.frieren.item.Zoltraak.clearCooldown(sp);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.OWN_BLACK_ZOLTRAAK.equals(slots.get(i).id())) {
                                StaffSpellConfig.setLevel(StaffSpellConfig.OWN_BLACK_ZOLTRAAK, 1);
                                StaffSpellConfig.select(sp, i);
                            }
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                    } catch (Throwable t) { serverFailure = t; }
                });
                zoltraakStage = 7;
                zoltraakWait = 0;
            }
            case 7 -> {
                if (++zoltraakWait < 3) return;
                if (mc.level.getEntity(zoltraakMob) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                }
                zoltraakStage = 8;
            }
            case 8 -> {
                zoltraakWait++;
                boolean shown = com.mak.frieren.client.ZoltraakVisuals.lastDark
                        && com.mak.frieren.client.ZoltraakVisuals.circlesDrawn > zoltraakCirclesBefore;
                // retry the right-click while the slot switch / cooldown reset reaches the server
                if (!shown && zoltraakWait >= 2 && zoltraakWait % 2 == 0 && zoltraakWait <= 28) {
                    mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                }
                if (!shown && zoltraakWait < 34) return;
                extraFrame = "zoltraak-black";
                zoltraakStage = 9;
                zoltraakWait = 0;
            }
            case 9 -> {
                if (++zoltraakWait < 4) return;
                int circles = com.mak.frieren.client.ZoltraakVisuals.circlesDrawn - zoltraakCirclesBefore;
                int beams = com.mak.frieren.client.ZoltraakVisuals.beamsDrawn - zoltraakBeamsBefore;
                boolean dark = com.mak.frieren.client.ZoltraakVisuals.lastDark;
                if (!dark || circles <= 0 || beams <= 0)
                    throw new AssertionError("black Zoltraak visuals missing: dark=" + dark + " circles=" + circles + " beams=" + beams);
                zoltraakInfo = zoltraakInfo + " darkCircles=" + circles + " darkBeams=" + beams
                        + " darkBeamsN=" + com.mak.frieren.client.ZoltraakVisuals.lastBeams;
                zoltraakCirclesBefore = com.mak.frieren.client.ZoltraakVisuals.circlesDrawn;
                zoltraakBeamsBefore = com.mak.frieren.client.ZoltraakVisuals.beamsDrawn;
                // Third cast method: the great Zoltraak — one huge circle and a wide beam (level I keeps the mob alive).
                server.execute(() -> {
                    try {
                        var sp = server.getPlayerList().getPlayer(uuid);
                        com.mak.frieren.item.Zoltraak.setMode(sp, com.mak.frieren.item.Zoltraak.Mode.GREAT);
                        com.mak.frieren.item.Zoltraak.clearCooldown(sp);
                        var slots = StaffSpellConfig.spells();
                        for (int i = 0; i < slots.size(); i++) {
                            if (StaffSpellConfig.OWN_ZOLTRAAK.equals(slots.get(i).id())) {
                                StaffSpellConfig.setLevel(StaffSpellConfig.OWN_ZOLTRAAK, 1);
                                StaffSpellConfig.select(sp, i);
                            }
                        }
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FrierenItems.STAFF.get()));
                    } catch (Throwable t) { serverFailure = t; }
                });
                zoltraakStage = 10;
                zoltraakWait = 0;
            }
            case 10 -> {
                if (++zoltraakWait < 3) return;
                if (mc.level.getEntity(zoltraakMob) instanceof net.minecraft.world.entity.LivingEntity mob) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            mob.getBoundingBox().getCenter());
                }
                zoltraakStage = 11;
                zoltraakWait = 0;
            }
            case 11 -> {
                zoltraakWait++;
                boolean shown = com.mak.frieren.client.ZoltraakVisuals.lastBeams == 1
                        && Math.abs(com.mak.frieren.client.ZoltraakVisuals.lastScale - 1.8F) < 0.02F
                        && com.mak.frieren.client.ZoltraakVisuals.beamsDrawn > zoltraakBeamsBefore;
                if (!shown && zoltraakWait >= 2 && zoltraakWait % 2 == 0 && zoltraakWait <= 28) {
                    mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                }
                if (!shown && zoltraakWait < 34) return;
                extraFrame = "zoltraak-great";
                zoltraakStage = 12;
                zoltraakWait = 0;
            }
            case 12 -> {
                if (++zoltraakWait < 4) return;
                int circles = com.mak.frieren.client.ZoltraakVisuals.circlesDrawn - zoltraakCirclesBefore;
                int beams = com.mak.frieren.client.ZoltraakVisuals.beamsDrawn - zoltraakBeamsBefore;
                boolean great = com.mak.frieren.client.ZoltraakVisuals.lastBeams == 1
                        && Math.abs(com.mak.frieren.client.ZoltraakVisuals.lastScale - 1.8F) < 0.02F
                        && !com.mak.frieren.client.ZoltraakVisuals.lastDark;
                FrierenMod.LOG.info("ZOLTRAAK_STAFF_PASS: staff slot cast great={} greatCircles={} greatBeams={} {}",
                        great, circles, beams, zoltraakInfo);
                if (!great || circles <= 0 || beams <= 0)
                    throw new AssertionError("great Zoltraak visuals missing: great=" + great + " circles=" + circles + " beams=" + beams);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                zoltraakStage = 14;
            }
            default -> { }
        }
    }

    private static void scrolls(Minecraft mc) throws ReflectiveOperationException {
        var screen = new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player,
                mc.level.enabledFeatures(), false);
        mc.options.hideGui = false;
        mc.setScreen(screen);
        var select = screen.getClass().getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
        select.setAccessible(true);
        var tab = FrierenItems.TAB.get();
        select.invoke(screen, tab);
        var row = List.copyOf(tab.getDisplayItems());
        if (row.size() < 3 || !row.get(2).is(FrierenItems.MIMIC_EGG.get())
                || !mc.getItemRenderer().getModel(row.get(2),mc.level,mc.player,0).isCustomRenderer())
            throw new AssertionError("missing mimic chest icon");
        int start = -1;
        for (int i = 0; i < row.size(); i++) if (row.get(i).is(FrierenItems.FLIGHT_SCROLL.get())) start = i;
        if (start < 0 || row.size() - start < 4) throw new AssertionError("missing scrolls: " + row);
        int scrolls = 0, own = 0;
        var atlas = mc.getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
        for (int i = start; i < row.size(); ++i) {
            var stack = row.get(i);
            var model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
            var sprite = model.getParticleIcon(net.neoforged.neoforge.client.model.data.ModelData.EMPTY).contents().name();
            // The mod's own spell scrolls sit between the flight scroll and the addon
            // scrolls: own parchment base plus the spell's seal layer, both baked.
            if (stack.getItem() instanceof com.mak.frieren.item.SpellScrollItem scroll) {
                String path = scroll.spellId().substring(scroll.spellId().indexOf(':') + 1);
                if (!sprite.toString().equals("frieren:item/scroll_base"))
                    throw new AssertionError("own scroll base not baked for " + path + ": " + sprite);
                var seal = atlas.apply(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                        "frieren", "item/seal_" + path));
                if (seal.contents().name().getPath().contains("missingno"))
                    throw new AssertionError("own scroll seal not baked: " + path);
                own++;
                continue;
            }
            if (!sprite.toString().equals("irons_spellbooks:item/scroll_ender"))
                throw new AssertionError("wrong scroll " + i + ": " + sprite);
            scrolls++;
        }
        if (scrolls < 1 || own < 1) throw new AssertionError("missing scrolls or own spell icons: " + row);
        FrierenMod.LOG.info("SCROLLS_PASS: {} addon scrolls with Ender school model, {} own scrolls with parchment base and seal baked", scrolls, own);
    }

    private static double angle(Vec3 a, Vec3 b) {
        return Math.toDegrees(Math.acos(Math.clamp(a.normalize().dot(b.normalize()),-1,1)));
    }

    private static void checkRenderedAim(Minecraft mc) throws ReflectiveOperationException {
        var f = (FrierenEntity)mc.level.getEntity(actorId);
        var renderer = (LivingEntityRenderer<?,?>)mc.getEntityRenderDispatcher().getRenderer(f);
        var model = (com.mak.frieren.client.FrierenModel)renderer.getModel();
        var head = Vec3.directionFromRotation((float)Math.toDegrees(model.head.xRot),
                f.yBodyRot + (float)Math.toDegrees(model.head.yRot));
        // Follow the same hand -> vanilla item layer -> held item matrix as the rendered shaft.
        var hand = new com.mojang.blaze3d.vertex.PoseStack();
        model.translateToHand(net.minecraft.world.entity.HumanoidArm.RIGHT,hand);
        var axis = hand.last().pose().rotateX((float)(-Math.PI/2)).rotateY((float)Math.PI)
                .translate(1/16f,.125f,-.625f).mul(model.heldStaffTransform())
                .transformDirection(new org.joml.Vector3f(0,1,0)).normalize();
        var shaft = new Vec3(-axis.x,-axis.y,axis.z).yRot((float)Math.toRadians(180-f.yBodyRot));
        var beam = mc.level.getEntity(beamId);
        var cls = beam.getClass();
        var origin = (Vec3)cls.getMethod("visualOrigin",float.class).invoke(beam,1f);
        var direction = (Vec3)cls.getMethod("visualDirection",float.class).invoke(beam,1f);
        var gem = StaffItemRenderer.getBeamAnchor(actorId);
        double offset = gem.distanceTo(origin);
        double gaze = angle(head,fixtureEye.subtract(f.getEyePosition()));
        double grip = angle(shaft,head), ray = angle(direction,fixtureEye.subtract(origin));
        FrierenMod.LOG.info("RENDER_AIM: {} gazeDeg={} shaftHeadDeg={} shaftBeamDeg={} rayDeg={} gemOffset={} body={} head={} pitch={}",
                pending,gaze,grip,angle(shaft,direction),ray,offset,f.yBodyRot,f.getYHeadRot(),f.getXRot());
        if (!(gaze < 3 && grip < 1 && ray < .1 && offset < .001 && fixtureEye.distanceTo(f.beamAim()) < .01
                && StaffItemRenderer.getBeamAnchorAge(actorId)<=1 && (int)cls.getMethod("casterId").invoke(beam)==actorId))
            throw new AssertionError("rendered aim " + pending);
        ++aimViews;
    }

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Post event) {
        if (RUN == null || finished) return;
        var mc = Minecraft.getInstance();
        try {
            if (System.nanoTime() - started > 300_000_000_000L) throw new AssertionError("timeout at " + stage + " screen=" + mc.screen);
            if (BENCH) {
                long now = System.nanoTime();
                if (benchStart == 0 || now < benchStart) return;
                if (mc.screen != null || mc.getOverlay()!=null || org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(),org.lwjgl.glfw.GLFW.GLFW_ICONIFIED)!=0) throw new AssertionError("benchmark interrupted");
                if (previousFrame != 0) frames[frameCount++] = now - previousFrame;
                previousFrame = now;
                if (now - benchStart >= 3 * WINDOW) {
                    var out = new StringBuilder("frame_ns\n");
                    for(int i=0;i<frameCount;i++) out.append(frames[i]).append('\n');
                    Files.writeString(Path.of(RUN,"frames.csv"),out);
                    finished = true;
                    FrierenMod.LOG.info("BENCH_PASS: {} samples",frameCount);
                    mc.stop();
                }
                return;
            }
            if (extraFrame != null) {
                if (extraFrame.startsWith("staff-review-")) checkStaffReviewFrame(mc,extraFrame);
                if (extraFrame.startsWith("direction-") || extraFrame.startsWith("flight-direction-")) {
                    if (!(playerAxisError < .01745F) || renderedAt != mc.player.tickCount)
                        throw new AssertionError("misaligned staff: " + extraFrame + " " + playerAxisError);
                    boolean airborne = extraFrame.startsWith("flight-");
                    if (StaffAimState.phase(mc.player)<.99F || WITH_CASE != mc.player.getOffhandItem().is(FrierenItems.SUITCASE.get())
                            || (airborne && (!mc.player.getAbilities().flying || !StaffFlightSpell.active(mc.player)
                            || mc.player.onGround() || shots.get() <= shotsBeforeFlight)))
                        throw new AssertionError("invalid cast state: " + extraFrame);
                    if (airborne) ++flightViews; else ++groundViews;
                    String marker = airborne ? "PLAYER_FLIGHT_AIM_PASS" : "PLAYER_AIM_PASS";
                    FrierenMod.LOG.info("{}: {} errorDegrees={} suitcase={}", marker, extraFrame,
                            Math.toDegrees(2*Math.asin(playerAxisError*.5)),WITH_CASE);
                }
                if (extraFrame.startsWith("shift-")) checkShift(mc, extraFrame);
                if (extraFrame.startsWith("jump-")) checkJump(mc, extraFrame);
                if (extraFrame.startsWith("step-")) {
                    var f = (FrierenEntity)mc.level.getEntity(actorId);
                    var renderer = (LivingEntityRenderer<?,?>)mc.getEntityRenderDispatcher().getRenderer(f);
                    var model = (com.mak.frieren.client.FrierenModel)renderer.getModel();
                    var hair = model.head.getChild("frieren_headwear_bridge").getChild("hair");
                    var l = hair.getChild("left_long_hair_locks");
                    var r = hair.getChild("right_long_hair_locks");
                    minLeft = Math.min(minLeft, l.zRot);
                    maxLeft = Math.max(maxLeft, l.zRot);
                    minRight = Math.min(minRight, r.zRot);
                    maxRight = Math.max(maxRight, r.zRot);
                    maxLag = Math.max(maxLag, Math.abs((l.zRot-l.getInitialPose().zRot)-(r.zRot-r.getInitialPose().zRot)));
                    float stride = model.leftLeg.xRot - model.rightLeg.xRot;
                    if (!Float.isFinite(stride)) throw new AssertionError("non-finite stride");
                    minStride = Math.min(minStride, stride);
                    maxStride = Math.max(maxStride, stride);
                    int lead = stride > .3F ? 1 : stride < -.3F ? -1 : 0;
                    if (lead != 0) {
                        if (previousLeg == -lead) ++legSwaps;
                        previousLeg = lead;
                    }
                }
                try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                    image.writeToFile(Path.of(RUN, "screenshots", extraFrame + ".png"));
                }
                ++captured;
                extraFrame = null;
                return;
            }
            if (pending == null) return;
            if (WITH_CASE) {
                if (stage >= VIEWS.length && !mc.player.getOffhandItem().is(FrierenItems.SUITCASE.get()))
                    throw new AssertionError("lost player suitcase: " + pending);
                if ((stage < VIEWS.length || stage == VIEWS.length + 9) && mc.level.getEntity(actorId) instanceof FrierenEntity mage) {
                    if (!mage.getOffhandItem().is(FrierenItems.SUITCASE.get())) throw new AssertionError("lost mage suitcase: " + pending);
                    if (mage.hasStaffOut() && !mage.isSleeping() && !mage.isSwallowed()) {
                        var renderer = (LivingEntityRenderer<?,?>)mc.getEntityRenderDispatcher().getRenderer(mage);
                        var arm = ((com.mak.frieren.client.FrierenModel)renderer.getModel()).leftArm;
                        if (arm.skipDraw || Math.abs(arm.xRot) > .35F) throw new AssertionError("mage lifted luggage: " + pending);
                    }
                }
            }
            if (AIM_ONLY && VIEWS[stage].tracking()) checkRenderedAim(mc);
            checkShader(pending);
            if (stage >= VIEWS.length && stage != VIEWS.length + 9 && stage != VIEWS.length + 11
                    && stage < VIEWS.length + 14 && StaffItemRenderer.getBeamAnchorAge(mc.player.getId()) > 2)
                throw new AssertionError("no player crystal in " + pending);
            try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                if (pending.equals("work-dark") || pending.equals("work-trap") || pending.equals("work-escape") || pending.equals("work-timeout")) {
                    int bright = 0;
                    for (int y=8; y<image.getHeight(); y+=16) for (int x=8; x<image.getWidth(); x+=16)
                        if ((image.getPixelRGBA(x,y) & 0x00ffffff) != 0) bright++;
                    if (bright < 100)
                        throw new AssertionError("wrong camera visibility " + pending + ": " + bright);
                }
                image.writeToFile(Path.of(RUN, "screenshots", pending + ".png"));
            }
            FrierenMod.LOG.info("CLIENT_PROBE: {} aim={} shots={}", pending, StaffAimState.phase(mc.player), shots);
            if (pending.equals("work-case-staff")) mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (pending.equals("work-case-held") || pending.equals("work-case-offhand") || pending.equals("work-case-menu")) mc.player.closeContainer();
            ++captured;
            pending = null;
            ++stage;
            age = 0;
            if (AIM_ONLY) {
                if (aimViews == 4) {
                    finished = true;
                    FrierenMod.LOG.info("RENDER_AIM_PASS: {} casts", aimViews);
                    mc.stop();
                    return;
                }
                while (!VIEWS[stage].tracking()) ++stage;
                ready = stage - 1;
            }
            if (MOVEMENT_ONLY && stage == 6) {
                stage = VIEWS.length;
                ready = stage - 1;
            }
            if (MOVEMENT_ONLY && stage == VIEWS.length + 3) {
                verifyMovement();
                mc.options.keyUse.setDown(false);
                finished = true;
                FrierenMod.LOG.info("MOVEMENT_PASS: {} frames, {} shots", captured, shots);
                mc.stop();
                return;
            }
            if (stage == VIEWS.length + 15) {
                if (SPELLS_ONLY) {
                    finished = true;
                    FrierenMod.LOG.info("SPELLS_CLIENT_PASS: {} frames, {} shots, spell probes only", captured, shots);
                    mc.stop();
                    return;
                }
                if (groundViews != 5 || flightViews != 5) throw new AssertionError("direction coverage " + groundViews + "/" + flightViews);
                if (contactFrames != 6) throw new AssertionError("contact checks incomplete");
                verifyMovement();
                finished = true;
                FrierenMod.LOG.info("CLIENT_PASS: {} frames, {} shots, held aim, flight, landing, staff and companion defense", captured, shots);
                mc.stop();
            }
            if (Boolean.getBoolean("frieren.previewOnly") && stage <= VIEWS.length && "work-tab".equals(VIEWS[stage-1].name)) {
                finished = true;
                FrierenMod.LOG.info("CLIENT_PREVIEW_PASS: {} companion frames through player escape and creative tab", captured);
                mc.stop();
            }
        } catch (Throwable t) { fail(mc, t); }
    }

    private static void verifyMovement() {
        if (shiftFrames != 14) throw new AssertionError("missing Shift views: " + shiftFrames);
        if (jumpFrames != 84 || jumps != 4 || landings != 4) throw new AssertionError("jump coverage " + jumpFrames + "/" + jumps + "/" + landings);
        FrierenMod.LOG.info("JUMP_PASS: {} frames, {} jumps, {} landings", jumpFrames, jumps, landings);
        FrierenMod.LOG.info("SHIFT_PASS: {} views, staff at rest and during held cast", shiftFrames);
    }

    private static void fail(Minecraft mc, Throwable t) {
        finished = true;
        mc.options.keyShift.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.keyUse.setDown(false);
        FrierenMod.LOG.error("CLIENT_FAIL at stage " + stage + ": " + t, t);
        mc.stop();
    }
}
