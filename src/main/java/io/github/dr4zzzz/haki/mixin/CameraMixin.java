package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.Ritual;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.*;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow private boolean thirdPerson;
    @Shadow protected abstract void setPos(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow private float clipToSpace(float distance) { throw new AssertionError(); }
    @Shadow protected abstract void moveBy(float x, float y, float z);

    @Inject(method="update", at=@At("TAIL"))
    private void haki$pan(BlockView level, Entity focus, boolean third, boolean front, float delta, CallbackInfo ci) {
        if (!Ritual.playing(focus)) return;
        Camera camera = (Camera)(Object)this;
        float t = Ritual.time(delta);
        float mix = Ritual.ease(t/12) * Ritual.ease((Ritual.END-t)/10);
        float yaw = MathHelper.lerpAngleDegrees(mix, camera.getYaw(), Ritual.facing - Ritual.side * 106);
        float lift = Ritual.conquering ? Ritual.ease((t-13)/23) * Ritual.ease((62-t)/12) : 0;
        float pitch = MathHelper.lerp(mix, camera.getPitch(), 6f+lift*26);
        Vec3d foot = focus.getLerpedPos(delta);
        Vec3d target = foot.add(Vec3d.fromPolar(0, Ritual.facing).multiply(0.25*mix))
                .add(0, MathHelper.lerp(mix, focus.getStandingEyeHeight(), 0.80), 0);
        thirdPerson = true;
        setRotation(yaw, pitch);
        setPos(target.x, target.y, target.z);
        float distance = MathHelper.lerp(mix, third ? 4f : 0.55f, 2.65f+lift*9.5f);
        moveBy(-clipToSpace(distance), 0, 0);
    }
}
