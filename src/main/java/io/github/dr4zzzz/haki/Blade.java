package io.github.dr4zzzz.haki;

import java.util.*;
import net.minecraft.client.render.*;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.util.math.MatrixStack;

/** Use the actual sword sprite as the mask for both the kneel and normal held-item passes. */
public final class Blade {
    private record Pixel(float x,float y,float size,float along,int shade,boolean edge,int sides,float u,float v) {}
    private record Mask(List<Pixel> pixels,float tip) {}
    private static final Map<SpriteContents,Mask> masks=new WeakHashMap<>();
    private static final net.minecraft.util.Identifier ARC=Dominion.texture("blade_arc");
    // Choreography shared with tools/vfx/armament.cjs. Catch at the tip,
    // brace around the midpoint, then snap the rest of the way to the guard.
    private static final float[] FRONT={
        -1,-1,0,.025f,.065f,.12f,.19f,.27f,.34f,.4f,.44f,.46f,.48f,.52f,.59f,.68f,.79f,.88f,.95f,1
    };

    private static Mask mask(SpriteContents sprite) {
        int n=sprite.getWidth();
        if (n!=sprite.getHeight() || n<8 || n>64) return new Mask(List.of(),0);
        int grid=n;
        float size=16f/grid;
        List<Pixel> pixels=new ArrayList<>();
        float tip=0;
        for (int v=0;v<n;v++) for (int u=v+1;u<n;u++)
            if (!sprite.isPixelTransparent(0,u,v)) tip=Math.max(tip,(u-v)*size);
        if (tip<7) return new Mask(List.of(),0);
        for (int j=0;j<grid;j++) for (int i=0;i<grid;i++) {
            int u=(int)((i+0.5)*n/grid), v=(int)((j+0.5)*n/grid);
            if (sprite.isPixelTransparent(0,u,v)) continue;
            float x=(i+0.5f)*size-8, y=8-(j+0.5f)*size;
            // Walk across the blade at a fixed distance from the tip. The northwest
            // half is the cutting edge. Give the centre texel to ink on odd widths.
            int front=0,back=0;
            while (u>front && v>front && !sprite.isPixelTransparent(0,u-front-1,v-front-1)) front++;
            while (u+back+1<n && v+back+1<n && !sprite.isPixelTransparent(0,u+back+1,v+back+1)) back++;
            float along=(tip-(x+y))/(tip+4);
            if (front>back || Math.abs(x-y)>4 || (front+back+1)*size>4.5f) along=2;
            boolean edge=u==0 || v==0 || sprite.isPixelTransparent(0,u-1,v)
                    || sprite.isPixelTransparent(0,u,v-1);
            // Faceted iron-black bevel. Leave the back of the sprite and grip intact.
            int shade=front==back ? 0xff0b0811 : 0xff19131f;
            if (edge) {
                int facet=(int)(along*17);
                shade=switch (facet) {
                    case 0,1,6,13,16 -> 0xff670e24;
                    case 2,5,12,15 -> 0xff330d20;
                    case 3,10 -> 0xff2e2333;
                    default -> 0xff100a19;
                };
            }
            int sides=0;
            if (u==0 || sprite.isPixelTransparent(0,u-1,v)) sides|=1;
            if (u==n-1 || sprite.isPixelTransparent(0,u+1,v)) sides|=2;
            if (v==0 || sprite.isPixelTransparent(0,u,v-1)) sides|=4;
            if (v==n-1 || sprite.isPixelTransparent(0,u,v+1)) sides|=8;
            pixels.add(new Pixel(x,y,size,along,shade,edge,sides,(u+0.5f)/n,(v+0.5f)/n));
        }
        return new Mask(pixels,tip);
    }

    /** The red belongs to Advanced Armament. Normal Armament wears muted purple in its place. */
    private static int tone(int red,boolean advanced) {
        if (advanced) return HakiPalette.accent(red);
        return switch (red) {
            case 0xff96112d -> 0xff4e3f66;
            case 0xff670e24 -> 0xff43355a;
            default -> 0xff2c213c;
        };
    }

    // Replace the generated sword once. Bare and coated cells are disjoint, and
    // only exterior edges have side walls, so no vanilla faces compete for depth.
    public static boolean draw(BakedModel original,MatrixStack m,VertexConsumerProvider buffers,
                               int light,float progress,float age,boolean glint,boolean advanced) {
        if (progress<0 || original.hasDepth() || original.isBuiltin()) return false;
        var sprite=original.getParticleSprite();
        var mask=masks.computeIfAbsent(sprite.getContents(),Blade::mask);
        var pixels=mask.pixels;
        if (pixels.isEmpty()) return false;
        int tick=(int)(progress*22+.0001f);
        float front=FRONT[Math.min(tick,FRONT.length-1)];
        int beat=((int)age+41)%62;
        int frame=tick<26 ? tick : beat<6 ? 26+beat : -1;
        var entry=m.peek();
        var base=net.minecraft.client.render.item.ItemRenderer.getItemGlintConsumer(buffers,
                RenderLayer.getEntityCutoutNoCull(sprite.getAtlasId()),true,glint);
        for (var p:pixels) if (p.along>front) {
            float u=sprite.getMinU()+(sprite.getMaxU()-sprite.getMinU())*p.u;
            float v=sprite.getMinV()+(sprite.getMaxV()-sprite.getMinV())*p.v;
            cell(entry,base,p,u,v,light,0xffffffff);
        }
        var out=buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(Coating.FLECK));
        for (var p:pixels) {
            if (p.along>front) continue;
            int color=p.shade;
            if (color==0xff670e24 || color==0xff330d20) color=tone(color,advanced);
            boolean hot=tick<=19 && front-p.along<.062f;
            if (hot) color=tone(p.edge?0xff96112d:0xff330d20,advanced);
            cell(entry,out,p,0.5f,0.5f,hot && advanced ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light,color);
        }
        if (advanced && frame>=0) {
            var effect=buffers.getBuffer(RenderLayer.getEntityCutout(HakiPalette.texture(ARC)));
            arc(entry,effect,mask.tip,frame,1);
            arc(entry,effect,mask.tip,frame,-1);
        }
        return true;
    }

    // One outward-facing cutout per face, aligned to the sprite's cutting edge.
    // Fit the authored tip to each blade while keeping the guard at x+y = -4.
    private static void arc(MatrixStack.Entry m,VertexConsumer out,float tip,int frame,int side) {
        float scale=(tip+4)/19, z=side*(1/32f+.001f);
        float center=(scale-1)*2/16;
        float top=(frame+.0001f)/32, bottom=(frame+.9999f)/32;
        for (int i=0;i<4;i++) {
            int x=(i==0 || i==3)?side:-side, y=i<2?1:-1;
            out.vertex(m,center+x*.625f*scale,center+y*.625f*scale,z)
                    .color(0xffffffff).texture(x<0?0:1,y>0?top:bottom)
                    .overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                    .normal(m,0,0,side);
        }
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
