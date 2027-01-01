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

    // The same grid, sectors and peel order, heavier and in black with muted purple, for the Iron Squire.
    private static final List<List<Strip>> DARK=new ArrayList<>();
    static {
        for(int frame=0;frame<8;frame++){
            List<Strip> strips=new ArrayList<>();
            double scatter=Math.max(0,frame-2)/5.0;
            for(int y=-13;y<13;y++) for(int x=-13;x<13;x++){
                double a=x+.5,b=y+.5;
                int sector=(int)((Math.atan2(b,a)+Math.PI)*16/Math.PI);
                int seed=(sector*11+sector/4*3)%19;
                double d=9+scatter*scatter*(1+seed*.13)-Math.hypot(a,b);
                int ink=0;
                if(d>=0 && d<2.4-.14*frame && seed>=Math.max(0,frame-3)*3) ink=d<1.5 || frame>3 ? 0xff100a19 : 0xff1b1327;
                else if(d>3.3 && d<4.35 && seed>8+frame) ink=frame<4 ? 0xff4e3f66 : 0xff2c213c;
                if(ink!=0) strips.add(new Strip(x,y,1,ink));
            }
            DARK.add(strips);
        }
    }
    /** @param size final radius in blocks @param turn sixteenths of a half turn, so repeats peel differently */
    static void dark(MatrixStack.Entry m,VertexConsumerProvider buffers,Vec3d origin,Vec3d normal,double age,double size,int turn){
        if(age<0 || age>=7)return;
        double t=Math.min(1,(age+.35)/7),pixel=(.15+size*t*(2-t))/9;
        // Quarter turns only: the steps must stay level with the world.
        Vec3d side=normal.crossProduct(new Vec3d(0,1,0)).normalize(),up=side.crossProduct(normal);
        Vec3d u=(turn&1)==0 ? side : up, v=(turn&1)==0 ? up : side;
        if((turn&2)!=0) u=u.negate();
        if((turn&4)!=0) v=v.negate();
        u=u.multiply(pixel);
        v=v.multiply(pixel);
        var out=buffers.getBuffer(INK);
        for(var row:DARK.get(Math.min(7,(int)(8*t)))){
            Vec3d a=origin.add(u.multiply(row.x)).add(v.multiply(row.y)),b=a.add(u);
            Dominion.quad(m,out,a,b,b.add(v),a.add(v),row.ink);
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
