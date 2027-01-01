package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.PunchScene;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The punch draws the player away from where they really stand. Their shadow would stay behind. */
@Mixin(LivingEntityRenderer.class)
abstract class ShadowMixin {
    @Inject(method="getShadowRadius(Lnet/minecraft/entity/LivingEntity;)F",at=@At("HEAD"),cancellable=true)
    private void haki$shadow(LivingEntity e,CallbackInfoReturnable<Float> ci) {
        if (PunchScene.playing(e)) ci.setReturnValue(0f);
    }
}
