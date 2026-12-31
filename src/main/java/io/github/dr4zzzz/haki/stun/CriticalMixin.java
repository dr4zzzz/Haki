package io.github.dr4zzzz.haki.stun;

import io.github.dr4zzzz.haki.SwordImpact;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerEntity.class)
abstract class CriticalMixin {
    @Inject(method="addCritParticles",at=@At("HEAD"))
    private void haki$critical(Entity target,CallbackInfo ci) {
        SwordImpact.critical((ServerPlayerEntity)(Object)this,target);
    }
}
