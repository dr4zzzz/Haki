package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.Ritual;
import net.minecraft.client.render.*;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class HandMixin {
    @Inject(method="renderHand", at=@At("HEAD"), cancellable=true)
    private void haki$hide(Camera camera, float delta, Matrix4f view, CallbackInfo ci) {
        if (Ritual.playing(camera.getFocusedEntity()) || io.github.dr4zzzz.haki.LeapClient.brace(camera.getFocusedEntity(),delta)>0 || io.github.dr4zzzz.haki.LeapClient.chase(camera.getFocusedEntity(),delta)>0) ci.cancel();
    }
}
