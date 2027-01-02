package io.github.dr4zzzz.haki;

import java.io.File;
import java.util.Locale;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.ScreenshotRecorder;

/** Build server only. Saves what the game really draws, frame by frame. */
public final class DemoClient implements ClientModInitializer {
    private static int clock, since;
    private static double last=-1;
    private static String stage="";
    private static volatile int pops;
    static boolean popped() { return pops!=1; }
    private static volatile int drawn;
    /** Both drawings of the impact frame reached the screen. */
    static boolean inked() { return (drawn&3)==3; }
    private static boolean looking() { return stage.startsWith("look"); }
    static int step() { return HandLook.step(); }
    private static volatile int chests;
    private static boolean up;
    /** How often a chest has opened. */
    static int chests() { return chests; }
    private boolean hooked;

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            clock++;
            if (!hooked) { // After every other mod, so the pop-up is in the picture.
                hooked=true;
                HudRenderCallback.EVENT.register((d,ticks) -> { d.draw(); frame(mc,ticks.getTickDelta(false)); });
                // The HUD is off during the scene itself.
                net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.END.register(ctx -> { if (PunchScene.cinema() && PunchScene.inked()==null) frame(mc,ctx.tickCounter().getTickDelta(false)); });
            }
            Duel.watcher=() -> { drawn|=1<<(PunchScene.inked()==null ? 2 : PunchScene.inked().drawing()); frame(mc,mc.getRenderTickCounter().getTickDelta(false)); };
            String now=DemoServer.stage;
            if (!now.equals(stage)) {
                stage=now;
                since=clock;
                last=-1;
                mc.options.setPerspective(now.equals("coat") ? Perspective.THIRD_PERSON_FRONT : Perspective.FIRST_PERSON);
            }
            if (stage.equals("punch") && clock-since==4 && mc.player!=null) {
                boolean found=mc.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult hit && hit.getEntity() instanceof Squire;
                System.out.println(found ? "DEMO ok: the crosshair finds the Squire" : "DEMO FAILED: crosshair on "+mc.crosshairTarget);
                if (found) {
                    mc.interactionManager.attackEntity(mc.player,((net.minecraft.util.hit.EntityHitResult)mc.crosshairTarget).getEntity());
                    mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                }
            }
            if (HandLook.fresh() && !looking()) pops++;
            if (ChestView.opened() && !up) chests++;
            up=ChestView.opened();
            if (stage.equals("end") && clock-since>20) mc.scheduleStop();
        });
    }

    private static boolean vanished;
    private static void frame(MinecraftClient mc,float delta) {
        if (PunchScene.cinema() && PunchScene.age()>=PunchPose.WIND && PunchScene.hidden(mc.player,delta) && !vanished) {
            vanished=true;
            System.out.println("DEMO FAILED: the player vanishes in the middle of the scene");
        }
        if (!stage.equals("coat") && !stage.equals("punch") && !stage.equals("adv") && !looking() || mc.world==null) return;
        double t=clock-since+delta;
        if (t-last<(PunchScene.inked()!=null ? .2 : .45) || t>(stage.equals("look4") ? 240 : 150)) return;
        last=t;
        var folder=new File("shots");
        folder.mkdirs();
        try (var image=ScreenshotRecorder.takeScreenshot(mc.getFramebuffer())) {
            image.writeTo(new File(folder,String.format(Locale.ROOT,"%s_%06.2f.png",stage,t)));
        } catch (java.io.IOException e) { e.printStackTrace(); }
    }
}
