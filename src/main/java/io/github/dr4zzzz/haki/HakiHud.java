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
    private static final int FLIGHT=15;
    private static int depart=-1;
    private static final java.util.List<net.minecraft.client.particle.Particle> motes=new java.util.ArrayList<>();
    private static boolean shown=true,practice;
    private static KeyBinding toggle;
    private static ItemStack knot;
    static boolean unlocked() { return charge>=0 || practice; }

    static void init() {
        toggle=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.haki.hud",
                InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_V,"category.haki"));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> {
            motes.clear(); charge=age=depart=-1; armTicks=recovery=0; practice=false; shown=true;
        });
        ClientPlayNetworking.registerGlobalReceiver(Willpower.State.ID,(state,ctx) ->
            ctx.client().execute(() -> {
                charge=state.charge();
                armTicks=state.armTicks();
                recovery=state.recovery();
                if (state.awaken()) {
                    knot=new ItemStack(Haki.KNOT);
                    Haki.setCharge(knot,Haki.MAX);
                    motes.clear(); age=0; depart=-1; shown=true;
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
                motes.removeIf(particle -> !particle.isAlive());
                // Wait for the final burst as well as the spiral. Bound stale references
                // in case the world changes or another mod evicts particles without ticking them.
                if (depart<0 && age>=27 && (motes.isEmpty() || age>=120)) {
                    motes.clear();
                    depart=age;
                }
                if (depart>=0 && age==depart+FLIGHT) {
                    p.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP,0.48f,1.18f);
                    p.sendMessage(Text.literal(practice ? "Training preview  •  " : "Haki awakened  •  ")
                            .append(toggle.getBoundKeyLocalizedText()).append("  Toggle HUD"),true);
                }
                if (depart>=0 && age>=depart+FLIGHT+8) age=depart=-1;
            }
        });
        HudRenderCallback.EVENT.register((d,ticks) -> render(d,ticks.getTickDelta(false)));
    }

    private static final DustColorTransitionParticleEffect EMBER=new DustColorTransitionParticleEffect(
            new Vector3f(0.92f,0.055f,0.10f),new Vector3f(0.24f,0.015f,0.05f),0.68f);

    private static void emit(MinecraftClient mc,ParticleEffect kind,double x,double y,double z,
                             double vx,double vy,double vz) {
        int rate=switch (mc.options.getParticles().getValue()) {
            case MINIMAL -> 8;
            case DECREASED -> 2;
            default -> 1;
        };
        if (rate>1 && mc.world.random.nextInt(rate)!=0) return;
        var particle=mc.particleManager.addParticle(kind,x,y,z,vx,vy,vz);
        if (particle!=null) motes.add(particle);
    }

    // Emit once per game tick. Vanilla owns movement, fading and particle settings.
    private static void awaken(MinecraftClient mc) {
        var p=mc.player;
        var world=mc.world;
        if (p==null || world==null || age>25) return;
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
                emit(mc,EMBER,point.x,point.y,point.z,-offset.x*0.04,0.006,-offset.z*0.04);
                if ((age+i)%3==0)
                    emit(mc,ParticleTypes.ENCHANT,centre.x,centre.y,centre.z,offset.x,offset.y,offset.z);
            }
        }
        if (age==24) {
            for (int i=0;i<16;i++) {
                double a=i*Math.PI/8;
                Vec3d v=right.multiply(Math.cos(a)).add(up.multiply(Math.sin(a))).multiply(i%2==0 ? 0.065 : 0.035);
                emit(mc,i%4==0 ? ParticleTypes.END_ROD : ParticleTypes.WAX_ON,
                        centre.x,centre.y,centre.z,v.x,v.y,v.z);
            }
        }
    }

    private static void render(DrawContext d,float dt) {
        var mc=MinecraftClient.getInstance();
        var p=mc.player;
        if (!shown || !unlocked() || mc.options.hudHidden || p==null || !p.isAlive() || p.isSpectator()) return;
        var m=d.getMatrices();
        if (age>=0 && (depart<0 || age<depart+FLIGHT)) {
            float t=age+dt, travel=depart<0 ? 0 : Ritual.ease((t-depart)/FLIGHT);
            float scale=(1.4f+1.1f*Ritual.ease(t/8))*(1-0.72f*travel);
            m.push();
            m.translate(MathHelper.lerp(travel,d.getScaledWindowWidth()*0.5f,17f),
                    MathHelper.lerp(travel,d.getScaledWindowHeight()*0.52f,23f)-18*Math.sin(travel*Math.PI),0);
            m.multiply(RotationAxis.POSITIVE_Z.rotation((float)(0.25*Math.sin(t*0.31)*(1-travel))));
            m.scale(scale,scale,1);
            d.drawItem(knot,-8,-8);
            m.pop();
            return;
        }
        int reserve=practice ? Willpower.CAP : armTicks;
        boolean active=Coating.active(p);
        int value=practice ? Haki.MAX : charge;
        boolean cooling=!practice && recovery>0;
        m.push();
        m.translate(8,8,0);
        row(d,Ritual.activate,0,30,"Armament",
                (active ? "ON " : "")+((reserve+Willpower.UNIT-1)/Willpower.UNIT),reserve>0);
        lightning(d,reserve,active);
        row(d,Ritual.conquer,32,16,"Conqueror’s",
                cooling ? ((recovery+19)/20)+"s "+value+"%" : value+"%",value==Haki.MAX && !cooling);
        m.pop();
    }

    private static final int GOLD=0xffba872e, LIGHT=0xffffdc87, WOOD=0xff37150f, INK=0xff210e0a;

    private static void row(DrawContext d,KeyBinding key,int y,int h,String name,String status,boolean ready) {
        var font=MinecraftClient.getInstance().textRenderer;
        int trim=ready ? GOLD : 0xff795126;
        d.fill(0,y+2,130,y+h-2,INK);
        d.fill(2,y,128,y+h,INK);
        d.fill(2,y+2,128,y+h-2,WOOD);
        d.fill(2,y,128,y+2,trim);
        d.fill(2,y+h-2,128,y+h,trim);
        d.fill(0,y+2,2,y+h-2,trim);
        d.fill(128,y+2,130,y+h-2,trim);
        d.fill(17,y+2,19,y+h-2,trim);
        String k=font.trimToWidth(key.getBoundKeyLocalizedText().getString(),13);
        d.drawTextWithShadow(font,k,10-font.getWidth(k)/2,y+h/2-4,LIGHT);
        int x=124-font.getWidth(status);
        d.drawTextWithShadow(font,font.trimToWidth(name,x-26),23,y+4,ready ? 0xffffe6b5 : 0xffc8a686);
        d.drawTextWithShadow(font,status,x,y+4,ready ? LIGHT : 0xffdbad79);
    }

    // A single continuous burgundy charge well with chunky stepped gold ends.
    private static void lightning(DrawContext d,int reserve,boolean active) {
        int x=23,y=14;
        d.fill(x+2,y,x+98,y+14,GOLD);
        d.fill(x,y+2,x+100,y+12,GOLD);
        d.fill(x+2,y+2,x+98,y+12,0xff24090b);
        int filled=(96*reserve+Willpower.CAP-1)/Willpower.CAP;
        if (filled<=0) return;
        int stop=x+2+filled;
        d.fill(x+2,y+2,stop,y+12,active ? 0xffa31a1e : 0xff681217);
        int spark=active ? 0xffffdc87 : 0xffd79856;
        for (int i=0;i<4;i++) {
            int a=x+4+i*24;
            band(d,a+11,a+18,y+2,stop,spark);
            band(d,a+8,a+15,y+4,stop,spark);
            band(d,a+5,a+16,y+6,stop,spark);
            band(d,a+9,a+14,y+8,stop,spark);
            band(d,a+6,a+11,y+10,stop,spark);
        }
    }

    private static void band(DrawContext d,int a,int b,int y,int stop,int color) {
        if (stop>a) d.fill(a,y,Math.min(stop,b),y+2,color);
    }
}
