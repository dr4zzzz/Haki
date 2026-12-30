package io.github.dr4zzzz.haki;

import java.util.*;
import net.minecraft.client.render.*;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.util.math.MatrixStack;

/** Use the actual sword sprite as the mask for both the kneel and normal held-item passes. */
public final class Blade {
    private static final int WEST=1, EAST=2, NORTH=4, SOUTH=8, JOIN=16;
    private record Pixel(float x,float y,float size,float along,int sides,float u,float v) {}
    private static final Map<SpriteContents,List<Pixel>> masks=new WeakHashMap<>();

    private static List<Pixel> mask(SpriteContents sprite) {
        int n=sprite.getWidth();
        if (n!=sprite.getHeight() || n<8 || n>64) return List.of();
        int tip=Integer.MIN_VALUE, butt=Integer.MAX_VALUE;
        for (int y=0;y<n;y++) for (int x=0;x<n;x++) {
            if (sprite.isPixelTransparent(0,x,y)) continue;
            tip=Math.max(tip,x-y);
            butt=Math.min(butt,x-y);
        }
        if (tip<n/3 || tip<=butt) return List.of();
        List<Pixel> pixels=new ArrayList<>();
        float size=16f/n;
        for (int v=0;v<n;v++) for (int u=0;u<n;u++) {
            if (sprite.isPixelTransparent(0,u,v)) continue;
            int sides=0;
            if (u==0 || sprite.isPixelTransparent(0,u-1,v)) sides|=WEST;
            if (u==n-1 || sprite.isPixelTransparent(0,u+1,v)) sides|=EAST;
            if (v==0 || sprite.isPixelTransparent(0,u,v-1)) sides|=NORTH;
            if (v==n-1 || sprite.isPixelTransparent(0,u,v+1)) sides|=SOUTH;
            if ((sides&(NORTH|WEST))==0 && sprite.isPixelTransparent(0,u-1,v-1)) sides|=JOIN;
            float along=(tip-u+v)/(float)(tip-butt);
            pixels.add(new Pixel((u+0.5f)*size-8,8-(v+0.5f)*size,size,along,sides,
                    (u+0.5f)/n,(v+0.5f)/n));
        }
        return pixels;
    }

    // Keep the original material on both faces. Only cut a narrow channel on the
    // exposed stair steps of the upper-left cutting edge in item space.
    public static boolean draw(BakedModel original,MatrixStack m,VertexConsumerProvider buffers,
                               int light,float progress,float age,boolean glint) {
        if (progress<=0 || original.hasDepth() || original.isBuiltin()) return false;
        var sprite=original.getParticleSprite();
        var pixels=masks.computeIfAbsent(sprite.getContents(),Blade::mask);
        if (pixels.isEmpty()) return false;
        float front=Math.min(1,progress);
        var entry=m.peek();
        for (int pass=0;pass<2;pass++) {
            boolean ink=pass==1;
            var out=ink ? buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(Coating.FLECK))
                    : net.minecraft.client.render.item.ItemRenderer.getItemGlintConsumer(buffers,
                            RenderLayer.getEntityCutoutNoCull(sprite.getAtlasId()),true,glint);
            for (var p:pixels) {
                int edge=p.along<=front ? p.sides&(WEST|NORTH|JOIN) : 0;
                if (ink && edge==0) continue;
                float r=p.size/32, x=p.x/16, y=p.y/16, z=1f/32;
                float width=Math.min(r*1.5f,(0.62f-0.36f*Ritual.ease((p.along-0.53f)/0.27f))/16);
                float l=x-r, b=y-r, right=x+r, top=y+r;
                float leftCut=(edge&WEST)!=0 ? l+width : l;
                float topCut=(edge&NORTH)!=0 ? top-width : top;
                if (!ink) {
                    float u=sprite.getMinU()+(sprite.getMaxU()-sprite.getMinU())*p.u;
                    float v=sprite.getMinV()+(sprite.getMaxV()-sprite.getMinV())*p.v;
                    if (edge==JOIN) {
                        panel(entry,out,l,b,right,top-width,u,v,light,0xffffffff);
                        panel(entry,out,l+width,top-width,right,top,u,v,light,0xffffffff);
                    } else panel(entry,out,leftCut,b,right,topCut,u,v,light,0xffffffff);
                    int bare=p.sides & ~edge;
                    if ((bare&WEST)!=0) face(entry,out,l,y,0,0,0,z,0,r,0,u,v,light,0xffffffff);
                    if ((bare&EAST)!=0) face(entry,out,right,y,0,0,0,-z,0,r,0,u,v,light,0xffffffff);
                    if ((bare&NORTH)!=0) face(entry,out,x,top,0,r,0,0,0,0,-z,u,v,light,0xffffffff);
                    if ((bare&SOUTH)!=0) face(entry,out,x,b,0,r,0,0,0,0,z,u,v,light,0xffffffff);
                    continue;
                }
                // A bright vein runs toward the grip, fading into a darker trace there.
                float head=front<1 ? front : (age%52)/35f-0.15f;
                float heat=Ritual.ease(1-Math.abs(head-p.along)/0.16f);
                int red=(int)((162-65*p.along)+heat*88);
                int color=0xff000000|(red<<16)|0x091b;
                int black=0xff0c050a, glow=LightmapTextureManager.MAX_LIGHT_COORDINATE;
                float line=width*0.46f;
                if (edge==JOIN) {
                    panel(entry,out,l,top-line,l+line,top,0.5f,0.5f,glow,color);
                    panel(entry,out,l+line,top-width,l+width,top,0.5f,0.5f,light,black);
                    panel(entry,out,l,top-width,l+line,top-line,0.5f,0.5f,light,black);
                }
                if ((edge&WEST)!=0) {
                    panel(entry,out,l,b,l+line,top,0.5f,0.5f,glow,color);
                    panel(entry,out,l+line,b,leftCut,top,0.5f,0.5f,light,black);
                    face(entry,out,l,y,0,0,0,z,0,r,0,0.5f,0.5f,glow,color);
                }
                if ((edge&NORTH)!=0) {
                    panel(entry,out,leftCut,top-line,right,top,0.5f,0.5f,glow,color);
                    panel(entry,out,leftCut,topCut,right,top-line,0.5f,0.5f,light,black);
                    face(entry,out,x,top,0,r,0,0,0,0,-z,0.5f,0.5f,glow,color);
                }
            }
        }
        return true;
    }

    private static void panel(MatrixStack.Entry m,VertexConsumer out,float l,float b,float r,float t,
                              float u,float v,int light,int color) {
        float x=(l+r)/2,y=(b+t)/2,w=(r-l)/2,h=(t-b)/2;
        face(m,out,x,y,1f/32,w,0,0,0,h,0,u,v,light,color);
        face(m,out,x,y,-1f/32,-w,0,0,0,h,0,u,v,light,color);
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
