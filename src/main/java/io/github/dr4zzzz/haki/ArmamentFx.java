package io.github.dr4zzzz.haki;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/** One hit, one snapshot. All viewers see a swing in the attack plane.
 * Only translation into view space uses the camera. */
final class ArmamentFx {
    private enum Sheet {
        CHOP("chop",96,64,8,6), SWEEP("sweep",96,40,8,6),
        PUNCH("punch",80,56,8,7), CRIT("awakening",128,80,10,9),
        GUARD("guard",72,56,8,7), TEMPER("temper",96,64,8,8),
        SHED("shed",80,64,8,8);

        final Identifier texture;
        final double aspect;
        final int frames, ticks;
        Sheet(String name,int w,int h,int frames,int ticks){
            texture=Dominion.texture(name);
            aspect=h/(double)w;
            this.frames=frames;
            this.ticks=ticks;
        }
    }

    private final ClientWorld world;
    private final Sheet sheet;
    private final Vec3d center, across, vertical;
    private final int born;
    private final FloorStrike ground;
    private float firstSample=-1;

    private ArmamentFx(ClientWorld world,Sheet sheet,Vec3d point,Vec3d side,Vec3d up,
                       double halfWidth,int tick,FloorStrike ground){
        this.world=world;
        this.sheet=sheet;
        center=point;
        across=side.multiply(halfWidth);
        vertical=up.multiply(halfWidth*sheet.aspect);
        born=tick;
        this.ground=ground;
    }

    static ArmamentFx coating(ClientWorld world,Entity user,boolean harden,int tick){
        float yaw=user instanceof LivingEntity living?living.bodyYaw:user.getYaw();
        Vec3d forward=Vec3d.fromPolar(0,yaw);
        Vec3d right=Vec3d.fromPolar(0,yaw+90);
        Vec3d at=user.getPos().add(0,user.getHeight()*.66,0).add(forward.multiply(.23));
        return new ArmamentFx(world,harden?Sheet.TEMPER:Sheet.SHED,at,right,
                new Vec3d(0,1,0),harden?1.09:.86,tick,null);
    }

    static ArmamentFx hit(ClientWorld world,SwordImpact.Hit hit,int tick){
        int flags=hit.kind(),kind=flags & SwordImpact.KIND_MASK;
        boolean crit=kind==SwordImpact.CRIT;
        Entity attacker=world.getEntityById(hit.attacker());
        Entity victim=world.getEntityById(hit.victim());
        Vec3d point=new Vec3d(hit.x(),hit.y(),hit.z());
        // Crit packets carry the feet. The optional floor discharge and the
        // actual strike use different origins, even on a tall target.
        FloorStrike ground=null;
        Entity owner=attacker!=null?attacker:victim;
        if((flags & SwordImpact.GROUND)!=0 && owner!=null)
            ground=FloorStrike.critical(world,owner,point);

        if((flags & SwordImpact.BLADE)!=0 && attacker instanceof LivingEntity user){
            int swing=(flags >>> SwordImpact.SWING_SHIFT)&3;
            Vec3d forward=user.getRotationVec(1);
            Vec3d side=Vec3d.fromPolar(0,user.getYaw()+90);
            Vec3d up=side.crossProduct(forward).normalize();
            double reach=Math.max(.78,Math.min(1.52,user.getEyePos().distanceTo(point)*.68));
            Vec3d at=user.getEyePos().add(forward.multiply(reach)).subtract(up.multiply(.18*reach));
            if((user.getMainArm()==Arm.LEFT) != ((swing&1)!=0))side=side.multiply(-1);
            Sheet cut=(swing&2)==0?Sheet.CHOP:Sheet.SWEEP;
            return new ArmamentFx(world,cut,at,side,up,reach*(crit?.66:.60),tick,ground);
        }

        if(crit)point=point.add(0,victim==null?.9:victim.getHeight()*.55,0);
        Vec3d dir=attacker==null?new Vec3d(0,0,1):point.subtract(attacker.getEyePos());
        double distance=dir.length();
        Vec3d forward=distance<.001?new Vec3d(0,0,1):dir.normalize();
        Vec3d right=forward.crossProduct(new Vec3d(0,1,0)).normalize();
        if(right.lengthSquared()<.001)right=new Vec3d(1,0,0);
        Vec3d up=right.crossProduct(forward).normalize();
        double radius=crit && victim!=null?victim.getWidth()*.5:0;
        Vec3d at=point.subtract(forward.multiply(Math.min(distance*.55,radius+.06)));
        Sheet shape=kind==SwordImpact.BLOCK?Sheet.GUARD:crit?Sheet.CRIT:Sheet.PUNCH;
        double width=Math.min(crit?1.43:.85,Math.max(.32,.62*(distance-radius)));
        if(((hit.attacker()^hit.victim())&1)!=0)right=right.multiply(-1);
        return new ArmamentFx(world,shape,at,right,up,width,tick,ground);
    }

    boolean expired(ClientWorld current,int tick){
        return current!=world || tick-born>=Math.max(sheet.ticks,ground==null?0:8)+2;
    }

    void draw(MatrixStack.Entry m,VertexConsumerProvider buffers,ClientWorld current,
              Vec3d eye,int tick,float dt){
        if(current!=world || center.squaredDistanceTo(eye)>48*48)return;
        float elapsed=tick-born+dt;
        // A hit received just before END_CLIENT_TICK must still show cell zero.
        if(firstSample<0)firstSample=Math.min(2,elapsed);
        float age=Math.max(0,elapsed-firstSample);
        if(ground!=null && age<8)ground.drawCritical(m,buffers,eye,(int)age);
        if(age>=sheet.ticks)return;

        int frame=Math.min(sheet.frames-1,(int)(age*sheet.frames/sheet.ticks));
        boolean slash=sheet==Sheet.CHOP || sheet==Sheet.SWEEP;
        double scale=slash?1:.84+.16*Ritual.ease(age/2.5f);
        Vec3d at=center.subtract(eye);
        Vec3d a=at.add(across.multiply(scale)),b=at.subtract(across.multiply(scale));
        Vec3d h=vertical.multiply(scale);
        var out=buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(HakiPalette.texture(sheet.texture)));
        Dominion.tile(m,out,a.add(h),b.add(h),b.subtract(h),a.subtract(h),
                0,(frame+.002f)/sheet.frames,1,(frame+.998f)/sheet.frames,0xffffffff);
    }
}
