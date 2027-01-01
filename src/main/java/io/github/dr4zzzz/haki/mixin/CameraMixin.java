package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.Ritual;
import io.github.dr4zzzz.haki.StrikeShot;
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
        float shake=io.github.dr4zzzz.haki.SkyView.shake(delta)
                +io.github.dr4zzzz.haki.KnotView.shake(focus,delta);
        if(shake!=0){
            Camera cam=(Camera)(Object)this;
            setRotation(cam.getYaw()+shake*.33f,cam.getPitch()+shake);
        }
        float jolt=io.github.dr4zzzz.haki.HandLook.kick(delta);
        if (jolt!=0 && !third) {
            Camera cam=(Camera)(Object)this;
            setRotation(cam.getYaw()+jolt*.6f,cam.getPitch()-jolt);
        }
        Camera self = (Camera)(Object)this;
        var punch = io.github.dr4zzzz.haki.PunchScene.view(focus,delta,self.getPos(),self.getYaw(),self.getPitch());
        if (punch != null) {
            thirdPerson = true;
            setRotation(punch.yaw(), punch.pitch());
            setPos(punch.at().x, punch.at().y, punch.at().z);
            return;
        }
        if (!Ritual.playing(focus)) return;
        Camera camera = (Camera)(Object)this;
        float t = Ritual.time(delta);
        float mix = Ritual.ease(t/12) * Ritual.ease((Ritual.duration()-t)/10);
        float yaw = MathHelper.lerpAngleDegrees(mix, camera.getYaw(), Ritual.facing - Ritual.side * (Ritual.conquering ? 9f : 106f));
        float lift = Ritual.conquering ? Ritual.ease((t-13)/23) * Ritual.ease((62-t)/12) : 0;
        float pitch = MathHelper.lerp(mix, camera.getPitch(), 6f+lift*8);
        Vec3d foot = focus.getLerpedPos(delta);
        Vec3d target = foot.add(Vec3d.fromPolar(0, Ritual.facing).multiply((Ritual.conquering ? 0.75 : 0.25)*mix))
                .add(0, MathHelper.lerp(mix, focus.getStandingEyeHeight(), Ritual.conquering ? 1.29 : 0.80), 0);
        if (Ritual.conquering) {
            Vec3d shoulder = Vec3d.fromPolar(0,Ritual.facing+90).multiply(0.48*mix*Ritual.side);
            target = target.add(shoulder);
        }
        if (Ritual.conquering) {
            float kick = io.github.dr4zzzz.haki.Dominion.kick(focus.getId(),delta);
            target = target.add(0,0.066*mix*kick,0);
            pitch += 0.48f*mix*kick;
        }
        float distance = MathHelper.lerp(mix, third ? 4f : 0.55f, Ritual.conquering ? 2.85f+lift*1.65f : 2.65f);
        var shot=StrikeShot.current(delta);
        if (shot!=null) {
            float weight=shot.weight();
            target=target.lerp(shot.aim(),weight);
            yaw=MathHelper.lerpAngleDegrees(weight,yaw,shot.yaw());
            pitch=MathHelper.lerp(weight,pitch,shot.pitch());
            distance=MathHelper.lerp(weight,distance,shot.distance());
        }
        thirdPerson = true;
        setRotation(yaw, pitch);
        setPos(target.x, target.y, target.z);
        moveBy(-clipToSpace(distance), 0, 0);
    }
}
