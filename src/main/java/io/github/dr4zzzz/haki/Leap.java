package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.particle.*;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;

final class Leap {
    static final int MAX=40, START=1, RELEASE=2, CANCEL=0;
    record Input(int action) implements CustomPayload {
        static final Id<Input> ID=new Id<>(Identifier.of("haki","leap"));
        public Id<Input> getId(){return ID;}
    }
    // Positive strength launches, negative lands, zero cancels, MAX+1 starts the windup.
    record Cue(int id,int power,double x,double y,double z) implements CustomPayload {
        static final Id<Cue> ID=new Id<>(Identifier.of("haki","leap_fx"));
        public Id<Cue> getId(){return ID;}
    }
    private record Charge(ServerWorld world,int tick,Vec3d origin) {}
    private static final class Flight {
        final ServerWorld world;
        final int start, power;
        final double y;
        boolean airborne;
        Flight(ServerPlayerEntity p,int tick,int strength) {
            world=(ServerWorld)p.getWorld(); start=tick; power=strength; y=p.getY();
        }
    }
    private static final Map<ServerPlayerEntity,Charge> charging=new IdentityHashMap<>();
    private static final Map<ServerPlayerEntity,Flight> flights=new IdentityHashMap<>();
    private static final Map<ServerPlayerEntity,Integer> ready=new IdentityHashMap<>();

    static void init() {
        PayloadTypeRegistry.playC2S().register(Input.ID,PacketCodec.tuple(PacketCodecs.VAR_INT,Input::action,Input::new));
        PayloadTypeRegistry.playS2C().register(Cue.ID,PacketCodec.tuple(PacketCodecs.VAR_INT,Cue::id,
                PacketCodecs.VAR_INT,Cue::power,PacketCodecs.DOUBLE,Cue::x,PacketCodecs.DOUBLE,Cue::y,
                PacketCodecs.DOUBLE,Cue::z,Cue::new));
        ServerPlayNetworking.registerGlobalReceiver(Input.ID,(packet,ctx) ->
                ctx.server().execute(() -> input(ctx.player(),packet.action())));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int tick=server.getTicks();
            ready.values().removeIf(t -> tick>=t);
            charging.entrySet().removeIf(entry -> {
                var p=entry.getKey(); var c=entry.getValue();
                if (valid(p,c) && tick-c.tick<600) return false;
                if (!p.isRemoved()) cue(p,0);
                return true;
            });
            flights.entrySet().removeIf(entry -> {
                var p=entry.getKey(); var f=entry.getValue();
                if (invalid(p) || p.getWorld()!=f.world || tick-f.start>100 || p.isTouchingWater()
                        || p.isInLava() || p.isFallFlying()) return true;
                if (!p.isOnGround()) {
                    f.airborne=true;
                    // Discount the leap's own descent, not a cliff below the launch point.
                    p.fallDistance=Math.min(p.fallDistance,(float)Math.max(0,f.y-p.getY()));
                    return false;
                }
                if (!f.airborne) return tick-f.start>15;
                burst(p,-f.power);
                return true;
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server) -> {
            charging.remove(handler.player); flights.remove(handler.player); ready.remove(handler.player);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            charging.clear(); flights.clear(); ready.clear();
        });
    }

    private static boolean invalid(ServerPlayerEntity p) {
        return !p.isAlive() || p.isRemoved() || p.isSpectator() || p.hasVehicle() || p.isSleeping()
                || p.getAbilities().flying || Conqueror.locked(p);
    }
    private static boolean valid(ServerPlayerEntity p,Charge c) {
        return !invalid(p) && p.isOnGround() && !p.isTouchingWater() && !p.isInLava()
                && c.world==p.getWorld() && p.squaredDistanceTo(c.origin)<2.25;
    }
    private static void input(ServerPlayerEntity p,int action) {
        int tick=p.getServer().getTicks();
        if (action==START) {
            if (charging.containsKey(p)) return;
            Charge c=new Charge((ServerWorld)p.getWorld(),tick,p.getPos());
            if (!valid(p,c) || flights.containsKey(p) || ready.containsKey(p)) {
                if (ServerPlayNetworking.canSend(p,Cue.ID))
                    ServerPlayNetworking.send(p,new Cue(p.getId(),0,p.getX(),p.getY(),p.getZ()));
                return;
            }
            charging.put(p,c);
            p.setSprinting(false);
            cue(p,MAX+1);
            return;
        }
        Charge c=charging.remove(p);
        if (c==null) return;
        if (action!=RELEASE || !valid(p,c)) { cue(p,0); return; }
        int power=MathHelper.clamp(tick-c.tick,1,MAX);
        double q=power/(double)MAX;
        Vec3d aim=Vec3d.fromPolar(0,p.getYaw());
        var border=c.world.getWorldBorder();
        double speed=0.55+2.75*q;
        // Conservatively reserve the entire drag tail at 0.91 horizontal retention.
        double dx=aim.x>0 ? border.getBoundEast()-p.getX() : p.getX()-border.getBoundWest();
        double dz=aim.z>0 ? border.getBoundSouth()-p.getZ() : p.getZ()-border.getBoundNorth();
        if (Math.abs(aim.x)>0.0001) speed=Math.min(speed,0.085*(dx-1)/Math.abs(aim.x));
        if (Math.abs(aim.z)>0.0001) speed=Math.min(speed,0.085*(dz-1)/Math.abs(aim.z));
        speed=Math.max(0,speed);
        double up=0.52+1.06*q;
        p.setVelocity(aim.x*speed,up,aim.z*speed);
        p.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(p));
        flights.put(p,new Flight(p,tick,power));
        ready.put(p,tick+14);
        burst(p,power);
    }
    private static void cue(ServerPlayerEntity p,int power) {
        var packet=new Cue(p.getId(),power,p.getX(),p.getY(),p.getZ());
        for (var viewer:PlayerLookup.around((ServerWorld)p.getWorld(),p.getPos(),56))
            if (ServerPlayNetworking.canSend(viewer,Cue.ID)) ServerPlayNetworking.send(viewer,packet);
    }
    private static void burst(ServerPlayerEntity p,int power) {
        cue(p,power);
        var world=(ServerWorld)p.getWorld();
        var pos=p.getPos();
        float q=Math.abs(power)/(float)MAX;
        var state=world.getBlockState(BlockPos.ofFloored(pos.add(0,-0.08,0)));
        if (!state.isAir()) world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK,state),
                pos.x,pos.y+0.12,pos.z,10+(int)(26*q),0.44,0.08,0.44,0.15);
        world.playSound(null,pos.x,pos.y,pos.z,power>0 ? SoundEvents.ENTITY_ENDER_DRAGON_FLAP :
                SoundEvents.ENTITY_GENERIC_EXPLODE.value(),SoundCategory.PLAYERS,0.45f+q*0.55f,power>0 ? 1.25f : 0.8f);
        world.playSound(null,pos.x,pos.y,pos.z,Conqueror.STRIKE,SoundCategory.PLAYERS,0.25f+q*0.24f,
                power>0 ? 1.56f : 0.7f);
    }
}
