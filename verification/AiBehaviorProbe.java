package com.mak.frieren.verify;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.ai.Mind;
import com.mak.frieren.ai.Intent;
import com.mak.frieren.entity.FrierenEntities;
import com.mak.frieren.entity.FrierenEntity;
import com.mak.frieren.event.FrierenEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Optional diagnostic for the disposable test world. Never assigns Frieren a target. */
final class AiBehaviorProbe {
    private final ServerLevel world;
    private final BlockPos base;
    private final java.util.List<Entity> actors = new java.util.ArrayList<>();
    private final java.util.List<BlockPos> stones = new java.util.ArrayList<>();
    private final java.util.Set<Integer> beams = new java.util.HashSet<>();
    private FrierenEntity mage;
    private int cases;
    private final java.util.List<String> failures = new java.util.ArrayList<>();

    static void run(ServerLevel world) throws ReflectiveOperationException {
        var probe = new AiBehaviorProbe(world);
        var floor = new java.util.ArrayList<BlockPos>();
        try {
            for (int x=-7;x<=7;x++) for (int z=-7;z<=16;z++) {
                var p = probe.base.offset(x,-1,z);
                if (!world.isEmptyBlock(p)) throw new AssertionError("occupied floor");
                world.setBlockAndUpdate(p,Blocks.SMOOTH_STONE.defaultBlockState());
                floor.add(p);
            }
            probe.audit();
            if (!probe.failures.isEmpty()) throw new AssertionError("AI regressions: " + probe.failures);
            FrierenMod.LOG.info("AI_AUDIT: complete cases={}",probe.cases);
        } finally {
            probe.reset();
            for (var p : floor) world.setBlockAndUpdate(p,Blocks.AIR.defaultBlockState());
        }
    }

    private AiBehaviorProbe(ServerLevel world) {
        this.world = world;
        var pos = world.getSharedSpawnPos();
        base = new BlockPos((pos.getX() >> 4)*16+8,world.getMaxBuildHeight()-43,(pos.getZ() >> 4)*16+4);
    }

    private void reset() {
        for (var e : actors) e.discard();
        actors.clear();
        var left = new java.util.ArrayList<Entity>();
        for (var e : world.getAllEntities()) {
            if (e.getClass().getName().startsWith("com.frierenvoid.") && e.distanceToSqr(base.getCenter())<1600) left.add(e);
        }
        left.forEach(Entity::discard);
        beams.clear();
        for (var pos : stones) world.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        stones.clear();
    }

    private void stone(int x,int y,int z) {
        var pos = base.offset(x,y,z);
        if (!world.isEmptyBlock(pos)) throw new AssertionError("occupied arena " + pos);
        world.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        stones.add(pos);
    }

    private <T extends Mob> T spawn(EntityType<T> type,int x,int z) {
        T mob = type.create(world);
        mob.moveTo(base.getX()+.5+x,base.getY(),base.getZ()+.5+z,0,0);
        mob.setNoGravity(true);
        if (!(mob instanceof FrierenEntity)) mob.setNoAi(true);
        if (!world.addFreshEntity(mob)) throw new AssertionError("spawn " + type);
        actors.add(mob);
        return mob;
    }

    private void setup() {
        reset();
        mage = spawn(FrierenEntities.FRIEREN.get(),0,0);
        mage.getRandom().setSeed(42);
    }

    private void advance(int ticks) {
        for (int i=0;i<ticks;i++) {
            world.tickNonPassenger(mage);
            for (var e : world.getAllEntities()) {
                if (!e.isRemoved() && e.getClass().getName().equals("com.frierenvoid.ZoltraakEntity")) beams.add(e.getId());
            }
        }
    }

    private void expect(boolean ok, String label) {
        if (!ok) failures.add(label);
    }

