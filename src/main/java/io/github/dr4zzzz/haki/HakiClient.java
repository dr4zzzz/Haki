package io.github.dr4zzzz.haki;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

public final class HakiClient implements ClientModInitializer {
    private record Trail(Vec3d start, long tick) {}
    private final List<Trail> trails = new ArrayList<>();
    private ClientWorld world;
    private Haki.Pulse last;
    private ItemStack icon;
    private long tick, shown;

    @Override
    public void onInitializeClient() {
        Coating.init();
        Ritual.init();
        Dominion.init();
        ClientPlayNetworking.registerGlobalReceiver(Haki.Pulse.ID, (pulse, context) ->
            context.client().execute(() -> {
                var player = context.client().player;
                if (player == null) return;
                resetWorld(context.client().world);
                last = pulse;
                shown = tick;
                icon = new ItemStack(Haki.KNOT);
                Haki.setCharge(icon, pulse.after());
                if (pulse.after() > 0) {
                    if (trails.size() >= 12) trails.remove(0);
                    trails.add(new Trail(new Vec3d(pulse.x(), pulse.y(), pulse.z()), tick));
                    if (pulse.after() == Haki.MAX)
                        player.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.4f, 1.25f);
                }
            }));
        ClientTickEvents.END_CLIENT_TICK.register(this::update);
        HudRenderCallback.EVENT.register((draw, counter) -> {
            var p = MinecraftClient.getInstance().player;
            if (Ritual.playing(p)) {
                float t = Ritual.time(counter.getTickDelta(false));
                if (Ritual.flash && !Ritual.conquering && t >= Ritual.IMPACT && t < Ritual.IMPACT + 1)
                    Knight.impact(draw, p, t);
                return;
            }
            render(draw);
        });
    }

    private void resetWorld(ClientWorld current) {
        if (world != current) {
            last = null;
            trails.clear();
            world = current;
        }
    }

    private void update(MinecraftClient client) {
        resetWorld(client.world);
        if (world == null || client.player == null || client.isPaused()) return;
        tick++;
        Vec3d end = client.player.getPos().add(0, client.player.getHeight() * 0.55, 0);
        trails.removeIf(trail -> {
            double t = (tick - trail.tick()) / 14.0;
            if (t > 1) return true;
            Vec3d p = trail.start().lerp(end, t * t);
            double arc = Math.sin(Math.PI * t);
            for (int i = -1; i <= 1; i++) {
                world.addParticle(i == 0 ? ParticleTypes.END_ROD : ParticleTypes.ENCHANTED_HIT,
                        p.x + i * arc * 0.32, p.y + arc * (1.2 + i * 0.24),
                        p.z - i * arc * 0.32, 0, 0.008, 0);
            }
            return false;
        });
    }

    private static int tint(int rgb, int alpha) { return (alpha << 24) | rgb; }

    private void render(DrawContext d) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var p = mc.player;
        if (last == null || p == null || mc.options.hudHidden || p.isSpectator() || !p.isAlive()) return;
        int value = last.after();
        boolean full = value == Haki.MAX, active = value == 0;
        int age = (int)(tick - shown), duration = full || active ? 66 : 40;
        if (age >= duration) return;
        int a = Math.min(255, (duration - age) * 32);
        int rows = (int)Math.ceil((Math.max(p.getHealth(), p.getMaxHealth()) + p.getAbsorptionAmount()) / 20f);
        int hearts = Math.max(0, rows - 1) * Math.max(3, 11 - rows);
        int x = d.getScaledWindowWidth() / 2 - 72;
        int y = d.getScaledWindowHeight() - Math.max(94, 77 + hearts + (p.hasVehicle() ? 22 : 0))
                + Math.max(0, 5 - age);
        if (y < 2) return;
        int ink = tint(0x171315, a), brass = tint(full ? 0xffdb77 : 0xbc8644, a);
        int light = tint(0xffe3a0, a);
        // Stepped corners, recessed track and a separate socket for the knot.
        d.fill(x+10,y+2,x+142,y+22,ink);
        d.fill(x+142,y+4,x+144,y+20,ink);
        d.fill(x+21,y+2,x+140,y+3,brass);
        d.fill(x+21,y+21,x+140,y+22,tint(0x745234,a));
        d.fill(x+2,y,x+22,y+24,brass);
        d.fill(x,y+2,x+24,y+22,brass);
        d.fill(x+2,y+2,x+22,y+22,tint(0x352326,a));
        d.fill(x+3,y+1,x+12,y+2,light);
        if (a >= 128) d.drawItem(icon,x+4,y+4);
        Text label = active ? Text.translatable("haki.active") : full ? Text.translatable("haki.full")
                : Text.translatable("haki.gain",value-last.before());
        String number = active ? "30s" : value + "%";
        d.drawTextWithShadow(mc.textRenderer,label,x+29,y+5,full ? light : tint(0xfff1db,a));
        d.drawTextWithShadow(mc.textRenderer,number,x+138-mc.textRenderer.getWidth(number),y+5,light);
        int width = active ? 110 : (int)(1.1 * (last.before() +
                (value-last.before()) * Math.min(1f,age/12f)));
        d.fill(x+28,y+15,x+139,y+20,tint(0x503333,a));
        d.fill(x+29,y+16,x+29+width,y+19,tint(full ? 0xffbd41 : 0xb32932,a));
        d.fill(x+29,y+16,x+29+width,y+17,full ? light : tint(0xff6950,a));
        for (int i=1;i<10;i++) d.fill(x+28+i*11,y+16,x+29+i*11,y+19,ink);
        if (full && age >= 12 && age < 30) {
            int shine = x+29+(age-12)*6;
            d.fill(shine,y+16,shine+3,y+19,tint(0xfff9dd,a));
        }
    }
}
