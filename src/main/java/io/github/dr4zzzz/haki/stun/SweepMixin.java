package io.github.dr4zzzz.haki.stun;

import io.github.dr4zzzz.haki.SwordImpact;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntity.class)
abstract class SweepMixin {
    @Inject(method="spawnSweepAttackParticles",at=@At("HEAD"),cancellable=true)
    private void haki$suppressArc(CallbackInfo ci) {
        if ((Object)this instanceof ServerPlayerEntity user && SwordImpact.coated(user)) ci.cancel();
    }
}
