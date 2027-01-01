package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.packet.CustomPayload;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.*;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.util.Identifier;

public final class SwordImpact {
    private static final Identifier ID = Identifier.of("haki", "impact");
    private static final SoundEvent SOUND = SoundEvent.of(ID);
    static final int CUT=0, FIST=1, BLOCK=2, CRIT=3, GROUND=8;
    // Upper bits select a swing shared by every observer. Keep damage flags intact.
    static final int KIND_MASK=7, SWING_SHIFT=4, BLADE=1<<6;
    private static final Map<ServerPlayerEntity,Integer> lastSwing=new WeakHashMap<>();
    record Hit(int attacker,int victim,int kind,double x,double y,double z) implements CustomPayload {
        static final Id<Hit> ID=new Id<>(Identifier.of("haki","armament_hit_v2"));
        static final PacketCodec<RegistryByteBuf,Hit> CODEC=PacketCodec.tuple(
                PacketCodecs.VAR_INT,Hit::attacker,PacketCodecs.VAR_INT,Hit::victim,PacketCodecs.VAR_INT,Hit::kind,
                PacketCodecs.DOUBLE,Hit::x,PacketCodecs.DOUBLE,Hit::y,PacketCodecs.DOUBLE,Hit::z,Hit::new);
        public Id<Hit> getId() { return ID; }
    }
    private record Contact(ServerWorld world, Hit hit) {}
    // Damage fires before vanilla sends its crit particles. Resolve the two signals
    // at the end of the tick so a lethal hit or sweep doesn't play a second burst.
    private static final Map<ServerPlayerEntity,Contact> contacts=new IdentityHashMap<>();
    static void init() {
        Registry.register(Registries.SOUND_EVENT, ID, SOUND);
        PayloadTypeRegistry.playS2C().register(Hit.ID,Hit.CODEC);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victim,source,base,taken,blocked) -> {
            if (blocked || taken>0) hit(victim,source,blocked);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((victim,source) -> hit(victim,source,false));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            contacts.forEach(SwordImpact::emit);
            contacts.clear();
        });
    }

    private static void hit(LivingEntity victim,DamageSource source,boolean blocked) {
        if (!source.isOf(DamageTypes.PLAYER_ATTACK) ||
                !(source.getAttacker() instanceof ServerPlayerEntity user)) return;
        queue(user,victim,blocked ? BLOCK : user.getMainHandStack().isEmpty() ? FIST : CUT);
    }

    public static boolean coated(ServerPlayerEntity player) { return Armament.active(player); }

    public static void critical(ServerPlayerEntity user,net.minecraft.entity.Entity target) {
        if (target instanceof LivingEntity victim) queue(user,victim,CRIT);
    }

    private static void queue(ServerPlayerEntity user,LivingEntity victim,int kind) {
        if (!Armament.active(user) || !(victim.getWorld() instanceof ServerWorld world)) return;
        if (kind!=CRIT && contacts.containsKey(user)) return;
        // Freeze the contact at the moment of impact, before knockback or despawn.
        var pos=victim.getPos();
        if (kind!=CRIT) {
            pos=pos.add(0,victim.getHeight()*0.55,0);
            var dir=user.getEyePos().subtract(pos);
            pos=pos.add(dir.normalize().multiply(Math.min(victim.getWidth()*0.5,dir.length()*0.6)));
        }
        // Roll once for all observers, independently of the attacker’s client-side impact frame.
        if (kind==CRIT && world.random.nextInt(10)==0) kind|=GROUND;
        // Capture the weapon at contact, before either side can change slots.
        if ((kind & KIND_MASK)!=BLOCK && user.getMainHandStack().isIn(net.minecraft.registry.tag.ItemTags.SWORDS))
            kind|=BLADE;
        contacts.put(user,new Contact(world,new Hit(user.getId(),victim.getId(),kind,pos.x,pos.y,pos.z)));
    }

    private static void emit(ServerPlayerEntity user,Contact contact) {
        Hit h=contact.hit;
        var world=contact.world;
        if (user.isRemoved() || user.getWorld()!=world) return;
        int kind=h.kind & KIND_MASK;
        if ((h.kind & BLADE)!=0) {
            Integer previous=lastSwing.get(user);
            int swing=previous==null ? world.random.nextInt(4) : (previous+1+world.random.nextInt(3))%4;
            lastSwing.put(user,swing);
            h=new Hit(h.attacker,h.victim,h.kind | (swing<<SWING_SHIFT),h.x,h.y,h.z);
        }
        for (var viewer:PlayerLookup.around(world,user.getPos(),48)) {
            if (ServerPlayNetworking.canSend(viewer,Hit.ID)) ServerPlayNetworking.send(viewer,h);
        }
        boolean crit=kind==CRIT;
        float level=(crit?1.35f:kind==BLOCK?.45f:.82f)*(.975f+world.random.nextFloat()*.05f);
        float pitch=(crit?.64f:kind==BLOCK?1.6f:.99f)*(.981f+world.random.nextFloat()*.038f);
        world.playSound(null,h.x,h.y,h.z,SOUND,SoundCategory.PLAYERS,level,pitch);
    }
}
