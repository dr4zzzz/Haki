package io.github.dr4zzzz.haki;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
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

    // One white exposure, then a dark crimson afterimage over the live target.
    static void impact(DrawContext draw,float delta) {
        if (!Ritual.flash) return;
        Shot shot=current(delta);
        if (shot==null || shot.age>=2.25f) return;
        int w=draw.getScaledWindowWidth(), h=draw.getScaledWindowHeight();
        boolean first=shot.age<1.05f;
        draw.fill(0,0,w,h,first ? 0xffffffff : 0x6809000b);
        if (first) {
            // An angular black fracture splits the white field at the point of contact.
            int unit=Math.max(1,h/128), x=w/2+unit*6;
            for (int y=0;y<h;y+=unit*4) {
                int next=w/2+unit*(int)(6*Math.sin(y/(double)h*13+count)+3*Math.cos(y/(double)h*43));
                int left=Math.min(x,next), right=Math.max(x,next);
                draw.fill(left-3*unit,y,right+3*unit,y+4*unit,0xff0c0307);
                draw.fill(left,y,right+unit,y+3*unit,0xffcb0420);
                x=next;
            }
        }
        var matrices=draw.getMatrices();
        matrices.push();
        matrices.translate(w*0.5f,h*0.5f,0);
        int extent=(int)Math.hypot(w,h);
        for (int i=0;i<48;i++) {
            matrices.push();
            matrices.multiply(RotationAxis.POSITIVE_Z.rotation((float)(i*Math.PI/24+0.027*Math.sin(i*19+count))));
            int tip=(int)(h*((first ? 0.17 : 0.26)+0.19*(1+Math.sin(31*i+count))*0.5));
            int width=Math.max(1,h/(i%3==0 ? 48 : 96));
            draw.fill(tip,-1,extent,1,0xeb090410);
            draw.fill(tip+h/10,-width,extent,width,0xdf090410);
            draw.fill(tip+h/5,-2*width,extent,2*width,0xd4070309);
            if (i%3!=1) draw.fill(tip+h/16,0,extent,Math.max(1,width/2),
                    !first && i%2==0 ? 0xfff5e6d7 : 0xffc60823);
            matrices.pop();
        }
        matrices.pop();
    }
}
