package io.github.dr4zzzz.haki;

import java.util.*;
import net.minecraft.client.render.*;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.util.math.MatrixStack;

/** Use the actual sword sprite as the mask for both the kneel and normal held-item passes. */
public final class Blade {
    private record Pixel(float x,float y,float size,float along,int shade,boolean edge) {}
    private static final Map<SpriteContents,List<Pixel>> masks=new WeakHashMap<>();

    private static List<Pixel> mask(SpriteContents sprite) {
        int n=sprite.getWidth();
        if (n!=sprite.getHeight() || n<8) return List.of();
        int grid=Math.min(64,n);
        float size=16f/grid;
        List<Pixel> pixels=new ArrayList<>();
        for (int j=0;j<grid;j++) for (int i=0;i<grid;i++) {
            int u=(int)((i+0.5)*n/grid), v=(int)((j+0.5)*n/grid);
            if (sprite.isPixelTransparent(0,u,v)) continue;
            float x=(i+0.5f)*size-8, y=8-(j+0.5f)*size;
            float along=(16-x-y)/22f;
            // Finish on the guard. Leave the grip and pommel in their original material.
            if (along>1 || Math.abs(x-y)>7) continue;
            boolean edge=u==0 || v==0 || sprite.isPixelTransparent(0,u-1,v)
                    || sprite.isPixelTransparent(0,u,v-1);
            int shade=edge ? 0xff343039 : x<y ? 0xff19191e : x==y ? 0xff060609 : 0xff0b0b0e;
            if (along>0.82f) shade=edge ? 0xff581221 : 0xff111115;
            pixels.add(new Pixel(x,y,size,along,shade,edge));
        }
        return pixels;
    }

    public static void draw(BakedModel original,MatrixStack m,VertexConsumerProvider buffers,
                            int light,float progress,float age) {
        if (progress<=0 || original.hasDepth() || original.isBuiltin()) return;
        var sprite=original.getParticleSprite().getContents();
        var pixels=masks.computeIfAbsent(sprite,Blade::mask);
        if (pixels.isEmpty()) return;
        var out=buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(Coating.FLECK));
        float front=Math.min(1,progress);
        float pulse=1.2f-(age%44)/22f;
        for (var p:pixels) {
            if (p.along>front) continue;
            int color=p.shade;
            boolean hot=false;
            if (front<1 && front-p.along<0.095f) {
                color=p.edge ? 0xffed142d : 0xff860b19;
                hot=true;
            } else if (p.edge && Math.abs(pulse-p.along)<0.12f) {
                color=Math.abs(pulse-p.along)<0.055f ? 0xffac1022 : 0xff520c19;
                hot=true;
            }
            Coating.block(m,out,p.x,p.y,0,p.size,p.size,1.055f,
                    hot ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light,color);
        }
    }
}
