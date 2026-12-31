package io.github.dr4zzzz.haki;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.particle.*;
import org.joml.Vector3f;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Identifier;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.*;
import org.lwjgl.glfw.GLFW;

final class HakiHud {
    private static int charge=-1,recovery,age=-1,armTicks;
    // Cue flight from the visible burst, independent of lingering particle lifetimes.
    private static final int BURST=24, DEPART=BURST+6, DOCK=DEPART+10;
    private static final Identifier STATUS = Identifier.of("haki","textures/gui/status.png");
    private static final Identifier FLOW = Identifier.of("haki","textures/gui/knot_flow.png");
    private static final float TARGET_SCALE=1.2f;
    private static int flowTick=-1;
    private static float fill, armFill;
    private static boolean shown=true,practice;
    private static KeyBinding toggle;
    private static ItemStack knot;
    static boolean low(net.minecraft.entity.Entity player) {
        return player==MinecraftClient.getInstance().player && !practice && armTicks<15*Willpower.UNIT;
    }
    static boolean unlocked() { return charge>=0 || practice; }

    static void init() {
        toggle=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.haki.hud",
                InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_V,"category.haki"));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> {
            charge=age=flowTick=-1; armFill=fill=armTicks=recovery=0; practice=false; shown=true;
        });
        ClientPlayNetworking.registerGlobalReceiver(Willpower.State.ID,(state,ctx) ->
            ctx.client().execute(() -> {
                if (charge<0) {
                    fill=Math.max(0,state.charge());
                    armFill=state.armTicks();
                }
                charge=state.charge();
                armTicks=state.armTicks();
                recovery=state.recovery();
                if (state.awaken()) {
                    knot=new ItemStack(Haki.KNOT);
                    Haki.setCharge(knot,Haki.MAX);
                    age=0; shown=true; armFill=fill=0;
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
            if (!practice && Coating.active(p) && armTicks>0) armTicks--;
            flowTick=full() ? (flowTick+1)%42 : -1;
            if (age>=0) {
                age++;
                awaken(mc);
                if (age==DOCK) {
                    p.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP,0.48f,1.18f);
                    p.sendMessage(Text.literal(practice ? "Training preview  •  " : "Haki awakened  •  ")
                            .append(toggle.getBoundKeyLocalizedText()).append("  Toggle HUD"),true);
                }
                if (age>=DOCK+8) age=-1;
            }
            if (age<0 || age>=DEPART) {
                fill=advance(fill,practice ? Haki.MAX : Math.max(0,charge));
                armFill=advance(armFill,practice ? Willpower.CAP : armTicks);
            }
        });
        HudRenderCallback.EVENT.register((d,ticks) -> render(d,ticks.getTickDelta(false)));
    }

    private static final DustColorTransitionParticleEffect EMBER=new DustColorTransitionParticleEffect(
            new Vector3f(0.92f,0.055f,0.10f),new Vector3f(0.24f,0.015f,0.05f),0.68f);

    // Emit once per game tick. Vanilla owns movement, fading and particle settings.
    private static void awaken(MinecraftClient mc) {
        var p=mc.player;
        var world=mc.world;
        if (p==null || world==null || age>BURST) return;
        boolean first=mc.options.getPerspective().isFirstPerson();
        Vec3d forward=p.getRotationVec(1);
        Vec3d right=Vec3d.fromPolar(0,p.getYaw()+90);
        Vec3d up=right.crossProduct(forward).normalize();
        Vec3d centre=first ? p.getEyePos().add(forward.multiply(1.4)).add(up.multiply(-0.1))
                : p.getPos().add(0,1.05,0);
        if (age<=22) {
            float t=age/22f;
            double radius=(first ? 0.62 : 1.14)*(1-0.84*Ritual.ease(t));
            for (int i=0;i<2;i++) {
                double a=t*6.6+i*Math.PI;
                Vec3d offset=first ? right.multiply(radius*Math.cos(a)).add(up.multiply(radius*Math.sin(a)))
                        : new Vec3d(radius*Math.cos(a),1.25*t-0.65,radius*Math.sin(a));
                Vec3d point=centre.add(offset);
                world.addParticle(EMBER,point.x,point.y,point.z,-offset.x*0.04,0.006,-offset.z*0.04);
                if ((age+i)%3==0)
                    world.addParticle(ParticleTypes.ENCHANT,centre.x,centre.y,centre.z,offset.x,offset.y,offset.z);
            }
        }
        if (age==BURST) {
            for (int i=0;i<16;i++) {
                double a=i*Math.PI/8;
                Vec3d v=right.multiply(Math.cos(a)).add(up.multiply(Math.sin(a))).multiply(i%2==0 ? 0.065 : 0.035);
                world.addParticle(i%4==0 ? ParticleTypes.END_ROD : ParticleTypes.WAX_ON,
                        centre.x,centre.y,centre.z,v.x,v.y,v.z);
            }
        }
    }

    private static boolean full() {
        return practice || armTicks>=Willpower.CAP || charge>=Haki.MAX;
    }

    private static void render(DrawContext d,float dt) {
        var mc=MinecraftClient.getInstance();
        var p=mc.player;
        if (!shown || !unlocked() || mc.options.hudHidden || p==null || !p.isAlive() || p.isSpectator()) return;
        // Round to physical pixels to keep every source texel the same width.
        double gui=mc.getWindow().getScaleFactor();
        float scaleHud=(float)(Math.max(1,Math.round(gui*TARGET_SCALE))/gui);
        var m=d.getMatrices();
        if (age>=0 && age<DOCK) {
            float t=age+dt, travel=Ritual.ease((t-DEPART)/(DOCK-DEPART));
            float scale=(1.4f+1.1f*Ritual.ease(t/8))*(1-0.72f*travel);
            m.push();
            m.translate(MathHelper.lerp(travel,d.getScaledWindowWidth()*0.5f,8f+47*scaleHud),
                    MathHelper.lerp(travel,d.getScaledWindowHeight()*0.52f,8f+13*scaleHud)-18*Math.sin(travel*Math.PI),0);
            m.multiply(RotationAxis.POSITIVE_Z.rotation((float)(0.25*Math.sin(t*0.31))));
            m.scale(scale,scale,1);
            d.drawItem(knot,-8,-8);
            m.pop();
            return;
        }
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
        region(d,66,0,28,26);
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
        boolean ready=(practice || (charge==Haki.MAX && recovery==0))
                && !Ritual.locked(p) && p.isOnGround() && !p.hasVehicle()
                && !p.isSneaking() && !p.isSleeping() && !p.isSwimming()
                && p.getMainHandStack().isIn(ItemTags.SWORDS);
        if (ready) {
            double wave=0.5-0.5*Math.cos(((p.age%30)+dt)*Math.PI/15);
            int ruby=((int)(224*wave)<<24)|0xff2330;
            int glint=((int)(217*wave*wave)<<24)|0xffb47f;
            for (int x=77;x<=83;x+=3) {
                d.fill(x,14,x+2,16,ruby);
                d.fill(x,14,x+1,15,glint);
            }
        }
        RenderSystem.setShaderColor(tint[0],tint[1],tint[2],tint[3]);
        m.pop();
    }

    private static float advance(float value,int target) {
        // Ease gains over a few ticks. A spent charge clears immediately.
        return target-value<0.5f ? target : value+(target-value)*0.4f;
    }

    private static void meter(DrawContext d,int x,float amount,int cap) {
        int rows=amount>=cap ? 18 : amount<=0 ? 0 : MathHelper.clamp(Math.round(18*amount/cap),1,17);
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
