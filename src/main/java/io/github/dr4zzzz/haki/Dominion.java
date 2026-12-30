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
                    if (cue.target()>=0 && ~cue.id()==mc.player.getId() && Ritual.conquering
                            && Ritual.playing(mc.player) && Ritual.locked(mc.player)) {
                        StrikeShot.contact(mc.world.getEntityById(cue.target()),
                                new Vec3d(cue.x(),cue.y(),cue.z()),mc.player);
                    }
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
            var shot=StrikeShot.current(dt);
            if (Ritual.flash && shot!=null && shot.age()<2.25f) {
                // The burst sits behind the struck mob, so its actual silhouette cuts into the ink.
                var stack=ctx.matrixStack();
                Vec3d centre=shot.aim().subtract(camera);
                stack.push();
                stack.translate(centre.x,centre.y,centre.z);
                stack.multiply(ctx.camera().getRotation());
                double depth=-Math.max(0.8,shot.distance()*0.24);
                var m=stack.peek();
                boolean first=shot.age()<1.15f;
                for (int i=0;i<30;i++) {
                    double a=i*Math.PI/15;
                    Vec3d dir=new Vec3d(Math.cos(a),Math.sin(a),0);
                    Vec3d side=new Vec3d(-dir.y,dir.x,0).multiply(0.14+0.08*Math.sin(i*17));
                    Vec3d base=new Vec3d(0,0,depth);
                    Vec3d mid=base.add(dir.multiply(0.65));
                    Vec3d tip=base.add(dir.multiply((first ? 1.68 : 1.35)+0.52*Math.sin(i*7)));
                    quad(m,ink,base,mid.subtract(side),tip,mid.add(side),
                            i%3==0 ? 0xff09040c : first ? 0xffffefdf : 0xffdc0824);
                }
                stack.pop();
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
            for (var e:events) if (e.world == ctx.world() && e.id>=0) {
                room(ctx.matrixStack(),ctx.consumers(),ctx.camera(),e,clock-e.born+dt);
            }
        });
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((draw,ticks) -> {
            if (events.isEmpty()) return;
            var mc=MinecraftClient.getInstance();
            if (mc.player==null || mc.options.hudHidden) return;
            StrikeShot.impact(draw,ticks.getTickDelta(false));
            var eye=mc.gameRenderer.getCamera().getPos();
            float alpha=0;
            for (var e:events) {
                if (e.world!=mc.world || e.id<0 || e.id==mc.player.getId()) continue;
                float t=clock-e.born+ticks.getTickDelta(false);
                float depth=Conqueror.RADIUS*growth(t)-(float)eye.distanceTo(e.pos);
                alpha=Math.max(alpha,Ritual.ease(depth/2)*Ritual.ease((e.end-e.born-t)/13));
            }
            if (alpha<=0) return;
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            draw.setShaderColor(1,1,1,0.32f*alpha);
            draw.drawTexture(EDGE,0,0,draw.getScaledWindowWidth(),draw.getScaledWindowHeight(),
                    0f,0f,128,128,128,128);
            draw.setShaderColor(1,1,1,1);
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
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
        int width = font.getWidth(words), pad = (width+1)/2 + 3;
        float pop = Ritual.ease((t-16)/3)*Ritual.ease((38-t)/3);
        if (pop < 0.02f) return;
        matrices.push();
        matrices.translate(at.x,at.y+0.07*pop,at.z);
        matrices.multiply(camera.getRotation());
        float scale = 0.018f*pop;
        matrices.scale(scale,-scale,scale);
        var m=matrices.peek();
        var out=buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE));
        int ink=0xff09070b;
        patch(m,out,-pad,-5,2*pad,10,0,ink);
        patch(m,out,-pad+1,-6,2*pad-2,12,0,ink);
        patch(m,out,-2,6,3,1,0,ink);
        patch(m,out,-1,7,1,1,0,ink);
        patch(m,out,-pad+2,5,2*pad-4,1,0.25,0xffa2091b);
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

    private static Identifier texture(String name) {
        return Identifier.of("haki","textures/room/haki_"+name+".png");
    }
    private static final Identifier SKIN = texture("shell"), HAZE = texture("smoke"),
            EDGE = texture("victim_vignette");
    private static final Identifier[] ARCS = new Identifier[4], PUFFS = new Identifier[4];
    static {
        for (int i=0;i<4;i++) {
            ARCS[i]=texture("lightning_"+i);
            PUFFS[i]=texture("smoke_puff_"+i);
        }
    }

    private static float growth(float t) {
        return Ritual.ease((t-13)/(Conqueror.RELEASE-13));
    }

    private static void room(MatrixStack stack,VertexConsumerProvider buffers,Camera camera,Effect e,float t) {
        if (t<13) return;
        float size=growth(t), radius=Conqueror.RADIUS*size;
        float fade=Ritual.ease((e.end-e.born-t)/13);
        if (fade<0.01f || radius<0.12f) return;
        Vec3d center=e.pos.subtract(camera.getPos());
        boolean inside=center.lengthSquared()<radius*radius;
        float detail=fade*Ritual.ease(size*4);
        // The supplied shell already contains its opacity. Keep detail layers on the viewer's side.
        stack.push();
        stack.translate(center.x,center.y,center.z);
        stack.scale(radius,radius,radius);
        var m=stack.peek();
        surface(m,buffers,SKIN,fade,1,0);
        float offset=inside ? -0.006f : 0.006f;
        surface(m,buffers,HAZE,0.59f*detail,1+offset,t*0.00095f);
        float phase=(t-13)/16f;
        int frame=(int)phase;
        float mix=Ritual.ease(phase-frame);
        float energy=detail*(0.61f+0.18f*Ritual.ease(1-Math.abs(t-Conqueror.RELEASE)/10));
        surface(m,buffers,ARCS[frame%4],energy*(1-mix),1+2*offset,0);
        surface(m,buffers,ARCS[(frame+1)%4],energy*mix,1+3*offset,0);
        stack.pop();
        if (detail<0.04f) return;
        for (int index=0;index<24;index++) {
            int i=(index%6)*4+index/6;
            double angle=i*2.39996+0.006*t;
            double lift=(1+Math.sin(i*37+t*0.09))*0.32;
            double distance=radius*(inside ? 0.94 : 1.015);
            float width=(float)(0.62+0.19*Math.sin(i*17))*Math.min(1,radius/3);
            stack.push();
            stack.translate(center.x+distance*Math.cos(angle),center.y+lift,
                    center.z+distance*Math.sin(angle));
            stack.multiply(camera.getRotation());
            var out=buffers.getBuffer(RenderLayer.getEntityTranslucent(PUFFS[i%4]));
            tile(stack.peek(),out,new Vec3d(-width,width,0),new Vec3d(width,width,0),
                    new Vec3d(width,-width,0),new Vec3d(-width,-width,0),0,0,1,1,tint(detail*0.72f));
            stack.pop();
        }
        if (inside) mist(stack,buffers,camera,center,radius,t,detail);
    }

    // Draw mist in world space so distant objects have more smoke between them and the viewer.
    private static void mist(MatrixStack stack,VertexConsumerProvider buffers,Camera camera,
                             Vec3d center,float radius,float t,float detail) {
        float density=detail*Ritual.ease((radius-(float)center.length())/1.6f);
        if (density<0.03f) return;
        var out=buffers.getBuffer(RenderLayer.getEntityTranslucent(PUFFS[2]));
        for (int i=0;i<60;i++) {
            // Fixed spiral spacing keeps the banks stable as the room expands.
            double phase=i*2.399963+0.012*t;
            double distance=1.8+5.9*Math.sqrt((i+0.5)/60.0);
            double y=1.15+1.65*Math.sin(i*1.73)+0.35*Math.sin(i*0.91+t*0.068);
            double space=radius-Math.hypot(distance,y);
            if (space<=0) continue;
            Vec3d at=center.add(distance*Math.cos(phase),y,distance*Math.sin(phase));
            float near=Ritual.ease(((float)at.length()-1.4f)/2.3f);
            float alpha=density*near*Ritual.ease((float)space/2.2f)*(float)(0.215+0.035*Math.cos(i*13+t*0.072));
            if (alpha<0.02f) continue;
            // Keep even the corners inside the shell, regardless of camera rotation.
            double w=Math.min(space*0.8,1.85+0.32*Math.cos(i*7.3));
            double h=w*0.66;
            stack.push();
            stack.translate(at.x,at.y,at.z);
            stack.multiply(camera.getRotation());
            float u=i%2;
            tile(stack.peek(),out,new Vec3d(-w,h,0),new Vec3d(w,h,0),
                    new Vec3d(w,-h,0),new Vec3d(-w,-h,0),u,0,1-u,1,tint(alpha));
            stack.pop();
        }
    }

    private static int tint(float opacity) {
        return (Math.round(255*opacity)<<24)|0xffffff;
    }

    private static void surface(MatrixStack.Entry m,VertexConsumerProvider buffers,Identifier texture,
                                float opacity,float scale,float scroll) {
        if (opacity<0.012f) return;
        var out=buffers.getBuffer(RenderLayer.getEntityTranslucent(texture));
        int color=tint(opacity);
        for (int k=0;k<BANDS;k++) {
            Vec3d[] row=SHELL[k], next=SHELL[k+1];
            float v=1-k/(float)BANDS, top=1-(k+1)/(float)BANDS;
            for (int i=0;i<SIDES;i++) {
                int j=(i+1)%SIDES;
                float u=i/(float)SIDES+scroll, right=(i+1)/(float)SIDES+scroll;
                uv(m,out,row[i],scale,u,v,color);
                uv(m,out,row[j],scale,right,v,color);
                uv(m,out,next[j],scale,right,top,color);
                uv(m,out,next[i],scale,u,top,color);
            }
        }
    }

    private static void uv(MatrixStack.Entry m,VertexConsumer out,Vec3d p,float s,float u,float v,int color) {
        out.vertex(m,(float)p.x*s,(float)p.y*s,(float)p.z*s).color(color).texture(u,v)
                .overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                .normal(m,0,1,0);
    }

    private static void tile(MatrixStack.Entry m,VertexConsumer out,Vec3d a,Vec3d b,Vec3d c,Vec3d d,
                             float u,float v,float right,float bottom,int color) {
        uv(m,out,a,1,u,v,color); uv(m,out,b,1,right,v,color);
        uv(m,out,c,1,right,bottom,color); uv(m,out,d,1,u,bottom,color);
    }

    private static void bolt(MatrixStack.Entry m,VertexConsumer out,Vec3d hit,float t,int seed) {
        float power = (1-Ritual.ease((t-4)/8))*(1-0.18f*Ritual.ease(1-Math.abs(t-3)/2));
        if (power < 0.03f) return;
        Random rng = new Random(seed);
        shock(m,out,hit,t,seed);
        Vec3d last=hit;
        for (int i=1; i<=22; i++) {
            double h=0.95*i;
            double spread=Math.min(1.05,0.11*i);
            Vec3d next=hit.add((rng.nextDouble()-0.5)*spread,h,(rng.nextDouble()-0.5)*spread);
            double width = (0.24-0.004*i)*power;
            line(m,out,last,next,width);
            if (i%6==3) {
                Vec3d end=next.add(rng.nextDouble()*1.5-0.75,-0.55,rng.nextDouble()*1.2-0.6);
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
