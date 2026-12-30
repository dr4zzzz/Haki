package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.*;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
abstract class SwordMixin {
    @Shadow private void renderArmHoldingItem(MatrixStack matrices, VertexConsumerProvider buffers,
            int light, float equip, float swing, Arm arm) { throw new AssertionError(); }

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
    private void haki$forearm(AbstractClientPlayerEntity player, float delta, float pitch, Hand hand,
            float swing, ItemStack stack, float equip, MatrixStack matrices,
            VertexConsumerProvider buffers, int light, CallbackInfo ci) {
        if (!Coating.active(player) || player.isInvisible()
                || !(stack.isIn(ItemTags.SWORDS) || stack.isOf(Haki.KNOT))) return;
        Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        matrices.push();
        matrices.translate(arm == Arm.RIGHT ? 0.035 : -0.035, -0.105, -0.075);
        renderArmHoldingItem(matrices, buffers, light, equip, swing, arm);
        matrices.pop();
    }

    @Inject(method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("TAIL"))
    private void haki$blade(LivingEntity entity, ItemStack stack, ModelTransformationMode mode,
            boolean left, MatrixStack matrices, VertexConsumerProvider buffers, int light, CallbackInfo ci) {
        if (!Coating.active(entity) || !stack.isIn(ItemTags.SWORDS)) return;
        var client = MinecraftClient.getInstance();
        var models = client.getBakedModelManager();
        var blade = models.getModel(Coating.BLADE);
        if (blade == null || blade == models.getMissingModel()) return;
        matrices.push();
        // Vanilla has already drawn the actual weapon. Match its transform for a narrow glint.
        var items = client.getItemRenderer();
        var original = items.getModel(stack, entity.getWorld(), entity, entity.getId() + mode.ordinal());
        original.getTransformation().getTransformation(mode).apply(left, matrices);
        items.renderItem(stack, ModelTransformationMode.NONE, false, matrices, buffers,
                LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, blade);
        matrices.pop();
    }
}
