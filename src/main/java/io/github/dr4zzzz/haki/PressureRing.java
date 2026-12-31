package io.github.dr4zzzz.haki;

import java.util.*;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/** Square pixels in a fixed plane normal to travel. Only the outside and
 * inside steps have a lip, so a ring is still visible from directly beside it. */
final class PressureRing {
    private static final RenderLayer INK=RenderLayer.getEntityCutoutNoCull(Identifier.of("haki","textures/entity/fleck.png"));
    private record Strip(int x,int y,int count,int ink){}
    private record Edge(int x,int y,int dx,int dy){}
    private record Sprite(List<Strip> strips,List<Edge> edges){}
    private static final List<Sprite> FRAMES=new ArrayList<>();
    private static final int N=24, CENTER=N/2+1;
    static {
        for(int frame=0;frame<8;frame++){
            int[][] pixels=new int[N+2][N+2];
            double r=10+frame*.16;
            for(int y=1;y<=N;y++) for(int x=1;x<=N;x++){
                double a=x-CENTER+.5,b=y-CENTER+.5,d=r-Math.hypot(a,b);
                int sector=(int)((Math.atan2(b,a)+Math.PI)*6);
                int tooth=sector*13%17;
                if(d>=0 && d<1.85-.105*frame && (frame<5 || tooth>2*(frame-5)))
                    pixels[y][x]=d<1?0xfffaf8ed:0xffcbc9ce;
                if(d>3 && d<4 && tooth>8+frame) pixels[y][x]=0xffb5b3bf;
            }
            List<Strip> strips=new ArrayList<>();
            List<Edge> edges=new ArrayList<>();
            for(int y=1;y<=N;y++) for(int x=1;x<=N;x++){
                int color=pixels[y][x];
                if(color==0)continue;
                if(pixels[y][x-1]!=color){
                    int end=x+1;
                    while(pixels[y][end]==color)end++;
                    strips.add(new Strip(x-CENTER,y-CENTER,end-x,color));
                }
                if(pixels[y][x-1]==0)edges.add(new Edge(x-CENTER,y-CENTER,0,1));
                if(pixels[y][x+1]==0)edges.add(new Edge(x-CENTER+1,y-CENTER,0,1));
                if(pixels[y-1][x]==0)edges.add(new Edge(x-CENTER,y-CENTER,1,0));
                if(pixels[y+1][x]==0)edges.add(new Edge(x-CENTER,y-CENTER+1,1,0));
            }
            FRAMES.add(new Sprite(strips,edges));
        }
    }

    static void draw(MatrixStack.Entry m,VertexConsumerProvider buffers,Vec3d origin,Vec3d normal,float age){
        if(age<0 || age>=7)return;
        double t=age/7,r=.15+(normal.y<0?3.3:2.3)*t*(2-t),pixel=r/11;
        Vec3d u=normal.crossProduct(Math.abs(normal.z)<.95?new Vec3d(0,0,1):new Vec3d(1,0,0)).normalize();
        Vec3d v=normal.crossProduct(u).multiply(pixel);
        u=u.multiply(pixel);
        Vec3d lip=normal.multiply(-pixel*.82);
        var sprite=FRAMES.get((int)(8*t));
        var out=buffers.getBuffer(INK);
        for(var row:sprite.strips){
            Vec3d a=origin.add(u.multiply(row.x)).add(v.multiply(row.y));
            Vec3d b=a.add(u.multiply(row.count));
            Dominion.quad(m,out,a,b,b.add(v),a.add(v),row.ink);
        }
        for(var edge:sprite.edges){
            Vec3d a=origin.add(u.multiply(edge.x)).add(v.multiply(edge.y));
            Vec3d b=a.add(edge.dx==1?u:v);
            Dominion.quad(m,out,a,b,b.add(lip),a.add(lip),0xffb7b6c0);
        }
    }
}
