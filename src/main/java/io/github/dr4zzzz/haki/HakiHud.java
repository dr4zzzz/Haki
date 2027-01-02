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
    /** The sword's frame with the Gold rings fist, one under the other: off, on, then the 42 ticks of the Advanced heartbeat. */
    private static final Identifier FIST = Identifier.of("haki","textures/gui/fist.png");
    private static final float TARGET_SCALE=1.2f;
    private static int flowTick=-1;
    private static float fill, armFill;
    private static boolean shown=true,practice,king,advanced;
    private static KeyBinding toggle;
    static boolean low(net.minecraft.entity.Entity player) {
        return player==MinecraftClient.getInstance().player && !practice && armTicks<Balance.ARM_LOW;
    }
    static boolean affordsThrow() { return practice || armTicks>=Balance.MACE_MIN; }
    static boolean advanced() { return advanced || practice; }
    static boolean unlocked() { return charge>=0 || practice; }
    /** What the HUD shows. It waits for the chest to open before it gives Advanced away. */
    private static boolean revealed() { return ChestView.running() ? ChestView.opened() : advanced() && !HandLook.unlocking(); }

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
            flowTick=revealed() ? (flowTick+1)%42 : -1;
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
        region(d,66,0,2,26); // Right edge of the Conqueror's bar. The crown icon starts at 68.
        boolean crowned=practice || king;
        float gold=!crowned ? 0 : practice ? 1 : Math.min((charge>=Haki.MAX ? Haki.MAX : fill)/Haki.MAX,
                recovery>0 ? 1-recovery/(float)Balance.KING_COOLDOWN : 1);
        crown(d,MathHelper.clamp(gold,0,1));
        meter(d,28,practice || armTicks>=Willpower.CAP ? Willpower.CAP : armFill,Willpower.CAP);
        meter(d,62,practice || charge>=Haki.MAX ? Haki.MAX : fill,Haki.MAX);
        if (revealed()) { // The wave running through the rope marks Advanced Armament.
            int frame=Math.max(0,flowTick);
            d.drawTexture(FLOW,39,4,0f,16f*frame,16,16,16,672);
            // The HUD rope extends two pixels beyond each end of the item sprite.
            for (int n=1;n<=2;n++) {
                d.drawTexture(FLOW,39-n,11,0f,16f*((frame+n)%42)+7,1,2,16,672);
                d.drawTexture(FLOW,54+n,11,15f,16f*((frame+42-n)%42)+7,1,2,16,672);
            }
        }
        RenderSystem.disableBlend();

        // Bare when Armament is off, black when it is on. With Advanced it beats in step with the rope.
        boolean on=Coating.active(p);
        int cell=revealed() && (on || ChestView.running()) ? 2+Math.max(0,flowTick) : on ? 1 : 0;
        d.drawTexture(FIST,0,0,0f,26f*cell,26,26,26,26*44);
        double power=SkyView.charging(); // Training shows the cost without paying it.
        int cost=power<0 ? 0 : practice ? Balance.maceCost(power) : Math.min(armTicks,Balance.maceCost(power));
        float beat=(float)(0.5-0.5*Math.cos(((p.age%20)+dt)*Math.PI/10));
        if (cost>0) {
            // The slice of the meter that this throw will use, in the colours of the ready gems.
            int top=22-rows(armFill,Willpower.CAP), slice=Math.max(1,Math.round(18f*cost/Willpower.CAP));
            for (int y=Math.max(4,top);y<Math.min(22,top+slice);y++)
                d.fill(29,y,31,y+1,((int)(120+135*beat)<<24)|(y==Math.max(4,top) ? 0xffb47f : 0xff2330));
        }
        plaque(d,14,(cost>0 ? "-"+Balance.percent(cost) : practice ? "100" : Balance.percent(armTicks))+"%",
                cost>0 ? HOT : PALE);
        plaque(d,81,!crowned ? "---" : practice ? "100%" : recovery>0 ? MathHelper.ceil(recovery/20f)+"s" : Math.max(0,charge)+"%",
                crowned && !practice && recovery>0 ? HOT : PALE);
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
