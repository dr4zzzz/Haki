package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

final class Armament {
    private static final Map<ServerPlayerEntity, Integer> ends = new HashMap<>();

    record State(int entityId, int remaining) implements CustomPayload {
        static final Id<State> ID = new Id<>(Identifier.of("haki", "coating"));
        static final PacketCodec<RegistryByteBuf, State> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, State::entityId, PacketCodecs.VAR_INT, State::remaining, State::new);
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
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (entity instanceof ServerPlayerEntity user && ends.containsKey(user))
                send(viewer, user, Math.max(0, ends.get(user) - user.getServer().getTicks()));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ends.remove(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ends.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> ends.entrySet().removeIf(entry -> {
            var user = entry.getKey();
            int left = entry.getValue() - server.getTicks();
            if (left <= 0 || !user.isAlive() || user.isRemoved()
                    || !user.hasStatusEffect(StatusEffects.STRENGTH)
                    || !user.hasStatusEffect(StatusEffects.RESISTANCE)) {
                broadcast(user, 0);
                return true;
            }
            return false;
        }));
    }

    static boolean active(ServerPlayerEntity user) { return ends.containsKey(user); }

    static void start(ServerPlayerEntity user, int duration) {
        ends.put(user, user.getServer().getTicks() + duration);
        broadcast(user, duration);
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
