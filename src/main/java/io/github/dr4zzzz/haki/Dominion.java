package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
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
    private static int clock, localBeat;
    private record Contact(ClientWorld world,Vec3d pos,int kind,int born,int attacker,Vec3d blade,Vec3d side,Vec3d up,Vec3d forward,boolean ground) {}
    private static final List<Contact> contacts=new ArrayList<>();
    private static final int HARDEN=4, BREAK=5;
    private static void contact(ClientWorld world,Vec3d pos,int kind,int attacker) {
        if (contacts.size()>=64) contacts.remove(0);
        boolean ground=(kind & SwordImpact.GROUND)!=0;
        int swing=kind >>> SwordImpact.SWING_SHIFT;
        kind &= SwordImpact.KIND_MASK;
        Vec3d blade=null,side=null,up=null,forward=null;
        // Snapshot the swing once. Turning or changing slots cannot drag a slash around.
        if ((kind==SwordImpact.CUT || kind==SwordImpact.CRIT)
                && world.getEntityById(attacker) instanceof net.minecraft.entity.LivingEntity user
                && user.getMainHandStack().isIn(net.minecraft.registry.tag.ItemTags.SWORDS)) {
            forward=user.getRotationVec(1f);
            Vec3d right=Vec3d.fromPolar(0,user.getYaw()+90);
            side=right.multiply(user.getMainArm()==net.minecraft.util.Arm.RIGHT?1:-1);
            up=right.crossProduct(forward).normalize();
            double reach=Math.max(.78,Math.min(1.52,user.getEyePos().distanceTo(pos)*.68));
            blade=user.getEyePos().add(forward.multiply(reach)).subtract(up.multiply(.18*reach));
            side=side.multiply(reach/44);
            up=up.multiply(reach/44);
            // Mirror the hand, then shear the diagonal into a horizontal sweep.
            // The branches and square steps travel with the main stroke.
            if ((swing & 1)!=0) side=side.multiply(-1);
            if ((swing & 2)!=0) side=side.subtract(up.multiply(.55));
            forward=forward.multiply(reach);
        }
        contacts.add(new Contact(world,pos,kind,clock,attacker,blade,side,up,forward,ground));
    }

    static void coatingEffect(net.minecraft.entity.Entity user,boolean harden) {
        if (!(user.getWorld() instanceof ClientWorld world) || user.isInvisible()) return;
        contact(world,user.getPos().add(0,user.getHeight()*(harden?0.62:0.66),0),
                harden?HARDEN:BREAK,user.getId());
    }
    // Keep a real 3D source as the shot camera jumps between targets. Only the
    // caster and local rehearsal bypass distance falloff. Observers use world audio.
    private static void hearStrike(Vec3d hit,int beat) {
        MinecraftClient.getInstance().getSoundManager().play(
                new net.minecraft.client.sound.PositionedSoundInstance(
                        Identifier.of("haki","strike"), SoundCategory.PLAYERS,
                        beat==0?1f:.87f, Conqueror.pitch(beat),
                        net.minecraft.client.sound.SoundInstance.createRandom(),false,0,
                        net.minecraft.client.sound.SoundInstance.AttenuationType.NONE,
                        hit.x,hit.y,hit.z,false));
    }
    private static boolean burstEnabled=true;
    private static final Identifier BURST=texture("burst"), FORK=texture("fork");

    private static int toggleBurst() {
        burstEnabled=!burstEnabled;
        var p=MinecraftClient.getInstance().player;
        if (p!=null) p.sendMessage(Text.literal(burstEnabled ? "Conqueror’s expanded effects on" : "Conqueror’s classic bolts"),true);
        return 1;
    }
    private record Effect(ClientWorld world,int id,Vec3d pos,int born,int seed,int end,int held) {
        Effect(ClientWorld w,int id,Vec3d p,int born,int seed,int end) {
            this(w,id,p,born,seed,end,0);
        }
        boolean charging() { return held==Conqueror.CHARGING; }
        float radius(float t) {
            return Conqueror.radius(charging()?t:held)*growth(t);
        }
    }
    private record Mark(ClientWorld world,Vec3d at,int start,boolean demo) {}
    private static final List<Mark> marks=new ArrayList<>();
    private static boolean largeDemo;

    // Local render-only rehearsal. No fake network player or server-side ability.
    private static final int DEMO=Integer.MAX_VALUE;
    private record Preview(ClientWorld world,Vec3d pos,float facing,int start,boolean loop,
                           net.minecraft.item.ItemStack weapon) {}
    private static Preview demo;

    private static int stopPreview() {
        demo=null;
        marks.removeIf(Mark::demo);
        events.removeIf(e -> e.id==DEMO || e.id==~DEMO);
        return 1;
    }

    private static int preview(boolean loop,boolean large) {
        var mc=MinecraftClient.getInstance();
        if (mc.player==null || mc.world==null) return 0;
        stopPreview();
        largeDemo=large;
        var held=mc.player.getMainHandStack();
        var weapon=held.isIn(net.minecraft.registry.tag.ItemTags.SWORDS) ? held.copy()
                : new net.minecraft.item.ItemStack(net.minecraft.item.Items.IRON_SWORD);
        demo=new Preview(mc.world,mc.player.getPos(),mc.player.getYaw(),clock+100,loop,weapon);
        mc.player.sendMessage(Text.literal("Conqueror’s preview here in 5 seconds. Walk away to watch. /hakitest stop"),false);
        return 1;
    }

    private static void rehearse(MinecraftClient client) {
        if (demo==null) return;
        if (demo.world!=client.world || client.player==null || !client.player.isAlive()) {
            stopPreview();
            return;
        }
        int age=clock-demo.start;
        if (age>=100) {
            if (!demo.loop) { stopPreview(); return; }
            demo=new Preview(demo.world,demo.pos,demo.facing,clock+100,true,demo.weapon);
            return;
        }
        Vec3d p=demo.pos;
        if (age==0) {
            events.add(new Effect(demo.world,DEMO,p,clock,37,clock+87,largeDemo?80:0));
            demo.world.playSound(p.x,p.y,p.z,SoundEvents.ENTITY_WARDEN_SONIC_CHARGE,
                    SoundCategory.PLAYERS,0.75f,1.36f,false);
        }
        int due=Conqueror.RELEASE;
        for (int i=0;i<Conqueror.SHOTS;i++) {
            if (age==due || age==due-4) {
                Vec3d mark=p.add(Vec3d.fromPolar(0,demo.facing+45+90*i).multiply(largeDemo?11:4.5));
                // Snap to a nearby solid surface, including uneven ground.
                var ray=demo.world.raycast(new net.minecraft.world.RaycastContext(mark.add(0,2,0),
                        mark.add(0,-3,0),net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                        net.minecraft.world.RaycastContext.FluidHandling.NONE,client.player));
                if (ray.getType()==net.minecraft.util.hit.HitResult.Type.BLOCK) mark=ray.getPos();
                if (age==due-4) {
                    marks.add(new Mark(demo.world,mark,clock,true));
                    due+=Conqueror.interval(i);
                    continue;
                }
                events.add(new Effect(demo.world,~DEMO,mark,clock,37+i*19,clock+12));
                hearStrike(mark,i);
            }
            due+=Conqueror.interval(i);
        }
    }

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(SwordImpact.Hit.ID,(hit,ctx) ->
            ctx.client().execute(() -> {
                var world=ctx.client().world;
                if (world==null) return;
                contact(world,new Vec3d(hit.x(),hit.y(),hit.z()),hit.kind(),hit.attacker());
                var player=ctx.client().player;
                if (player!=null && hit.attacker()==player.getId() && (hit.kind() & SwordImpact.KIND_MASK)==SwordImpact.CRIT
                        && Ritual.flash && !Ritual.conquering && java.util.concurrent.ThreadLocalRandom.current().nextInt(100)<ImpactOptions.chance)
                    TargetFrame.start(world,hit.victim());
            }));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,access) -> dispatcher.register(
                literal("hakitest").executes(c -> preview(false,false))
                    .then(literal("large").executes(c -> preview(false,true)))
                    .then(literal("burst").executes(c -> toggleBurst()))
                    .then(literal("loop").executes(c -> preview(true,false)))
                    .then(literal("stop").executes(c -> stopPreview()))));
        ClientPlayNetworking.registerGlobalReceiver(Conqueror.Cue.ID,(cue,ctx) ->
            ctx.client().execute(() -> {
                var mc = ctx.client();
                if (mc.world == null || mc.player == null) return;
                if (cue.id() >= 0) {
                    events.removeIf(e -> e.id == cue.id());
                    if (mc.player.getId()==cue.id()) { localBeat=0; Ritual.domain(mc.player,cue.target()); }
                    if (cue.target()==Conqueror.ABORT) return;
                    int held=cue.target();
                    boolean winding=held==Conqueror.CHARGING;
                    int start=clock-(winding?0:held);
                    int end=winding?Integer.MAX_VALUE:clock+Conqueror.lead(held)+49;
                    events.add(new Effect(mc.world,cue.id(),new Vec3d(cue.x(),cue.y(),cue.z()),
                            start,cue.id(),end,held));
                    return;
                }
                if (cue.target()==Conqueror.WARNING) {
                    marks.add(new Mark(mc.world,new Vec3d(cue.x(),cue.y(),cue.z()),clock,false));
                    return;
                }
                if (cue.id() < 0) {
                    if (~cue.id()==mc.player.getId())
                        hearStrike(new Vec3d(cue.x(),cue.y(),cue.z()),localBeat++);
                    if (cue.target()>=0 && ~cue.id()==mc.player.getId() && Ritual.conquering
                            && Ritual.playing(mc.player) && Ritual.locked(mc.player)) {
                        if (Ritual.flash) TargetFrame.start(mc.world,cue.target());
                        StrikeShot.contact(mc.world.getEntityById(cue.target()),
                                new Vec3d(cue.x(),cue.y(),cue.z()),mc.player);
                    }
                    // Keep the sphere visible until the last strike has faded.
                    for (int i=0;i<events.size();i++) {
                        Effect e=events.get(i);
                        if (e.id==~cue.id()) events.set(i,new Effect(e.world,e.id,e.pos,e.born,e.seed,
                                Math.max(e.end,clock+24),e.held));
                    }
                }
                Vec3d pos = new Vec3d(cue.x(),cue.y(),cue.z());
                if (events.size() >= 256) events.removeIf(e -> e.id < 0 && clock-e.born > 4);
                events.add(new Effect(mc.world,cue.id(),pos,clock,pos.hashCode() ^ clock,clock+(cue.id()<0?12:61)));
            }));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!client.isPaused()) { clock++; rehearse(client); }
            TargetFrame.tick(client);
            contacts.removeIf(c -> c.world!=client.world || clock-c.born>=9);
            marks.removeIf(m -> m.world!=client.world || clock-m.start>=4);
            events.removeIf(e -> e.world != client.world || clock >= e.end ||
                    (e.charging() && clock-e.born>100 && e.world.getEntityById(e.id)==null));
        });
        WorldRenderEvents.END.register(ctx -> {
            if (!Ritual.flash) return;
            if (burstEnabled && MinecraftClient.getInstance().player!=null) {
                for (Effect e:events) if (e.id==MinecraftClient.getInstance().player.getId()) {
                    float t=clock-e.born+ctx.tickCounter().getTickDelta(false);
                    if (t>=6 && t<16) InkFrame.render(-1-(t-6)/10);
                    break;
                }
            }
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING
                .register(client -> { TargetFrame.close(); InkFrame.close(); });
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
            TargetFrame.capture(ctx);
            if ((events.isEmpty() && demo==null && marks.isEmpty() && contacts.isEmpty()) || ctx.matrixStack()==null || ctx.consumers()==null) return;
            var entry = ctx.matrixStack().peek();
            var camera = ctx.camera().getPos();
            float dt = ctx.tickCounter().getTickDelta(false);
            if (!contacts.isEmpty()) renderContacts(ctx.matrixStack(),ctx.consumers(),ctx.world(),camera,dt);
            if (demo!=null && demo.world==ctx.world() && MinecraftClient.getInstance().player!=null) {
                float age=clock-demo.start+dt;
                Vec3d at=demo.pos.subtract(camera);
                var stack=ctx.matrixStack();
                stack.push();
                stack.translate(at.x,at.y,at.z);
                Knight.preview(MinecraftClient.getInstance().player,Math.max(0,age),stack,
                        ctx.consumers(),demo.facing,demo.weapon);
                stack.pop();
                if (age>=16 && age<38)
                    speak(stack,ctx.consumers(),ctx.camera(),at.add(0,1.96,0),age);
            }
            // Batch the two crossed sprites for each strike before switching to the bolt layer.
            if (burstEnabled) {
                VertexConsumer sprites=null;
                for (var e:events) {
                    if (e.world!=ctx.world() || e.id>=0) continue;
                    int frame=clock-e.born;
                    if (frame<0 || frame>=8 || e.pos.squaredDistanceTo(camera)>64*64) continue;
                    if (sprites==null) sprites=ctx.consumers().getBuffer(RenderLayer.getEntityCutoutNoCull(BURST));
                    burst(entry,sprites,e.pos.subtract(camera),frame,e.seed);
                }
            }
            if (burstEnabled) {
                VertexConsumer forks=null;
                for (Effect e:events) {
                    if (e.world!=ctx.world() || e.id>=0 || e.pos.squaredDistanceTo(camera)>72*72) continue;
                    if (forks==null) forks=ctx.consumers().getBuffer(RenderLayer.getEntityCutoutNoCull(FORK));
                    fork(entry,forks,e,camera,clock-e.born+dt);
                }
            }
            var ink = ctx.consumers().getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE));
            if (burstEnabled) {
                for (Mark mark:marks) if (mark.world==ctx.world())
                    warning(entry,ink,mark.at.subtract(camera),clock-mark.start+dt);
                for (Effect e:events) if (e.world==ctx.world() && e.id>=0)
                    atmosphere(entry,ink,e,camera,clock-e.born+dt);
            }
            for (var e:events) if (e.world == ctx.world() && e.id<0) {
                bolt(entry,ink,e.pos.subtract(camera),clock-e.born+dt,e.seed);
            }
            for (var e : events) if (e.world == ctx.world() && e.id >= 0) {
                float age = clock - e.born + dt;
                if (e.id!=DEMO && age >= 16 && age < 38) {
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
            var eye=mc.gameRenderer.getCamera().getPos();
            float alpha=0;
            for (var e:events) {
                if (e.world!=mc.world || e.id<0 || e.id==mc.player.getId()) continue;
                float t=clock-e.born+ticks.getTickDelta(false);
                float depth=e.radius(t)-(float)eye.distanceTo(e.pos);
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
        return Ritual.ease((t-5)/15);
    }

    private static void room(MatrixStack stack,VertexConsumerProvider buffers,Camera camera,Effect e,float t) {
        float size=growth(t), radius=e.radius(t);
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
        float phase=Math.max(0,t-5)/(burstEnabled?5f:16f);
        int frame=(int)phase;
        // Hold each pixel pattern, with a brief dissolve between frames.
        float mix=Ritual.ease((phase-frame-0.72f)/0.28f);
        float energy=detail*(0.62f+0.24f*Ritual.ease(1-Math.abs(e.end-e.born-t-49)/10));
        surface(m,buffers,ARCS[frame%4],energy*(1-mix),1+2*offset,burstEnabled?t*0.002f:0);
        surface(m,buffers,ARCS[(frame+1)%4],energy*mix,1+3*offset,burstEnabled?t*0.002f:0);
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
            double distance=1.8+Math.max(0,radius*0.85-2.6)*Math.sqrt((i+0.5)/60.0);
            double y=1.15+1.65*Math.sin(i*1.73)+0.35*Math.sin(i*0.91+t*0.068);
            double space=radius-Math.hypot(distance,y);
            if (space<=0) continue;
            Vec3d at=center.add(distance*Math.cos(phase),y,distance*Math.sin(phase));
            float near=Ritual.ease(((float)at.length()-1.4f)/2.3f);
            float alpha=density*near*Ritual.ease((float)space/2.2f)*(float)(0.215+0.035*Math.cos(i*13+t*0.072));
            if (alpha<0.02f) continue;
            // Keep even the corners inside the shell, regardless of camera rotation.
            double w=Math.min(space*0.8,(1.85+0.32*Math.cos(i*7.3))*Math.sqrt(radius/10));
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

    // Intersect a ray leaning in toward the caster with the sphere so edge hits
    // still get a visible bolt and never use a fixed-height world column.
    private static void fork(MatrixStack.Entry m,VertexConsumer out,Effect e,Vec3d eye,float t) {
        Vec3d hit=e.pos.subtract(eye);
        Vec3d axis=new Vec3d(0,10,0);
        for (Effect room:events) if (room.id==~e.id && room.world==e.world) {
            Vec3d offset=e.pos.subtract(room.pos);
            double r=room.radius(clock-room.born);
            Vec3d dir=new Vec3d(-offset.x*0.65,Math.max(1,r-offset.y),-offset.z*0.65).normalize();
            double b=offset.dotProduct(dir);
            axis=dir.multiply(Math.max(0.25,Math.sqrt(Math.max(0,b*b+r*r-offset.lengthSquared()))-b));
            break;
        }
        int frame=Math.min(7,(int)(t*0.8f));
        double width=Math.min(3.6,axis.length()*0.25)*(1-Ritual.ease((t-8)/4));
        if (width<0.01) return;
        Vec3d u=axis.crossProduct(hit).normalize();
        if (u.lengthSquared()<0.01) u=axis.crossProduct(new Vec3d(1,0,0)).normalize();
        for (int i=0;i<2;i++) {
            Vec3d a=u.multiply(width);
            float left=((e.seed+i)&1)==0?0:1;
            tile(m,out,hit.add(axis).subtract(a),hit.add(axis).add(a),hit.add(a),hit.subtract(a),
                    left,(frame+0.001f)/8,1-left,(frame+0.999f)/8,0xffffffff);
            u=axis.crossProduct(u).normalize();
        }
    }

    private static void warning(MatrixStack.Entry m,VertexConsumer out,Vec3d hit,float t) {
        double r=1.18-0.21*t;
        for (int j=0;j<3;j++) {
            double a=j*2.094+t*0.46;
            Vec3d p=hit.add(r*Math.cos(a),0.12,r*Math.sin(a));
            for (int n=1;n<=5;n++) {
                double b=a+n*.26, s=r*(n%2==0?1:0.78);
                Vec3d q=hit.add(s*Math.cos(b),0.12+0.22*n,s*Math.sin(b));
                line(m,out,p,q,0.036);
                p=q;
            }
        }
    }

    private static void atmosphere(MatrixStack.Entry m,VertexConsumer out,Effect e,Vec3d eye,float t) {
        Vec3d c=e.pos.subtract(eye);
        float r=e.radius(t), left=e.end-e.born-t;
        float fall=Ritual.ease((14-left)/14);
        if (t<20 || e.charging()) {
            // Rising chips while the player holds the stance.
            for (int i=0;i<24;i++) {
                double a=i*2.4+t*.035,h=((i*13+t)%32)/32;
                double rad=0.9+0.055*(i%13);
                Vec3d p=c.add(Math.cos(a)*rad,0.08+h*h*1.75,Math.sin(a)*rad);
                shard(m,out,p,a,0.055*(1-h)+0.025,i%5==0?0xffdc1730:0xff2b2122);
            }
        }
        if (r<0.25f) return;
        if (t<21 || (!e.charging() && left>45 && left<=54)) {
            double ring=t<21?r:Math.min(r,r*(54-left)/9);
            for (int i=0;i<56;i++) {
                double a=i*Math.PI/28,b=a+.109;
                Vec3d p=c.add(ring*Math.cos(a),.13,ring*Math.sin(a));
                Vec3d q=c.add(ring*Math.cos(b),.13,ring*Math.sin(b));
                line(m,out,p,q,.069);
            }
        }
        for (int i=0;i<54;i++) {
            double a=i*2.39996+t*.008,d=(.18+(i%13)*.048)*r;
            Vec3d p=c.add(d*Math.cos(a),.3+(1+Math.sin(t*.046+i*1.3))*r*.14,d*Math.sin(a));
            if (p.lengthSquared()>1) shard(m,out,p,a,.027*(1-fall),i%4==0?0xffff4442:0xffaa0a21);
        }
        if (fall>0) for (int i=0;i<128;i++) {
            double y=(i+.5)/64-1,a=2.39996*i+e.seed%17;
            double d=Math.sqrt(1-y*y),travel=r*(.97+fall*(.13+.025*(i%9)));
            Vec3d p=c.add(d*travel*Math.cos(a),y*travel-fall*fall*1.7,d*travel*Math.sin(a));
            shard(m,out,p,a+fall*5,r*(.017+.009*(i%5))*(1-fall),
                    i%7==0?0xffc30b2b:0xff100812);
        }
    }

    private static void shard(MatrixStack.Entry m,VertexConsumer out,Vec3d p,double a,double s,int color) {
        Vec3d u=new Vec3d(s*Math.cos(a),0,s*Math.sin(a));
        Vec3d v=new Vec3d(s*.37,s*1.6,s*.24);
        quad(m,out,p.subtract(u),p.add(v),p.add(u),p.subtract(v.multiply(.5)),color);
    }

    private static void bolt(MatrixStack.Entry m,VertexConsumer out,Vec3d hit,float t,int seed) {
        float power = (1-Ritual.ease((t-4)/8))*(1-0.18f*Ritual.ease(1-Math.abs(t-3)/2));
        if (power < 0.03f) return;
        Random rng = new Random(seed);
        shock(m,out,hit,t,seed);
        if (burstEnabled) return;
        // Quantised risers and right-angle steps on a 3/16-block grid.
        double grid=3.0/16;
        int x=0,z=0,y=0;
        for (int i=0;i<24;i++) {
            int top=y+3+rng.nextInt(4);
            double width=(0.186-0.0035*i)*power;
            Vec3d start=hit.add(x*grid,y*grid,z*grid);
            Vec3d corner=hit.add(x*grid,top*grid,z*grid);
            step(m,out,start,corner,width);
            int dx=rng.nextBoolean() ? 1 : -1;
            if (i%2==0) x+=Math.abs(x)>=2 ? -Integer.signum(x) : dx;
            else z+=Math.abs(z)>=2 ? -Integer.signum(z) : dx;
            Vec3d next=hit.add(x*grid,top*grid,z*grid);
            step(m,out,corner,next,width);
            if (i%6==2) {
                Vec3d fork=next.add(dx*grid*2,0,0);
                Vec3d low=fork.add(0,-grid*2,0);
                Vec3d end=low.add(dx*grid,0,dx*grid);
                step(m,out,next,fork,width*0.53);
                step(m,out,fork,low,width*0.53);
                step(m,out,low,end,width*0.45);
                step(m,out,end,end.add(0,-grid*2,0),width*0.36);
            }
            y=top;
        }
    }

    // Overlapping square caps seal the corners of each pixel stair.
    private static void step(MatrixStack.Entry m,VertexConsumer out,Vec3d a,Vec3d b,double width) {
        Vec3d cap=b.subtract(a).normalize().multiply(width);
        line(m,out,a.subtract(cap),b.add(cap),width);
    }

    // One row per column, from the raised sword hand to the opposite hip.
    // Bake opaque runs once so the red border and black spine never overlap.
    private record Run(int x,int low,int high,int ink) {}
    private static final List<Run> BOLT=makeBolt();
    private static List<Run> makeBolt() {
        int[] path={13,12,12,11,10,9,9,8,8,8,9,10,10,8,6,5,4,4,3,2,2,3,4,4,
                    2,0,-1,-2,-3,-3,-3,-2,-1,-1,-3,-5,-6,-6,-7,-8,-9,-9,-10,-11,-12,-12,-13};
        int[][] grid=new int[path.length+2][42];
        for (int x=0;x<path.length;x++) {
            int y=path[x]+20;
            int r=x<5 || x>40?0:1;
            for (int k=-r;k<=r;k++) grid[x+1][y+k]=2;
            if (x>11 && x<=19) grid[x+1][30+(x-12)/2-(x>16?2:0)]=2;
            if (x>=26 && x<=34) grid[x+1][18-(x-26)-(x>30?1:0)]=2;
        }
        for (int x=1;x<=path.length;x++) for (int y=1;y<41;y++) if (grid[x][y]==2)
            for (int i=x-1;i<=x+1;i++) for (int j=y-1;j<=y+1;j++)
                if (grid[i][j]==0) grid[i][j]=1;
        List<Run> runs=new ArrayList<>();
        for (int x=0;x<grid.length;x++) for (int y=0;y<42;) {
            int start=y,ink=grid[x][y++];
            while (y<42 && grid[x][y]==ink) y++;
            if (ink!=0) runs.add(new Run(x,start-20,y-20,ink==2?0xff09030b:0xffed1028));
        }
        return runs;
    }
    private static void cut(MatrixStack.Entry m,VertexConsumer out,Vec3d center,Vec3d side,Vec3d up,Vec3d forward,float age) {
        int first=(int)Math.max(0,(age-1.8)*15.4),last=(int)(14+age*21);
        for (var run:BOLT) {
            if (run.x<first || run.x>last) continue;
            // Give each pixel column the depth of the swinging blade.
            double x=24.5-run.x;
            Vec3d col=center.add(side.multiply(x)).add(forward.multiply(.035*age-.00038*x*x));
            Vec3d next=col.subtract(side).add(forward.multiply(.00038*(2*x-1)));
            Vec3d low=up.multiply(run.low),high=up.multiply(run.high);
            quad(m,out,col.add(low),col.add(high),next.add(high),next.add(low),run.ink);
        }
    }

    // Feet remain fixed through knockback. Each fork holds its shape for two ticks.
    private static void discharge(MatrixStack.Entry m,VertexConsumer out,Vec3d feet,int seed,float age) {
        double fade=1-age/7,reach=Math.min(1,.5+age*.5);
        var rng=new java.util.Random(seed*8191L+(int)(age*.5));
        for (int i=0;i<6;i++) {
            double angle=seed*.71+i*Math.PI/3;
            Vec3d dir=new Vec3d(Math.cos(angle),0,Math.sin(angle));
            Vec3d cross=new Vec3d(-dir.z,0,dir.x);
            boolean high=i%2==0;
            Vec3d last=feet;
            for (int j=1;j<=7;j++) {
                double t=j/7.,jitter=rng.nextDouble()-.5;
                double y=high?t*(1.1+.42*Math.sin(seed+i))+.24*jitter:.015+.07*rng.nextDouble();
                Vec3d next=feet.add(dir.multiply((high?.86:1.68)*t*reach))
                        .add(cross.multiply(.44*jitter)).add(0,y*reach,0);
                double width=(.076-.055*t)*fade;
                line(m,out,last,next,width);
                if (j==3 || j==5) {
                    Vec3d fork=next.add(cross.multiply(j==3?.28:-.28)).add(0,high?.19:.04,0);
                    line(m,out,next,fork,width*.61);
                    line(m,out,fork,fork.add(dir.multiply(.27)).add(0,high?.28:.02,0),width*.29);
                }
                last=next;
            }
        }
    }

    private static void renderContacts(MatrixStack stack,VertexConsumerProvider buffers,ClientWorld world,
                                       Vec3d eye,float dt) {
        for (var c:contacts) {
            if (c.world!=world || c.pos.squaredDistanceTo(eye)>48*48) continue;
            Vec3d pos=c.pos.subtract(eye);
            float time=clock-c.born+dt, life=time/9;
            int seed=c.born+c.attacker;
            boolean crit=c.kind==SwordImpact.CRIT;
            if ((c.ground || c.kind==HARDEN) && time<8) {
                float size=crit?0.76f:0.44f;
                stack.push();
                stack.translate(pos.x,crit ? pos.y+.03 : pos.y-size*.62,pos.z);
                stack.scale(size,size,size);
                burst(stack.peek(),buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(BURST)),
                        Vec3d.ZERO,(int)time,seed);
                stack.pop();
            }
            var out=buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE));
            if (c.blade!=null && time<5) {
                Vec3d center=c.blade.subtract(eye);
                cut(stack.peek(),out,center,c.side,c.up,c.forward,time);
            }
            if (c.ground && time<7) discharge(stack.peek(),out,pos.add(0,.045,0),seed,time);
            if (c.kind==SwordImpact.FIST && time<7) {
                stack.push();
                stack.translate(pos.x,pos.y,pos.z);
                stack.scale(.42f,.42f,.42f);
                shock(stack.peek(),out,Vec3d.ZERO,time,seed);
                stack.pop();
            }
            boolean block=c.kind==SwordImpact.BLOCK, breaking=c.kind==BREAK;
            int count=crit?20:block||breaking?16:9;
            double extent=(block?1.05:crit?1.24:0.72)*(1-(1-life)*(1-life));
            for (int i=0;i<count;i++) {
                double a=seed+i*2.39996,d=extent*(.6+.4*Math.sin(i*17));
                double y=crit ? .025+extent*Math.abs(Math.sin(2.3*i))*(1-life)
                        : breaking?.28-life*life*1.25:extent*Math.sin(2.3*i)-.36*life*life;
                Vec3d at=pos.add(d*Math.cos(a),y,d*Math.sin(a));
                int color=block && i%3==0?0xffffb051:i%3==1?0xffda1232:0xff0b050f;
                shard(stack.peek(),out,at,a+life*4,(breaking?.09:.055)*(1-life),color);
            }
        }
    }

    private static void burst(MatrixStack.Entry m,VertexConsumer out,Vec3d hit,int frame,int seed) {
        // Fixed world orientation for the lifetime of each impact. Inset UVs prevent frame bleed.
        double angle=(seed & 255)*Math.PI/512;
        double dx=Math.cos(angle)*2.25,dz=Math.sin(angle)*2.25;
        float top=(frame*32+0.1f)/256f,bottom=(frame*32+31.9f)/256f;
        for (int i=0;i<2;i++) {
            Vec3d a=hit.add(-dx,-0.04,-dz), b=hit.add(dx,-0.04,dz);
            tile(m,out,a.add(0,2.25,0),b.add(0,2.25,0),b,a,
                    i==0?0f:1f,top,i==0?1f:0f,bottom,0xffffffff);
            double oldX=dx;
            dx=-dz;
            dz=oldX;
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
            if (!burstEnabled && i%3==0) {
                Vec3d peak=base.add(u.multiply(r*0.84)).add(0,(0.44+0.22*Math.cos(i))*Math.sin(s*Math.PI),0);
                line(m,out,base.add(u.multiply(inner*0.55)),peak,0.05*(1-s));
            }
        }
    }

    // Camera-facing ribbons with a dark core and a narrow red border.
    private static void line(MatrixStack.Entry m,VertexConsumer out,Vec3d a,Vec3d b,double width) {
        Vec3d axis=b.subtract(a).crossProduct(a.add(b)).normalize().multiply(width);
        Vec3d core=axis.multiply(0.57);
        quad(m,out,a.subtract(axis),b.subtract(axis),b.subtract(core),a.subtract(core),0xffff1830);
        quad(m,out,a.subtract(core),b.subtract(core),b.add(core),a.add(core),0xff080309);
        quad(m,out,a.add(core),b.add(core),b.add(axis),a.add(axis),0xffb40019);
    }
}
