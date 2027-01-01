package io.github.dr4zzzz.haki;

import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import org.joml.Quaternionf;

/** Draws the boxes in SquireShape. Everything above the iron foot leans; the helm also comes loose. */
final class SquireRenderer extends EntityRenderer<Squire> {
    private static final Identifier TEXTURE=Identifier.of("haki","textures/entity/iron_squire.png");
    SquireRenderer(EntityRendererFactory.Context context) {
        super(context);
        shadowRadius=.45f;
    }
    @Override public Identifier getTexture(Squire squire) { return TEXTURE; }

    @Override
    public void render(Squire s,float yaw,float delta,MatrixStack m,VertexConsumerProvider buffers,int light) {
        var scene=PunchScene.of(s);
        float face=MathHelper.lerpAngleDegrees(delta,s.prevYaw,s.getYaw());
        boolean print=s.printed();
        // After the punch the helm stays slightly crooked.
        double lean=0,sway=0,lift=0,tip=0,turn=print ? 12 : 0,tilt=print ? -3 : 0;
        if (scene!=null) {
            double t=scene.time(delta), b=t-PunchPose.BOOM;
            face=MathHelper.lerpAngleDegrees((float)PunchPose.ease(t/PunchPose.WIND),scene.squireYaw,scene.yaw+180);
            lean=PunchPose.lean(t);
            print=scene.printed || t>=PunchPose.HIT;
            if (!scene.printed) turn=tilt=0;
            if (t>=PunchPose.WIND && t<PunchPose.HOLD) sway=.5*Math.sin(t*5.1)*PunchPose.ease((t-PunchPose.WIND)/15);
            if (b>=0) {
                double back=PunchPose.ease((t-PunchPose.SETTLE)/9);
                lift=b<5 ? Math.min(3.6,b*1.2) : Math.max(0,3.6-(b-5)*.9);
                tip=-3*Math.min(b,4)*(1-back);
                turn=MathHelper.lerp(back,MathHelper.lerp(Math.min(1,b/6),turn,30*scene.helm),12);
                tilt=MathHelper.lerp(Math.min(1,b/6),tilt,-3);
            }
        }
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-face));
        var out=buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(TEXTURE));
        group(SquireShape.BASE,m,out,light);
        m.translate(0,3/16f,0);
        float w=s.knockAge+delta;
        if (scene==null && w<26) {
            // An ordinary hit: rock away from it and back.
            float way=(s.knockYaw-face)*MathHelper.RADIANS_PER_DEGREE;
            float angle=(float)(.26*Math.exp(-w/6)*Math.sin(w*.85));
            m.multiply(new Quaternionf().rotationAxis(angle,MathHelper.cos(way),0,MathHelper.sin(way)));
        }
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float)-lean));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float)sway));
        m.translate(0,-3/16f,0);
        group(SquireShape.BODY,m,out,light);
        group(SquireShape.HEAD,m,out,light);
        if (print) group(SquireShape.PRINT,m,out,light);
        m.translate(0,(28+lift)/16,-Math.min(.5,lift*.4)/16);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float)tip));
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float)turn));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float)tilt));
        m.translate(0,-28/16f,0);
        group(SquireShape.HELM,m,out,light);
        m.pop();
        super.render(s,yaw,delta,m,buffers,light);
    }

    private static void group(int group,MatrixStack m,VertexConsumer out,int light) {
        var e=m.peek();
        for (float[] b : SquireShape.BOXES) if (b[0]==group) {
            float x=b[1]/16,y=b[2]/16,z=b[3]/16,X=x+b[4]/16,Y=y+b[5]/16,Z=z+b[6]/16;
            side(e,out,light,b,7, 0,0,1,  x,Y,Z, X,Y,Z, X,y,Z, x,y,Z);
            if (b[6]==0) continue; // A flat cut-out.
            side(e,out,light,b,11,0,0,-1, X,Y,z, x,Y,z, x,y,z, X,y,z);
            side(e,out,light,b,15,-1,0,0, x,Y,z, x,Y,Z, x,y,Z, x,y,z);
            side(e,out,light,b,19,1,0,0,  X,Y,Z, X,Y,z, X,y,z, X,y,Z);
            side(e,out,light,b,23,0,1,0,  x,Y,z, X,Y,z, X,Y,Z, x,Y,Z);
            side(e,out,light,b,27,0,-1,0, x,y,Z, X,y,Z, X,y,z, x,y,z);
        }
    }
    // Corners run from the texture's top left, clockwise.
    private static void side(MatrixStack.Entry e,VertexConsumer out,int light,float[] b,int i,float nx,float ny,float nz,float... p) {
        float u=(b[i]+.01f)/SquireShape.SHEET,v=(b[i+1]+.01f)/SquireShape.SHEET;
        float U=(b[i]+b[i+2]-.01f)/SquireShape.SHEET,V=(b[i+1]+b[i+3]-.01f)/SquireShape.SHEET;
        for (int n=0;n<4;n++)
            out.vertex(e,p[n*3],p[n*3+1],p[n*3+2]).color(0xffffffff).texture(n==0 || n==3 ? u : U,n<2 ? v : V)
                    .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e,nx,ny,nz);
    }
}
