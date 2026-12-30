package io.github.dr4zzzz.haki.stun;

import io.github.dr4zzzz.haki.Conqueror;
import net.minecraft.entity.*;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class MotionMixin {
    @Inject(method="move", at=@At("HEAD"), cancellable=true)
    private void haki$freeze(MovementType type, Vec3d movement, CallbackInfo ci) {
        if ((Object)this instanceof net.minecraft.server.network.ServerPlayerEntity p && Conqueror.locked(p)) {
            p.setVelocity(Vec3d.ZERO);
            ci.cancel();
            return;
        }
        if (type == MovementType.SELF && (Object)this instanceof MobEntity mob && Conqueror.stunned(mob)) {
            mob.setVelocity(Vec3d.ZERO);
            ci.cancel();
        }
    }
}
