package io.github.dr4zzzz.haki;

import java.util.*;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;

/** Cache exposed top faces at impact. The eye is only used for world-to-view translation. */
final class FloorStrike {
    private record Face(double x0,double z0,double x1,double z1,double y) {}
    private final List<Face> faces=new ArrayList<>();
    private final Vec3d origin;

    FloorStrike(ClientWorld world,Entity owner,Vec3d point){
        this(world,owner,point,false);
    }

    private static final double CRIT_RADIUS=1.65;
    static FloorStrike critical(ClientWorld world,Entity owner,Vec3d point){
        return new FloorStrike(world,owner,point,true);
    }

    private FloorStrike(ClientWorld world,Entity owner,Vec3d point,boolean critical){
        origin=point;
        double range=critical?CRIT_RADIUS:4.1;
        var floor=world.raycast(new RaycastContext(point.add(0,.02,0),point.add(0,critical?-1.5:-64,0),
                RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,owner));
        if(floor.getType()==HitResult.Type.MISS) return;
        double ground=floor.getPos().y;
        for(int x=MathHelper.floor(point.x-range);x<=MathHelper.floor(point.x+range);x++)
            for(int z=MathHelper.floor(point.z-range);z<=MathHelper.floor(point.z+range);z++){
                if(Math.abs(x+.5-point.x)>3.16 && Math.abs(z+.5-point.z)>3.16) continue;
                column(world,x,z,ground);
            }
    }

    // Split at collision-box edges, so a step can show ink on both treads
    // without a full square floating over the lower one.
    private void column(ClientWorld world,int x,int z,double ground){
        List<Box> boxes=new ArrayList<>();
        TreeSet<Double> xs=new TreeSet<>(),zs=new TreeSet<>();
        for(int y=MathHelper.floor(ground)-2;y<=MathHelper.floor(ground)+1;y++){
            var pos=new BlockPos(x,y,z);
            if(!world.isChunkLoaded(pos)) return;
            var state=world.getBlockState(pos);
            if(state.isAir()) continue;
            for(Box b:state.getCollisionShape(world,pos).getBoundingBoxes()){
                Box local=b.offset(0,y,0);
                if(local.maxY<ground-1.01 || local.minY>ground+1.01) continue;
                boxes.add(local);
                xs.add(b.minX);xs.add(b.maxX);zs.add(b.minZ);zs.add(b.maxZ);
            }
        }
        if(boxes.isEmpty()) return;
        for(double x0:xs) for(double z0:zs){
            Double x1=xs.higher(x0),z1=zs.higher(z0);
            if(x1==null || z1==null) continue;
            double top=Double.NEGATIVE_INFINITY;
            for(Box box:boxes)
                if(x0>=box.minX && x1<=box.maxX && z0>=box.minZ && z1<=box.maxZ)
                    top=Math.max(top,box.maxY);
            if(Math.abs(top-ground)>1.01) continue;
            faces.add(new Face(x+x0-origin.x,z+z0-origin.z,x+x1-origin.x,z+z1-origin.z,top));
        }
    }

    void draw(MatrixStack.Entry mat,VertexConsumerProvider buffers,Vec3d eye,float age,
              RenderLayer fault,RenderLayer burst){
        if(faces.isEmpty()) return;
        VertexConsumer out=buffers.getBuffer(fault);
        int f=Math.min(7,(int)(age*.8f));
        layer(mat,out,eye,4.1,-.68,2.73,f,0,.009,0xffffffff);
        layer(mat,out,eye,4.1,-.68,2.73,f,1,.014,0xffffffff);
        if(age<8){
            out=buffers.getBuffer(burst);
            layer(mat,out,eye,2.65,-.1,2.65,(int)age,0,.019,HakiPalette.lightning<0?0xffa282a0:0xffdedede);
            layer(mat,out,eye,2.65,-.1,2.65,(int)age,2,.024,HakiPalette.lightning<0?0xffa282a0:0xffdedede);
        }
    }

    void drawCritical(MatrixStack.Entry mat,VertexConsumerProvider buffers,Vec3d eye,int frame){
        if(faces.isEmpty())return;
        var layer=RenderLayer.getEntityCutoutNoCull(HakiPalette.texture(Dominion.texture("fault_crit")));
        layer(mat,buffers.getBuffer(layer),eye,CRIT_RADIUS,-CRIT_RADIUS,
                CRIT_RADIUS*2,frame,0,.012,0xffffffff);
    }

    // Clip each animation in the same XZ coordinate system for all observers.
    private void layer(MatrixStack.Entry mat,VertexConsumer out,Vec3d eye,double half,
                       double start,double length,int frame,int turn,double bias,int color){
        for(Face face:faces){
            double a=turn==1?face.z0:face.x0,b=turn==1?face.z1:face.x1;
            double c=turn==1?face.x0:turn==2?-face.z1:face.z0;
            double d=turn==1?face.x1:turn==2?-face.z0:face.z1;
            a=Math.max(-half,a);b=Math.min(half,b);
            c=Math.max(start,c);d=Math.min(start+length,d);
            if(b<=a || d<=c) continue;
            double y=face.y+bias;
            float left=(float)((a+half)/(2*half)),right=(float)((b+half)/(2*half));
            float v=(float)((frame+.002+.996*(start+length-d)/length)/8);
            float bottom=(float)((frame+.002+.996*(start+length-c)/length)/8);
            Dominion.tile(mat,out,vertex(eye,a,y,d,turn),vertex(eye,b,y,d,turn),
                    vertex(eye,b,y,c,turn),vertex(eye,a,y,c,turn),left,v,right,bottom,color);
        }
    }

    private Vec3d vertex(Vec3d eye,double a,double y,double b,int turn){
        return new Vec3d(origin.x+(turn==1?b:a)-eye.x,y-eye.y,
                origin.z+(turn==1?a:turn==2?-b:b)-eye.z);
    }
}
