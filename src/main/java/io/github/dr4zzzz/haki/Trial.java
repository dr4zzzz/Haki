package io.github.dr4zzzz.haki;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.item.*;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.registry.*;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;

/** The four steps to Advanced Armament. For now each one is the same: a punch on the Iron Squire with full Armament. */
final class Trial {
    private Trial() {}
    /** One bit per step. Saved with the player, kept after death. */
    static final int ALL=15;
    private static final AttachmentType<Integer> STEPS=AttachmentRegistry.create(
            Identifier.of("haki","advanced_steps"),b -> b.persistent(Codec.INT).copyOnDeath());
    static final SoundEvent WIND=sound("punch_wind"), PUNCH=sound("punch");
    /** One for each look at the hand. */
    static final SoundEvent[] LOOK={sound("hand1"),sound("hand2"),sound("hand3"),sound("hand4")};
    /** The treasure chest that follows the fourth look. */
    static final SoundEvent CHEST=sound("chest");
    private static SoundEvent sound(String name) { return SoundEvent.of(Identifier.of("haki",name)); }

    /** Starts the scene, or ends it early when there is no Squire (-1). */
    record Scene(int player,int squire,float yaw,int seed) implements CustomPayload {
        static final Id<Scene> ID=new Id<>(Identifier.of("haki","punch_v1"));
        static final PacketCodec<RegistryByteBuf,Scene> CODEC=PacketCodec.tuple(
                PacketCodecs.VAR_INT,Scene::player,PacketCodecs.INTEGER,Scene::squire,
                PacketCodecs.FLOAT,Scene::yaw,PacketCodecs.INTEGER,Scene::seed,Scene::new);
        public Id<Scene> getId() { return ID; }
    }
    /** The look at the hand, with this many steps done. */
    record Quarter(int done) implements CustomPayload {
        static final Id<Quarter> ID=new Id<>(Identifier.of("haki","quarter_v1"));
        static final PacketCodec<RegistryByteBuf,Quarter> CODEC=PacketCodec.tuple(
                PacketCodecs.VAR_INT,Quarter::done,Quarter::new);
        public Id<Quarter> getId() { return ID; }
    }

    private static final class Session {
        final ServerWorld world;
        final Squire squire;
        final Vec3d at;
        final int start;
        final boolean practice;
        int show; // Steps to announce once the camera is back, or 0.
        Session(ServerPlayerEntity p,Squire squire) {
            world=p.getServerWorld();
            this.squire=squire;
            at=p.getPos();
            start=p.getServer().getTicks();
            practice=KnotItem.training(p);
        }
    }
    private static final Map<ServerPlayerEntity,Session> sessions=new IdentityHashMap<>();

