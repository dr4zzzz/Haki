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
    private static final Identifier SOUND_ID = Identifier.of("haki","strike");
    static final SoundEvent STRIKE = SoundEvent.of(SOUND_ID);
    private static final Map<UUID,Wave> pending = new HashMap<>();
    private static final Map<UUID,Integer> cooldown = new HashMap<>();
    private static final Map<MobEntity,Integer> frozen = new IdentityHashMap<>();
    private static final class Wave {
        final ServerPlayerEntity player;
        final ServerWorld world;
        final Vec3d center;
        final float attack;
        final net.minecraft.item.ItemStack sword;
        int due, hits;
        Vec3d lastContact;
        int lastTarget;
        final Map<MobEntity,Integer> lastDamage = new IdentityHashMap<>();
        LinkedHashSet<MobEntity> targets;
        Wave(ServerPlayerEntity player,ServerWorld world,Vec3d center,int due,float attack) {
            this.attack=attack;
            this.sword=player.getMainHandStack().copy();
            this.player=player; this.world=world; this.center=center; this.due=due;
        }
    }

    record Cast(boolean scene) implements CustomPayload {
        static final Id<Cast> ID = new Id<>(Identifier.of("haki","conquer"));
        public Id<Cast> getId() { return ID; }
    }
    // An entity id identifies the kneeling player. Negative ids mark lightning contacts.
    record Cue(int id, int target, double x, double y, double z) implements CustomPayload {
        static final Id<Cue> ID = new Id<>(Identifier.of("haki","domain_v2"));
        static final PacketCodec<RegistryByteBuf,Cue> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, Cue::id, PacketCodecs.VAR_INT, Cue::target,
                PacketCodecs.DOUBLE, Cue::x,
                PacketCodecs.DOUBLE, Cue::y, PacketCodecs.DOUBLE, Cue::z, Cue::new);
        public Id<Cue> getId() { return ID; }
    }

    static void init() {
        Registry.register(Registries.SOUND_EVENT,SOUND_ID,STRIKE);
        PayloadTypeRegistry.playC2S().register(Cast.ID,PacketCodec.tuple(PacketCodecs.BOOL,Cast::scene,Cast::new));
        PayloadTypeRegistry.playS2C().register(Cue.ID,Cue.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Cast.ID,(packet,ctx) ->
                ctx.server().execute(() -> cast(ctx.player(),packet.scene())));
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server) -> locked.remove(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int tick = server.getTicks();
            locked.entrySet().removeIf(e -> release(e.getKey(),e.getValue(),tick));
            frozen.entrySet().removeIf(e -> e.getKey().isRemoved() || tick >= e.getValue());
            cooldown.values().removeIf(end -> tick >= end);
            pending.values().removeIf(w -> {
                if (!w.player.isAlive() || w.player.isRemoved() || w.player.isSpectator() || w.player.getWorld()!=w.world) return true;
                if (tick < w.due) return false;
                return strike(w,tick);
            });
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            locked.clear(); pending.clear(); cooldown.clear(); frozen.clear();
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

    private static void cast(ServerPlayerEntity p,boolean scene) {
        if (locked(p) || pending.containsKey(p.getUuid())) return;
        if (!p.isAlive() || p.isSpectator()) return;
        if (!p.getMainHandStack().isIn(ItemTags.SWORDS) || !p.isOnGround() || p.hasVehicle()
                || p.isSneaking() || p.isSleeping() || p.isSwimming()) {
            p.sendMessage(Text.translatable("haki.sword"),true);
            return;
        }
        int tick = p.getServer().getTicks();
        boolean training=KnotItem.training(p);
        if (!training) {
            if (cooldown.containsKey(p.getUuid())) {
                p.sendMessage(Text.translatable("haki.wait"),true);
                return;
            }
            if (!Willpower.spend(p)) return;
            cooldown.put(p.getUuid(),tick+KnotItem.DURATION);
            Willpower.sync(p,false);
        }
        var world = (ServerWorld)p.getWorld();
        Vec3d c = p.getPos();
        if (scene) {
            p.setVelocity(Vec3d.ZERO);
            p.setSprinting(false);
            locked.put(p,new Anchor(world,c,tick+ROOM_TICKS));
        }
        // Snapshot at cast, so changing equipment mid-animation cannot alter a strike.
        double attack=p.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GENERIC_ATTACK_DAMAGE);
        pending.put(p.getUuid(),new Wave(p,world,c,tick+RELEASE,(float)attack));
        send(world,c,new Cue(p.getId(),-1,c.x,c.y,c.z));
        world.playSound(null,c.x,c.y,c.z,SoundEvents.ENTITY_WARDEN_SONIC_CHARGE,
                SoundCategory.PLAYERS,0.75f,1.36f);
    }

    private static void send(ServerWorld world,Vec3d center,Cue cue) {
        for (var viewer : PlayerLookup.around(world,center,48))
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

    private static boolean strike(Wave w,int tick) {
        Vec3d c = w.center;
        var world = w.world;
        if (w.targets == null) {
            var mobs = new ArrayList<>(world.getEntitiesByClass(MobEntity.class,new Box(c,c).expand(RADIUS+1),
                    m -> m.isAlive() && m.squaredDistanceTo(c) <= RADIUS*RADIUS));
            mobs.sort(Comparator.comparingDouble(MobEntity::getHealth).reversed()
                    .thenComparingDouble(m -> m.squaredDistanceTo(c)).thenComparingInt(MobEntity::getId));
            w.targets = new LinkedHashSet<>(mobs);
            for (var target : mobs) {
                target.getNavigation().stop();
                target.setVelocity(Vec3d.ZERO);
            }
            if (mobs.isEmpty()) world.playSound(null,c.x,c.y,c.z,STRIKE,SoundCategory.PLAYERS,0.8f,0.76f);
        }
        MobEntity mob=null;
        while (!w.targets.isEmpty()) {
            var candidate=w.targets.removeFirst();
            if (!candidate.isAlive() || candidate.isRemoved() || candidate.getWorld()!=world
                    || candidate.squaredDistanceTo(c)>RADIUS*RADIUS) continue;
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
        world.playSound(null,x,y,z,STRIKE,SoundCategory.PLAYERS,level,pitch(w.hits));
        world.spawnParticles(ParticleTypes.CRIT,x,y,z,10,0.24,0.3,0.24,0.28);
        w.due=tick+interval(w.hits++);
        return w.hits>=SHOTS;
    }
}
