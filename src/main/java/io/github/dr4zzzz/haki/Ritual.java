package io.github.dr4zzzz.haki;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.text.Text;
import net.minecraft.util.Arm;
import net.minecraft.util.math.*;
import org.lwjgl.glfw.GLFW;

public final class Ritual {
    private static ClientPlayerEntity actor;
    private static Vec3d origin;
    private static int start;
    static final int IMPACT = 55;
    public static final int END = 69;
    static boolean flash = true;
    private static boolean enabled = true;
    public static boolean conquering;
    public static float facing;
    public static int side;

    private static KeyBinding key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.haki."+name,
                InputUtil.Type.KEYSYM, code, "category.haki"));
    }

    static void init() {
        var activate = key("activate", GLFW.GLFW_KEY_H);
        var conquer = key("conquer", GLFW.GLFW_KEY_J);
        var impact = key("flash", GLFW.GLFW_KEY_UNKNOWN);
        var toggle = key("scene", GLFW.GLFW_KEY_K);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var p = client.player;
            if (actor != null && (p != actor || p.age-start >= END || !eligible(p)
                    || (!conquering && !Coating.active(p)) || p.squaredDistanceTo(origin) > 0.025
                    || client.options.attackKey.isPressed() || client.options.useKey.isPressed()
                    || p.hurtTime > 0 || client.currentScreen != null)) actor = null;
            if (p == null || client.currentScreen != null) return;
            while (toggle.wasPressed()) {
                enabled = !enabled;
                actor = null;
                p.sendMessage(Text.literal("Haki animation " + (enabled ? "on" : "off")), true);
            }
            while (impact.wasPressed()) {
                flash = !flash;
                p.sendMessage(Text.literal("Armament impact flash " + (flash ? "on" : "off")), true);
            }
            while (conquer.wasPressed()) {
                if (ClientPlayNetworking.canSend(Conqueror.Cast.ID))
                    ClientPlayNetworking.send(new Conqueror.Cast());
            }
            while (activate.wasPressed()) {
                if (actor != null && !KnotItem.training(p)) actor = null;
                else if (ClientPlayNetworking.canSend(Armament.Activate.ID))
                    ClientPlayNetworking.send(new Armament.Activate());
            }
        });
    }

    private static boolean eligible(ClientPlayerEntity p) {
        return p.isAlive() && p.isOnGround() && !p.hasVehicle() && !p.isInvisible()
                && !p.isSneaking() && !p.isSleeping() && !p.isSwimming()
                && p.getMainHandStack().isIn(ItemTags.SWORDS);
    }

    static void begin(ClientPlayerEntity p) {
        begin(p, false);
    }

    static void begin(ClientPlayerEntity p, boolean conquer) {
        actor = null;
        if (!enabled || !eligible(p)) return;
        conquering = conquer;
        actor = p;
        start = p.age;
        origin = p.getPos();
        facing = p.getYaw();
        side = p.getMainArm() == Arm.RIGHT ? 1 : -1;
    }

    public static boolean playing(Entity e) {
        return actor != null && e == actor && MinecraftClient.getInstance().getCameraEntity() == actor;
    }
    public static float time(float delta) { return actor.age - start + delta; }
    public static float ease(float t) {
        float x = MathHelper.clamp(t, 0, 1);
        return x*x*(3-2*x);
    }
}