    static void init() {
        Registry.register(Registries.ENTITY_TYPE,Identifier.of("haki","iron_squire"),Squire.TYPE);
        Registry.register(Registries.ITEM,Identifier.of("haki","iron_squire"),Squire.Place.ITEM);
        for (var s : List.of(WIND,PUNCH,LOOK[0],LOOK[1],LOOK[2],LOOK[3],CHEST)) Registry.register(Registries.SOUND_EVENT,s.getId(),s);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> entries.add(Squire.Place.ITEM));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS).register(entries -> entries.add(Squire.Place.ITEM));
        PayloadTypeRegistry.playS2C().register(Scene.ID,Scene.CODEC);
        PayloadTypeRegistry.playS2C().register(Quarter.ID,Quarter.CODEC);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim,source,amount) ->
                !(victim instanceof ServerPlayerEntity p) || !sessions.containsKey(p)
                        || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY));
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server) -> sessions.remove(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { sessions.clear(); turns.clear(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int now=server.getTicks();
            sessions.entrySet().removeIf(e -> step(e.getKey(),e.getValue(),now-e.getValue().start));
        });
    }

    static boolean busy(ServerPlayerEntity p) { return sessions.containsKey(p); }
    static int steps(ServerPlayerEntity p) { return p.getAttachedOrElse(STEPS,0) & ALL; }
    /** Back to no steps, and Advanced Armament with them. */
    static void reset(ServerPlayerEntity p) {
        p.removeAttached(STEPS);
        turns.remove(p.getUuid());
        if (Willpower.mastered(p)) Willpower.setAdvanced(p,false);
    }
    /** With the Training Knot each punch shows the look after the last one: 1, 2, 3, 4 and round again. Never saved. */
    private static final Map<UUID,Integer> turns=new HashMap<>();
    private static int rehearse(ServerPlayerEntity p) { return turns.merge(p.getUuid(),1,(last,one) -> last%4+1); }
    /** Completes the next missing step for real, as if it had just been done. False if none is left. */
    static boolean advance(ServerPlayerEntity p) {
        int done=next(p);
        if (done>0) preview(p,done);
        return done>0;
    }
    /** Plays a look at the hand without earning anything. */
    static void preview(ServerPlayerEntity p,int done) {
        if (!busy(p) && ServerPlayNetworking.canSend(p,Quarter.ID)) ServerPlayNetworking.send(p,new Quarter(done));
    }

    /** Saves a step. Returns the new total, or 0 if it was already done. */
    private static int earn(ServerPlayerEntity p,int step) {
        int before=steps(p), after=before|step;
        if (after==before) return 0;
        p.setAttached(STEPS,after);
        if (after==ALL) Willpower.setAdvanced(p,true);
        return Integer.bitCount(after);
    }

    /** The first step still missing. */
    private static int next(ServerPlayerEntity p) { return earn(p,Integer.lowestOneBit(~steps(p)) & ALL); }

    static void hit(ServerPlayerEntity p,Squire squire) {
        if (busy(p) || p.isSpectator() || sessions.values().stream().anyMatch(s -> s.squire==squire)) return;
        float yaw=(float)Math.toDegrees(Math.atan2(-(squire.getX()-p.getX()),squire.getZ()-p.getZ()));
        if (p.isSneaking()) {
            if (!p.canModifyBlocks()) return;
            squire.getWorld().playSound(null,squire.getBlockPos(),SoundEvents.ENTITY_ARMOR_STAND_BREAK,SoundCategory.BLOCKS,.8f,.8f);
            if (!p.isCreative()) squire.dropStack(new ItemStack(Squire.Place.ITEM));
            squire.discard();
            return;
        }
        if (!ready(p)) {
            // An ordinary thump. It costs nothing and teaches nothing.
            squire.getWorld().playSound(null,squire.getBlockPos(),SoundEvents.ENTITY_ARMOR_STAND_HIT,SoundCategory.BLOCKS,
                    .8f,.72f+p.getRandom().nextFloat()*.16f);
            squire.knock(yaw);
            return;
        }
        sessions.put(p,new Session(p,squire));
        squire.setYaw(yaw+180);
        send(p,new Scene(p.getId(),squire.getId(),yaw,p.getRandom().nextInt()));
    }
    private static boolean ready(ServerPlayerEntity p) {
        return Armament.active(p) && (KnotItem.training(p) || Balance.percent(Willpower.arm(p))>=100)
                && p.isOnGround() && !p.hasVehicle() && !p.isSwimming() && !p.isInvisible()
                && !Skyfall.busy(p) && !Conqueror.busy(p);
    }

    /** One server tick of a scene. Returns true when it is over. */
    private static boolean step(ServerPlayerEntity p,Session s,int age) {
        if (!p.isAlive() || p.isRemoved() || p.isSpectator() || p.getWorld()!=s.world || s.squire.isRemoved()
                || p.squaredDistanceTo(s.at)>9) {
            // Before the punch lands nothing is spent. Afterwards the step is already saved.
            send(p,new Scene(p.getId(),-1,0,0));
            return true;
        }
        p.setVelocity(Vec3d.ZERO);
        p.fallDistance=0;
        if (p.squaredDistanceTo(s.at)>.01) p.requestTeleport(s.at.x,s.at.y,s.at.z);
        if (age==PunchPose.HIT) {
            s.squire.strike();
            if (s.practice) s.show=rehearse(p);
            else {
                s.show=next(p);
                Willpower.setArm(p,0); // Everything goes into the Squire. Armament then switches off by itself.
                Willpower.sync(p,false);
            }
        }
        if (age==PunchPose.BACK && s.show>0 && ServerPlayNetworking.canSend(p,Quarter.ID))
            ServerPlayNetworking.send(p,new Quarter(s.show));
        return age>=PunchPose.END;
    }

    private static void send(ServerPlayerEntity user,Scene scene) {
        if (ServerPlayNetworking.canSend(user,Scene.ID)) ServerPlayNetworking.send(user,scene);
        for (var viewer : PlayerLookup.tracking(user))
            if (viewer!=user && ServerPlayNetworking.canSend(viewer,Scene.ID)) ServerPlayNetworking.send(viewer,scene);
    }
}
