package io.github.dr4zzzz.haki;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Pixel strips wrapped around the animated limb. Four texels per skin pixel.
 * Material and lightning never own the same texel, even during the leading edge. */
final class ArmWrap {
    private static final Identifier ARM=Dominion.texture("arm_ink"), SLIM=Dominion.texture("slim_ink");
    // Normal Armament: whole skin pixels, no lightning layer. The red sheets belong to Advanced.
    private static final Identifier PLAIN=Dominion.texture("normal_arm_ink"), PLAIN_SLIM=Dominion.texture("normal_slim_ink");
    private static final Identifier ARC=Dominion.texture("arm_arc"), THIN=Dominion.texture("slim_arc");

    static void draw(ModelPart pose, boolean left, boolean slim, boolean sleeve, MatrixStack matrices,
                     VertexConsumerProvider buffers, int light, int elapsed, int localAge, boolean low, boolean advanced) {
        if (localAge<0 || !pose.visible) return;
        int frame=localAge;
        if (frame>=24) {
            // Offset the fists so they never flash together during sustained use.
            int beat=(elapsed+(left?8:0)+41)%(low?19:62);
            frame=beat<7 ? 24+beat : 31;
        }
        matrices.push();
        pose.rotate(matrices);
        matrices.scale(1/16f,1/16f,1/16f);
        var entry=matrices.peek();
        wrap(entry,buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(advanced ? (slim?SLIM:ARM) : (slim?PLAIN_SLIM:PLAIN))),
                left,slim,sleeve,frame,light);
        if (advanced && frame!=31) {
            var arc=HakiPalette.texture(slim?THIN:ARC);
            wrap(entry,buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(arc)),
                    left,slim,sleeve,frame,LightmapTextureManager.MAX_LIGHT_COORDINATE);
        }
        matrices.pop();
    }

    /** The red of Advanced Armament on its own, or on top of its coat. Used for the look at the hand. */
    static void red(ModelPart pose,boolean left,boolean slim,boolean sleeve,MatrixStack matrices,
                    VertexConsumerProvider buffers,int light,HandPose.Red red) {
        matrices.push();
        pose.rotate(matrices);
        matrices.scale(1/16f,1/16f,1/16f);
        var entry=matrices.peek();
        // The last cell of the climb has holes for its own lightning. A finished coat has none.
        if (red.coat()>=0) wrap(entry,buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(slim?SLIM:ARM)),
                left,slim,sleeve,red.coat()>=23 ? 31 : red.coat(),light);
        var layer=RenderLayer.getEntityCutoutNoCull(HakiPalette.texture(slim?THIN:ARC));
        for (int cell : red.cells()) wrap(entry,buffers.getBuffer(layer),left,slim,sleeve,cell,LightmapTextureManager.MAX_LIGHT_COORDINATE);
        for (int cell : red.loose()) wrap(entry,buffers.getBuffer(layer),left,slim,sleeve,cell,LightmapTextureManager.MAX_LIGHT_COORDINATE,red.pad());
        matrices.pop();
    }

    private static void wrap(MatrixStack.Entry m,VertexConsumer out,boolean left,boolean slim,
                             boolean sleeve,int frame,int light) { wrap(m,out,left,slim,sleeve,frame,light,0); }
    private static void wrap(MatrixStack.Entry m,VertexConsumer out,boolean left,boolean slim,
                             boolean sleeve,int frame,int light,float off) {
        float sign=left?-1:1, pad=(sleeve?.265f:.016f)+off;
        float x0=sign*((slim?-2:-3)-pad), x1=sign*(1+pad);
        float y0=-2-pad, y1=10+pad, z=2+pad;
        int w=slim?12:16, row=frame*64;
        // Follow one continuous strip from the front around to the outer edge.
        panel(m,out,light,0,row,w,48, x0,y0,-z,x1,y1,-z,0,0,-1);
        panel(m,out,light,w,row,16,48, x1,y0,-z,x1,y1,z,sign,0,0);
        panel(m,out,light,w+16,row,w,48, x1,y0,z,x0,y1,z,0,0,1);
        panel(m,out,light,w*2+16,row,16,48, x0,y0,z,x0,y1,-z,-sign,0,0);
        panel(m,out,light,0,row+48,w,16, x0,y1,-z,x1,y1,z,0,1,0);
        panel(m,out,light,16,row+48,w,16, x0,y0,-z,x1,y0,z,0,-1,0);
    }

    // Sides run down the arm. The two caps run from front to back instead.
    private static void panel(MatrixStack.Entry m,VertexConsumer out,int light,int u,int v,int w,int h,
                              float x0,float y0,float z0,float x1,float y1,float z1,
                              float nx,float ny,float nz) {
        float a=(u+.002f)/64, b=(u+w-.002f)/64, c=(v+.002f)/2048, d=(v+h-.002f)/2048;
        point(m,out,x0,y0,z0,a,c,light,nx,ny,nz);
        point(m,out,x1,y0,ny==0?z1:z0,b,c,light,nx,ny,nz);
        point(m,out,x1,y1,z1,b,d,light,nx,ny,nz);
        point(m,out,x0,y1,ny==0?z0:z1,a,d,light,nx,ny,nz);
    }

    private static void point(MatrixStack.Entry m,VertexConsumer out,float x,float y,float z,
                              float u,float v,int light,float nx,float ny,float nz) {
        out.vertex(m,x,y,z).color(0xffffffff).texture(u,v)
                .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(m,nx,ny,nz);
    }
}
