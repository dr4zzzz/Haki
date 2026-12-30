package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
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
    public static final Identifier BLADE = Identifier.of("haki", "item/armament");
    private static final Identifier INK = Identifier.of("haki", "textures/entity/ink.png");
    private static final Identifier EMBER = Identifier.of("haki", "textures/entity/ember.png");
    private static final Map<Integer, Integer> timers = new HashMap<>();
    private static final ModelPart[] parts = new ModelPart[8 * 16];
    private static final Identifier FLECK = Identifier.of("haki", "textures/entity/fleck.png");
    private static final ModelPart SPARK = spark();
    private static ModelPart spark() {
        var data = new ModelData();
        data.getRoot().addChild("spark", ModelPartBuilder.create().uv(0, 0)
            .cuboid(-0.5f, -0.5f, -0.5f, 1, 1, 1), ModelTransform.NONE);
        return TexturedModelData.of(data, 4, 4).createModel().getChild("spark");
    }

    static void init() {
        ModelLoadingPlugin.register(ctx -> ctx.addModels(BLADE));
        ClientPlayNetworking.registerGlobalReceiver(Armament.State.ID, (state, ctx) ->
            ctx.client().execute(() -> {
                if (state.remaining() <= 0) timers.remove(state.entityId());
                else timers.put(state.entityId(), state.remaining());
            }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> timers.clear());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!client.isPaused()) timers.values().removeIf(t -> t <= 1);
            if (!client.isPaused()) timers.replaceAll((id, t) -> t - 1);
        });
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer playerRenderer)
                helper.register(new Arms(playerRenderer));
        });
    }

    public static boolean active(LivingEntity player) {
        return player instanceof AbstractClientPlayerEntity && player.isAlive() && timers.containsKey(player.getId());
    }

    private static ModelPart part(boolean left, boolean slim, boolean armor, int frame) {
        int index = (frame << 3) | (left ? 1 : 0) | (slim ? 2 : 0) | (armor ? 4 : 0);
        if (parts[index] == null) {
            ModelData data = new ModelData();
            float x = left ? -1 : slim ? -2 : -3;
            data.getRoot().addChild("shell", ModelPartBuilder.create().uv(0, frame * 16)
                    .cuboid(x, -2, -2, slim ? 3 : 4, 12, 4, new Dilation(armor ? 1.07f : 0.29f)),
                    ModelTransform.NONE);
            parts[index] = TexturedModelData.of(data, 16, 256).createModel().getChild("shell");
        }
        return parts[index];
    }

    public static void draw(AbstractClientPlayerEntity player, ModelPart pose, boolean left,
                            boolean armored, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        if (!active(player) || player.isInvisible() || !pose.visible) return;
        boolean slim = !armored && player.getSkinTextures().model() == SkinTextures.Model.SLIM;
        // Reconstruct the stage from the server timer so new observers see the right frame.
        int elapsed = Math.max(0, KnotItem.DURATION - timers.get(player.getId()));
        int frame = Math.min(15, elapsed * 16 / 20);
        ModelPart shell = part(left, slim, armored, frame);
        shell.copyTransform(pose);
        shell.render(matrices, buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(INK)),
                light, OverlayTexture.DEFAULT_UV);
        int step = (player.age / 3) % 8;
        int brightness = frame < 15 ? 255 : 159 + 24 * Math.abs(4 - step);
        shell.render(matrices, buffers.getBuffer(RenderLayer.getEntityTranslucentEmissive(EMBER)),
                LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV,
                (brightness << 24) | 0xffffff);
        stream(pose, matrices, buffers, left, armored, slim, elapsed, frame);
    }

    // Local coordinates keep the stream aligned to each arm during punches and camera turns.
    private static void stream(ModelPart pose, MatrixStack matrices, VertexConsumerProvider buffers,
                               boolean left, boolean armor, boolean slim, int elapsed, int frame) {
        matrices.push();
        pose.rotate(matrices);
        float center = (left ? 1 : -1) * (slim ? 0.5f : 1f);
        var vertices = buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(FLECK));
        for (int i = 0; i < 28; i++) {
            int seed = i * 37 + (left ? 7 : 0);
            int phase = (elapsed + seed) % 18;
            if (i >= 13 && elapsed > 18 + i % 10) continue;
            float progress = phase / 18f;
            double angle = seed * 2.39 + (left ? 1 : -1) * phase * 0.14;
            float radius = (armor ? 3.35f : 2.65f) + progress * (1.1f + i % 3 * 0.7f);
            float y = 9.8f - Math.min(12, 2 + frame) * progress;
            float size = (0.55f + (seed % 5) * 0.18f) * (1f - progress * 0.68f);
            int color = switch (i % 5) {
                case 0, 3 -> 0xff0b0409;
                case 1 -> 0xff7b0010;
                case 2 -> 0xffed0922;
                default -> 0xffb5071b;
            };
            matrices.push();
            matrices.translate((center + Math.cos(angle) * radius) / 16, y / 16,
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
            if (!active(player)) return;
            boolean armor = player.getEquippedStack(EquipmentSlot.CHEST).getItem() instanceof net.minecraft.item.ArmorItem;
            draw(player, getContextModel().rightArm, false, armor, matrices, buffers, light);
            draw(player, getContextModel().leftArm, true, armor, matrices, buffers, light);
        }
    }
}
