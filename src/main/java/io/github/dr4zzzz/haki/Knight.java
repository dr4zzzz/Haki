package io.github.dr4zzzz.haki;

import java.util.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.*;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;

public final class Knight {
    private static final Map<String,ModelPart> mesh = new HashMap<>();
    private static final Identifier WHITE = Identifier.of("haki", "textures/entity/fleck.png");
    private static ModelPart box(String id, int u, int v, float x, float y, float z,
                                 int w, int h, int d, float pad) {
        ModelPart part = mesh.get(id);
        if (part == null) {
            ModelData data = new ModelData();
            data.getRoot().addChild("part", ModelPartBuilder.create().uv(u,v)
                    .cuboid(x,y,z,w,h,d,new Dilation(pad)), ModelTransform.NONE);
            part = TexturedModelData.of(data,64,64).createModel().getChild("part");
            mesh.put(id,part);
        }
        return part;
    }

    private static ModelPart place(ModelPart part, float x,float y,float z,float pitch) {
        part.setPivot(x,y,z);
        part.setAngles(pitch,0,0);
        return part;
    }

    private static void skin(ModelPart part, AbstractClientPlayerEntity player, MatrixStack m,
                             VertexConsumerProvider buffers, int light) {
        part.render(m,buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(player.getSkinTextures().texture())),
                light,OverlayTexture.DEFAULT_UV);
    }

    public static void draw(AbstractClientPlayerEntity player, float t, MatrixStack m,
                            VertexConsumerProvider buffers, int light) {
        float bend = Ritual.ease(t/14) * Ritual.ease((49-t)/9);
        float hip = 12+6*bend, lean = 0.21f*bend;
        float neck = hip-12*MathHelper.cos(lean), z = -12*MathHelper.sin(lean);
        boolean slim = player.getSkinTextures().model() == SkinTextures.Model.SLIM;
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180-Ritual.facing));
        m.scale(-0.9375f,-0.9375f,0.9375f);
        m.translate(0,-1.5,0);
        skin(place(box("body",16,16,-4,0,-2,8,12,4,0),0,neck,z,lean),player,m,buffers,light);
        skin(place(box("coat",16,32,-4,0,-2,8,12,4,0.25f),0,neck,z,lean),player,m,buffers,light);
        float bow = bend*0.48f;
        skin(place(box("head",0,0,-4,-8,-4,8,8,8,0),0,neck,z,bow),player,m,buffers,light);
        skin(place(box("hat",32,0,-4,-8,-4,8,8,8,0.5f),0,neck,z,bow),player,m,buffers,light);

        for (int sign : new int[]{-1,1}) {
            boolean left = sign == 1, sword = sign == -Ritual.side;
            // Six pixels per leg segment. Keep the forward foot on the floor.
            float thigh = sword ? 0.84f*bend : -(float)Math.acos(1-bend);
            float knee = hip+6*MathHelper.cos(thigh);
            float kz = 6*MathHelper.sin(thigh);
            float shin = sword ? (float)Math.acos(MathHelper.clamp((24-knee)/6,0,1)) : 0;
            for (int layer=0;layer<2;layer++) {
                int u = left ? (layer==0 ? 16 : 0) : 0;
                int v = left ? 48 : 16+16*layer;
                float pad = layer*0.23f;
                String id = sign+"leg"+layer;
                skin(place(box(id+"a",u,v,-2,0,-2,4,6,4,pad),sign*2,hip,0,thigh),player,m,buffers,light);
                skin(place(box(id+"b",u,v+6,-2,0,-2,4,6,4,pad),sign*2,knee,kz,shin),player,m,buffers,light);
            }
            int w = slim ? 3 : 4;
            float ax = sign*5, ay = neck+(slim ? 2.5f : 2);
            float pitch = sword ? -0.53f-0.88f*bend : -0.55f*bend;
            float offset = left ? -1 : 1-w;
            String id = sign+"arm"+w;
            ModelPart arm = place(box(id,left?32:40,left?48:16,offset,-2,-2,w,12,4,0),ax,ay,z,pitch);
            skin(arm,player,m,buffers,light);
            skin(place(box(id+"s",left?48:40,left?48:32,offset,-2,-2,w,12,4,0.25f),
                    ax,ay,z,pitch),player,m,buffers,light);
            float progress = (t-(sword ? 25 : 29))/11f;
            if (progress >= 0) Coating.paint(arm,left,slim,true,m,buffers,light,
                    (int)t,Math.min(15,(int)(progress*16)));
            if (sword) {
                float gripY = ay+8.7f*MathHelper.cos(pitch);
                float gripZ = z+8.7f*MathHelper.sin(pitch);
                blade(player,m,buffers,light,sign*(slim?5.5f:6),gripY,gripZ,bend,t);
            }
        }
        m.pop();
    }

    private static void blade(AbstractClientPlayerEntity player, MatrixStack m, VertexConsumerProvider buffers,
                              int light,float x,float y,float z,float bend,float t) {
        m.push();
        m.translate(x/16,y/16,z/16);
        m.multiply(RotationAxis.POSITIVE_X.rotation(-1.24f*(1-bend)));
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90));
        float scale = MathHelper.lerp(bend,1f,(24-y)/16.25f);
        m.scale(scale,scale,scale);
        m.push();
        m.translate(0,5.65/16,0);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(45));
        MinecraftClient.getInstance().getItemRenderer().renderItem(player.getMainHandStack(),
                ModelTransformationMode.NONE,light,OverlayTexture.DEFAULT_UV,m,buffers,player.getWorld(),0);
        m.pop();
        float amount = Ritual.ease((t-13)/12)*Ritual.ease((48-t)/7);
        if (amount > 0) {
            var vertices = buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE));
            int count = Math.min(16,(int)Math.ceil(16*amount));
            for (int i=0; i<count; i++) {
                int width = i==0 ? 1 : i==1 || i>=13 ? 2 : 3;
                var segment = box("edge"+width,0,0,-width/2f,0,-0.6f,width,1,1,0.14f);
                place(segment,0,15-i,0,0).render(m,vertices,light,OverlayTexture.DEFAULT_UV,
                        i==count-1 && count<16 ? 0xff660914 : 0xff09090c);
            }
        }
        m.pop();
    }
}
