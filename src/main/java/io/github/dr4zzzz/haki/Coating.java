package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.*;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.*;
import net.minecraft.util.Identifier;

public final class Coating {
    private static final Identifier INK = Identifier.of("haki", "textures/entity/ink.png");
    private static final Map<Integer, Integer> timers = new HashMap<>();
    private static final ModelPart[] parts = new ModelPart[8 * 16];
    static final Identifier FLECK = Identifier.of("haki", "textures/entity/fleck.png");
    static final ModelPart SPARK = spark();
    private static ModelPart spark() {
        var data = new ModelData();
        data.getRoot().addChild("spark", ModelPartBuilder.create().uv(0, 0)
            .cuboid(-0.5f, -0.5f, -0.5f, 1, 1, 1), ModelTransform.NONE);
        return TexturedModelData.of(data, 4, 4).createModel().getChild("spark");
    }

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Armament.State.ID, (state, ctx) ->
            ctx.client().execute(() -> {
                if (state.agePlusOne() <= 0) timers.remove(state.entityId());
                else {
                    timers.put(state.entityId(), state.agePlusOne());
                    var local = ctx.client().player;
                    if (local != null && local.getId() == state.entityId() && state.agePlusOne() == 1)
                        Ritual.begin(local);
                }
            }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> timers.clear());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world==null || client.isPaused()) return;
            timers.keySet().removeIf(id -> client.world.getEntityById(id)==null);
            timers.replaceAll((id,t) -> t+1);
        });
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer playerRenderer)
                helper.register(new Arms(playerRenderer));
        });
    }

    public static boolean active(LivingEntity player) {
        return player instanceof AbstractClientPlayerEntity && player.isAlive() && timers.containsKey(player.getId());
    }

    public static int elapsed(LivingEntity player) {
        return Math.max(0,timers.getOrDefault(player.getId(),1)-1);
    }

    // Two whole skin pixels across the shoulder, one along the outer chest.
    static void collar(ModelPart body,boolean jacket,MatrixStack m,VertexConsumerProvider buffers,
                       int light,float progress) {
        if (!body.visible || progress<=0) return;
        m.push();
        body.rotate(m);
        float pad=jacket ? 0.25f : 0;
        float col=(8+2*pad)/8, row=(12+2*pad)/12;
        var out=buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(FLECK));
        for (int sign=-1;sign<=1;sign+=2) {
            int rows=Math.min(4,(int)(progress*4+0.5f));
            for (int i=0;i<rows;i++) {
                float w=(i<2 && progress>=0.5f ? 2 : 1)*col;
                block(m,out,sign*(4+pad+0.015f-w/2),-pad+(i+0.5f)*row,0,
                        w,row,4+2*pad+0.04f,light,0xff0b0b0e);
            }
        }
        m.pop();
    }

    static void block(MatrixStack m,VertexConsumer out,float x,float y,float z,
                      float w,float h,float d,int light,int color) {
        m.push();
        m.translate(x/16,y/16,z/16);
        m.scale(w,h,d);
        SPARK.render(m,out,light,OverlayTexture.DEFAULT_UV,color);
        m.pop();
    }

    private static ModelPart part(boolean left, boolean slim, boolean sleeve, int frame) {
        int index = (frame << 3) | (left ? 1 : 0) | (slim ? 2 : 0) | (sleeve ? 4 : 0);
        if (parts[index] == null) {
            ModelData data = new ModelData();
            float x = left ? -1 : slim ? -2 : -3;
            data.getRoot().addChild("shell", ModelPartBuilder.create().uv(0, (frame + (slim ? 16 : 0)) * 16)
                    .cuboid(x, -2, -2, slim ? 3 : 4, 12, 4, new Dilation(sleeve ? 0.26f : 0.012f)),
                    ModelTransform.NONE);
            parts[index] = TexturedModelData.of(data, 16, 512).createModel().getChild("shell");
        }
        return parts[index];
    }

    public static void draw(AbstractClientPlayerEntity player, ModelPart pose, boolean left,
                            boolean sleeve, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        if (!active(player) || player.isInvisible() || !pose.visible) return;
        boolean slim = player.getSkinTextures().model() == SkinTextures.Model.SLIM;
        // Reconstruct the stage from the server timer so new observers see the right frame.
        int elapsed = elapsed(player);
        int frame = Math.min(15, elapsed * 16 / 20);
        paint(pose, left, slim, sleeve, matrices, buffers, light, elapsed, frame);
    }

    static void paint(ModelPart pose, boolean left, boolean slim, boolean sleeve, MatrixStack matrices,
                      VertexConsumerProvider buffers, int light, int elapsed, int frame) {
        ModelPart shell = part(left, slim, sleeve, frame);
        shell.copyTransform(pose);
        shell.render(matrices, buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(INK)),
                light, OverlayTexture.DEFAULT_UV);
        stream(pose, matrices, buffers, left, slim, elapsed, frame);
    }

    // Local coordinates keep the stream aligned to each arm during punches and camera turns.
    private static void stream(ModelPart pose, MatrixStack matrices, VertexConsumerProvider buffers,
                               boolean left, boolean slim, int elapsed, int frame) {
        matrices.push();
        pose.rotate(matrices);
        float center = (left ? 1 : -1) * (slim ? 0.5f : 1f);
        var vertices = buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(FLECK));
        for (int i = 0; i < 2; i++) {
            int seed = i * 37 + (left ? 7 : 0);
            int phase = (elapsed + seed) % 18;
            if (phase >= 13) continue;
            float progress = phase / 18f;
            double angle = seed * 2.39 + (left ? 1 : -1) * phase * 0.14;
            float radius = 2.42f + progress * (0.55f + i % 3 * 0.3f);
            float y = 9.8f - Math.min(12, 2 + frame) * progress;
            float size = (0.36f + (seed % 5) * 0.095f) * (1f - progress * 0.68f);
            int color = i == 0 ? 0xff690b16 : 0xff470810;
            matrices.push();
            matrices.translate((center + Math.cos(angle) * (radius - (slim ? 0.5f : 0f))) / 16, y / 16,
                    Math.sin(angle) * radius / 16);
            matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(seed + 12 * phase));
            matrices.scale(size, size, size);
            SPARK.render(matrices, vertices, LightmapTextureManager.MAX_LIGHT_COORDINATE,
                    OverlayTexture.DEFAULT_UV, color);
            matrices.pop();
        }
        matrices.pop();
    }

    private static final class Arms extends FeatureRenderer<AbstractClientPlayerEntity,
            PlayerEntityModel<AbstractClientPlayerEntity>> {
        Arms(PlayerEntityRenderer renderer) { super(renderer); }
        @Override
        public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light,
                AbstractClientPlayerEntity player, float angle, float distance, float delta,
                float animation, float headYaw, float headPitch) {
            if (!active(player) || player.isInvisible()) return;
            float age=elapsed(player)+delta;
            var model=getContextModel();
            collar(model.body,model.jacket.visible,matrices,buffers,light,
                    Ritual.ease((age-15)/8));
            draw(player, getContextModel().rightArm, false, getContextModel().rightSleeve.visible, matrices, buffers, light);
            draw(player, getContextModel().leftArm, true, getContextModel().leftSleeve.visible, matrices, buffers, light);
        }
    }
}
