package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.PunchScene;
import net.minecraft.client.render.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
abstract class LensMixin {
    @Inject(method="getFov",at=@At("RETURN"),cancellable=true)
    private void haki$lens(Camera camera,float delta,boolean changing,CallbackInfoReturnable<Double> ci) {
        var focus=camera.getFocusedEntity();
        if (PunchScene.playing(focus)) ci.setReturnValue(PunchScene.lens(focus,delta,ci.getReturnValueD()));
    }
}
