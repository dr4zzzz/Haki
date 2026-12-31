package io.github.dr4zzzz.haki;

import java.util.*;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/** Flat, double-sided pixel animation perpendicular to the pressure front. */
final class PressureRing {
    private static final RenderLayer INK=RenderLayer.getEntityTranslucent(Identifier.of("haki","textures/entity/fleck.png"));
    private record Strip(int x,int y,int count,int ink){}
    private static final List<List<Strip>> FRAMES=new ArrayList<>();
    static {
        // Keep the same angular groups throughout the burst. Each group peels
        // away at its own speed, leaving gaps without random per-tick noise.
        for(int frame=0;frame<8;frame++){
            List<Strip> strips=new ArrayList<>();
            double scatter=Math.max(0,frame-2)/5.0;
            for(int y=-13;y<13;y++){
                int start=-13,last=0;
                for(int x=-13;x<=13;x++){
                    double a=x+.5,b=y+.5;
                    int sector=(int)((Math.atan2(b,a)+Math.PI)*16/Math.PI);
                    int seed=(sector*11+sector/4*3)%19;
                    double radius=9+scatter*scatter*(1+seed*.13);
                    double d=radius-Math.hypot(a,b);
                    int ink=0;
                    if(d>=0 && d<1.65-.105*frame && seed>=Math.max(0,frame-3)*3)
                        ink=0x00f2f7fa | ((245-frame*frame*4)<<24);
                    else if(d>2.6 && d<3.65 && seed>8+frame)
                        ink=0x00cadbe3 | ((162-frame*20)<<24);
                    if(ink!=last){
                        if(last!=0)strips.add(new Strip(start,y,x-start,last));
                        start=x;
                        last=ink;
                    }
                }
            }
            FRAMES.add(strips);
        }
    }

    static void draw(MatrixStack.Entry m,VertexConsumerProvider buffers,Vec3d origin,Vec3d normal,float age){
        if(age<0 || age>=7)return;
        double t=age/7,r=.15+(normal.y<0?3.3:2.3)*t*(2-t),pixel=r/9;
        Vec3d u=normal.crossProduct(Math.abs(normal.z)<.95?new Vec3d(0,0,1):new Vec3d(1,0,0)).normalize();
        Vec3d v=normal.crossProduct(u).multiply(pixel);
        u=u.multiply(pixel);
        var sprite=FRAMES.get((int)(8*t));
        var out=buffers.getBuffer(INK);
        for(var row:sprite){
            Vec3d a=origin.add(u.multiply(row.x)).add(v.multiply(row.y));
            Vec3d b=a.add(u.multiply(row.count));
            Dominion.quad(m,out,a,b,b.add(v),a.add(v),row.ink);
        }
    }
}
