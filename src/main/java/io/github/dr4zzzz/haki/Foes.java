package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.*;
import net.minecraft.entity.passive.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

/** Who counts as an enemy, what they are worth, and who helped beat a boss. */
final class Foes {
    private static final Map<UUID,Set<UUID>> helpers=new HashMap<>();

    static double weight(LivingEntity e) {
        if (e instanceof TameableEntity pet && pet.isTamed()) return Balance.HARMLESS;
        if (e instanceof IronGolemEntity golem && golem.isPlayerCreated()) return Balance.HARMLESS;
        if (e instanceof Monster) return Balance.HOSTILE;
        return e instanceof Angerable ? Balance.NEUTRAL : Balance.HARMLESS;
    }
    /** Hostile mobs, plus anything currently after a player. Calm endermen and piglins are left alone. */
    static boolean hostile(PlayerEntity caster,MobEntity mob) {
        if (mob instanceof TameableEntity pet && pet.isOwner(caster)) return false;
        if (mob.getTarget() instanceof PlayerEntity) return true;
        return mob instanceof Monster && !(mob instanceof Angerable);
    }
    private static boolean boss(LivingEntity e) {
        return e instanceof ElderGuardianEntity || e instanceof WardenEntity
                || e instanceof WitherEntity || e instanceof EnderDragonEntity;
    }
    private static void helped(LivingEntity e,DamageSource source) {
        if (boss(e) && source.getAttacker() instanceof ServerPlayerEntity p)
            helpers.computeIfAbsent(e.getUuid(),k -> new HashSet<>()).add(p.getUuid());
    }
    static void init() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victim,source,base,taken,blocked) -> {
            if (taken>0) helped(victim,source);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((victim,source) -> {
            if (!boss(victim)) return;
            helped(victim,source);
            MinecraftServer server=victim.getServer();
            Set<UUID> group=helpers.remove(victim.getUuid());
            if (server==null || group==null) return;
            for (UUID id:group) {
                var p=server.getPlayerManager().getPlayer(id);
                if (p!=null) Willpower.crown(p);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> helpers.clear());
    }
}
