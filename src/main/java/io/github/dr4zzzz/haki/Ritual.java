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
    private static ClientPlayerEntity heldBy;
    private static boolean winding;
    private static int quickStart, quickOffset;
    private static void send(int action) {
        if (ClientPlayNetworking.canSend(Conqueror.Cast.ID))
            ClientPlayNetworking.send(new Conqueror.Cast(enabled && !MinecraftClient.getInstance().player.isInvisible(),action));
    }
    // The server roots every caster. Without the scene only the camera stays free.
    private static ClientPlayerEntity rootedBy;
    private static Vec3d rootAt;
    private static int rootEnd;
    public static boolean rooted(Entity e) {
        return locked(e) || PunchScene.playing(e) || e!=null && e==rootedBy && e.isAlive() && e.age<rootEnd;
    }
    static void domain(ClientPlayerEntity p,int state) {
        if (state==Conqueror.ABORT) rootedBy=null;
        else {
            rootedBy=p;
            rootAt=p.getPos();
            rootEnd=state==Conqueror.CHARGING ? Integer.MAX_VALUE : p.age+Conqueror.lead(state)+Conqueror.root();
        }
        if (state==Conqueror.ABORT) {
            if (conquering) clear();
            heldBy=null;
        } else if (state==Conqueror.CHARGING) {
            begin(p,true);
            winding=conquering;
        } else {
            if (!locked(p)) begin(p,true);
            winding=false;
            if (conquering) {
                int elapsed=Math.min(33,p.age-start);
                start=p.age-(Conqueror.RELEASE-Conqueror.lead(state));
                quickStart=p.age;
                quickOffset=Math.max(0,p.age-start-elapsed);
            }
        }
    }
    public static final int END = Conqueror.SCENE_TICKS;
    public static int duration() { return conquering ? Conqueror.ROOM_TICKS : END; }
    private static net.minecraft.client.world.ClientWorld sceneWorld;
    static net.minecraft.item.ItemStack sword = net.minecraft.item.ItemStack.EMPTY;
    private static float pitch;
    private static int requested = -1000;
    private static float castYaw, castPitch;

    public static boolean locked(Entity entity) {
        return conquering && entity != null && entity == actor && actor.isAlive()
                && (winding || actor.age-start < duration()) && entity.getWorld() == sceneWorld;
    }

    private static void clear() {
        winding=false;
        quickOffset=0;
        StrikeShot.clear();
        actor = null;
        sceneWorld = null;
        sword = net.minecraft.item.ItemStack.EMPTY;
        conquering = false;
    }

    private static void steady(ClientPlayerEntity p) {
        p.setVelocity(Vec3d.ZERO);
        p.setSprinting(false);
        p.setYaw(facing);
        p.setPitch(pitch);
        p.setHeadYaw(facing);
        p.bodyYaw = facing;
    }
    static boolean flash = true;
    private static boolean enabled = true;
    public static boolean conquering;
    public static float facing;
    public static int side;

    private static KeyBinding key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.haki."+name,
                InputUtil.Type.KEYSYM, code, "category.haki"));
    }

    static KeyBinding activate,conquer;
    static void init() {
        activate = key("activate", GLFW.GLFW_KEY_H);
        conquer = key("conquer", GLFW.GLFW_KEY_J);
        ImpactOptions.load();
        var settings = key("impact_menu", GLFW.GLFW_KEY_I);
        var impact = key("flash", GLFW.GLFW_KEY_UNKNOWN);
        var toggle = key("scene", GLFW.GLFW_KEY_K);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler,client) -> {
            clear();
            heldBy=null;
            rootedBy=null;
            requested = -1000;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var p = client.player;
            if (actor != null && (p != actor || (!winding && p.age-start >= duration()) || !p.isAlive()
                    || p.isSpectator() || client.world != sceneWorld || p.squaredDistanceTo(origin)>9)) clear();
            if (rootedBy!=null && (rootedBy!=p || p.squaredDistanceTo(rootAt)>9)) rootedBy=null;
            if (heldBy!=null) {
                if (heldBy!=p || client.currentScreen!=null || !client.isWindowFocused() || !p.isAlive()) {
                    if (p!=null) send(Conqueror.CANCEL);
                    heldBy=null;
                } else if (!conquer.isPressed()) {
                    send(Conqueror.FIRE);
                    heldBy=null;
                } else if ((p.age-requested)%20==0) send(Conqueror.KEEP);
            }
            if (rooted(p) || SkyView.busy()) {
                if (locked(p)) steady(p);
                // Drain queued actions instead of replaying them at the end.
                while (toggle.wasPressed()) {}
                while (impact.wasPressed()) {}
                while (settings.wasPressed()) {}
                while (activate.wasPressed()) {}
                while (conquer.wasPressed()) {}
                return;
            }
            if (actor != null && (!eligible(p) || !Coating.active(p) || p.squaredDistanceTo(origin)>0.025
                    || client.options.attackKey.isPressed() || client.options.useKey.isPressed()
                    || p.hurtTime>0 || client.currentScreen != null)) clear();
            if (p == null || client.currentScreen != null) return;
            if (settings.wasPressed()) {
                client.setScreen(new ImpactOptions());
                return;
            }
            while (toggle.wasPressed()) {
                enabled = !enabled;
                actor = null;
                p.sendMessage(Text.literal("Haki animation " + (enabled ? "on" : "off")), true);
            }
            while (impact.wasPressed()) {
                flash = !flash;
                ImpactOptions.save();
                p.sendMessage(Text.literal("Haki impact frames " + (flash ? "on" : "off")), true);
            }
            while (conquer.wasPressed()) {
                if (heldBy==null && ClientPlayNetworking.canSend(Conqueror.Cast.ID)) {
                    requested = p.age;
                    castYaw = p.getYaw();
                    castPitch = p.getPitch();
                    send(Conqueror.START);
                    if (conquer.isPressed()) heldBy=p;
                    else send(Conqueror.FIRE);
                }
            }
            while (activate.wasPressed()) {
                if (ClientPlayNetworking.canSend(Armament.Activate.ID))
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
        if (locked(p)) return;
        clear();
        if (!enabled || (conquer ? p.isInvisible() : !eligible(p))) return;
        sceneWorld = MinecraftClient.getInstance().world;
        sword = p.getMainHandStack().copy();
        conquering = conquer;
        actor = p;
        start = p.age;
        origin = p.getPos();
        boolean recent = conquer && p.age>=requested && p.age-requested<30;
        facing = recent ? castYaw : p.getYaw();
        pitch = recent ? castPitch : p.getPitch();
        if (conquer) steady(p);
        side = p.getMainArm() == Arm.RIGHT ? 1 : -1;
    }

    public static boolean playing(Entity e) {
        return actor != null && e == actor && MinecraftClient.getInstance().getCameraEntity() == actor;
    }
    public static float time(float delta) {
        float t=actor.age-start+delta;
        if (winding) return Math.min(33,t);
        return t-quickOffset*(1-ease((actor.age-quickStart+delta)/12));
    }
    public static float ease(float t) {
        float x = MathHelper.clamp(t, 0, 1);
        return x*x*(3-2*x);
    }
}
