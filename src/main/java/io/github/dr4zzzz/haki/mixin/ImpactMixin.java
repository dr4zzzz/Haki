package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.TargetFrame;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class ImpactMixin {
    @Inject(method="renderWorld",at=@At("RETURN"))
    private void haki$outline(RenderTickCounter ticks,CallbackInfo ci) {
        TargetFrame.present();
        io.github.dr4zzzz.haki.Duel.present();
    }
}
