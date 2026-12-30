package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.Ritual;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

import net.minecraft.client.input.*;

@Mixin(KeyboardInput.class)
abstract class InputMixin {
    @Inject(method="tick",at=@At("TAIL"))
    private void haki$still(boolean slow,float factor,CallbackInfo ci) {
        if (!Ritual.locked(MinecraftClient.getInstance().player)
                && !io.github.dr4zzzz.haki.LeapClient.holding()) return;
        Input keys = (Input)(Object)this;
        keys.movementForward = keys.movementSideways = 0;
        keys.pressingForward = keys.pressingBack = keys.pressingLeft = keys.pressingRight = false;
        keys.jumping = keys.sneaking = false;
    }
}
