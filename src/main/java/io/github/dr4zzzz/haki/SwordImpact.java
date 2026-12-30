package io.github.dr4zzzz.haki;

import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Arm;
import net.minecraft.util.math.Vec3d;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.*;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.util.Identifier;

final class SwordImpact {
    private static final Identifier ID = Identifier.of("haki", "impact");
    private static final SoundEvent SOUND = SoundEvent.of(ID);
    private static final Set<UUID> played = new HashSet<>();

    record Arc(Vec3d origin, Vec3d contact, boolean right) implements CustomPayload {
        static final Id<Arc> ID = new Id<>(Identifier.of("haki", "slash"));
        private static final PacketCodec<RegistryByteBuf, Vec3d> POINT = PacketCodec.tuple(
                PacketCodecs.DOUBLE, v -> v.x, PacketCodecs.DOUBLE, v -> v.y,
                PacketCodecs.DOUBLE, v -> v.z, Vec3d::new);
        static final PacketCodec<RegistryByteBuf, Arc> CODEC = PacketCodec.tuple(
                POINT, Arc::origin, POINT, Arc::contact, PacketCodecs.BOOL, Arc::right, Arc::new);
        public Id<Arc> getId() { return ID; }
    }

    static void init() {
        PayloadTypeRegistry.playS2C().register(Arc.ID, Arc.CODEC);
        Registry.register(Registries.SOUND_EVENT, ID, SOUND);
        ServerTickEvents.END_SERVER_TICK.register(server -> played.clear());
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, base, taken, blocked) -> {
            if (!blocked && taken > 0) hit(victim, source);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(SwordImpact::hit);
    }

    private static void hit(LivingEntity victim, DamageSource source) {
        if (!source.isOf(DamageTypes.PLAYER_ATTACK)
                || !(source.getAttacker() instanceof ServerPlayerEntity user)
                || !Armament.active(user) || !user.getMainHandStack().isIn(ItemTags.SWORDS)
                || !(victim.getWorld() instanceof ServerWorld world)) return;
        // A sweeping attack can damage several targets in the same tick.
        if (!played.add(user.getUuid())) return;
        double y = victim.getBodyY(0.55);
        Vec3d eye = user.getEyePos();
        Vec3d contact = victim.getBoundingBox()
                .raycast(eye, eye.add(user.getRotationVec(1f).multiply(8)))
                .orElse(new Vec3d(victim.getX(), y, victim.getZ()));
        Arc arc = new Arc(eye.add(0, -0.27, 0), contact, user.getMainArm() == Arm.RIGHT);
        var viewers = new HashSet<>(PlayerLookup.tracking(victim));
        viewers.add(user);
        if (victim instanceof ServerPlayerEntity target) viewers.add(target);
        for (var viewer : viewers) {
            if (ServerPlayNetworking.canSend(viewer, Arc.ID)) ServerPlayNetworking.send(viewer, arc);
        }
        world.playSound(null, victim.getX(), y, victim.getZ(), SOUND,
                SoundCategory.PLAYERS, 1.0f, 0.92f + world.random.nextFloat() * 0.12f);
        world.spawnParticles(ParticleTypes.SQUID_INK, victim.getX(), y, victim.getZ(),
                6, 0.14, 0.13, 0.14, 0.06);
        world.spawnParticles(ParticleTypes.CRIT, victim.getX(), y, victim.getZ(),
                9, 0.15, 0.12, 0.15, 0.23);
    }
}
