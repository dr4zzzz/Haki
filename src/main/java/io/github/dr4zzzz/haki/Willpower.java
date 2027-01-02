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

    static final int CAP=Balance.ARM_CAP;
    private static final AttachmentType<Integer> ARM=AttachmentRegistry.create(
            Identifier.of("haki","armament_ticks"),b -> b.persistent(Codec.INT).copyOnDeath());
    // Absent on players who awakened before alpha.69. They keep Conqueror's.
    private static final AttachmentType<Boolean> KING=AttachmentRegistry.create(
            Identifier.of("haki","conqueror"),b -> b.persistent(Codec.BOOL).copyOnDeath());

    // Advanced Armament. Trial grants it after all four steps. Only the first step exists so far.
    private static final AttachmentType<Boolean> ADVANCED=AttachmentRegistry.create(
            Identifier.of("haki","advanced_armament"),b -> b.persistent(Codec.BOOL).copyOnDeath());
    static boolean advanced(ServerPlayerEntity p) {
        return KnotItem.training(p) || mastered(p);
    }
    /** Really earned, whatever is carried. Decides between the black and the red look. */
    static boolean mastered(ServerPlayerEntity p) {
        return unlocked(p) && Boolean.TRUE.equals(p.getAttached(ADVANCED));
    }
    static void setAdvanced(ServerPlayerEntity p,boolean on) {
        p.setAttached(ADVANCED,on);
        sync(p,false);
        Armament.refresh(p);
    }

    static boolean king(ServerPlayerEntity p) {
        return unlocked(p) && !Boolean.FALSE.equals(p.getAttached(KING));
    }
    /** The knot: Armament and the mace. Conqueror's waits for a boss, unless one is already beaten. */
    static void awaken(ServerPlayerEntity p) {
        if (p.getAttached(KING)==null) p.setAttached(KING,false);
        set(p,0);
        if (king(p)) set(p,Haki.MAX);
        setArm(p,CAP);
    }
    static void crown(ServerPlayerEntity p) {
        if (king(p) || Boolean.TRUE.equals(p.getAttached(KING))) return;
        p.setAttached(KING,true);
        p.sendMessage(Text.translatable(unlocked(p) ? "haki.king_awake" : "haki.king_waiting"),false);
        p.playSoundToPlayer(net.minecraft.sound.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                net.minecraft.sound.SoundCategory.PLAYERS,.7f,.9f);
        sync(p,false);
    }

    static int arm(ServerPlayerEntity p) {
        if (!unlocked(p)) return 0;
        // On first use of an older save, split from the previous meter exactly once.
        if (p.getAttached(ARM)==null) setArm(p,get(p)*CAP/Haki.MAX);
        return Math.max(0,Math.min(CAP,p.getAttachedOrElse(ARM,0)));
    }
    static void setArm(ServerPlayerEntity p,int ticks) {
        p.setAttached(ARM,Math.max(0,Math.min(CAP,ticks)));
    }
    record State(int charge,int armTicks,int recovery,boolean awaken,boolean king,boolean advanced) implements CustomPayload {
        static final Id<State> ID=new Id<>(Identifier.of("haki","meter_v4"));
        public Id<State> getId() { return ID; }
    }
    static void init() {
        PayloadTypeRegistry.playS2C().register(State.ID,PacketCodec.tuple(
                PacketCodecs.VAR_INT,State::charge,PacketCodecs.VAR_INT,State::armTicks,
                PacketCodecs.VAR_INT,State::recovery,
                PacketCodecs.BOOL,State::awaken,PacketCodecs.BOOL,State::king,PacketCodecs.BOOL,State::advanced,State::new));
        // Operators only: toggles Advanced Armament on yourself, to test the real costs.
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher,access,env) ->
                dispatcher.register(net.minecraft.server.command.CommandManager.literal("haki")
                        .requires(s -> s.hasPermissionLevel(2))
                        .then(net.minecraft.server.command.CommandManager.literal("advanced").executes(c -> {
                            var p=c.getSource().getPlayerOrThrow();
                            if (!unlocked(p)) {
                                p.sendMessage(Text.translatable("haki.locked"),false);
                                return 0;
                            }
                            boolean on=!Boolean.TRUE.equals(p.getAttached(ADVANCED));
                            setAdvanced(p,on);
                            p.sendMessage(Text.translatable(on ? "haki.advanced_on" : "haki.advanced_off"),false);
                            return 1;
                        }))
                        // Operators only: forget the steps and Advanced Armament, so everything can be earned again.
                        .then(net.minecraft.server.command.CommandManager.literal("reset").executes(c -> {
                            var p=c.getSource().getPlayerOrThrow();
                            Trial.reset(p);
                            p.sendMessage(Text.translatable("haki.reset"),false);
                            return 1;
                        }))
                        // Operators only: a full Armament meter at once. Awakens Haki first if need be.
                        .then(net.minecraft.server.command.CommandManager.literal("full").executes(c -> {
                            var p=c.getSource().getPlayerOrThrow();
                            if (!unlocked(p)) awaken(p);
                            setArm(p,CAP);
                            sync(p,false);
                            p.sendMessage(Text.translatable("haki.filled"),false);
                            return 1;
                        }))
                        // Operators only: really completes the next of the four steps. The fourth unlocks Advanced Armament.
                        .then(net.minecraft.server.command.CommandManager.literal("step").executes(c -> {
                            var p=c.getSource().getPlayerOrThrow();
                            if (!unlocked(p)) awaken(p);
                            boolean done=Trial.advance(p);
                            p.sendMessage(done ? Text.translatable("haki.step",Integer.bitCount(Trial.steps(p))) : Text.translatable("haki.steps_done"),false);
                            return done ? 1 : 0;
                        }))
                        // Operators only: see the hand after any of the four steps. Nothing is earned.
                        .then(net.minecraft.server.command.CommandManager.literal("look").then(net.minecraft.server.command.CommandManager
                                .argument("step",com.mojang.brigadier.arguments.IntegerArgumentType.integer(1,4)).executes(c -> {
                            Trial.preview(c.getSource().getPlayerOrThrow(),com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c,"step"));
                            return 1;
                        })))));
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server) -> sync(handler.player,false));
        ServerPlayerEvents.AFTER_RESPAWN.register((old,p,alive) -> sync(p,false));
    }
    static int get(ServerPlayerEntity p) { return p.getAttachedOrElse(METER,-1); }
    static boolean unlocked(ServerPlayerEntity p) { return get(p)>=0; }
    static void set(ServerPlayerEntity p,int amount) { p.setAttached(METER,amount); }
    static boolean spend(ServerPlayerEntity p) {
        int value=get(p);
        if (value!=Haki.MAX) {
            p.sendMessage(Text.translatable(value<0 ? "haki.locked" : king(p) ? "haki.empty" : "haki.king_locked"),true);
            return false;
        }
        arm(p);
        set(p,0);
        return true;
    }
    static void sync(ServerPlayerEntity p,boolean awaken) {
        if (ServerPlayNetworking.canSend(p,State.ID))
            ServerPlayNetworking.send(p,new State(get(p),arm(p),Conqueror.remaining(p),awaken,king(p),advanced(p)));
    }
}
