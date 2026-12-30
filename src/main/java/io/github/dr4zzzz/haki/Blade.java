package io.github.dr4zzzz.haki;

import java.util.*;
import net.minecraft.client.render.*;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.util.math.MatrixStack;

/** Use the actual sword sprite as the mask for both the kneel and normal held-item passes. */
public final class Blade {
    private record Pixel(float x,float y,float size,float along,int shade,boolean edge,int sides,float u,float v) {}
    private static final Map<SpriteContents,List<Pixel>> masks=new WeakHashMap<>();

    private static List<Pixel> mask(SpriteContents sprite) {
        int n=sprite.getWidth();
        if (n!=sprite.getHeight() || n<8 || n>64) return List.of();
        int grid=n;
        float size=16f/grid;
        // In generated item UVs the sword points north-east. Measure from
        // the outermost opaque pixel so padding and handedness don't shift the cut.
        int tip=Integer.MIN_VALUE;
        for (int y=0;y<n;y++) for (int x=0;x<n;x++)
            if (!sprite.isPixelTransparent(0,x,y)) tip=Math.max(tip,x-y);
        if (tip<n/3) return List.of();
        List<Pixel> pixels=new ArrayList<>();
        for (int j=0;j<grid;j++) for (int i=0;i<grid;i++) {
            int u=(int)((i+0.5)*n/grid), v=(int)((j+0.5)*n/grid);
            if (sprite.isPixelTransparent(0,u,v)) continue;
            float x=(i+0.5f)*size-8, y=8-(j+0.5f)*size;
            float inset=(tip-(u-v))*size;
            float along=inset<5 && Math.abs(x-y)<=4 ? inset/5f : 2;
            int sides=0;
            if (u==0 || sprite.isPixelTransparent(0,u-1,v)) sides|=1;
            if (u==n-1 || sprite.isPixelTransparent(0,u+1,v)) sides|=2;
            if (v==0 || sprite.isPixelTransparent(0,u,v-1)) sides|=4;
            if (v==n-1 || sprite.isPixelTransparent(0,u,v+1)) sides|=8;
            // Red traces only the exposed point-facing faces, not one screen side.
            boolean edge=(sides&(2|4))!=0;
            int shade=edge ? 0xff920c21 : 0xff09070d;
            pixels.add(new Pixel(x,y,size,along,shade,edge,sides,(u+0.5f)/n,(v+0.5f)/n));
        }
        return pixels;
    }

    // Replace the generated sword once. Bare and coated cells are disjoint, and
    // only exterior edges have side walls, so no vanilla faces compete for depth.
    public static boolean draw(BakedModel original,MatrixStack m,VertexConsumerProvider buffers,
                               int light,float progress,float age) {
        if (progress<=0 || original.hasDepth() || original.isBuiltin()) return false;
        var sprite=original.getParticleSprite();
        var pixels=masks.computeIfAbsent(sprite.getContents(),Blade::mask);
        if (pixels.isEmpty()) return false;
        float front=Math.min(1,progress);
        float pulse=1.2f-(age%44)/22f;
        var entry=m.peek();
        var base=buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(sprite.getAtlasId()));
        for (var p:pixels) if (p.along>front) {
            float u=sprite.getMinU()+(sprite.getMaxU()-sprite.getMinU())*p.u;
            float v=sprite.getMinV()+(sprite.getMaxV()-sprite.getMinV())*p.v;
            cell(entry,base,p,u,v,light,0xffffffff);
        }
        var out=buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(Coating.FLECK));
        for (var p:pixels) {
            if (p.along>front) continue;
            int color=p.shade;
            boolean hot=p.edge;
            if (front<1 && front-p.along<0.095f) {
                color=p.edge ? 0xffed142d : 0xff860b19;
                hot=true;
            } else if (p.edge && Math.abs(pulse-p.along)<0.12f) {
                color=Math.abs(pulse-p.along)<0.055f ? 0xffac1022 : 0xff520c19;
                hot=true;
            }
            cell(entry,out,p,0.5f,0.5f,hot ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light,color);
        }
        return true;
    }

    private static void cell(MatrixStack.Entry m,VertexConsumer out,Pixel p,float u,float v,int light,int color) {
        float r=p.size/32, x=p.x/16,y=p.y/16,z=1f/32;
        face(m,out,x,y,z,r,0,0,0,r,0,u,v,light,color);
        face(m,out,x,y,-z,-r,0,0,0,r,0,u,v,light,color);
        if ((p.sides&1)!=0) face(m,out,x-r,y,0,0,0,z,0,r,0,u,v,light,color);
        if ((p.sides&2)!=0) face(m,out,x+r,y,0,0,0,-z,0,r,0,u,v,light,color);
        if ((p.sides&4)!=0) face(m,out,x,y+r,0,r,0,0,0,0,-z,u,v,light,color);
        if ((p.sides&8)!=0) face(m,out,x,y-r,0,r,0,0,0,0,z,u,v,light,color);
    }

    private static void face(MatrixStack.Entry m,VertexConsumer out,float x,float y,float z,
                             float ax,float ay,float az,float bx,float by,float bz,
                             float u,float v,int light,int color) {
        float nx=Math.signum(ay*bz-az*by),ny=Math.signum(az*bx-ax*bz),nz=Math.signum(ax*by-ay*bx);
        for (int i=0;i<4;i++) {
            int a=i==1 || i==2 ? 1 : -1, b=i<2 ? -1 : 1;
            out.vertex(m,x+a*ax+b*bx,y+a*ay+b*by,z+a*az+b*bz).color(color).texture(u,v)
                    .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(m,nx,ny,nz);
        }
    }
}
