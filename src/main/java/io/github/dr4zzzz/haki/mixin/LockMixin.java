package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.Ritual;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

import net.minecraft.entity.*;
import net.minecraft.util.math.Vec3d;

@Mixin(Entity.class)
abstract class LockMixin {
    @Inject(method="getTeamColorValue",at=@At("HEAD"),cancellable=true)
    private void haki$color(CallbackInfoReturnable<Integer> ci){
        int rgb=io.github.dr4zzzz.haki.SkyView.color((Entity)(Object)this);
        if(rgb>=0) ci.setReturnValue(rgb);
    }
    @Inject(method="changeLookDirection",at=@At("HEAD"),cancellable=true)
    private void haki$holdView(double dx,double dy,CallbackInfo ci) {
        if (Ritual.locked((Entity)(Object)this) || io.github.dr4zzzz.haki.PunchScene.playing((Entity)(Object)this)) ci.cancel();
    }
    @Inject(method="move",at=@At("HEAD"),cancellable=true)
    private void haki$holdPosition(MovementType type,Vec3d motion,CallbackInfo ci) {
        Entity player = (Entity)(Object)this;
        if (player.getWorld().isClient() && Ritual.rooted(player)) {
            player.setVelocity(Vec3d.ZERO);
            ci.cancel();
        }
    }
}
