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
                             VertexConsumerProvider buffers, int light, boolean silhouette) {
        if (silhouette) {
            part.render(m,buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE)),
                    LightmapTextureManager.MAX_LIGHT_COORDINATE,OverlayTexture.DEFAULT_UV,0xff090609);
            return;
        }
        part.render(m,buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(player.getSkinTextures().texture())),
                light,OverlayTexture.DEFAULT_UV);
    }

    public static void draw(AbstractClientPlayerEntity player, float t, MatrixStack m,
                            VertexConsumerProvider buffers, int light) {
        pose(player,t,m,buffers,light,false,Ritual.facing,Ritual.side,Ritual.conquering,Ritual.sword,-1);
    }

    static void preview(AbstractClientPlayerEntity player,float t,MatrixStack m,
                        VertexConsumerProvider buffers,float facing,net.minecraft.item.ItemStack blade) {
        pose(player,t,m,buffers,LightmapTextureManager.MAX_LIGHT_COORDINATE,false,facing,1,true,blade,-1);
    }

    public static void brace(AbstractClientPlayerEntity player,float charge,float delta,MatrixStack m,
                             VertexConsumerProvider buffers,int light) {
        pose(player,player.age+delta,m,buffers,light,false,player.getYaw(delta),1,true,
                net.minecraft.item.ItemStack.EMPTY,charge);
    }

    private static void pose(AbstractClientPlayerEntity player, float t, MatrixStack m,
                             VertexConsumerProvider buffers, int light, boolean silhouette,float facing,int side,
                             boolean conquer,net.minecraft.item.ItemStack weapon,float charge) {
        boolean leap=charge>=0;
        float bend = Ritual.ease(t/14) * Ritual.ease(((conquer ? Conqueror.ROOM_TICKS : Ritual.END)-3-t)/9);
        if (leap) bend=charge;
        float hip = 12+6*bend, lean = (leap ? 0.66f : 0.21f)*bend;
        float neck = hip-12*MathHelper.cos(lean), z = -12*MathHelper.sin(lean);
        boolean slim = player.getSkinTextures().model() == SkinTextures.Model.SLIM;
        m.push();
        if (!silhouette) {
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180-facing));
        m.scale(-0.9375f,-0.9375f,0.9375f);
        m.translate(0,-1.5,0);
        }
        skin(place(box("body",16,16,-4,0,-2,8,12,4,0),0,neck,z,lean),player,m,buffers,light,silhouette);
        var coat=place(box("coat",16,32,-4,0,-2,8,12,4,0.25f),0,neck,z,lean);
        skin(coat,player,m,buffers,light,silhouette);
        boolean armed=Coating.active(player);
        int elapsed=Coating.elapsed(player);
        if (armed && !silhouette)
            Coating.collar(coat,true,m,buffers,light,
                    conquer ? Ritual.ease((elapsed-15)/8f) : Ritual.ease((t-51)/8));
        float bow = bend*(leap ? -0.12f : 0.48f);
        skin(place(box("head",0,0,-4,-8,-4,8,8,8,0),0,neck,z,bow),player,m,buffers,light,silhouette);
        skin(place(box("hat",32,0,-4,-8,-4,8,8,8,0.5f),0,neck,z,bow),player,m,buffers,light,silhouette);

        for (int sign : new int[]{-1,1}) {
            boolean left = sign == 1, sword = sign == -side;
            // Six pixels per leg segment. Keep the forward foot on the floor.
            float thigh = leap ? -(float)Math.acos(1-bend*0.5f) : sword ? 0.84f*bend : -(float)Math.acos(1-bend);
            float knee = hip+6*MathHelper.cos(thigh);
            float kz = 6*MathHelper.sin(thigh);
            float shin = leap ? -thigh : sword ? (float)Math.acos(MathHelper.clamp((24-knee)/6,0,1)) : 0;
            for (int layer=0;layer<2;layer++) {
                int u = left ? (layer==0 ? 16 : 0) : 0;
                int v = left ? 48 : 16+16*layer;
                float pad = layer*0.23f;
                String id = sign+"leg"+layer;
                skin(place(box(id+"a",u,v,-2,0,-2,4,6,4,pad),sign*2,hip,0,thigh),player,m,buffers,light,silhouette);
                skin(place(box(id+"b",u,v+6,-2,0,-2,4,6,4,pad),sign*2,knee,kz,shin),player,m,buffers,light,silhouette);
            }
            int w = slim ? 3 : 4;
            float ax = sign*5, ay = neck+(slim ? 2.5f : 2);
            float pitch = leap ? bend*(left ? 1.22f : -0.42f) : sword ? -0.53f-0.88f*bend : -0.55f*bend;
            float offset = left ? -1 : 1-w;
            String id = sign+"arm"+w;
            ModelPart arm = place(box(id,left?32:40,left?48:16,offset,-2,-2,w,12,4,0),ax,ay,z,pitch);
            skin(arm,player,m,buffers,light,silhouette);
            skin(place(box(id+"s",left?48:40,left?48:32,offset,-2,-2,w,12,4,0.25f),
                    ax,ay,z,pitch),player,m,buffers,light,silhouette);
            float progress = (t-(sword ? 35 : 37))/(sword ? 19 : 18);
            if (conquer && armed && !silhouette)
                Coating.paint(arm,left,slim,true,m,buffers,light,elapsed,Math.min(15,elapsed*16/20));
            if (!conquer && !silhouette && progress >= 0) {
                Coating.paint(arm,left,slim,true,m,buffers,light,(int)t,
                        Math.min(15,(int)(progress*15)));
                m.push();
                arm.rotate(m);
                m.translate(sign*(slim ? 0.5f : 1f)/16,0,0);
                current(m,buffers,progress,10,12,slim?2.05f:2.55f,2.55f,sign*7);
                m.pop();
            }
            if (sword && !leap) {
                float gripY = ay+8.7f*MathHelper.cos(pitch);
                float gripZ = z+8.7f*MathHelper.sin(pitch);
                blade(player,m,buffers,light,sign*(slim?5.5f:6),gripY,gripZ,bend,t,silhouette,conquer,weapon);
            }
        }
        m.pop();
    }

    private static void blade(AbstractClientPlayerEntity player, MatrixStack m, VertexConsumerProvider buffers,
                              int light,float x,float y,float z,float bend,float t,boolean silhouette,boolean conquer,net.minecraft.item.ItemStack weapon) {
        m.push();
        m.translate(x/16,y/16,z/16);
        m.multiply(RotationAxis.POSITIVE_X.rotation(-1.24f*(1-bend)));
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90));
        float scale = MathHelper.lerp(bend,1f,(24-y)/16.25f);
        m.scale(scale,scale,scale);
        if (silhouette) {
            var ink = buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE));
            box("blackBlade",0,0,-1.15f,2,-0.6f,2,14,1,0.15f)
                    .render(m,ink,light,OverlayTexture.DEFAULT_UV,0xff090609);
            box("blackGuard",0,0,-3.5f,2,-0.6f,7,1,1,0.15f)
                    .render(m,ink,light,OverlayTexture.DEFAULT_UV,0xff090609);
            box("blackHilt",0,0,-0.5f,-4,-0.6f,1,6,1,0.15f)
                    .render(m,ink,light,OverlayTexture.DEFAULT_UV,0xff090609);
            m.pop();
            return;
        }
        m.push();
        m.translate(0,5.65/16,0);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(45));
        var held=conquer ? weapon : player.getMainHandStack();
        var items=MinecraftClient.getInstance().getItemRenderer();
        float age=conquer ? Coating.elapsed(player) : t;
        float progress=conquer ? age/22f : (t-13)/22f;
        if (!Coating.active(player) || !held.isIn(net.minecraft.registry.tag.ItemTags.SWORDS)
                || !Blade.draw(items.getModel(held,player.getWorld(),player,0),m,buffers,light,progress,age))
            items.renderItem(held,ModelTransformationMode.NONE,light,OverlayTexture.DEFAULT_UV,m,buffers,player.getWorld(),0);
        m.pop();
        if (!conquer) current(m,buffers,(t-13)/22f,16,16,1.8f,1.1f,0);
        m.pop();
    }

    // A wave made of individually moving cubes in blade or arm coordinates.
    // The leading sparks are crimson, the trailing particles cool to charcoal.
    private static void current(MatrixStack m, VertexConsumerProvider buffers, float progress,
                                float bottom,float length,float rx,float rz,int seed) {
        if (progress < 0 || progress > 1.32f) return;
        var out = buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE));
        ModelPart mote = box("mote",0,0,-0.5f,-0.5f,-0.5f,1,1,1,0);
        for (int i=0;i<42;i++) {
            float phase = (i*0.618034f + progress*1.8f) % 1;
            float trail = phase*0.30f;
            float u = progress-trail;
            if (u < 0 || u > 1) continue;
            float angle = i*2.39996f + seed + u*4.2f;
            float spread = 0.2f + 0.75f*phase;
            float x = MathHelper.cos(angle)*(rx+spread);
            float z = MathHelper.sin(angle)*(rz+spread);
            float y = bottom-length*u;
            float size = (0.33f+0.11f*(i%5))*MathHelper.sin(phase*3.14159f);
            size *= Ritual.ease((1-u)*12);
            if (size < 0.04f) continue;
            float heat = (1-phase)*(1-phase);
            int red = 12 + (int)(225*heat);
            int color = 0xff000000 | (red<<16) | ((6+(int)(13*heat))<<8) | (10+(int)(22*heat));
            m.push();
            m.translate(x/16,y/16,z/16);
            m.multiply(RotationAxis.POSITIVE_Z.rotation(angle+phase));
            m.scale(size,size*1.4f,size);
            mote.render(m,out,LightmapTextureManager.MAX_LIGHT_COORDINATE,OverlayTexture.DEFAULT_UV,color);
            m.pop();
        }
    }
}
