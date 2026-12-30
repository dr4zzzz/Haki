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
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.*;
import org.lwjgl.glfw.GLFW;

final class HakiHud {
    private static int charge=-1,recovery,age=-1,armTicks;
    // Cue flight from the visible burst, independent of lingering particle lifetimes.
    private static final int BURST=24, DEPART=BURST+6, DOCK=DEPART+10;
    private static float fill;
    private static boolean shown=true,practice;
    private static KeyBinding toggle;
    private static ItemStack knot;
    static boolean unlocked() { return charge>=0 || practice; }

    static void init() {
        toggle=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.haki.hud",
                InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_V,"category.haki"));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> {
            charge=age=-1; fill=armTicks=recovery=0; practice=false; shown=true;
        });
        ClientPlayNetworking.registerGlobalReceiver(Willpower.State.ID,(state,ctx) ->
            ctx.client().execute(() -> {
                if (charge<0) fill=Math.max(0,state.charge());
                charge=state.charge();
                armTicks=state.armTicks();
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
            if (!practice && Coating.active(p) && armTicks>0) armTicks--;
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
            if (age<0 || age>=DEPART) fill+=((practice ? Haki.MAX : charge)-fill)*0.32f;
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

    private static void render(DrawContext d,float dt) {
        var mc=MinecraftClient.getInstance();
        var p=mc.player;
        if (!shown || !unlocked() || mc.options.hudHidden || p==null || !p.isAlive() || p.isSpectator()) return;
        var m=d.getMatrices();
        if (age>=0 && age<DOCK) {
            float t=age+dt, travel=Ritual.ease((t-DEPART)/(DOCK-DEPART));
            float scale=(1.4f+1.1f*Ritual.ease(t/8))*(1-0.72f*travel);
            m.push();
            m.translate(MathHelper.lerp(travel,d.getScaledWindowWidth()*0.5f,18f),
                    MathHelper.lerp(travel,d.getScaledWindowHeight()*0.52f,22f)-18*Math.sin(travel*Math.PI),0);
            m.multiply(RotationAxis.POSITIVE_Z.rotation((float)(0.25*Math.sin(t*0.31))));
            m.scale(scale,scale,1);
            d.drawItem(knot,-8,-8);
            m.pop();
            return;
        }
        int value=practice ? Haki.MAX : charge;
        m.push();
        m.translate(30,30,0);
        if (age>=DOCK) m.translate(-12*(1-Ritual.ease((age+dt-DOCK)/8)),0,0);
        int reserve=practice ? Willpower.CAP : armTicks;
        boolean active=Coating.active(p);
        tab(d,Ritual.activate,"Armament",-16,136,0,reserve>0);
        tab(d,Ritual.conquer,"Conqueror’s",1,136,practice ? 0 : recovery,value==Haki.MAX);
        var font=mc.textRenderer;
        String n=(active ? "ON " : "")+((reserve+Willpower.UNIT-1)/Willpower.UNIT);
        d.drawTextWithShadow(font,n,125-font.getWidth(n),-13,active ? 0xffffac72 : GOLD);
        d.fill(41,-4,127,-2,0xff250e0a);
        if (reserve>0) d.fill(41,-4,41+(85*reserve+Willpower.CAP-1)/Willpower.CAP,-2,
                active ? 0xffff512d : 0xffe0a44c);
        dial(d,value,fill);
        m.pop();
    }

    private static final int INK=0xff210e0a, BRASS=0xffbd7d32, GOLD=0xffffdc87;
    // Stacked bands of dark wood with a recessed key and a bevel on the outer cap.
    private static void tab(DrawContext d,KeyBinding key,String label,int y,int end,int ticks,boolean ready) {
        var font=MinecraftClient.getInstance().textRenderer;
        int rim=ready ? BRASS : 0xff734529;
        d.fill(10,y,end-3,y+16,INK);
        d.fill(end-3,y+3,end,y+13,INK);
        d.fill(12,y+1,end-4,y+15,rim);
        d.fill(end-5,y+3,end-2,y+13,rim);
        d.fill(14,y+2,end-5,y+14,0xff482013);
        d.fill(14,y+2,end-5,y+4,0xff69361c);
        d.fill(14,y+12,end-5,y+14,0xff32130e);
        d.fill(23,y+1,40,y+2,ready ? GOLD : BRASS);
        d.fill(22,y+2,38,y+14,0xff8d5527);
        d.fill(23,y+3,37,y+13,0xff29100b);
        String k=font.trimToWidth(key.getBoundKeyLocalizedText().getString(),13);
        d.drawTextWithShadow(font,k,30-font.getWidth(k)/2,y+4,GOLD);
        String time=ticks>0 ? ((ticks+19)/20)+"s" : "";
        int limit=end-48-(ticks>0 ? font.getWidth(time)+2 : 0);
        d.drawTextWithShadow(font,font.trimToWidth(label,limit),41,y+4,
                ticks>0 ? 0xffdea875 : ready ? 0xffffedb4 : 0xffbd977c);
        if (ticks>0) d.drawTextWithShadow(font,time,end-7-font.getWidth(time),y+4,GOLD);
        else d.fill(end-9,y+6,end-6,y+9,ready ? GOLD : 0xff81412b);
    }

    private static void disc(DrawContext d,int radius,int top,int bottom) {
        for (int y=-radius;y<=radius;y++) {
            int w=(int)Math.sqrt(radius*radius-y*y);
            d.fill(-w,y,w+1,y+1,y<0 ? top : bottom);
        }
    }

    // Twenty inset stones around an enamel lightning seal. Fill clockwise from twelve.
    private static void dial(DrawContext d,int value,float smooth) {
        var font=MinecraftClient.getInstance().textRenderer;
        boolean full=value==Haki.MAX;
        disc(d,22,INK,INK);
        disc(d,21,0xffedbb60,0xff83441c);
        disc(d,20,0xff9f6028,0xffc98b3a);
        disc(d,19,0xff341612,0xff200c0a);
        disc(d,15,0xff955522,0xffefb65e);
        disc(d,14,INK,INK);
        disc(d,13,full ? 0xff78221b : 0xff54271a,full ? 0xff4a1012 : 0xff36160f);
        for (int i=0;i<20;i++) {
            double a=i*Math.PI/10;
            int x=(int)Math.round(17.5*Math.sin(a)),y=-(int)Math.round(17.5*Math.cos(a));
            int n=MathHelper.clamp(Math.round(smooth-i*5),0,4);
            d.fill(x-1,y-1,x+2,y+2,0xff713922);
            if (n>0) {
                d.fill(x-1,y+2-Math.min(n,3),x+2,y+2,full ? 0xfffaba45 : 0xffde4324);
                d.fill(x-1,y-1,x+1,y,full ? 0xffffefae : 0xffffa555);
            }
        }
        int metal=full ? 0xffffedac : 0xffe7ab56;
        d.fill(0,-11,4,-9,metal);
        d.fill(-2,-9,2,-7,metal);
        d.fill(-4,-7,1,-5,metal);
        d.fill(-5,-5,5,-4,metal);
        d.fill(-1,-4,4,-2,metal);
        d.fill(-2,-2,2,0,metal);
        d.fill(-3,0,0,1,metal);
        String amount=practice ? "MAX" : Integer.toString(value);
        d.drawTextWithShadow(font,amount,-font.getWidth(amount)/2,3,0xffffedc0);
    }
}
