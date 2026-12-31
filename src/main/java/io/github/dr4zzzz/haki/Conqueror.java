package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.entity.effect.*;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.particle.*;
import net.minecraft.registry.*;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;

public final class Conqueror {
    static final int SCENE_TICKS = 69, ROOM_TICKS = 78, SHOTS = 4;
    private record Anchor(ServerWorld world, Vec3d pos, int until) {}
    private static final Map<ServerPlayerEntity,Anchor> locked = new IdentityHashMap<>();

    public static boolean locked(ServerPlayerEntity p) {
        Anchor anchor = locked.get(p);
        return anchor != null && p.isAlive() && !p.isRemoved() && p.getWorld()==anchor.world;
    }

    private static boolean release(ServerPlayerEntity p, Anchor anchor, int tick) {
        if (!locked(p) || tick >= anchor.until || p.isSpectator()) return true;
        p.setVelocity(Vec3d.ZERO);
        double drift = p.squaredDistanceTo(anchor.pos);
        // Do not undo an external teleport.
        if (drift > 9) return true;
        if (drift > 0.0001) p.requestTeleport(anchor.pos.x,anchor.pos.y,anchor.pos.z);
        return false;
    }

    static final int RADIUS = 10, RELEASE = 38, STUN = 20;
    static final int START=0, FIRE=1, CANCEL=2, KEEP=3;
    static final int CHARGING=-2, ABORT=-3, WARNING=-4, MAX_HOLD=80, MAX_RADIUS=24;
    static float radius(float ticks) {
        return RADIUS+(MAX_RADIUS-RADIUS)*Math.max(0,Math.min(1,(ticks-20)/60f));
    }
    static int lead(int held) { return Math.max(5,25-held); }
    private record Hold(ServerWorld world, Vec3d center, int start, boolean scene, int expires) {}
    private static final Map<ServerPlayerEntity,Hold> holds=new IdentityHashMap<>();
    private static final Identifier SOUND_ID = Identifier.of("haki","strike");
    static final SoundEvent STRIKE = SoundEvent.of(SOUND_ID);
    private static final Map<UUID,Wave> pending = new HashMap<>();
    private static final Map<UUID,Integer> cooldown = new HashMap<>();
    private static final Map<MobEntity,Integer> frozen = new IdentityHashMap<>();
    private static final class Wave {
        final ServerPlayerEntity player;
        final ServerWorld world;
        final Vec3d center;
        final float attack, radius;
        final net.minecraft.item.ItemStack sword;
        int due, hits;
        Vec3d lastContact;
        int lastTarget;
        final Map<MobEntity,Integer> lastDamage = new IdentityHashMap<>();
        LinkedHashSet<MobEntity> targets;
        Wave(ServerPlayerEntity player,ServerWorld world,Vec3d center,int due,float attack,float radius) {
            this.radius=radius;
            this.attack=attack;
            this.sword=player.getMainHandStack().copy();
            this.player=player; this.world=world; this.center=center; this.due=due;
        }
    }

