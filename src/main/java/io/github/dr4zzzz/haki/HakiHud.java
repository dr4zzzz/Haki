package io.github.dr4zzzz.haki;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.*;
import org.lwjgl.glfw.GLFW;

final class HakiHud {
    private static int charge=-1,recovery,armTicks;
    private static final Identifier STATUS = Identifier.of("haki","textures/gui/status.png");
    private static final Identifier FLOW = Identifier.of("haki","textures/gui/knot_flow.png");
    // The user's own icons, side by side: gold, then the less saturated copy.
    private static final Identifier CROWN = Identifier.of("haki","textures/gui/crown.png");
    private static final float TARGET_SCALE=1.2f;
    private static int flowTick=-1;
    private static float fill, armFill;
    private static boolean shown=true,practice,king,advanced;
    private static KeyBinding toggle;
    static boolean low(net.minecraft.entity.Entity player) {
        return player==MinecraftClient.getInstance().player && !practice && armTicks<15*Willpower.UNIT;
    }
    static boolean advanced() { return advanced || practice; }
    static boolean unlocked() { return charge>=0 || practice; }

    static void init() {
        KnotView.init();
        toggle=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.haki.hud",
                InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_V,"category.haki"));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> {
            charge=flowTick=-1; armFill=fill=armTicks=recovery=0; practice=king=advanced=false; shown=true;
        });
        ClientPlayNetworking.registerGlobalReceiver(Willpower.State.ID,(state,ctx) ->
            ctx.client().execute(() -> {
                if (charge<0) {
                    fill=Math.max(0,state.charge());
                    armFill=state.armTicks();
                }
                charge=state.charge();
                king=state.king();
                advanced=state.advanced();
                armTicks=state.armTicks();
                recovery=state.recovery();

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
            if (!practice && Coating.active(p) && armTicks>0) armTicks--;
            flowTick=full() ? (flowTick+1)%42 : -1;
            if (!KnotView.closing(p)) {
                fill=advance(fill,practice ? Haki.MAX : Math.max(0,charge));
                armFill=advance(armFill,practice ? Willpower.CAP : armTicks);
            }
        });
        HudRenderCallback.EVENT.register((d,ticks) -> render(d,ticks.getTickDelta(false)));
    }

    static void awaken(MinecraftClient mc) {
        shown=true;
        var p=mc.player;
        if(p==null)return;
        p.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP,.36f,1.18f);
        p.sendMessage(Text.literal(practice ? "Training preview  •  " : "Haki awakened  •  ")
                .append(toggle.getBoundKeyLocalizedText()).append("  Toggle HUD"),true);
    }

    private static boolean full() {
        return practice || armTicks>=Willpower.CAP || charge>=Haki.MAX;
    }

    private static void render(DrawContext d,float dt) {
        var mc=MinecraftClient.getInstance();
        var p=mc.player;
        if (KnotView.closing(p) || !shown || !unlocked() || mc.options.hudHidden || p==null || !p.isAlive() || p.isSpectator()) return;
        // Round to physical pixels to keep every source texel the same width.
        double gui=mc.getWindow().getScaleFactor();
        float scaleHud=(float)(Math.max(1,Math.round(gui*TARGET_SCALE))/gui);
        var m=d.getMatrices();
        m.push();
        m.translate(8,8,0);
        m.scale(scaleHud,scaleHud,1);
        float[] tint=RenderSystem.getShaderColor().clone();
        RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Draw only the original texture. Undrawn texels reveal the world.
        region(d,0,0,28,26);
        region(d,32,0,30,26);
        boolean crowned=practice || king;
        float gold=!crowned ? 0 : practice ? 1 : Math.min((charge>=Haki.MAX ? Haki.MAX : fill)/Haki.MAX,
                recovery>0 ? 1-recovery/(float)Balance.KING_COOLDOWN : 1);
        crown(d,MathHelper.clamp(gold,0,1));
        meter(d,28,practice || armTicks>=Willpower.CAP ? Willpower.CAP : armFill,Willpower.CAP);
        meter(d,62,practice || charge>=Haki.MAX ? Haki.MAX : fill,Haki.MAX);
        if (full()) {
            int frame=Math.max(0,flowTick);
            d.drawTexture(FLOW,39,4,0f,16f*frame,16,16,16,672);
            // The HUD rope extends two pixels beyond each end of the item sprite.
            for (int n=1;n<=2;n++) {
                d.drawTexture(FLOW,39-n,11,0f,16f*((frame+n)%42)+7,1,2,16,672);
                d.drawTexture(FLOW,54+n,11,15f,16f*((frame+42-n)%42)+7,1,2,16,672);
            }
        }
        RenderSystem.disableBlend();

        // The supplied icon already shows the coated edge. Restore only
        // the coated pixels when inactive, sampling its teal palette.
        if (!Coating.active(p)) {
            // Teal outline, bevel and edge sampled directly from the PNG.
            for (int i=0;i<8;i++) {
                int x=11+i,y=13-i;
                d.fill(x,y,x+1,y+1,0xff156355);
                d.fill(x+1,y,x+2,y+1,0xff1e8a77);
                if (i>0) d.fill(x-1,y,x,y+1,0xff082520);
            }
            d.fill(18,5,21,6,0xff082520);
        }
        double power=SkyView.charging(); // Training shows the cost without paying it.
        if (power>=0 && !practice) power=Math.min(power,Math.max(0,Balance.affordable(armTicks)));
        int cost=power<0 ? 0 : Balance.maceCost(power);
        float beat=(float)(0.5-0.5*Math.cos(((p.age%20)+dt)*Math.PI/10));
        if (cost>0) {
            // The slice of the meter that this throw will use, in the colours of the ready gems.
            int top=22-rows(armFill,Willpower.CAP), slice=Math.max(1,Math.round(18f*cost/Willpower.CAP));
            for (int y=Math.max(4,top);y<Math.min(22,top+slice);y++)
                d.fill(29,y,31,y+1,((int)(120+135*beat)<<24)|(y==Math.max(4,top) ? 0xffb47f : 0xff2330));
        }
        plaque(d,14,cost>0 ? "-"+MathHelper.ceil(cost/20f)+"s" : practice ? Balance.ARM_SECONDS+"s" : MathHelper.ceil(armTicks/20f)+"s",
                cost>0 ? HOT : PALE);
        plaque(d,81,!crowned ? "---" : practice ? "100%" : recovery>0 ? MathHelper.ceil(recovery/20f)+"s" : Math.max(0,charge)+"%",
                crowned && !practice && recovery>0 ? HOT : PALE);
        if (advanced()) {
            boolean able=Coating.active(p) && (practice || armTicks>=Balance.MACE_TAP);
            badge(d,able ? MACE_READY : MACE_DIM,able && SkyView.charging()>=1 ? beat : 0);
        }
        RenderSystem.setShaderColor(tint[0],tint[1],tint[2],tint[3]);
        m.pop();
    }

    /** Colour climbs the crown like a bar. It is whole only when Conqueror's can be cast. */
    private static void crown(DrawContext d,float gold) {
        d.drawTexture(CROWN,68,0,26f,0f,26,26,52,26);
        // The crown itself covers rows 6 to 18. The frame is the same in both copies.
        float level=13*gold;
        int whole=Math.min(13,(int)level);
        float part=level-whole;
        if (whole>0) d.drawTexture(CROWN,68,19-whole,0f,19f-whole,26,whole,52,26);
        if (whole<13 && part>0.01f) {
            RenderSystem.setShaderColor(1,1,1,part);
            d.drawTexture(CROWN,68,18-whole,0f,18f-whole,26,1,52,26);
            RenderSystem.setShaderColor(1,1,1,1);
        }
    }

    private static float advance(float value,int target) {
        // Ease gains over a few ticks. A spent charge clears immediately.
        return target-value<0.5f ? target : value+(target-value)*0.4f;
    }

    private static final int PALE=0xffd6b286, HOT=0xffff5a4a;
    // Three by five pixel glyphs, one octal digit per row from the top.
    private static int glyph(char c) {
        return switch (c) {
            case '0' -> 075557; case '1' -> 026227; case '2' -> 071747; case '3' -> 071717;
            case '4' -> 055711; case '5' -> 074717; case '6' -> 074757; case '7' -> 071122;
            case '8' -> 075757; case '9' -> 075717; case '-' -> 000700; case 's' -> 000326;
            case '%' -> 051245; default -> 0;
        };
    }
    // Advanced Armament: a small copy of the icon frames on the corner of the sword's.
    // Colours follow the letters k a b c d h n: outline, four head shades, handle, grip.
    private static final String[] MACE={"..kkk.",".kabck",".kbcdk",".hcdk.","hnkk..","n....."};
    private static final int[] MACE_READY={0x14141c,0xced4de,0x969dac,0x6c7282,0x4a4e5c,0xd6b286,0x3e2a18},
            MACE_DIM={0x3e2a18,0xb8946c,0xa5825f,0x967453,0x6c4c2f,0x967453,0x3e2a18},
            MACE_FULL={0x3a0409,0xffe2b0,0xff8054,0xe83430,0xa81420,0xd6b286,0x3e2a18};
    private static void badge(DrawContext d,int[] colours,float glow) {
        int x=17, y=16, n=10;
        d.fill(x+1,y,x+n-1,y+n,0xffaf8d2d);
        d.fill(x,y+1,x+n,y+n-1,0xffaf8d2d);
        d.fill(x+1,y,x+n-1,y+1,0xffbc982d);
        d.fill(x,y+1,x+1,y+5,0xffbc982d);
        d.fill(x+1,y+n-1,x+n-1,y+n,0xffa47a00);
        d.fill(x+n-1,y+5,x+n,y+n-1,0xffa47a00);
        d.fill(x+1,y+1,x+n-1,y+n-1,0xff3a0409);
        d.fill(x+2,y+2,x+n-2,y+n-2,0xff7f5a38);
        for (int row=0;row<6;row++) for (int col=0;col<6;col++) {
            int i="kabcdhn".indexOf(MACE[row].charAt(col));
            if (i<0) continue;
            int px=x+2+col, py=y+2+row;
            d.fill(px,py,px+1,py+1,0xff000000|colours[i]);
            int hot=(int)(255*glow);
            if (hot>3) d.fill(px,py,px+1,py+1,(hot<<24)|MACE_FULL[i]);
        }
    }
    /** A small brass plate below an icon, built from the colours of the supplied frame. */
    private static void plaque(DrawContext d,int centre,String text,int ink) {
        int w=text.length()*4+5, x=centre-w/2, y=27;
        d.fill(x+1,y,x+w-1,y+11,0xffaf8d2d);
        d.fill(x,y+1,x+w,y+10,0xffaf8d2d);
        d.fill(x+1,y,x+w-1,y+1,0xffbc982d);
        d.fill(x+1,y+10,x+w-1,y+11,0xffa47a00);
        d.fill(x+1,y+1,x+w-1,y+10,0xff3a0409);
        d.fill(x+2,y+2,x+w-2,y+9,0xff4c050c);
        for (int i=0;i<text.length();i++) {
            int bits=glyph(text.charAt(i));
            for (int n=0;n<15;n++) if ((bits>>(14-n)&1)!=0) {
                int px=x+3+i*4+n%3, py=y+3+n/3;
                d.fill(px,py,px+1,py+1,ink);
            }
        }
    }

    private static int rows(float amount,int cap) {
        return amount>=cap ? 18 : amount<=0 ? 0 : MathHelper.clamp(Math.round(18*amount/cap),1,17);
    }
    private static void meter(DrawContext d,int x,float amount,int cap) {
        int rows=rows(amount,cap);
        if (rows==18) {
            region(d,x,0,4,26);
            return;
        }
        region(d,x,0,4,4);
        region(d,x,4,1,1);
        region(d,x+3,4,1,1);
        if (rows>0) {
            region(d,x,22-rows,4,4+rows);
        } else {
            region(d,x,21,1,1);
            region(d,x+3,21,1,1);
            region(d,x,22,4,4);
        }
    }

    private static void region(DrawContext d,int x,int y,int w,int h) {
        d.drawTexture(STATUS,x,y,(float)x,(float)y,w,h,94,26);
    }
}
