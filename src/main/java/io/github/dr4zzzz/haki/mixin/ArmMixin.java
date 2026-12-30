package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.Coating;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntityRenderer.class)
abstract class ArmMixin {
    @Inject(method = "renderArm", at = @At("TAIL"))
    private void haki$paint(MatrixStack matrices, VertexConsumerProvider buffers, int light,
            AbstractClientPlayerEntity player, ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        Coating.draw(player, arm, arm.pivotX > 0, sleeve.visible, matrices, buffers, light);
    }
}
