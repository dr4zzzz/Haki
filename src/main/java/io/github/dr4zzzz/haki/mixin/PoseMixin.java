package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.*;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntityRenderer.class)
abstract class PoseMixin {
    @Inject(method="render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at=@At("HEAD"), cancellable=true)
    private void haki$kneel(AbstractClientPlayerEntity p, float yaw, float delta, MatrixStack m,
                            VertexConsumerProvider buffers, int light, CallbackInfo ci) {
        if (Ritual.playing(p)) {
            Knight.draw(p, Ritual.time(delta), m, buffers, light);
            ci.cancel();
        } else if (PunchScene.hidden(p, delta)) ci.cancel();
        else if (PunchScene.playing(p)) {
            var shift = PunchScene.shift(p, delta);
            m.push();
            m.translate(shift.x, shift.y, shift.z);
            haki$shifted = true;
        }
    }
    @Unique private boolean haki$shifted;
    @Inject(method="render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at=@At("RETURN"))
    private void haki$settle(AbstractClientPlayerEntity p, float yaw, float delta, MatrixStack m,
                             VertexConsumerProvider buffers, int light, CallbackInfo ci) {
        if (!haki$shifted) return;
        haki$shifted = false;
        m.pop();
    }
}