    private void record(String label,String detail) {
        ++cases;
        var target = mage.combatTarget();
        FrierenMod.LOG.info("AI_CASE: {} ticks={} target={} intent={} flying={} shots={} {}",label,mage.tickCount,
                target==null ? "none" : EntityType.getKey(target.getType()),mage.intent(),mage.isFlying(),beams.size(),detail);
    }

    private void groundCombat() {
        for (boolean wall : new boolean[]{false,true}) {
            setup();
            mage.setNoGravity(false);
            if (wall) for (int x=-6;x<=6;x++) for (int y=0;y<3;y++) stone(x,y,-1);
            var enemy = spawn(EntityType.ZOMBIE,0,2);
            var start = mage.position();
            double worstFacing = 1;
            var clock = world.getServer().getWorldData().overworldData();
            long time = world.getGameTime();
            try {
                for (int i=0;i<55;i++) {
                    clock.setGameTime(world.getGameTime()+1);
                    advance(1);
                    if (i>=12 && enemy.isAlive()) {
                        var direction = enemy.getEyePosition().subtract(mage.getEyePosition()).normalize();
                        worstFacing = Math.min(worstFacing,mage.getLookAngle().dot(direction));
                    }
                    var shots = new java.util.ArrayList<Entity>();
                    for (var e : world.getAllEntities()) if (!e.isRemoved() && beams.contains(e.getId())) shots.add(e);
                    shots.forEach(world::tickNonPassenger);
                }
            } finally { clock.setGameTime(time); }
            String label = wall ? "wall_retreat" : "open_retreat";
            record(label,"delta="+mage.position().subtract(start)+" minDot="+worstFacing+" hp="+enemy.getHealth());
            expect(mage.distanceTo(enemy)>4 && mage.onGround(),label+" make space");
            expect(worstFacing>.90,label+" face enemy");
            expect(beams.size()==1 && enemy.getHealth()<enemy.getMaxHealth(),label+" hit while moving");
        }

        setup();
        mage.setNoGravity(false);
        var front = spawn(EntityType.ZOMBIE,0,2);
        var behind = spawn(EntityType.ZOMBIE,0,-4);
        double closest = mage.distanceTo(behind);
        for (int i=0;i<60;i++) {
            advance(1);
            closest = Math.min(closest,mage.distanceTo(behind));
        }
        record("flanked","rearMin="+closest+" front="+mage.distanceTo(front));
        expect(closest>2 && mage.distanceTo(front)>4 && beams.size()==1,"avoid retreating into another hostile");

        setup();
        mage.setNoGravity(false);
        var close = spawn(EntityType.ZOMBIE,0,2);
        advance(13);
        close.discard();
        advance(1);
        record("retreat_end","pathDone="+mage.getNavigation().isDone());
        expect(mage.getNavigation().isDone(),"cancel retreat when target vanishes");
    }

