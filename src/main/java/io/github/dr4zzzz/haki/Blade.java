package io.github.dr4zzzz.haki;

import java.util.*;
import net.minecraft.client.render.*;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.util.math.MatrixStack;

/** Use the actual sword sprite as the mask for both the kneel and normal held-item passes. */
public final class Blade {
    private static final int WEST=1, EAST=2, NORTH=4, SOUTH=8;
    private record Pixel(float x,float y,float size,float along,int coat,int sides,float u,float v) {}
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
            float along=(tip-u+v)/(float)(tip-butt);
            // Measure inward in source texels. A typical 16px blade gets a red
            // outer step backed by a charcoal step, tapering to one on the grip.
            int reach=Math.max(1,Math.round((2.0f-Ritual.ease((along-0.54f)/0.22f))/size));
            int rim=Math.max(1,Math.round(0.85f/size));
            int depth=1;
            while (depth<=reach && u>=depth && v>=depth &&
                    !sprite.isPixelTransparent(0,u-depth,v) &&
                    !sprite.isPixelTransparent(0,u,v-depth)) depth++;
            boolean opposite=(sides&(SOUTH|EAST))!=0 && (sides&(NORTH|WEST))==0;
            int coat=depth>reach || opposite ? 0 : depth<=rim ? 1 : 2;
            pixels.add(new Pixel((u+0.5f)*size-8,8-(v+0.5f)*size,size,along,coat,sides,
                    (u+0.5f)/n,(v+0.5f)/n));
        }
        return pixels;
    }

    // Partition whole pixels between the sword and the coating. No coincident faces.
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
                boolean painted=p.coat!=0 && p.along<=front;
                if (painted!=ink) continue;
                float r=p.size/32, x=p.x/16, y=p.y/16, z=1f/32;
                float u=0.5f, v=0.5f;
                int color=0xffffffff, illumination=light;
                if (!ink) {
                    u=sprite.getMinU()+(sprite.getMaxU()-sprite.getMinU())*p.u;
                    v=sprite.getMinV()+(sprite.getMaxV()-sprite.getMinV())*p.v;
                } else {
                    float head=front<1 ? front : (age%52)/35f-0.15f;
                    float heat=Ritual.ease(1-Math.abs(head-p.along)/0.16f);
                    if (p.coat==1) {
                        int red=(int)(163-88*p.along+heat*90);
                        color=0xff000000|(red<<16)|0x0819;
                        illumination=LightmapTextureManager.MAX_LIGHT_COORDINATE;
                    } else color=heat>0.5f ? 0xff420918 : 0xff0a060d;
                }
                panel(entry,out,x-r,y-r,x+r,y+r,u,v,illumination,color);
                if ((p.sides&WEST)!=0) face(entry,out,x-r,y,0,0,0,z,0,r,0,u,v,illumination,color);
                if ((p.sides&EAST)!=0) face(entry,out,x+r,y,0,0,0,-z,0,r,0,u,v,illumination,color);
                if ((p.sides&NORTH)!=0) face(entry,out,x,y+r,0,r,0,0,0,0,-z,u,v,illumination,color);
                if ((p.sides&SOUTH)!=0) face(entry,out,x,y-r,0,r,0,0,0,0,z,u,v,illumination,color);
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
