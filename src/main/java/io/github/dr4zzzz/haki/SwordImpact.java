package io.github.dr4zzzz.haki;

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

    static void init() {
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
        world.playSound(null, victim.getX(), y, victim.getZ(), SOUND,
                SoundCategory.PLAYERS, 1.0f, 0.92f + world.random.nextFloat() * 0.12f);
        world.spawnParticles(ParticleTypes.SQUID_INK, victim.getX(), y, victim.getZ(),
                6, 0.14, 0.13, 0.14, 0.06);
        world.spawnParticles(ParticleTypes.CRIT, victim.getX(), y, victim.getZ(),
                9, 0.15, 0.12, 0.15, 0.23);
    }
}
