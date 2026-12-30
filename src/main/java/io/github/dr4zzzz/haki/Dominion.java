package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

final class Dominion {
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
                    // Keep the dome visible until the last strike has faded.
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
            var glass = ctx.consumers().getBuffer(RenderLayer.getEntityTranslucent(WHITE));
            for (var e:events) if (e.world == ctx.world() && e.id>=0) {
                dome(entry,glass,e.pos.subtract(camera),clock-e.born+dt,e.end-e.born);
            }
        });
    }

    private static void point(MatrixStack.Entry m,VertexConsumer out,Vec3d p,int color) {
        out.vertex(m,(float)p.x,(float)p.y,(float)p.z).color(color).texture(0.5f,0.5f)
                .overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                .normal(m,0,1,0);
    }
    private static void quad(MatrixStack.Entry m,VertexConsumer out,Vec3d a,Vec3d b,Vec3d c,Vec3d d,int color) {
        point(m,out,a,color); point(m,out,b,color); point(m,out,c,color); point(m,out,d,color);
    }

    private static void dome(MatrixStack.Entry m,VertexConsumer out,Vec3d center,float t,int end) {
        if (t < 13 || t>=end) return;
        double r = Conqueror.RADIUS * Ritual.ease((t-13)/(Conqueror.RELEASE-13));
        float fade = Ritual.ease((end-t)/13);
        int opacity = (int)((115+65*Math.max(0,1-Math.abs(t-Conqueror.RELEASE)/5))*fade);
        if (opacity < 2 || r < 0.12) return;
        Vec3d pivot = center.add(0,0.13,0);
        int sides = 64;
        for (int i=0; i<sides; i++) {
            double a = i*2*Math.PI/sides, b=(i+1)*2*Math.PI/sides;
            Vec3d u = new Vec3d(Math.cos(a),0,Math.sin(a));
            Vec3d v = new Vec3d(Math.cos(b),0,Math.sin(b));
            Vec3d p = pivot.add(u.multiply(r)), q = pivot.add(v.multiply(r));
            // Two narrow rings travel along the ground at the wavefront.
            for (int band=0;band<2;band++) {
                double edge = r*(band==0 ? 0.998 : 0.94);
                double width = Math.min(edge*0.2,band==0 ? 0.16 : 0.055);
                quad(m,out,pivot.add(u.multiply(edge)),pivot.add(v.multiply(edge)),
                     pivot.add(v.multiply(edge-width)),pivot.add(u.multiply(edge-width)),
                     ((int)(235*fade)<<24) | (band==0 ? 0xaf0618 : 0x12070c));
            }
            for (int k=1;k<=12;k++) {
                double angle=k*Math.PI/24;
                double h=Math.sin(angle)*r, rad=Math.cos(angle)*r;
                Vec3d pn=pivot.add(u.multiply(rad)).add(0,h,0);
                Vec3d qn=pivot.add(v.multiply(rad)).add(0,h,0);
                int shade=k==1 ? 0x2c040c : 0x090711;
                quad(m,out,p,q,qn,pn,(opacity<<24)|shade);
                p=pn; q=qn;
            }
            if (i%4==0) {
                double h=0.26+0.38*(1+Math.sin(i*91+t*0.4));
                Vec3d foot=pivot.add(u.multiply(r*0.985));
                Vec3d tangent=new Vec3d(-u.z,0,u.x).multiply(0.045);
                quad(m,out,foot.subtract(tangent),foot.add(tangent),foot.add(0,h,0),
                        foot.add(0,h,0),((int)(210*fade)<<24)|0xdf0c26);
            }
        }
    }

    private static void bolt(MatrixStack.Entry m,VertexConsumer out,Vec3d hit,float t,int seed) {
        float power = (1-Ritual.ease((t-5)/7))*(t>2 && t<4 ? 0.56f : 1f);
        if (power < 0.03f) return;
        Random rng = new Random(seed + (t>=4 ? 13 : 0));
        Vec3d last=hit.add(0,-0.6,0);
        for (int i=0; i<13; i++) {
            double h=0.62*i;
            Vec3d next=hit.add((rng.nextDouble()-0.5)*1.25,h,(rng.nextDouble()-0.5)*1.25);
            if (i==0) next=hit;
            line(m,out,last,next,0.115*power);
            if (i%3==2) {
                Vec3d end=next.add(rng.nextDouble()*1.6-0.8,-0.45,rng.nextDouble()-0.5);
                line(m,out,next,end,0.054*power);
                line(m,out,end,end.add(end.subtract(next).multiply(0.65)).add(0,-0.52,0),0.026*power);
            }
            last=next;
        }
    }

    // Camera-facing ribbons with a dark core and a narrow red border.
    private static void line(MatrixStack.Entry m,VertexConsumer out,Vec3d a,Vec3d b,double width) {
        Vec3d axis=b.subtract(a).crossProduct(a.add(b)).normalize().multiply(width);
        Vec3d core=axis.multiply(0.61);
        quad(m,out,a.subtract(axis),b.subtract(axis),b.subtract(core),a.subtract(core),0xffff1830);
        quad(m,out,a.subtract(core),b.subtract(core),b.add(core),a.add(core),0xff080309);
        quad(m,out,a.add(core),b.add(core),b.add(axis),a.add(axis),0xffb40019);
    }
}
