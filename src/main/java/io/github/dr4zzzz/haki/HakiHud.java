package io.github.dr4zzzz.haki;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.*;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.*;
import org.lwjgl.glfw.GLFW;

final class HakiHud {
    private static int charge=-1,recovery,age=-1;
    private static float fill;
    private static boolean shown=true,practice;
    private static KeyBinding toggle;
    private static ItemStack knot;
    static boolean unlocked() { return charge>=0 || practice; }

    static void init() {
        toggle=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.haki.hud",
                InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_V,"category.haki"));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> {
            charge=age=-1; fill=recovery=0; practice=false; shown=true;
        });
        ClientPlayNetworking.registerGlobalReceiver(Willpower.State.ID,(state,ctx) ->
            ctx.client().execute(() -> {
                if (charge<0) fill=Math.max(0,state.charge());
                charge=state.charge();
                recovery=state.recovery();
                if (state.awaken()) {
                    knot=new ItemStack(Haki.KNOT);
                    Haki.setCharge(knot,Haki.MAX);
                    age=0; shown=true; fill=0;
                }
            }));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            var p=mc.player;
            if (p==null || mc.isPaused()) return;
            practice=KnotItem.training(p);
            while (toggle.wasPressed()) {
                if (!unlocked()) p.sendMessage(Text.translatable("haki.locked"),true);
                else shown=!shown;
            }
            if (recovery>0) recovery--;
            if (age>=0) {
                age++;
                if (age==25) {
                    p.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP,0.48f,1.18f);
                    p.sendMessage(Text.literal(practice ? "Training preview  •  " : "Haki awakened  •  ")
                            .append(toggle.getBoundKeyLocalizedText()).append("  Toggle HUD"),true);
                }
                if (age>=40) age=-1;
            }
            if (age<0 || age>=24) fill+=((practice ? Haki.MAX : charge)-fill)*0.32f;
        });
        WorldRenderEvents.AFTER_ENTITIES.register(HakiHud::awaken);
        HudRenderCallback.EVENT.register((d,ticks) -> render(d,ticks.getTickDelta(false)));
    }

    // Two staggered spirals of faceted motes settle into the player's chest.
    private static void awaken(WorldRenderContext ctx) {
        var p=MinecraftClient.getInstance().player;
        if (age<0 || age>30 || p==null || ctx.matrixStack()==null || ctx.consumers()==null) return;
        float delta=ctx.tickCounter().getTickDelta(false);
        var origin=p.getLerpedPos(delta).subtract(ctx.camera().getPos());
        var m=ctx.matrixStack();
        var out=ctx.consumers().getBuffer(RenderLayer.getEntityCutoutNoCull(Coating.FLECK));
        for (int i=0;i<28;i++) {
            float t=(age+delta-i%7)/24;
            if (t<=0 || t>=1) continue;
            double a=i*2.4+t*5.6,r=1.05*(1-Ritual.ease(t))+0.14;
            float w=1.28f*MathHelper.sin(t*3.141593f);
            m.push();
            m.translate(origin.x+r*Math.cos(a),origin.y+0.16+t*1.15+0.55*Math.sin(t*3.14),
                    origin.z+r*Math.sin(a));
            m.multiply(RotationAxis.POSITIVE_Y.rotation((float)a));
            m.multiply(RotationAxis.POSITIVE_Z.rotation(t*5));
            Coating.block(m,out,0,0,0,w,w,w,LightmapTextureManager.MAX_LIGHT_COORDINATE,
                    i%3==0 ? 0xffffdfa0 : i%3==1 ? 0xffbf1831 : 0xff25111b);
            m.pop();
        }
    }

    private static void render(DrawContext d,float dt) {
        var mc=MinecraftClient.getInstance();
        var p=mc.player;
        if (!shown || !unlocked() || mc.options.hudHidden || p==null || !p.isAlive() || p.isSpectator()) return;
        var m=d.getMatrices();
        if (age>=0 && age<26) {
            float t=age+dt, travel=Ritual.ease((t-12)/14);
            float scale=(1.4f+1.1f*Ritual.ease(t/8))*(1-0.72f*travel);
            m.push();
            m.translate(MathHelper.lerp(travel,d.getScaledWindowWidth()*0.5f,22f),
                    MathHelper.lerp(travel,d.getScaledWindowHeight()*0.52f,22f)-18*Math.sin(travel*Math.PI),0);
            m.multiply(RotationAxis.POSITIVE_Z.rotation((float)(0.25*Math.sin(t*0.31))));
            m.scale(scale,scale,1);
            d.drawItem(knot,-8,-8);
            m.pop();
            return;
        }
        var font=mc.textRenderer;
        int x=8,y=8;
        int value=practice ? 100 : charge;
        int gold=0xffffd993, cream=0xfff6e6c9;
        m.push();
        if (age>=26) m.translate(-12*(1-Ritual.ease((age+dt-26)/8)),0,0);
        // A stepped dark plate with a brass rim, inset ten-part gauge and diamond seal.
        d.fill(x+2,y,x+151,y+41,0xff79522e);
        d.fill(x,y+2,x+153,y+39,0xff79522e);
        d.fill(x+2,y+1,x+151,y+40,0xff171319);
        d.fill(x+1,y+2,x+152,y+39,0xff171319);
        d.fill(x+4,y+1,x+54,y+2,gold);
        for (int i=-8;i<=8;i++) {
            int w=8-Math.abs(i);
            d.fill(x+14-w,y+14+i,x+15+w,y+15+i,gold);
            if (w>1) d.fill(x+16-w,y+14+i,x+13+w,y+15+i,value==100 ? 0xffc42635 : 0xff602332);
        }
        d.fill(x+13,y+11,x+16,y+18,cream);
        d.drawTextWithShadow(font,practice ? "HAKI  /  TEST" : "HAKI",x+28,y+5,gold);
        String number=value+" / 100";
        d.drawTextWithShadow(font,number,x+146-font.getWidth(number),y+5,cream);
        int pixels=Math.round(MathHelper.clamp(fill,0,100)*1.2f);
        for (int i=0;i<10;i++) {
            int a=x+28+12*i, n=MathHelper.clamp(pixels-12*i,0,11);
            d.fill(a,y+16,a+11,y+22,0xff422a31);
            if (n>0) {
                d.fill(a,y+16,a+n,y+22,value==100 ? 0xffca8a38 : 0xffad1833);
                d.fill(a,y+16,a+n,y+18,value==100 ? gold : 0xfff45059);
            }
        }
        d.fill(x+5,y+25,x+148,y+26,0xff483038);
        int left=Coating.active(p) ? KnotItem.DURATION-Coating.elapsed(p) : 0;
        ability(d,Ritual.activate,"Armament",left,value,x+6,y+29);
        ability(d,Ritual.conquer,"ROOM",practice ? 0 : recovery,value,x+88,y+29);
        m.pop();
    }

    private static void ability(DrawContext d,KeyBinding key,String label,int ticks,int charge,int x,int y) {
        var font=MinecraftClient.getInstance().textRenderer;
        String k=font.trimToWidth(key.getBoundKeyLocalizedText().getString(),13);
        d.fill(x,y-1,x+15,y+9,0xff49332a);
        d.drawTextWithShadow(font,k,x+(15-font.getWidth(k))/2,y,0xffffd993);
        String status=ticks>0 ? (label.equals("ROOM") ? "CD " : "On ")+((ticks+19)/20)+"s" : label;
        d.drawTextWithShadow(font,status,x+18,y,ticks>0 ? 0xffffbb74 : charge==100 ? 0xfffff1d8 : 0xffb49b96);
    }
}
