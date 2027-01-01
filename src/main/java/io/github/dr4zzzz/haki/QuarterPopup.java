package io.github.dr4zzzz.haki;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/** The pop-up above the hotbar: one of four steps towards Advanced Armament. */
final class QuarterPopup {
    private static final Identifier PANEL=Identifier.of("haki","textures/gui/quarter.png");
    private static final int WIDTH=182, HEIGHT=34, RISE=6, FILL=8, FILLED=20, LEAVE=100, GONE=110;
    private static int done, age=GONE;

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Trial.Quarter.ID,(q,ctx) -> ctx.client().execute(() -> {
            done=MathHelper.clamp(q.done(),1,4);
            age=0;
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> age=GONE);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player==null || mc.isPaused() || age>=GONE) return;
            if (age==0) mc.player.playSound(SoundEvents.UI_TOAST_IN,.8f,.9f);
            if (age==FILL+4) mc.player.playSound(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,.9f,.62f);
            age++;
        });
        HudRenderCallback.EVENT.register((d,ticks) -> draw(d,ticks.getTickDelta(false)));
    }

    /** True for the one tick in which the pop-up appears. */
    static boolean fresh() { return age==1; }

    private static void draw(DrawContext d,float delta) {
        var mc=MinecraftClient.getInstance();
        if (age>=GONE || mc.options.hudHidden || mc.player==null) return;
        float t=age+delta;
        float shown=Math.min(1,t/RISE)*MathHelper.clamp((GONE-t)/(GONE-LEAVE),0,1);
        int alpha=(int)(255*shown);
        if (alpha<8) return;
        int left=d.getScaledWindowWidth()/2-WIDTH/2;
        int top=d.getScaledWindowHeight()-64-HEIGHT+Math.round(8*(1-(float)PunchPose.ease(t/RISE)));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1,1,1,shown);
        d.drawTexture(PANEL,left,top,0f,0f,WIDTH,HEIGHT,WIDTH,HEIGHT);
        RenderSystem.setShaderColor(1,1,1,1);
        int a=alpha<<24;
        for (int i=0;i<4;i++) {
            int x=left+30+i*37-(i>2 ? 1 : 0), y=top+26, w=35;
            d.fill(x,y,x+w,y+3,a|0x3a0409);
            d.fill(x,y,x+w,y+1,a|0x260308);
            if (i>=done) continue;
            // Only the newest step fills while you watch.
            int full=i<done-1 ? w : Math.round(w*MathHelper.clamp((t-FILL)/(FILLED-FILL),0,1));
            if (full<=0) continue;
            d.fill(x,y,x+full,y+3,a|0x96112d);
            d.fill(x,y,x+full,y+1,a|0xc61938);
            if (i==done-1) {
                d.fill(Math.max(x,x+full-3),y,x+full,y+3,a|0xec5649);
                d.fill(x+full-1,y,x+full,y+3,a|0xfff3cc);
            }
        }
        var font=mc.textRenderer;
        String count=done+"/4";
        d.drawTextWithShadow(font,Text.translatable("haki.quarter.title"),left+30,top+6,a|0xf0d9a8);
        d.drawTextWithShadow(font,count,left+176-font.getWidth(count),top+6,a|0xec5649);
        d.drawTextWithShadow(font,Text.translatable("haki.quarter."+done),left+30,top+16,a|0xb9a48c);
        RenderSystem.disableBlend();
    }
}
