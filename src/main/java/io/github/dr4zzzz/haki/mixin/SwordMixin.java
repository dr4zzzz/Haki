package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.*;
import net.minecraft.registry.tag.ItemTags;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
abstract class SwordMixin {
    @Inject(method="renderFirstPersonItem",at=@At("HEAD"),cancellable=true)
    private void haki$mace(net.minecraft.client.network.AbstractClientPlayerEntity p,float dt,float pitch,
            net.minecraft.util.Hand hand,float swing,ItemStack item,float equip,MatrixStack m,VertexConsumerProvider out,int light,CallbackInfo ci){
        if(KnotView.hands(p,hand,dt,m,out,light) || SkyView.hand(p,hand,item,dt,m,out,light)) ci.cancel();
    }
    @Inject(method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"), cancellable=true)
    private void haki$blade(LivingEntity entity, ItemStack stack, ModelTransformationMode mode,
            boolean left, MatrixStack matrices, VertexConsumerProvider buffers, int light, CallbackInfo ci) {
        if ((mode==ModelTransformationMode.THIRD_PERSON_LEFT_HAND || mode==ModelTransformationMode.THIRD_PERSON_RIGHT_HAND)
                && (KnotView.playing(entity) || SkyView.absent(entity,left?net.minecraft.util.Arm.LEFT:net.minecraft.util.Arm.RIGHT,stack))){
            ci.cancel();return;
        }
        if(SkyView.third(entity,stack,mode,left,matrices,buffers,light)){ci.cancel();return;}
        if (PunchScene.playing(entity)) { ci.cancel(); return; } // The punch is always a bare fist.
        if (!Coating.active(entity) || !stack.isIn(ItemTags.SWORDS)) return;
        var client = MinecraftClient.getInstance();
        var items = client.getItemRenderer();
        var original = items.getModel(stack, entity.getWorld(), entity, entity.getId() + mode.ordinal());
        matrices.push();
        original.getTransformation().getTransformation(mode).apply(left, matrices);
        int elapsed=Coating.elapsed(entity);
        if (Blade.draw(original,matrices,buffers,light,elapsed/22f,elapsed,stack.hasGlint(),Coating.advanced(entity))) ci.cancel();
        matrices.pop();
    }
}