    record Cast(boolean scene,int action) implements CustomPayload {
        static final Id<Cast> ID = new Id<>(Identifier.of("haki","conquer_hold"));
        public Id<Cast> getId() { return ID; }
    }
    // Nonnegative id: target carries a charging/cancel flag or server-measured hold ticks.
    // Complemented caster id: target carries the mob id or the pre-strike warning flag.
    record Cue(int id, int target, double x, double y, double z) implements CustomPayload {
        static final Id<Cue> ID = new Id<>(Identifier.of("haki","domain_v3"));
        static final PacketCodec<RegistryByteBuf,Cue> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, Cue::id, PacketCodecs.VAR_INT, Cue::target,
                PacketCodecs.DOUBLE, Cue::x,
                PacketCodecs.DOUBLE, Cue::y, PacketCodecs.DOUBLE, Cue::z, Cue::new);
        public Id<Cue> getId() { return ID; }
    }

    static void init() {
        Registry.register(Registries.SOUND_EVENT,SOUND_ID,STRIKE);
        PayloadTypeRegistry.playC2S().register(Cast.ID,PacketCodec.tuple(PacketCodecs.BOOL,Cast::scene,PacketCodecs.VAR_INT,Cast::action,Cast::new));
        PayloadTypeRegistry.playS2C().register(Cue.ID,Cue.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Cast.ID,(packet,ctx) ->
                ctx.server().execute(() -> input(ctx.player(),packet.scene(),packet.action())));
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server) -> { holds.remove(handler.player); locked.remove(handler.player); });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int tick = server.getTicks();
            if (!holds.isEmpty()) for (var player : new ArrayList<>(holds.keySet())) {
                Hold h=holds.get(player);
                if (tick>=h.expires || !valid(player,h)) cancel(player,h);
            }
            locked.entrySet().removeIf(e -> release(e.getKey(),e.getValue(),tick));
            frozen.entrySet().removeIf(e -> e.getKey().isRemoved() || tick >= e.getValue());
            cooldown.values().removeIf(end -> tick >= end);
            pending.values().removeIf(w -> {
                if (!w.player.isAlive() || w.player.isRemoved() || w.player.isSpectator() || w.player.getWorld()!=w.world) return true;
                if (tick==w.due-4) warn(w);
                if (tick < w.due) return false;
                return strike(w,tick);
            });
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            holds.clear(); locked.clear(); pending.clear(); cooldown.clear(); frozen.clear();
        });
    }

    public static boolean stunned(MobEntity mob) {
        if (mob.getWorld().isClient()) return false;
        if (frozen.containsKey(mob)) return true;
        // Membership is the hold: cancellation or unloading a wave releases all queued mobs.
        for (Wave w : pending.values())
            if (w.targets!=null && w.targets.contains(mob)) return true;
        return false;
    }

    static int remaining(ServerPlayerEntity p) {
        return Math.max(0,cooldown.getOrDefault(p.getUuid(),0)-p.getServer().getTicks());
    }

    private static boolean valid(ServerPlayerEntity p, Hold h) {
        return p.isAlive() && !p.isRemoved() && !p.isSpectator() && p.getWorld()==h.world
                && p.squaredDistanceTo(h.center)<9 && p.getMainHandStack().isIn(ItemTags.SWORDS)
                && !p.hasVehicle() && !p.isSleeping() && !p.isSwimming();
    }

    private static void cancel(ServerPlayerEntity p,Hold h) {
        holds.remove(p);
        locked.remove(p);
        Vec3d c=h.center;
        send(h.world,c,new Cue(p.getId(),ABORT,c.x,c.y,c.z));
    }

    // The server owns hold duration, targeting and cost. No target is frozen while charging.
    static boolean busy(ServerPlayerEntity p){
        return locked(p) || holds.containsKey(p) || pending.containsKey(p.getUuid());
    }
    private static void input(ServerPlayerEntity p,boolean scene,int action) {
        int tick=p.getServer().getTicks();
        Hold h=holds.get(p);
        boolean training=KnotItem.training(p);
        if (action==START) {
            if (Skyfall.busy(p) || h!=null || locked(p) || pending.containsKey(p.getUuid()) || !p.isAlive() || p.isSpectator()) return;
            var world=(ServerWorld)p.getWorld();
            Vec3d c=p.getPos();
            h=new Hold(world,c,tick,scene,tick+100);
            if (!valid(p,h) || !p.isOnGround() || p.isSneaking()) {
                p.sendMessage(Text.translatable("haki.sword"),true);
                return;
            }
            if (!training && (remaining(p)>0 || Willpower.get(p)!=Haki.MAX)) {
                p.sendMessage(Text.translatable(remaining(p)>0 ? "haki.wait" :
                        Willpower.unlocked(p) ? "haki.empty" : "haki.locked"),true);
                return;
            }
            holds.put(p,h);
            locked.put(p,new Anchor(world,c,Integer.MAX_VALUE));
            send(world,c,new Cue(p.getId(),CHARGING,c.x,c.y,c.z));
            world.playSound(null,c.x,c.y,c.z,SoundEvents.ENTITY_WARDEN_SONIC_CHARGE,
                    SoundCategory.PLAYERS,0.75f,1.36f);
            return;
        }
        if (h==null) return;
        if (action==CANCEL || !valid(p,h)) { cancel(p,h); return; }
        if (action==KEEP) {
            holds.put(p,new Hold(h.world,h.center,h.start,h.scene,tick+100));
            return;
        }
        if (action!=FIRE) return;
        if (!training) {
            if (remaining(p)>0 || !Willpower.spend(p)) { cancel(p,h); return; }
            cooldown.put(p.getUuid(),tick+KnotItem.DURATION);
            Willpower.sync(p,false);
        }
        holds.remove(p);
        int held=Math.min(MAX_HOLD,tick-h.start), delay=lead(held);
        Vec3d c=h.center;
        if (h.scene) locked.put(p,new Anchor(h.world,c,tick+delay+ROOM_TICKS-RELEASE));
        else locked.remove(p);
        double attack=p.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GENERIC_ATTACK_DAMAGE);
        pending.put(p.getUuid(),new Wave(p,h.world,c,tick+delay,(float)attack,radius(held)));
        send(h.world,c,new Cue(p.getId(),held,c.x,c.y,c.z));
    }

    private static void send(ServerWorld world,Vec3d center,Cue cue) {
        for (var viewer : PlayerLookup.around(world,center,72))
            if (ServerPlayNetworking.canSend(viewer,Cue.ID)) ServerPlayNetworking.send(viewer,cue);
    }

    static int interval(int index) {
        return switch (index) { case 0 -> 10; case 1 -> 8; case 2 -> 7; case 3 -> 6; default -> 1; };
    }

    static float pitch(int index) {
        return Math.min(1.60f,0.76f*(float)Math.pow(2,Math.min(index,10)*0.125));
    }

    private static float strikeDamage(Wave w,MobEntity target) {
        // A fully cooled Java crit multiplies the attack attribute before enchantment bonuses.
        var melee=w.world.getDamageSources().playerAttack(w.player);
        float bonus=net.minecraft.enchantment.EnchantmentHelper.getDamage(
                w.world,w.sword,target,melee,w.attack)-w.attack;
        float critical=w.attack*1.5f+bonus;
        return Math.max(0,critical*1.5f);
    }

    // Compare with the surface at the mob, not the caster's Y. Trees and slopes
    // should not shield a surface target. A solid ceiling above its head should.
    private static boolean exposed(Wave wave,MobEntity mob) {
        if (!mob.isAlive() || mob.isRemoved() || mob.getWorld()!=wave.world ||
                mob.squaredDistanceTo(wave.center)>wave.radius*wave.radius) return false;
        int top=wave.world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,
                mob.getBlockX(),mob.getBlockZ());
        return top<=mob.getBoundingBox().maxY;
    }

    private static void select(Wave w) {
        Vec3d c = w.center;
        var world = w.world;
        if (w.targets == null) {
            var mobs = new ArrayList<>(world.getEntitiesByClass(MobEntity.class,new Box(c,c).expand(w.radius+1),
                    m -> exposed(w,m)));
            mobs.sort(Comparator.comparingDouble(MobEntity::getHealth).reversed()
                    .thenComparingDouble(m -> m.squaredDistanceTo(c)).thenComparingInt(MobEntity::getId));
            w.targets = new LinkedHashSet<>(mobs);
            for (var target : mobs) {
                target.getNavigation().stop();
                target.setVelocity(Vec3d.ZERO);
            }
            if (mobs.isEmpty()) world.playSound(null,c.x,c.y,c.z,STRIKE,SoundCategory.PLAYERS,0.8f,0.76f);
        }
    }

    private static void warn(Wave w) {
        select(w);
        for (var m:w.targets) {
            if (!exposed(w,m)) continue;
            send(w.world,w.center,new Cue(~w.player.getId(),WARNING,m.getX(),m.getY(),m.getZ()));
            break;
        }
    }

    private static boolean strike(Wave w,int tick) {
        select(w);
        Vec3d c=w.center;
        var world=w.world;
        MobEntity mob=null;
        while (!w.targets.isEmpty()) {
            var candidate=w.targets.removeFirst();
            if (!exposed(w,candidate)) continue;
            mob=candidate;
            w.targets.add(mob); // rotate to the tail, preserving the initial health order
            w.lastContact=mob.getPos();
            w.lastTarget=mob.getId();
            break;
        }
        // No cast targets at all: don't manufacture shots. If the final mob died,
        // finish the four beats visually at its last position, without extra damage.
        if (w.lastContact==null) return true;
        double x=w.lastContact.x, floor=w.lastContact.y, z=w.lastContact.z;
        double y=mob==null ? floor+0.6 : mob.getBodyY(0.55);
        send(world,c,new Cue(~w.player.getId(),w.lastTarget,x,floor,z));
        var ground=world.getBlockState(BlockPos.ofFloored(x,floor-0.08,z));
        if (!ground.isAir() && ground.getFluidState().isEmpty()) {
            world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK,ground),
                    x,floor+0.12,z,22,0.46,0.09,0.46,0.18);
        }
        if (mob!=null) {
            frozen.merge(mob,tick+STUN,Math::max);
            mob.getNavigation().stop();
            mob.setVelocity(Vec3d.ZERO);
            mob.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS,100,0,false,false,true));
            // Short gaps can fall inside the previous hit's vanilla damage cooldown.
            // Only relax a cooldown matching this wave's own last successful hit.
            int old=mob.timeUntilRegen;
            Integer previous=w.lastDamage.get(mob);
            boolean repeat=previous!=null && old>10 && old==20-(tick-previous);
            if (repeat) mob.timeUntilRegen=10;
            if (mob.damage(world.getDamageSources().indirectMagic(w.player,w.player),strikeDamage(w,mob)))
                w.lastDamage.put(mob,tick);
            else if (repeat) mob.timeUntilRegen=old;
        }
        float level=w.hits==0 ? 1.55f : w.hits<3 ? 1.12f : 0.80f;
        world.playSound(w.player,x,y,z,STRIKE,SoundCategory.PLAYERS,level,pitch(w.hits));
        world.spawnParticles(ParticleTypes.CRIT,x,y,z,10,0.24,0.3,0.24,0.28);
        w.due=tick+interval(w.hits++);
        return w.hits>=SHOTS;
    }
}
