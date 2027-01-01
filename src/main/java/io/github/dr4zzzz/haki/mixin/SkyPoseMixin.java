package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.SkyView;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BipedEntityModel.class)
abstract class SkyPoseMixin {
    @Inject(method="setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V",at=@At("TAIL"))
    private void haki$lift(LivingEntity user,float limb,float stride,float age,float yaw,float pitch,CallbackInfo ci){
        io.github.dr4zzzz.haki.KnotView.pose(user,(BipedEntityModel<?>)(Object)this,age);
        SkyView.pose(user,(BipedEntityModel<?>)(Object)this,age);
        io.github.dr4zzzz.haki.PunchScene.pose(user,(BipedEntityModel<?>)(Object)this);
    }
}