    private void movementCases() {
        for (String scene : java.util.List.of("open", "wall", "edge", "cornered")) {
            setup();
            mage.setNoGravity(false);
            mage.setOnGround(true);
            if (scene.equals("edge")) mage.setPos(mage.position().add(0,0,-7));
            if (scene.equals("wall") || scene.equals("cornered")) {
                for (int y=0;y<3;y++) {
                    for(int x=-6;x<=6;x++) stone(x,y,-1);
                    if (scene.equals("cornered")) for(int z=0;z<4;z++) {
                        stone(-1,y,z);
                        stone(1,y,z);
                    }
                }
            }
            var enemy = spawn(EntityType.ZOMBIE,0,scene.equals("edge") ? -5 : 2);
            var start = mage.position();
            double worstYaw = 0;
            for(int i=0;i<55;i++) {
                advance(1);
                var direction = enemy.position().subtract(mage.position());
                if (i>=10) worstYaw = Math.max(worstYaw,Math.abs(net.minecraft.util.Mth.wrapDegrees(
                        Math.toDegrees(Math.atan2(-direction.x,direction.z))-mage.getYRot())));
                expect(mage.getY()>=start.y-.25 && mage.distanceTo(enemy)>=1.8,"unsafe retreat "+scene);
            }
            record("retreat_"+scene,"distance="+mage.distanceTo(enemy)+" yawError="+worstYaw+" moved="+mage.position().subtract(start));
            expect(beams.size()==1 && worstYaw<30,"aim during retreat "+scene);
            if (scene.equals("cornered")) expect(mage.position().distanceTo(start)<.5,"hold corner");
            else expect(mage.distanceTo(enemy)>4.5 && mage.distanceTo(enemy)<10,"gain space "+scene);
        }
        setup();
        mage.setNoGravity(false);
        mage.setOnGround(true);
        mage.setPos(mage.position().add(0,0,-4));
        var far = spawn(EntityType.ZOMBIE,0,10);
        double min = 14;
        for(int i=0;i<95;i++) {
            advance(1);
            min = Math.min(min,mage.distanceTo(far));
        }
        record("approach_hold","min="+min+" final="+mage.distanceTo(far));
        expect(min>7 && mage.distanceTo(far)<=12 && mage.getNavigation().isDone(),"stop pursuit at casting range");

        setup();
        mage.setNoGravity(false);
        mage.setOnGround(true);
        var start = mage.position();
        var close = spawn(EntityType.ZOMBIE,0,2);
        var player = FakePlayerFactory.getMinecraft(world);
        mage.hearCommand(player,"стой",false);
        advance(30);
        record("stay_cast","delta="+mage.position().subtract(start));
        expect(mage.position().distanceTo(start)<.1 && beams.size()==1,"hold on command while casting");
        mage.hearCommand(player,"за мной",false);
        advance(35);
        expect(mage.distanceTo(close)>4,"resume retreat after follow command");

        setup();
        mage.setNoGravity(false);
        mage.setOnGround(true);
        mage.setPos(mage.position().add(0,0,6));
        var pursuer = spawn(EntityType.ZOMBIE,0,10);
        var clock = world.getServer().getWorldData().overworldData();
        long time = world.getGameTime();
        double nearest = 4;
        try {
            for (int i=0;i<100 && pursuer.isAlive();i++) {
                clock.setGameTime(world.getGameTime()+1);
                var step = mage.position().subtract(pursuer.position()).normalize().scale(.105);
                pursuer.setPos(pursuer.position().add(step));
                advance(1);
                nearest = Math.min(nearest,mage.distanceTo(pursuer));
                var shots = new java.util.ArrayList<Entity>();
                for (var e : world.getAllEntities()) if (!e.isRemoved() && beams.contains(e.getId())) shots.add(e);
                shots.forEach(world::tickNonPassenger);
                world.tickNonPassenger(pursuer);
            }
        } finally { clock.setGameTime(time); }
        record("pursuit","min="+nearest+" hp="+pursuer.getHealth());
        expect(nearest>2 && beams.size()==2 && !pursuer.isAlive(),"repeat cast while pursued");
    }

