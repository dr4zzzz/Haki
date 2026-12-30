package io.github.dr4zzzz.haki;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.*;

/** Caster-only shots. Keep the impact position even if the damage kills the mob. */
public final class StrikeShot {
    public record Shot(Vec3d aim,float yaw,float pitch,float distance,float age,float weight) {}
    private static Vec3d aim;
    private static float yaw, pitch, distance, start;
    private static int count;

    static void clear() {
        aim=null;
        count=0;
    }

    static void contact(Entity mob,Vec3d feet,Entity caster) {
        if (count>=Conqueror.SHOTS) return;
        count++;
        start=Ritual.time(0);
        float height=mob==null ? 1.8f : mob.getHeight();
        float width=mob==null ? 0.8f : mob.getWidth();
        aim=feet.add(0,MathHelper.clamp(height*0.54,0.4,2.4),0);
        Vec3d radial=feet.subtract(caster.getPos());
        // Shoot outwards from within the shell, alternating shoulders at each cut.
        float heading=radial.horizontalLengthSquared()<0.25 ? Ritual.facing
                : (float)Math.toDegrees(Math.atan2(-radial.x,radial.z));
        yaw=heading+(count%2==0 ? -23 : 19);
        pitch=count==4 ? 24 : count==2 ? 41 : 31;
        if (radial.y>2) pitch=Math.max(-30,31-(float)radial.y*8);
        distance=MathHelper.clamp(2.5f+Math.max(height,width)*0.95f,3.4f,6.5f);
    }

    public static Shot current(float delta) {
        if (aim==null || !Ritual.conquering || !Ritual.playing(MinecraftClient.getInstance().player)) return null;
        float age=Ritual.time(delta)-start;
        float hold=Conqueror.interval(count-1);
        float weight=Ritual.ease((hold+5-age)/5);
        if (age<0 || weight<=0) return null;
        float pull=Ritual.ease((age-1.5f)/6);
        return new Shot(aim,yaw,pitch,distance*(0.90f+0.10f*pull),age,weight);
    }
}
