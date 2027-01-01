package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.entity.effect.*;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

final class Armament {
    private static final Map<ServerPlayerEntity,Session> sessions=new IdentityHashMap<>();
    private static final Map<UUID,Integer> toggled=new HashMap<>();
    static boolean ready(ServerPlayerEntity p) {
        int tick=p.getServer().getTicks();
        Integer last=toggled.get(p.getUuid());
        if (last!=null && tick-last<Balance.ARM_TOGGLE) return false;
        toggled.put(p.getUuid(),tick);
        return true;
    }
    private static final class Session {
        int age;
        final boolean practice;
        final Map<RegistryEntry<StatusEffect>,StatusEffectInstance> owned=new HashMap<>();
        Session(boolean practice) { this.practice=practice; }

        void apply(ServerPlayerEntity p,RegistryEntry<StatusEffect> type) {
            var current=p.getStatusEffect(type);
            if (current!=null && (current!=owned.get(type) || current.getAmplifier()!=0
                    || current.isInfinite() || current.getDuration()>10)) return;
            // Use a short renewable lease. Never replace a pre-existing potion.
            p.addStatusEffect(new StatusEffectInstance(type,40,0,false,false,true));
            owned.put(type,p.getStatusEffect(type));
        }
        void refresh(ServerPlayerEntity p) {
            apply(p,StatusEffects.STRENGTH);
            apply(p,StatusEffects.RESISTANCE);
        }
        void release(ServerPlayerEntity p) {
            owned.forEach((type,effect) -> {
                if (effect!=null && p.getStatusEffect(type)==effect && effect.getAmplifier()==0
                        && !effect.isInfinite() && effect.getDuration()<=40)
                    p.removeStatusEffect(type);
            });
        }
    }

    record State(int entityId, int agePlusOne) implements CustomPayload {
        static final Id<State> ID = new Id<>(Identifier.of("haki", "coating_v2"));
        static final PacketCodec<RegistryByteBuf, State> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, State::entityId, PacketCodecs.VAR_INT, State::agePlusOne, State::new);
        public Id<State> getId() { return ID; }
    }

    record Activate() implements CustomPayload {
        static final Id<Activate> ID = new Id<>(Identifier.of("haki", "activate"));
        public Id<Activate> getId() { return ID; }
    }

    static void init() {
        PayloadTypeRegistry.playC2S().register(Activate.ID, PacketCodec.unit(new Activate()));
        ServerPlayNetworking.registerGlobalReceiver(Activate.ID, (payload, ctx) ->
            ctx.server().execute(() -> KnotItem.activate(ctx.player())));
        SwordImpact.init();
        PayloadTypeRegistry.playS2C().register(State.ID, State.CODEC);
        EntityTrackingEvents.START_TRACKING.register((entity,viewer) -> {
            if (entity instanceof ServerPlayerEntity user) {
                var session=sessions.get(user);
                if (session!=null) send(viewer,user,session.age+1);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server) -> {
            var session=sessions.remove(handler.player);
            if (session!=null) session.release(handler.player);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { sessions.clear(); toggled.clear(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var iter=sessions.entrySet().iterator();
            while (iter.hasNext()) {
                var entry=iter.next();
                var p=entry.getKey();
                var session=entry.getValue();
                boolean valid=p.isAlive() && !p.isRemoved() && !p.isSpectator();
                if (valid && session.practice) valid=KnotItem.training(p);
                if (valid && !session.practice) {
                    int left=Willpower.arm(p)-1;
                    Willpower.setArm(p,left);
                    valid=left>0;
                    if (valid && left%Willpower.UNIT==0) Willpower.sync(p,false);
                }
                if (!valid) {
                    iter.remove();
                    finish(p,session);
                } else {
                    session.age++;
                    session.refresh(p);
                }
            }
        });
    }

    static boolean active(ServerPlayerEntity p) { return sessions.containsKey(p); }

    static void start(ServerPlayerEntity p) {
        var session=new Session(KnotItem.training(p));
        sessions.put(p,session);
        session.refresh(p);
        broadcast(p,1);
        Willpower.sync(p,false);
    }
    static void stop(ServerPlayerEntity p) {
        var session=sessions.remove(p);
        if (session!=null) finish(p,session);
    }
    private static void finish(ServerPlayerEntity p,Session session) {
        session.release(p);
        if (!p.isRemoved()) {
            broadcast(p,0);
            Willpower.sync(p,false);
        }
    }

    private static void broadcast(ServerPlayerEntity user, int ticks) {
        send(user, user, ticks);
        for (var viewer : PlayerLookup.tracking(user)) send(viewer, user, ticks);
    }

    private static void send(ServerPlayerEntity viewer, ServerPlayerEntity user, int ticks) {
        if (ServerPlayNetworking.canSend(viewer, State.ID))
            ServerPlayNetworking.send(viewer, new State(user.getId(), ticks));
    }
}
