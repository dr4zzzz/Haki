package io.github.dr4zzzz.haki.stun;

import io.github.dr4zzzz.haki.Conqueror;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MobEntity.class)
abstract class MobMixin {
    @Inject(method="tickNewAi", at=@At("HEAD"), cancellable=true)
    private void haki$pause(CallbackInfo ci) {
        if (Conqueror.stunned((MobEntity)(Object)this)) ci.cancel();
    }
}
