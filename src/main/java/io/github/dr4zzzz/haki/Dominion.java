package io.github.dr4zzzz.haki;

import java.util.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

public final class Dominion {
    private static final Identifier WHITE = Identifier.of("haki","textures/entity/fleck.png");
    private static final List<Effect> events = new ArrayList<>();
    private static int clock;
    private record Effect(ClientWorld world,int id,Vec3d pos,int born,int seed,int end) {}

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Conqueror.Cue.ID,(cue,ctx) ->
            ctx.client().execute(() -> {
                var mc = ctx.client();
                if (mc.world == null || mc.player == null) return;
                if (cue.id() >= 0) {
                    events.removeIf(e -> e.id == cue.id());
                    if (mc.player.getId() == cue.id()) Ritual.begin(mc.player,true);
                }
                if (cue.id() < 0) {
                    // Keep the sphere visible until the last strike has faded.
                    for (int i=0;i<events.size();i++) {
                        Effect e=events.get(i);
                        if (e.id==~cue.id()) events.set(i,new Effect(e.world,e.id,e.pos,e.born,e.seed,
                                Math.max(e.end,clock+24)));
                    }
                }
                Vec3d pos = new Vec3d(cue.x(),cue.y(),cue.z());
                if (events.size() >= 256) events.removeIf(e -> e.id < 0 && clock-e.born > 4);
                events.add(new Effect(mc.world,cue.id(),pos,clock,pos.hashCode() ^ clock,clock+(cue.id()<0?12:61)));
            }));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!client.isPaused()) clock++;
            events.removeIf(e -> e.world != client.world || clock >= e.end);
        });
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
            if (events.isEmpty() || ctx.matrixStack()==null || ctx.consumers()==null) return;
            var entry = ctx.matrixStack().peek();
            var camera = ctx.camera().getPos();
            float dt = ctx.tickCounter().getTickDelta(false);
            var ink = ctx.consumers().getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE));
            for (var e:events) if (e.world == ctx.world() && e.id<0) {
                bolt(entry,ink,e.pos.subtract(camera),clock-e.born+dt,e.seed);
            }
            for (var e : events) if (e.world == ctx.world() && e.id >= 0) {
                float age = clock - e.born + dt;
                if (age >= 16 && age < 38) {
                    var actor = e.world.getEntityById(e.id);
                    if (actor == null || actor.isInvisible() || !actor.isAlive()) continue;
                    boolean local = actor == MinecraftClient.getInstance().player;
                    if (local && (!Ritual.playing(actor) || !Ritual.conquering)) continue;
                    Vec3d at = actor.getLerpedPos(dt).subtract(camera).add(0,local ? 1.96 : 2.26,0);
                    speak(ctx.matrixStack(),ctx.consumers(),ctx.camera(),at,age);
                }
            }
            var glass = ctx.consumers().getBuffer(RenderLayer.getEntityTranslucent(WHITE));
            for (var e:events) if (e.world == ctx.world() && e.id>=0) {
                sphere(ctx.matrixStack(),glass,e.pos.subtract(camera),clock-e.born+dt,e.end-e.born);
            }
        });
    }

    public static float kick(int caster, float delta) {
        // Latest local bolt wins so large groups cannot stack the camera offset.
        for (int i=events.size()-1; i>=0; i--) {
            var e = events.get(i);
            if (e.id != ~caster) continue;
            float t = clock-e.born+delta;
            if (t>=5) break;
            return (float)(Math.cos(3.65*t)*Math.exp(-0.64*t));
        }
        return 0;
    }

    private static void patch(MatrixStack.Entry m,VertexConsumer out,
                              int x,int y,int w,int h,double depth,int color) {
        quad(m,out,new Vec3d(x,y,depth),new Vec3d(x+w,y,depth),
                new Vec3d(x+w,y+h,depth),new Vec3d(x,y+h,depth),color);
    }

    private static void speak(MatrixStack matrices,VertexConsumerProvider buffers,Camera camera,
                              Vec3d at,float t) {
        var font = MinecraftClient.getInstance().textRenderer;
        Text words = Text.literal("Kneel.").formatted(Formatting.BOLD);
        int width = font.getWidth(words), pad = (width+1)/2 + 4;
        float pop = Ritual.ease((t-16)/3)*Ritual.ease((38-t)/3);
        if (pop < 0.02f) return;
        matrices.push();
        matrices.translate(at.x,at.y+0.07*pop,at.z);
        matrices.multiply(camera.getRotation());
        float scale = 0.021f*pop;
        matrices.scale(scale,-scale,scale);
        var m=matrices.peek();
        var out=buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE));
        int ink=0xff09070b;
        patch(m,out,-pad,-6,2*pad,12,0,ink);
        patch(m,out,-pad+1,-7,2*pad-2,14,0,ink);
        patch(m,out,-3,7,5,1,0,ink);
        patch(m,out,-2,8,3,1,0,ink);
        patch(m,out,-1,9,1,1,0,ink);
        patch(m,out,-pad+2,6,2*pad-4,1,0.25,0xffa2091b);
        matrices.translate(0,0,0.65);
        font.draw(words,-width*0.5f,-4,0xffffead5,false,matrices.peek().getPositionMatrix(),
                buffers,TextRenderer.TextLayerType.NORMAL,0,LightmapTextureManager.MAX_LIGHT_COORDINATE);
        matrices.pop();
    }

    private static void point(MatrixStack.Entry m,VertexConsumer out,Vec3d p,int color) {
        out.vertex(m,(float)p.x,(float)p.y,(float)p.z).color(color).texture(0.5f,0.5f)
                .overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                .normal(m,0,1,0);
    }
    private static void quad(MatrixStack.Entry m,VertexConsumer out,Vec3d a,Vec3d b,Vec3d c,Vec3d d,int color) {
        point(m,out,a,color); point(m,out,b,color); point(m,out,c,color); point(m,out,d,color);
    }

    private static final int SIDES = 64, BANDS = 32;
    private static final Vec3d[][] SHELL = unitSphere();

    private static Vec3d[][] unitSphere() {
        Vec3d[][] rows = new Vec3d[BANDS+1][SIDES];
        for (int k=0; k<=BANDS; k++) {
            double latitude = Math.PI*(k/(double)BANDS-0.5);
            double ring = k==0 || k==BANDS ? 0 : Math.cos(latitude);
            double y = Math.sin(latitude);
            for (int i=0; i<SIDES; i++) {
                double longitude = 2*Math.PI*i/SIDES;
                rows[k][i] = new Vec3d(ring*Math.cos(longitude), y, ring*Math.sin(longitude));
            }
        }
        return rows;
    }

    private static void sphere(MatrixStack matrices,VertexConsumer out,Vec3d center,float t,int end) {
        if (t < 13 || t >= end) return;
        float radius = Conqueror.RADIUS * Ritual.ease((t-13)/(Conqueror.RELEASE-13));
        int alpha = Math.round(255*0.95f*Ritual.ease((end-t)/13));
        if (alpha < 2 || radius < 0.12f) return;
        int color = (alpha << 24) | 0x040309;
        // Use the same centre as the server's 10-block target check on both sides of the terrain.
        matrices.push();
        matrices.translate(center.x,center.y,center.z);
        matrices.scale(radius,radius,radius);
        var entry = matrices.peek();
        for (int k=0; k<BANDS; k++) {
            Vec3d[] row = SHELL[k], next = SHELL[k+1];
            for (int i=0; i<SIDES; i++) {
                int j = (i+1)%SIDES;
                quad(entry,out,row[i],row[j],next[j],next[i],color);
            }
        }
        matrices.pop();
    }

    private static void bolt(MatrixStack.Entry m,VertexConsumer out,Vec3d hit,float t,int seed) {
        float power = (1-Ritual.ease((t-5)/7))*(t>2 && t<4 ? 0.56f : 1f);
        if (power < 0.03f) return;
        Random rng = new Random(seed + (t>=4 ? 13 : 0));
        shock(m,out,hit,t,seed);
        Vec3d last=hit;
        for (int i=1; i<=22; i++) {
            double h=0.95*i;
            double spread=Math.min(1.8,0.16*i);
            Vec3d next=hit.add((rng.nextDouble()-0.5)*spread,h,(rng.nextDouble()-0.5)*spread);
            double width = (0.24-0.004*i)*power;
            line(m,out,last,next,width);
            if (i%3==2) {
                Vec3d end=next.add(rng.nextDouble()*2.4-1.2,-0.55,rng.nextDouble()*1.8-0.9);
                line(m,out,next,end,0.085*power);
                line(m,out,end,end.add(end.subtract(next).multiply(0.65)).add(0,-0.73,0),0.038*power);
            }
            last=next;
        }
    }

    private static void shock(MatrixStack.Entry m,VertexConsumer out,Vec3d hit,float age,int seed) {
        if (age>=8) return;
        double s=age/8.0, radius=0.15+1.55*(1-(1-s)*(1-s));
        Vec3d base=hit.add(0,0.055+0.08*(1-s)*Math.abs(Math.sin(age*2)),0);
        for (int i=0;i<26;i++) {
            double a=i*Math.PI/13, b=a+0.21;
            Vec3d u=new Vec3d(Math.cos(a),0,Math.sin(a));
            Vec3d v=new Vec3d(Math.cos(b),0,Math.sin(b));
            double r=radius*(1+0.07*Math.sin(i*17+seed));
            double inner=r-0.16*(1-s);
            quad(m,out,base.add(u.multiply(r)),base.add(v.multiply(r)),
                    base.add(v.multiply(inner)),base.add(u.multiply(inner)),
                    i%3==0 ? 0xffea1128 : 0xff10070c);
            if (i%3==0) {
                Vec3d peak=base.add(u.multiply(r*0.84)).add(0,(0.44+0.22*Math.cos(i))*Math.sin(s*Math.PI),0);
                line(m,out,base.add(u.multiply(inner*0.55)),peak,0.05*(1-s));
            }
        }
    }

    // Camera-facing ribbons with a dark core and a narrow red border.
    private static void line(MatrixStack.Entry m,VertexConsumer out,Vec3d a,Vec3d b,double width) {
        Vec3d axis=b.subtract(a).crossProduct(a.add(b)).normalize().multiply(width);
        Vec3d core=axis.multiply(0.68);
        quad(m,out,a.subtract(axis),b.subtract(axis),b.subtract(core),a.subtract(core),0xffff1830);
        quad(m,out,a.subtract(core),b.subtract(core),b.add(core),a.add(core),0xff080309);
        quad(m,out,a.add(core),b.add(core),b.add(axis),a.add(axis),0xffb40019);
    }
}
