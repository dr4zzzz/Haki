package io.github.dr4zzzz.haki;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

final class Willpower {
    // Missing means locked. Zero is an awakened player with an empty meter.
    private static final AttachmentType<Integer> METER=AttachmentRegistry.create(
            Identifier.of("haki","awakened"),b -> b.persistent(Codec.intRange(0,Haki.MAX)).copyOnDeath());

    // Store ticks so rapidly toggling never grants a free second.
    static final int UNIT=20, CAP=Haki.MAX*UNIT;
    private static final AttachmentType<Integer> ARM=AttachmentRegistry.create(
            Identifier.of("haki","armament_ticks"),b -> b.persistent(Codec.intRange(0,CAP)).copyOnDeath());

    static int arm(ServerPlayerEntity p) {
        if (!unlocked(p)) return 0;
        // On first use of an older save, split from the previous meter exactly once.
        if (p.getAttached(ARM)==null) setArm(p,get(p)*UNIT);
        return p.getAttachedOrElse(ARM,0);
    }
    static void setArm(ServerPlayerEntity p,int ticks) {
        p.setAttached(ARM,Math.max(0,Math.min(CAP,ticks)));
    }
    record State(int charge,int armTicks,int recovery,boolean awaken) implements CustomPayload {
        static final Id<State> ID=new Id<>(Identifier.of("haki","meter_v2"));
        public Id<State> getId() { return ID; }
    }
    static void init() {
        PayloadTypeRegistry.playS2C().register(State.ID,PacketCodec.tuple(
                PacketCodecs.VAR_INT,State::charge,PacketCodecs.VAR_INT,State::armTicks,
                PacketCodecs.VAR_INT,State::recovery,
                PacketCodecs.BOOL,State::awaken,State::new));
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server) -> sync(handler.player,false));
        ServerPlayerEvents.AFTER_RESPAWN.register((old,p,alive) -> sync(p,false));
    }
    static int get(ServerPlayerEntity p) { return p.getAttachedOrElse(METER,-1); }
    static boolean unlocked(ServerPlayerEntity p) { return get(p)>=0; }
    static void set(ServerPlayerEntity p,int amount) { p.setAttached(METER,amount); }
    static boolean spend(ServerPlayerEntity p) {
        int value=get(p);
        if (value!=Haki.MAX) {
            p.sendMessage(Text.translatable(value<0 ? "haki.locked" : "haki.empty"),true);
            return false;
        }
        arm(p);
        set(p,0);
        return true;
    }
    static void sync(ServerPlayerEntity p,boolean awaken) {
        if (ServerPlayNetworking.canSend(p,State.ID))
            ServerPlayNetworking.send(p,new State(get(p),arm(p),Conqueror.remaining(p),awaken));
    }
}
