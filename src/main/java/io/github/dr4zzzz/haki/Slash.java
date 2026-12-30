package io.github.dr4zzzz.haki;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.*;

final class Slash {
    private static ClientPlayerEntity owner;
    private static int start;
    private static boolean right;

    static void init() {
        // Predict the arc locally. Damage, contact particles and sound remain server-side.
        AttackEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            if (world.isClient() && player instanceof ClientPlayerEntity local
                    && hand == Hand.MAIN_HAND && !local.isSpectator() && Coating.active(local)
                    && local.getMainHandStack().isIn(ItemTags.SWORDS)
                    && MinecraftClient.getInstance().options.getPerspective().isFirstPerson()) {
                owner = local;
                start = local.age;
                right = local.getMainArm() == Arm.RIGHT;
            }
            return ActionResult.PASS;
        });
        HudRenderCallback.EVENT.register((draw, counter) -> {
            if (owner == null) return;
            var client = MinecraftClient.getInstance();
            if (client.player != owner || owner.age - start >= 5 || !Coating.active(owner)
                    || !client.options.getPerspective().isFirstPerson()) {
                owner = null;
                return;
            }
            if (client.currentScreen == null)
                drawArc(draw, (owner.age - start + counter.getTickDelta(false)) / 5f);
        });
    }

    private static void drawArc(DrawContext d, float t) {
        if (t < 0 || t >= 1) return;
        int cx = d.getScaledWindowWidth()/2, cy = d.getScaledWindowHeight()/2;
        float radius = Math.min(cx * 0.88f, cy * 1.38f);
        float head = Math.min(1f, 0.24f + 1.7f*t);
        float tail = Math.max(0f, (t-0.11f)/0.89f);
        int opacity = (int)(236 * Math.min(1f, (1f-t)*2.25f));
        if (opacity < 5) return;
        // A tapered band of square-edged segments crossing the aim point.
        for (int i=0; i<104; i++) {
            float u = (i+0.5f)/104f;
            if (u < tail || u > head) continue;
            float s = 1-2*u;
            float taper = (float)Math.sin(Math.PI*(u-tail)/(head-tail));
            int x = Math.round(cx + (right ? 1 : -1)*s*radius);
            int y = Math.round(cy + radius*(0.29f*s + 0.19f*s*s + 0.12f*(0.29f-t)));
            int h = Math.max(1, Math.round(radius*0.031f*taper));
            int w = Math.max(1, (int)Math.ceil(radius/104));
            int red = (opacity << 24) | 0xb41023;
            int black = (opacity << 24) | 0x09070c;
            d.fill(x-w,y-h,x+w,y+h,black);
            if (taper > 0.34f && i%19 != 0)
                d.fill(x-w,y-h-1,x+w,y-h,red);
            if (i%7 == 0 && taper > 0.42f) {
                int gap = h+3+(i*13)%9;
                d.fill(x-w,y+gap,x+w,y+gap+w,i%3 == 0 ? red : black);
            }
        }
    }
}
