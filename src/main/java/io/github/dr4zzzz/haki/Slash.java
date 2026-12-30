package io.github.dr4zzzz.haki;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.model.*;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

final class Slash {
    private static final Identifier WHITE = Identifier.of("haki", "textures/entity/fleck.png");
    private static final ModelPart PIXEL = createPixel();
    private static final List<Sweep> sweeps = new ArrayList<>();
    private static int tick;

    private static ModelPart createPixel() {
        ModelData model = new ModelData();
        model.getRoot().addChild("pixel", ModelPartBuilder.create().uv(0, 0)
                .cuboid(-0.5f, -0.5f, -0.5f, 1, 1, 1), ModelTransform.NONE);
        return TexturedModelData.of(model, 4, 4).createModel().getChild("pixel");
    }

    private record Sweep(ClientWorld world, int born, Vec3d center, Vec3d forward,
                         Vec3d tangent, Vec3d normal, double radius) {}

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(SwordImpact.Arc.ID, (arc, ctx) ->
            ctx.client().execute(() -> {
                ClientWorld world = ctx.client().world;
                if (world == null) return;
                Vec3d delta = arc.contact().subtract(arc.origin());
                if (delta.lengthSquared() < 0.01) return;
                Vec3d forward = delta.normalize();
                Vec3d side = forward.crossProduct(new Vec3d(0, 1, 0));
                if (side.lengthSquared() < 0.001) side = new Vec3d(1, 0, 0);
                side = side.normalize().multiply(arc.right() ? 1 : -1);
                Vec3d up = side.crossProduct(forward).multiply(arc.right() ? 1 : -1);
                Vec3d tangent = side.add(up.multiply(0.39)).normalize();
                if (sweeps.size() >= 16) sweeps.remove(0);
                sweeps.add(new Sweep(world, tick, arc.contact(), forward, tangent,
                        tangent.crossProduct(forward), Math.min(1.15, delta.length() * 0.56)));
            }));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!client.isPaused()) tick++;
            sweeps.removeIf(s -> s.world() != client.world || tick - s.born() >= 6);
        });
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
            if (sweeps.isEmpty() || ctx.consumers() == null || ctx.matrixStack() == null) return;
            var matrices = ctx.matrixStack();
            var buffer = ctx.consumers().getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE));
            Vec3d camera = ctx.camera().getPos();
            for (Sweep sweep : sweeps) {
                if (sweep.world() != ctx.world()) continue;
                float t = (tick - sweep.born() + ctx.tickCounter().getTickDelta(false)) / 6f;
                render(sweep, t, camera, matrices, buffer);
            }
        });
    }

    private static void render(Sweep s, float t, Vec3d camera, MatrixStack m, VertexConsumer out) {
        // The curve stays in the plane of the strike even if the camera moves.
        Vec3d center = s.center().subtract(camera);
        double head = Math.min(1, 0.31 + 1.55*t);
        double tail = Math.max(0, (t - 0.16)/0.84);
        if (tail >= head) return;
        for (int i = 0; i < 48; i++) {
            double u = (i + 0.5) / 48;
            if (u < tail || u > head) continue;
            double x = 1 - 2*u;
            double taper = Math.sin(Math.PI*(u-tail)/(head-tail));
            double size = s.radius() * (0.044 + 0.078*taper*(1-t));
            Vec3d at = center.add(s.tangent().multiply(x*s.radius()))
                    .add(s.forward().multiply(s.radius()*(0.15*t - 0.045 - 0.49*x*x)));
            pixel(m, out, at, size, 0xff0b080e);
            if (taper > 0.32 && i%13 != 0)
                pixel(m, out, at.add(s.normal().multiply(size*0.62)), size*0.42, 0xffae1024);
            if (i%6 == 1 && taper > 0.45)
                pixel(m, out, at.subtract(s.normal().multiply(size*(1.2 + 3*t))), size*0.38, 0xff140b13);
        }
    }

    private static void pixel(MatrixStack m, VertexConsumer out, Vec3d pos, double size, int color) {
        float scale = (float)(size * 16);
        m.push();
        m.translate(pos.x, pos.y, pos.z);
        m.scale(scale, scale, scale);
        PIXEL.render(m, out, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, color);
        m.pop();
    }
}