    private void audit() throws ReflectiveOperationException {
        groundCombat();
        movementCases();
        var commands = world.getServer().getCommands().getDispatcher().getRoot().getChild("frieren");
        expect(commands.getChild("cook")==null && commands.getChild("chest")!=null,"chest only");
        setup();
        var trap = spawn(FrierenEntities.MIMIC.get(),0,1);
        expect(trap.getMaxHealth()==8 && trap.getHealth()==8,"new mimic HP");
        var pos = trap.position();
        trap.knockback(2,1,0);
        trap.push(1,1,1);
        trap.move(net.minecraft.world.entity.MoverType.PISTON,new net.minecraft.world.phys.Vec3(1,0,0));
        world.tickNonPassenger(trap);
        expect(!trap.isPushable() && !trap.isPushedByFluid() && trap.position().equals(pos),"stationary mimic");
        var swallow = FrierenEntity.class.getDeclaredMethod("swallow",Mob.class);
        swallow.setAccessible(true);
        expect(Mind.findMimic(mage)==trap,"first mimic visible");
        swallow.invoke(mage,trap);
        expect(trap.open() && mage.isSwallowed(),"first capture");
        trap.mobInteract(FakePlayerFactory.getMinecraft(world),net.minecraft.world.InteractionHand.MAIN_HAND);
        advance(205);
        for(int i=0;i<605;i++) world.tickNonPassenger(trap);
        expect(mage.mimicReady() && trap.disguised() && Mind.findMimic(mage)==null,"memory after cooldown");
        trap.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(16);
        trap.setHealth(16);
        var saved = trap.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        var savedMage = mage.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        reset();
        mage = FrierenEntities.FRIEREN.get().create(world);
        mage.load(savedMage);
        var restored = FrierenEntities.MIMIC.get().create(world);
        restored.load(saved);
        if (!world.addFreshEntity(mage) || !world.addFreshEntity(restored)) throw new AssertionError("reload mimic scene");
        actors.add(mage);
        actors.add(restored);
        expect(restored.getMaxHealth()==8 && restored.getHealth()==8,"old mimic HP");
        swallow.invoke(mage,restored);
        expect(!mage.isSwallowed() && !restored.open() && Mind.findMimic(mage)==null,"memory after reload");
        var fresh = spawn(FrierenEntities.MIMIC.get(),0,3);
        expect(Mind.findMimic(mage)==fresh,"new mimic visible despite old one");
        swallow.invoke(mage,fresh);
        expect(mage.isSwallowed() && fresh.open(),"different mimic can capture");
        record("mimic","hp="+restored.getHealth()+" recognized="+mage.recognizesMimic(restored)+" newTrap="+fresh.open());
        setup();
        var fallenTrap = spawn(FrierenEntities.MIMIC.get(),0,2);
        fallenTrap.kill();
        world.tickNonPassenger(fallenTrap);
        int souls = mage.personality().soulsGuided();
        expect(fallenTrap.deathTime > 0 && !fallenTrap.isRemoved(),"mimic death visible");
        expect(Mind.findSoulToGuide(mage)==null && !mage.rememberedSoul(fallenTrap.getUUID()),"ignore fallen mimic");
        advance(80);
        expect(mage.riteTargetPos()==null && mage.personality().soulsGuided()==souls,"no mimic rite or credit");
        var sheep = spawn(EntityType.SHEEP,1,1);
        sheep.kill();
        world.tickNonPassenger(sheep);
        expect(sheep.blockPosition().equals(Mind.findSoulToGuide(mage)),"peaceful soul beside mimic");
        record("mimic_no_rite","souls="+mage.personality().soulsGuided()+" sheep="+mage.rememberedSoul(sheep.getUUID()));
        setup();
        var zombie = spawn(EntityType.ZOMBIE,0,7);
        advance(16);
        if (mage.combatTarget()!=zombie || beams.size()!=1) throw new AssertionError("open control");
        record("open","visible="+mage.hasLineOfSight(zombie));
        expect(zombie.getTarget()==mage,"local hostile alert");
        zombie.discard();
        advance(5);
        record("removed","after despawn");
        expect(mage.combatTarget()==null && mage.intent()==Intent.IDLE,"exit combat");

        for (var type : java.util.List.of(EntityType.COW,EntityType.ENDERMAN,EntityType.ZOMBIFIED_PIGLIN,EntityType.SPIDER)) {
            setup();
            var mob = spawn(type,0,7);
            advance(16);
            record("idle_"+EntityType.getKey(type).getPath(),"mobTarget="+mob.getTarget());
            expect(mage.combatTarget()==null && beams.isEmpty() && mob.getTarget()==null,"idle "+type);
        }

        setup();
        var wolf = spawn(EntityType.WOLF,0,6);
        wolf.setTarget(mage);
        advance(20);
        record("hostile_wolf","attackingMage="+(wolf.getTarget()==mage));
        expect(mage.combatTarget()==wolf && beams.size()==1,"hostile wolf");

        setup();
        var ally = spawn(EntityType.ZOMBIE,0,7);
        var board = world.getScoreboard();
        var team = board.addPlayerTeam("frieren_ai_test");
        try {
            board.addPlayerToTeam(mage.getScoreboardName(),team);
            board.addPlayerToTeam(ally.getScoreboardName(),team);
            advance(16);
            record("team_zombie","allied="+mage.isAlliedTo(ally));
            expect(mage.isAlliedTo(ally) && mage.combatTarget()==null && beams.isEmpty(),"team");
        } finally { board.removePlayerTeam(team); }

        for (int z : new int[]{5,8}) {
            setup();
            for (int x=-3;x<=3;x++) for (int y=0;y<=3;y++) stone(x,y,2);
            var hidden = spawn(EntityType.ZOMBIE,0,z);
            advance(16);
            record("wall_"+z,"visible="+mage.hasLineOfSight(hidden));
            expect(!mage.hasLineOfSight(hidden) && mage.combatTarget()==null && beams.isEmpty(),"wall "+z);
            if (z==8) {
                var creeper = spawn(EntityType.CREEPER,5,0);
                creeper.setTarget(mage);
                advance(124);
                record("wall_vs_creeper","zombieVisible="+mage.hasLineOfSight(hidden)+" creeperVisible="+mage.hasLineOfSight(creeper)
                        +" creeperAttacking="+(creeper.getTarget()==mage)+" pathDone="+mage.getNavigation().isDone());
                expect(mage.combatTarget()==creeper && !beams.isEmpty(),"visible creeper");
            }
        }

        setup();
        spawn(EntityType.ZOMBIE,0,7);
        advance(12);
        var warden = spawn(EntityType.WARDEN,6,0);
        warden.setAttackTarget(mage);
        advance(8);
        record("urgent_warden","attacking="+(warden.getTarget()==mage));
        expect(mage.combatTarget()==warden && mage.intent()==Intent.COMBAT,"urgent retarget");
        advance(80);
        record("lock_90","wardenVisible="+mage.hasLineOfSight(warden)+" attacking="+(warden.getTarget()==mage));
        advance(30);
        record("lock_120","wardenVisible="+mage.hasLineOfSight(warden)+" attacking="+(warden.getTarget()==mage));

        setup();
        mage.beginRiteAt(base.offset(5,0,0),80,false);
        var threat = spawn(EntityType.ZOMBIE,0,7);
        threat.setTarget(mage);
        advance(50);
        record("rite","mind="+Mind.decide(mage)+" visible="+mage.hasLineOfSight(threat));
        expect(mage.intent()==Intent.COMBAT && !beams.isEmpty() && mage.riteTargetPos()!=null,"pause rite");
        threat.discard();
        advance(2);
        record("resume_rite","destination="+mage.riteTargetPos());
        expect(mage.intent()==Intent.RITE && base.offset(5,0,0).equals(mage.riteTargetPos()),"resume rite");

        setup();
        var foreign = FakePlayerFactory.getMinecraft(world);
        var attacker = spawn(EntityType.ZOMBIE,0,6);
        attacker.setTarget(foreign);
        record("other_player","owner="+mage.ownerUuid()+" redirected="+(attacker.getTarget()==mage));
        expect(attacker.getTarget()==foreign,"foreign player");
        mage.setOwnerUuid(foreign.getUUID());
        mage.setKneeling(true);
        attacker.setTarget(null);
        attacker.setTarget(foreign);
        record("kneeling","redirected="+(attacker.getTarget()==mage));
        expect(attacker.getTarget()==foreign,"kneeling");
        mage.setKneeling(false);
        attacker.setTarget(null);
        attacker.setTarget(foreign);
        record("own_player","redirected="+(attacker.getTarget()==mage));
        expect(attacker.getTarget()==mage,"owner protection");

        setup();
        // Use the real combat selector with a local player substitute; no login is needed.
        var owner = FakePlayerFactory.getMinecraft(world);
        var before = owner.getPose();
        var old = owner.position();
        float oldHealth = owner.getHealth();
        var companion = new FrierenEntity(FrierenEntities.FRIEREN.get(),world) {
            @Override public Player owner() { return owner; }
        };
        mage.discard();
        mage = companion;
        mage.setOwnerUuid(owner.getUUID());
        mage.moveTo(base.getX()+.5,base.getY(),base.getZ()+.5,0,0);
        mage.setNoGravity(true);
        if (!world.addFreshEntity(mage)) throw new AssertionError("owner fixture");
        actors.add(mage);
        try {
            owner.setPos(mage.position().add(12,0,0));
            owner.setHealth(3);
            advance(1);
            expect(owner.getHealth()>3,"heal before combat");
            owner.setPos(mage.position().add(-2,0,0));
            owner.setPose(Pose.SWIMMING);
            var original = spawn(EntityType.ZOMBIE,0,7);
            advance(20);
            record("swimming","downed="+FrierenEvents.isDowned(owner.getUUID())+" alive="+owner.isAlive());
            expect(mage.combatTarget()==original && mage.intent()==Intent.COMBAT && beams.size()==1,"swimming");
            owner.setPose(Pose.STANDING);
            advance(5);
            record("standing","downed="+FrierenEvents.isDowned(owner.getUUID()));
            var danger = spawn(EntityType.SKELETON,-6,0);
            danger.setTarget(owner);
            advance(5);
            record("owner_priority","redirected="+(danger.getTarget()==mage));
            expect(danger.getTarget()==mage && mage.combatTarget()==danger,"intercept priority");
            var field = FrierenEvents.class.getDeclaredField("DOWNED");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            var downed = (java.util.Map<java.util.UUID,int[]>)field.get(null);
            downed.put(owner.getUUID(),new int[]{600,0});
            try {
                advance(1);
                record("rescue","downed="+mage.needsRescue());
                expect(mage.intent()==Intent.PROTECT && !mage.isFlying(),"real rescue");
            } finally { downed.remove(owner.getUUID()); }
        } finally {
            owner.setHealth(oldHealth);
            owner.setPose(before);
            owner.setPos(old);
        }
        int total=0, selected=0, shots=0;
        for (var type : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE) {
            if (type == EntityType.PLAYER || type == EntityType.ARMOR_STAND) continue;
            if (!net.minecraft.world.entity.ai.attributes.DefaultAttributes.hasSupplier(type)
                    && type.getCategory() == net.minecraft.world.entity.MobCategory.MISC) continue;
            setup();
            if (!(type.create(world) instanceof Mob mob)) continue;
            mob.moveTo(base.getX()+.5,base.getY(),base.getZ()+7.5,180,0);
            mob.setNoAi(true);
            mob.setNoGravity(true);
            if (!world.addFreshEntity(mob)) throw new AssertionError("spawn " + type);
            actors.add(mob);
            advance(16);
            boolean chosen = mage.combatTarget()==mob;
            if (chosen) selected++;
            if (!beams.isEmpty()) shots++;
            total++;
            FrierenMod.LOG.info("AI_MOB: {} enemy={} chosen={} vanilla={} shots={} flight={} mobTarget={}",
                    EntityType.getKey(type),mob instanceof net.minecraft.world.entity.monster.Enemy,chosen,
                    mage.getTarget()==mob,beams.size(),mage.isFlying(),mob.getTarget()!=null);
        }
        FrierenMod.LOG.info("AI_AUDIT: idle={} chosen={} shots={}",total,selected,shots);
    }
}
