package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.HandLook;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
abstract class LookMixin {
    @Inject(method="renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at=@At("HEAD"), cancellable=true)
    private void haki$look(float delta, MatrixStack m, VertexConsumerProvider.Immediate buffers, ClientPlayerEntity p, int light, CallbackInfo ci) {
        if (HandLook.draw(delta,m,buffers,p,light)) ci.cancel();
    }
}
