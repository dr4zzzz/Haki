package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.*;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.*;
import org.lwjgl.glfw.GLFW;

public final class LeapClient {
    private record Burst(int id,Vec3d pos,int born,float power,boolean landing) {}
    private static final List<Burst> bursts=new ArrayList<>();
    private static final Map<Integer,Integer> starts=new HashMap<>();
    private static int clock, since;
    private static boolean down, held;
    private static ClientWorld world;

    public static boolean holding() { return held; }
    private static void reset(ClientWorld next) {
        world=next; down=held=false; starts.clear(); bursts.clear();
    }
    private static void send(int action) {
        if (ClientPlayNetworking.canSend(Leap.Input.ID)) ClientPlayNetworking.send(new Leap.Input(action));
    }
    static void init() {
        var key=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.haki.leap",
                InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_V,"category.haki"));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client) -> reset(null));
        ClientPlayNetworking.registerGlobalReceiver(Leap.Cue.ID,(cue,ctx) -> ctx.client().execute(() -> {
            var client=ctx.client();
            if (client.world==null || client.player==null) return;
            if (world!=client.world) reset(client.world);
            boolean local=cue.id()==client.player.getId();
            if (cue.power()>Leap.MAX) {
                if (!local) starts.put(cue.id(),clock);
                return;
            }
            starts.remove(cue.id());
            if (local) held=false;
            if (cue.power()!=0) bursts.add(new Burst(cue.id(),new Vec3d(cue.x(),cue.y(),cue.z()),
                    clock,Math.abs(cue.power())/(float)Leap.MAX,cue.power()<0));
        }));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.world!=world) reset(mc.world);
            var p=mc.player;
            if (p==null || mc.isPaused()) return;
            clock++;
            bursts.removeIf(b -> clock-b.born>16);
            starts.entrySet().removeIf(a -> clock-a.getValue()>600 || world.getEntityById(a.getKey())==null);
            boolean pressed=key.isPressed();
            boolean tap=false;
            while (key.wasPressed()) tap=true;
            boolean valid=mc.currentScreen==null && mc.isWindowFocused() && p.isAlive() && !p.isSpectator()
                    && !p.getAbilities().flying && !p.hasVehicle() && !p.isSleeping() && p.isOnGround()
                    && !p.isTouchingWater() && !p.isInLava() && !Ritual.playing(p);
            if (!held && !down && (pressed || tap) && valid && ClientPlayNetworking.canSend(Leap.Input.ID)) {
                held=true; since=clock;
                starts.put(p.getId(),clock);
                send(Leap.START);
            }
            if (held && (!valid || !pressed || clock-since>=600)) {
                boolean launch=valid && !pressed && clock-since<600;
                held=false;
                starts.remove(p.getId());
                send(launch ? Leap.RELEASE : Leap.CANCEL);
            }
            if (held && clock-since==Leap.MAX)
                p.playSound(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,0.85f,0.68f);
            down=pressed;
        });
        WorldRenderEvents.AFTER_ENTITIES.register(LeapClient::render);
        HudRenderCallback.EVENT.register((draw,timer) -> {
            if (!held || MinecraftClient.getInstance().options.hudHidden) return;
            int x=draw.getScaledWindowWidth()/2-30,y=draw.getScaledWindowHeight()/2+20;
            float q=Math.min(1,(clock-since+timer.getTickDelta(false))/Leap.MAX);
            draw.fill(x-2,y-2,x+62,y+4,0xcc09040a);
            for (int i=0;i<10;i++) {
                int w=MathHelper.clamp((int)(q*60)-6*i,0,5);
                draw.fill(x+6*i,y,x+6*i+5,y+2,0xff40101a);
                if (w>0) draw.fill(x+6*i,y,x+6*i+w,y+2,q>=1 ? 0xffffdbcf : 0xffe3122d);
            }
        });
    }

    public static float brace(Entity e,float delta) {
        if (e==null || e.getWorld()!=world) return 0;
        Integer begin=starts.get(e.getId());
        if (begin==null) return 0;
        float age=clock-begin+delta;
        return 0.48f*Ritual.ease(age/7)+0.52f*Ritual.ease(age/Leap.MAX);
    }
    public static float chase(Entity e,float delta) {
        if (e==null || e.getWorld()!=world) return 0;
        for (Burst b:bursts) if (e.getId()==b.id && !b.landing)
            return Ritual.ease(1-(clock-b.born+delta)/10f)*(0.45f+0.55f*b.power);
        return 0;
    }
    public static float shake(Entity e,float delta) {
        if (e==null || e.getWorld()!=world) return 0;
        float amount=brace(e,delta);
        float value=0.32f*amount*amount*MathHelper.sin((clock+delta)*2.46f);
        for (Burst b:bursts) if (e.getId()==b.id) {
            float t=clock-b.born+delta;
            value+=MathHelper.sin(t*1.55f)*(b.landing ? 1.35f : -1.8f)*b.power*Ritual.ease(1-t/7);
        }
        return value;
    }
    private static void render(WorldRenderContext ctx) {
        if (world!=ctx.world() || (starts.isEmpty() && bursts.isEmpty())
                || ctx.matrixStack()==null || ctx.consumers()==null) return;
        float dt=ctx.tickCounter().getTickDelta(false);
        Vec3d camera=ctx.camera().getPos();
        var m=ctx.matrixStack();
        var out=ctx.consumers().getBuffer(RenderLayer.getEntityCutoutNoCull(Coating.FLECK));
        for (var entry:starts.entrySet()) {
            var actor=world.getEntityById(entry.getKey());
            if (actor==null || actor.isInvisible()) continue;
            float age=clock-entry.getValue()+dt, q=Math.min(1,age/Leap.MAX);
            Vec3d at=actor.getLerpedPos(dt).subtract(camera);
            ring(m,out,at,1.5-0.92*q,0.04+0.035*q,age*0.055,0.1,0xffab091e);
            for (int i=0;i<26;i++) {
                double f=(age*(0.026+q*0.013)+i*0.618)%1;
                double a=i*2.4+f*1.7+age*0.03;
                double r=(1-f)*(1.1-q*0.36)+0.34;
                Vec3d pos=at.add(Math.cos(a)*r,0.06+f*(0.68+q*0.78),Math.sin(a)*r);
                spark(m,out,pos,0.075*(1-f),i%3==0 ? 0xffee102e : 0xff0a050c);
            }
        }
        for (var b:bursts) {
            double t=clock-b.born+dt, f=Math.min(1,t/12);
            Vec3d at=b.pos.subtract(camera);
            double radius=(b.landing ? 1.5+3*b.power : 1+2*b.power)*(1-Math.pow(1-f,3));
            if (f<1) {
                ring(m,out,at,0.32+radius,0.16*(1-f),0.1,0.09,0xff0b040b);
                ring(m,out,at,0.30+radius*0.91,0.08*(1-f),0.1,0.16,0xffe90724);
                for (int i=0;i<32;i++) {
                    double a=i*2.4, r=(0.42+0.013*i)*radius;
                    double y=(b.landing ? 0.8 : 1.9)*(0.5+0.5*Math.sin(i*31))*4*f*(1-f);
                    spark(m,out,at.add(Math.cos(a)*r,0.12+y,Math.sin(a)*r),0.15*(1-f),
                            i%4==0 ? 0xffff2035 : 0xff100710);
                }
            }
            var actor=world.getEntityById(b.id);
            if (actor==null || b.landing || actor.isInvisible()) continue;
            Vec3d tip=actor.getLerpedPos(dt).subtract(camera);
            Vec3d movement=actor.getPos().subtract(actor.getLerpedPos(0));
            for (int i=1;i<=14;i++) {
                double a=i*2.4+0.3*t;
                spark(m,out,tip.subtract(movement.multiply(i*0.17)).add(Math.sin(a)*0.3,0.4,Math.cos(a)*0.3),
                        0.12*(1-i/16.0)*Math.max(0,1-t/16),i%3==0 ? 0xffe8102b : 0xff0b050d);
            }
        }
    }
    private static void ring(MatrixStack m,VertexConsumer out,Vec3d at,double r,double width,
                             double phase,double height,int color) {
        for (int i=0;i<48;i++) {
            if (i%12==0) continue;
            double a=phase+i*Math.PI/24;
            m.push();
            m.translate(at.x+Math.cos(a)*r,at.y+height,at.z+Math.sin(a)*r);
            m.multiply(RotationAxis.POSITIVE_Y.rotation((float)-a));
            Coating.block(m,out,0,0,0,(float)width*16,(float)width*9,(float)r*2.15f,
                    LightmapTextureManager.MAX_LIGHT_COORDINATE,color);
            m.pop();
        }
    }
    private static void spark(MatrixStack m,VertexConsumer out,Vec3d at,double size,int color) {
        if (size<0.009) return;
        float w=(float)size*16;
        m.push();
        m.translate(at.x,at.y,at.z);
        Coating.block(m,out,0,0,0,w,w*1.35f,w,LightmapTextureManager.MAX_LIGHT_COORDINATE,color);
        m.pop();
    }
}
