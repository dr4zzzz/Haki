package io.github.dr4zzzz.haki;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.texture.*;
import net.minecraft.util.Identifier;

/** Shows the treasure chest above the hotbar when Advanced Armament unlocks. The picture itself comes from ChestArt. */
final class ChestView {
    private ChestView() {}
    private static final Identifier SCREEN=Identifier.of("haki","chest_popup"), PARTS=Identifier.of("haki","textures/gui/chest.png");
    private static int age=-1;
    private static SoundInstance sound;
    private static ChestArt art;
    private static NativeImageBackedTexture picture;
    private static double drawn=-1;

    static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> stop(mc));
        HudRenderCallback.EVENT.register((d,ticks) -> render(d,ticks.getTickDelta(false)));
    }
    static void start() {
        stop(MinecraftClient.getInstance());
        age=0;
        sound=PunchScene.close(Trial.CHEST,1);
    }
    private static void stop(MinecraftClient mc) {
        if (sound!=null) mc.getSoundManager().stop(sound);
        sound=null;
        age=-1;
        drawn=-1;
    }
    /** Once per game tick. Another punch or death ends it early. */
    static void tick(MinecraftClient mc) {
        if (age<0) return;
        if (!mc.player.isAlive() || PunchScene.playing(mc.player)) stop(mc);
        else if (++age>=ChestArt.END) { sound=null; stop(mc); }
    }
    static boolean running() { return age>=0; }
    /** The lid is up: from here on the HUD may show Advanced. */
    static boolean opened() { return age>=ChestArt.BOOM; }

    private static void render(DrawContext d,float delta) {
        var mc=MinecraftClient.getInstance();
        if (age<0 || mc.options.hudHidden || mc.player==null) return;
        if (art==null) {
            art=new ChestArt(read(mc,PARTS),read(mc,Dominion.texture("awakening")));
            picture=new NativeImageBackedTexture(ChestArt.W,ChestArt.H,false);
            mc.getTextureManager().registerTexture(SCREEN,picture);
        }
        double t=age+delta;
        if (drawn<0 || Math.abs(t-drawn)>=.3) { // About 66 new pictures a second are plenty.
            art.draw(t);
            var image=picture.getImage();
            for (int y=0,i=0;y<ChestArt.H;y++) for (int x=0;x<ChestArt.W;x++,i++) {
                int c=art.out[i];
                image.setColor(x,y,c&0xff00ff00 | c>>16&255 | (c&255)<<16); // The game stores blue and red the other way round.
            }
            picture.upload();
            drawn=t;
        }
        RenderSystem.disableDepthTest(); // Otherwise the crosshair and the hotbar, drawn nearer, cut holes into it.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        d.drawTexture(SCREEN,(d.getScaledWindowWidth()-ChestArt.W)/2,d.getScaledWindowHeight()-ChestArt.H,0f,0f,
                ChestArt.W,ChestArt.H,ChestArt.W,ChestArt.H);
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }
    private static int[] read(MinecraftClient mc,Identifier id) {
        try (var in=mc.getResourceManager().getResourceOrThrow(id).getInputStream(); var image=NativeImage.read(in)) {
            int w=image.getWidth(), h=image.getHeight();
            int[] out=new int[w*h];
            for (int y=0,i=0;y<h;y++) for (int x=0;x<w;x++,i++) {
                int c=image.getColor(x,y);
                out[i]=c&0xff00ff00 | c>>16&255 | (c&255)<<16;
            }
            return out;
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
}
