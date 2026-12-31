package io.github.dr4zzzz.haki;

import static io.github.dr4zzzz.haki.Skyfall.*;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.util.*;
import net.minecraft.util.math.*;

public final class SkyView {
    private static final Map<Integer,Track> tracks=new HashMap<>();
    private static final Map<Integer,Integer> outlines=new HashMap<>();
    private static boolean held,waitRelease;
    private static int confirm=-1;
    private static int ready=-1;
    public static void confirm(){
        if(held && choice>=0) confirm=choice;
    }
    private static int clock,started,choice=-1,kick=-100,selectedAt;
    private static net.minecraft.client.world.ClientWorld scene;
    private static float dim,oldDim,force;
    private static final class Track {
        Frame f;
        // Ordered server samples. All render passes sample the same segment and fraction.
        final Deque<Frame> pending=new ArrayDeque<>();
        Frame prior;
        int segment=-1;
        Vec3d control;
        double cursor=-1.84, stamp=Double.NaN;
        int serial;
        float fraction,chargedAt;
        float time(){return serial+fraction;}
        float age(){
            if(serial==0 && f.phase()==CHARGE && cursor<0) return (float)Math.max(0,f.tick()+cursor);
            return f.tick()+fraction;
        }
        float missLift;
        int handLight=-1;
        org.joml.Quaternionf lastFlight,missRotation;
        float lastSize=1.18f;
        float handFov=1;
        boolean returningFromHit;
        float baseSize=1.18f;
        ItemStack mace;
        int last;
        float heading;
        final List<Wake> wakes=new ArrayList<>();
        Track(Frame frame,ItemStack stack){
            f=frame; mace=stack.isOf(Items.MACE)?stack.copy():new ItemStack(Items.MACE);
        }
        Vec3d point(){
            Frame next=pending.peekFirst();
            if(next==null || next.phase()==OFF) return f.point();
            Vec3d a=f.point(),b=next.point();
            // Freeze the outgoing tangent for this segment. Late samples
            // may guide the next segment, never reshape one already on screen.
            if(segment!=serial){
                var it=pending.iterator();it.next();
                Frame after=it.hasNext()?it.next():null;
                control=after==null || after.phase()==OFF?b.add(b.subtract(a)):after.point();
                segment=serial;
            }
            Vec3d before=prior==null || f.phase()==RISE && f.tick()==0 ? a : prior.point();
            Vec3d c=control;
            return new Vec3d(curve(before.x,a.x,b.x,c.x,fraction),
                    curve(before.y,a.y,b.y,c.y,fraction),curve(before.z,a.z,b.z,c.z,fraction));
        }
        boolean flying(){return f.phase()>=RISE && f.phase()!=CATCH;}
    }
    private record Wake(Vec3d at,int born,int direction){}
    // Limited Hermite tangents preserve the exact endpoints, including a stop or reversal.
    private static double slope(double a,double b){return a*b<=0?0:2*a*b/(a+b);}
    private static double curve(double p,double a,double b,double n,double u){
        double d=b-a,v=1-u;
        return a+d*u*u*(3-2*u)+u*v*(v*slope(a-p,d)-u*slope(d,n-b));
    }
    private static Track local(){
        var p=MinecraftClient.getInstance().player;
        return p==null?null:tracks.get(p.getId());
    }
    public static boolean busy(){return held || local()!=null;}
    public static boolean use(){
        var mc=MinecraftClient.getInstance();
        var p=mc.player;
        if(p==null || p.isSpectator() || !p.getMainHandStack().isOf(Items.MACE)
                || !ClientPlayNetworking.canSend(Input.ID)) return false;
        if(scene!=mc.world){reset();scene=mc.world;}
        if(!waitRelease && !busy() && !Ritual.playing(p) && !p.isUsingItem() && mc.options.useKey.isPressed()){
            held=true;ready=choice=-1;started=clock;
            ClientPlayNetworking.send(new Input(BEGIN,-1));
        }
        return true;
    }
    public static int color(Entity e){return e.getWorld().isClient()?outlines.getOrDefault(e.getId(),-1):-1;}
    private static void reset(){
        tracks.clear();outlines.clear();held=waitRelease=false;confirm=ready=-1;oldDim=dim=force=0;choice=-1;
    }
    static void init(){
        ClientPlayConnectionEvents.DISCONNECT.register((h,mc)->reset());
        ClientPlayNetworking.registerGlobalReceiver(Frame.ID,(f,ctx)->ctx.client().execute(()->receive(ctx.client(),f)));
        ClientTickEvents.END_CLIENT_TICK.register(SkyView::tick);
        WorldRenderEvents.START.register(ctx->advance(MinecraftClient.getInstance(),clock+(double)ctx.tickCounter().getTickDelta(false)));
        WorldRenderEvents.AFTER_ENTITIES.register(SkyView::draw);
        WorldRenderEvents.END.register(ctx->{
            float darkness=MathHelper.lerp(ctx.tickCounter().getTickDelta(false),oldDim,dim);
            if(darkness>.001f) InkFrame.shade(darkness);
            Track t=local();
            if(t==null || !Ritual.flash) return;
            if(t.f.phase()==HIT && t.age()<5) InkFrame.render(-1-t.age()/5f);
        });
    }
    private static void receive(MinecraftClient mc,Frame f){
        if(mc.world==null || mc.player==null) return;
        if(scene!=mc.world){reset();scene=mc.world;}
        if(f.owner()==mc.player.getId()) ready=f.phase()==AIM?f.target():-1;
        if(f.phase()==OFF){
            Track t=tracks.get(f.owner());
            if(t!=null && (t.flying() || t.f.phase()==CATCH)) t.pending.addLast(f);
            else tracks.remove(f.owner());
            if(f.owner()==mc.player.getId()) held=false;
            return;
        }
        if(!(mc.world.getEntityById(f.owner()) instanceof PlayerEntity user)) return;
        Track t=tracks.get(f.owner());
        if(t==null || f.phase()==CHARGE && f.tick()==1){
            t=new Track(f,user.getMainHandStack());
            t.heading=-user.getYaw();
            tracks.put(f.owner(),t);
            cue(mc,t,f);
        } else t.pending.addLast(f);
        t.last=clock;
    }
    // Never reset interpolation to the client tick fraction when a packet arrives.
    // A short look-ahead absorbs staggered delivery. Catch up gently after bursts.
    private static void advance(MinecraftClient mc,double now){
        if(mc.isPaused() || mc.world!=scene || mc.player==null) return;
        for(var it=tracks.values().iterator();it.hasNext();){
            Track t=it.next();
            double elapsed=Double.isNaN(t.stamp)?0:Math.max(0,now-t.stamp);
            t.stamp=now;
            double backlog=t.pending.size()-t.cursor-elapsed;
            t.cursor+=elapsed*(1+MathHelper.clamp((backlog-1.42)*.018,-.05,.18));
            if(t.pending.size()>10) t.cursor=Math.max(t.cursor,t.pending.size()-2);
            while(t.cursor>=1 && !t.pending.isEmpty()){
                Frame next=t.pending.removeFirst();
                if(next.phase()==OFF){it.remove(); break;}
                if(next.phase()==MISS && next.tick()==0){
                    t.missLift=lift(t,t.f.tick()+1);
                    t.missRotation=t.lastFlight;
                    t.baseSize=t.lastSize;
                }
                if(next.phase()==RETURN && next.tick()==0) t.returningFromHit=t.f.phase()==HIT;
                t.prior=t.f;t.f=next;t.cursor--;t.serial++;
                cue(mc,t,next);
            }
            if(t.f.phase()<=THROW && mc.world.getEntityById(t.f.owner()) instanceof PlayerEntity user)
                t.heading=-user.getYaw();
            if(t.pending.isEmpty()) t.cursor=Math.min(t.cursor,0);
            t.fraction=(float)Math.max(t.cursor,0);
        }
    }
    private static void sound(MinecraftClient mc,Frame f,net.minecraft.sound.SoundEvent event,float volume,float pitch){
        Vec3d at=f.point();
        mc.world.playSound(at.x,at.y,at.z,event,net.minecraft.sound.SoundCategory.PLAYERS,
                volume*(.98f+.04f*mc.world.random.nextFloat()),pitch*(.98f+.04f*mc.world.random.nextFloat()),false);
    }
    private static void cue(MinecraftClient mc,Track t,Frame f){
        var source=mc.world.getEntityById(f.owner());
        if(f.phase()==AIM && f.tick()==0){
            t.chargedAt=t.serial;
            sound(mc,f,Conqueror.STRIKE,1.18f,.78f);
        }
        if(f.tick()==0){
            switch(f.phase()){
                case RISE -> sound(mc,f,Skyfall.breach,1.3f,1.07f);
                case MISS -> sound(mc,f,Skyfall.breach,.62f,1.35f);
                case HIT -> sound(mc,f,Skyfall.crush,1.9f,.89f);
                case CATCH -> sound(mc,f,Skyfall.breach,.48f,.73f);
            }
        }
        if(f.phase()==FALL && (f.tick()==0 || f.tick()==5))
            sound(mc,f,Skyfall.breach,f.tick()==0?5.6f:3.6f,f.tick()==0?.76f:1.18f);
        if((f.phase()==RISE && f.tick()==0) || f.phase()==FALL && (f.tick()==3 || f.tick()==5 || f.tick()==7))
            t.wakes.add(new Wake(f.point(),t.serial,f.phase()==RISE?1:-1));
        if(f.phase()==HIT && f.tick()==0){
            float power=(float)Math.max(0,1-mc.player.getPos().distanceTo(f.point())/38);
            if(power>0){kick=clock;force=power;}
            if(mc.player==source && Ritual.flash && mc.world.getEntityById(f.target()) instanceof LivingEntity mob
                    && mc.player.canSee(mob)) TargetFrame.start(mc.world,f.target());
        }
    }
    private static void tick(MinecraftClient mc){
        if(scene!=mc.world){reset();scene=mc.world;}
        if(mc.world==null || mc.player==null || !mc.player.isAlive()){reset();return;}
        if(mc.isPaused()) return;
        clock++;
        tracks.values().removeIf(t->clock-t.last>30);
        var p=mc.player;
        Track t=local();
        boolean aiming=t!=null && t.f.phase()==AIM && held;
        boolean down=mc.options.useKey.isPressed();
        if(!down) waitRelease=false;
        int next=aiming && ready>=0 && mc.world.getEntityById(ready) instanceof LivingEntity e
                && visible(p,e)?ready:-1;
        boolean click=aiming && confirm>=0 && mc.world.getEntityById(confirm) instanceof LivingEntity chosen
                && visible(p,chosen);
        if(click) next=confirm;
        confirm=-1;
        if(held){
            boolean cancel=mc.currentScreen!=null || !mc.isWindowFocused() || !p.getMainHandStack().isOf(Items.MACE)
                    || (t==null && clock-started>35);
            if(cancel || click || !down){
                if(click && down) waitRelease=true;
                if(ClientPlayNetworking.canSend(Input.ID))
                    ClientPlayNetworking.send(new Input(!cancel && next>=0?FIRE:CANCEL,next));
                held=false;aiming=false;
            } else if((clock-started)%12==0) ClientPlayNetworking.send(new Input(KEEP,-1));
        }
        oldDim=dim;
        dim=MathHelper.clamp(dim+(aiming?.095f:-.16f),0,1);
        outlines.clear();
        if(aiming && next>=0){
            if(next!=choice) selectedAt=clock;
            float focus=ease((clock-selectedAt+1)/4f);
            int red=(int)(144+focus*(41+18*Math.sin(clock*.52)));
            outlines.put(next,(red<<16)|((int)(30-23*focus)<<8)|(int)(48-19*focus));
        }
        if(!aiming) next=-1;
        choice=next;
    }
    public static float shake(float dt){
        float age=clock-kick+dt;
        return age>=0 && age<7?force*(1-age/7)*(float)Math.sin(age*2.65)*1.6f:0;
    }
    private static float ease(float x){x=MathHelper.clamp(x,0,1);return x*x*(3-2*x);}
    // Shared arm beats, in degrees above rest. The wrist trails the shoulder.
    private static float lift(Track t,float a){
        return switch(t.f.phase()){
            case CHARGE -> 84*ease(a/22)-8*(float)Math.sin(Math.PI*ease(a/9));
            case AIM -> 84+4*ease(a/1.3f)*(1-ease((a-1.3f)/3.7f));
            case THROW -> 84-29*ease(a/3)+113*ease((a-3)/3);
            case RISE -> 168-137*ease((a-1)/10);
            case HANG,FALL,HIT -> 31;
            case MISS -> MathHelper.lerp(ease(a/3),t.missLift,31f);
            case RETURN -> 31+62*ease((a-3)/9);
            case CATCH -> 93-39*ease(a/3)+23*ease((a-3)/4)-77*ease((a-7)/5);
            default -> 0;
        };
    }
    public static void pose(LivingEntity user,BipedEntityModel<?> model,float anim){
        Track t=tracks.get(user.getId());
        if(t==null || !(user instanceof PlayerEntity) || !user.getMainHandStack().isOf(Items.MACE)) return;
        boolean right=user.getMainArm()==Arm.RIGHT;
        var arm=right?model.rightArm:model.leftArm;
        float a=t.age();
        float weight=t.f.phase()==CHARGE?ease(a/6):t.f.phase()==CATCH?1-ease((a-7)/5):1;
        arm.pitch=MathHelper.lerp(weight,arm.pitch,-lift(t,a)*.0174533f);
        arm.yaw=MathHelper.lerp(weight,arm.yaw,right?-.13f:.13f);
        arm.roll=MathHelper.lerp(weight,arm.roll,right?.09f:-.09f);
    }
    public static boolean absent(LivingEntity entity,Arm arm,ItemStack stack){
        Track t=tracks.get(entity.getId());
        return t!=null && t.flying() && stack.isOf(Items.MACE) && arm==entity.getMainArm();
    }
    public static boolean hand(AbstractClientPlayerEntity p,Hand hand,ItemStack item,float dt,
                               MatrixStack m,VertexConsumerProvider buffers,int light){
        Track t=tracks.get(p.getId());
        if(t==null || hand!=Hand.MAIN_HAND || !item.isOf(Items.MACE)) return false;
        int phase=t.f.phase();
        t.handLight=light;
        t.handFov=Math.abs(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix().m11());
        float a=t.age(),angle=lift(t,a);
        float weight=phase==CHARGE?ease(a/17):phase==CATCH?1-ease((a-6)/6):1;
        boolean left=p.getMainArm()==Arm.LEFT;
        float h=left?-1:1;
        float bend=(float)Math.toRadians(angle);
        float pull=phase==THROW?ease(a/3)*(1-ease((a-3)/3)):0;
        float recoil=phase==CATCH?ease(a/3)*(1-ease((a-3)/5)):0;
        float x=h*(.56f-weight*.18f+.09f*pull);
        float y=-.52f+weight*(.29f-.43f*(float)Math.cos(bend))-.08f*recoil;
        if(phase==AIM && a<5) y-=.052f*ease(a/1.3f)*(1-ease((a-1.3f)/3.7f));
        float z=-.72f+weight*(.25f-.48f*(float)Math.sin(bend))+.16f*pull+.14f*recoil;
        var mc=MinecraftClient.getInstance();
        m.push();
        m.translate(x,y,z);
        // Render the actual skin and sleeve with their wrist at the grip.
        if(weight>.02f && !p.isInvisible() && mc.getEntityRenderDispatcher().getRenderer(p) instanceof PlayerEntityRenderer renderer){
            m.push();
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(h*22));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-42-angle*.24f));
            m.translate(0,-.6*(1-weight),.38*(1-weight));
            m.translate(h*.3125,-.68,0);
            if(left) renderer.renderLeftArm(m,buffers,light,p); else renderer.renderRightArm(m,buffers,light,p);
            m.pop();
        }
        if(!t.flying()){
            // Blend the pack's actual idle transform into a wrist-pivoted grip.
            var renderer=mc.getItemRenderer();
            var mode=left?ModelTransformationMode.FIRST_PERSON_LEFT_HAND:ModelTransformationMode.FIRST_PERSON_RIGHT_HAND;
            var pose=renderer.getModel(item,p.getWorld(),p,p.getId()).getTransformation().getTransformation(mode);
            float idle=1-weight;
            m.translate(h*pose.translation.x*idle,pose.translation.y*idle,pose.translation.z*idle);
            var rotation=new org.joml.Quaternionf().rotationXYZ(
                    pose.rotation.x*.0174533f,h*pose.rotation.y*.0174533f,h*pose.rotation.z*.0174533f);
            var grip=new org.joml.Quaternionf().rotationXYZ(
                    (80-angle)*.010f,h*(-.42f+.25f*pull),h*(.45f-.61f*pull+.16f*recoil));
            if(left) grip.rotateY((float)Math.PI);
            m.multiply(rotation.slerp(grip,weight));
            m.scale(pose.scale.x*idle+.68f*weight,pose.scale.y*idle+.68f*weight,pose.scale.z*idle+.68f*weight);
            m.translate(.22*weight,.22*weight,0);
            renderer.renderItem(p,item,ModelTransformationMode.NONE,false,m,buffers,p.getWorld(),light,OverlayTexture.DEFAULT_UV,p.getId());
            charge(m,buffers,t,a,h,true);
        }
        m.pop();
        return true;
    }

    private static void draw(WorldRenderContext ctx){
        if(tracks.isEmpty() || ctx.matrixStack()==null || ctx.consumers()==null) return;
        var mc=MinecraftClient.getInstance();
        var m=ctx.matrixStack();
        var eye=ctx.camera().getPos();
        float dt=ctx.tickCounter().getTickDelta(false);
        for(var t:tracks.values()){
            if(!(ctx.world().getEntityById(t.f.owner()) instanceof PlayerEntity p)) continue;
            float age=t.age();
            int phase=t.f.phase();
            Vec3d point=t.point().subtract(eye);
            if(t.flying()){
                boolean first=p==mc.player && mc.options.getPerspective().isFirstPerson();
                boolean recall=phase==RETURN,launch=phase==RISE;
                float grip=launch?1-ease(age/1.75f):recall?ease((age-9)/3):0;
                float height=switch(phase){
                    case RISE -> ease(age/8);
                    case HANG -> 1;
                    case FALL -> 1-ease(age/8);
                    default -> 0;
                };
                float spin=switch(phase){
                    case RISE -> 360*ease(age/11);
                    case HANG -> 180*ease((age-14)/6);
                    case RETURN -> 180+540*ease(age/12);
                    default -> 180;
                };
                float size=launch?.68f+.5f*ease(age/3):1.18f;
                if(phase==MISS) size=MathHelper.lerp(ease(age/3),t.baseSize,size);
                // Turn the broad face toward the ground at the apex so the
                // item doesn't disappear edge-on when seen from underneath.
                var orientation=new org.joml.Quaternionf().rotationY((t.heading+28)*.0174533f)
                        .rotateX(-1.18f*height).rotateZ((45+spin)*.0174533f);
                if(phase==MISS && t.missRotation!=null)
                    orientation=new org.joml.Quaternionf(t.missRotation).slerp(orientation,ease(age/3));
                float raise=phase==HIT?.31f:recall && t.returningFromHit?.31f*(1-ease(age/4)):
                        phase==FALL?.31f*ease((age-7)):0;
                point=point.add(0,raise,0);
                if(first && grip>0){
                    // Match the held renderer's FOV, pivot and wrist at both boundaries.
                    float ratio=MathHelper.clamp(t.handFov/Math.abs(ctx.projectionMatrix().m11()),.45f,2.5f);
                    float angle=launch?168:93,h=p.getMainArm()==Arm.RIGHT?1:-1;
                    float rad=angle*.0174533f;
                    var wrist=new org.joml.Quaternionf().rotationXYZ((80-angle)*.010f,-.42f*h,.45f*h);
                    if(h<0) wrist.rotateY((float)Math.PI);
                    var offset=new org.joml.Vector3f(.22f,.22f,0).mul(.68f).rotate(wrist)
                            .add(.38f*h,-.23f-.43f*(float)Math.cos(rad),-.47f-.48f*(float)Math.sin(rad));
                    offset.x*=ratio;offset.y*=ratio;
                    offset.rotate(ctx.camera().getRotation());
                    point=point.lerp(new Vec3d(offset.x,offset.y,offset.z),grip);
                    orientation.slerp(new org.joml.Quaternionf(ctx.camera().getRotation()).mul(wrist),grip);
                    size=MathHelper.lerp(grip,size,.68f*ratio);
                }else if(recall) size-=.5f*grip;
                t.lastSize=size;t.lastFlight=orientation;
                m.push();
                m.translate(point.x,point.y,point.z);
                m.multiply(orientation);
                m.scale(size,size,size);
                int environment=WorldRenderer.getLightmapCoordinates(ctx.world(),BlockPos.ofFloored(point.add(eye)));
                int heldLight=first && t.handLight>=0?t.handLight:mc.getEntityRenderDispatcher().getLight(p,dt);
                int light=blendLight(environment,heldLight,grip);
                mc.getItemRenderer().renderItem(p,t.mace,ModelTransformationMode.NONE,false,m,ctx.consumers(),
                        ctx.world(),light,OverlayTexture.DEFAULT_UV,p.getId());
                m.pop();
            }
            var mat=m.peek();
            if(phase==RISE || phase==FALL || phase==HANG || phase==RETURN){
                Vec3d velocity=t.pending.isEmpty()?Vec3d.ZERO:t.pending.getFirst().point().subtract(t.f.point());
                Vec3d right=axis(ctx.camera(),1,0),up=axis(ctx.camera(),0,1);
                int cell=(int)(t.time()*1.4)%8;
                if(phase==HANG){
                    frame(mat,ctx.consumers(),GRIP,point.subtract(up.multiply(.94)),right.multiply(1.08),
                            up.multiply(2.16),cell,0xffffffff);
                }else{
                    boolean down=phase==FALL;
                    double speed=velocity.length();
                    Vec3d motion=velocity.subtract(point.normalize().multiply(velocity.dotProduct(point.normalize())));
                    Vec3d tail=motion.lengthSquared()>.01?motion.normalize().multiply(-1):up.multiply(down?1:-1);
                    Vec3d across=tail.crossProduct(point.normalize()).normalize();
                    if(across.lengthSquared()<.01) across=right;
                    double width=down?1.42:phase==RETURN?.54:.94;
                    double length=down?2.45+.37*speed:1.1+.36*speed;
                    double fade=launchFade(phase,age);
                    if(fade>.01) frame(mat,ctx.consumers(),WAKE,point.add(tail.multiply(length*fade)),
                            across.multiply(width*fade),tail.multiply(-length*fade),cell,0xffffffff);
                }
            }
            t.wakes.removeIf(w->t.time()-w.born>=7);
            for(var w:t.wakes) pressure(mat,ctx.consumers(),ctx.camera(),w.at.subtract(eye),t.time()-w.born,w.direction);
            if(phase==HIT && age<10) groundStrike(mat,ctx.consumers(),t.f.point().subtract(eye),age,t.f.owner());
        }
    }

    private static final RenderLayer GRIP=sprite("grip"), FAULT=sprite("fault"),
            STRIKE=sprite("fork"), BURST=sprite("burst"), PRESSURE=sprite("pressure"), WAKE=sprite("wake");
    private static RenderLayer sprite(String name){
        return RenderLayer.getEntityCutoutNoCull(Dominion.texture(name));
    }
    private static void frame(MatrixStack.Entry mat,VertexConsumerProvider buffers,RenderLayer layer,
                              Vec3d origin,Vec3d right,Vec3d height,int frame,int color){
        Vec3d a=origin.subtract(right),b=origin.add(right);
        Dominion.tile(mat,buffers.getBuffer(layer),a.add(height),b.add(height),b,a,
                0,(frame+.002f)/8,1,(frame+.998f)/8,color);
    }
    // Both held views use the baked item plane, including the player's handedness.
    public static void third(LivingEntity owner,ItemStack stack,ModelTransformationMode mode,
                             boolean left,MatrixStack m,VertexConsumerProvider buffers){
        if(!stack.isOf(Items.MACE) || (mode!=ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                && mode!=ModelTransformationMode.THIRD_PERSON_RIGHT_HAND)
                || left!=(owner.getMainArm()==Arm.LEFT)) return;
        Track t=tracks.get(owner.getId());
        if(t==null || t.flying()) return;
        var model=MinecraftClient.getInstance().getItemRenderer().getModel(stack,owner.getWorld(),owner,owner.getId());
        m.push();
        model.getTransformation().getTransformation(mode).apply(left,m);
        charge(m,buffers,t,t.age(),left?-1:1,false);
        m.pop();
    }
    private static void charge(MatrixStack m,VertexConsumerProvider buffers,Track t,float age,double hand,boolean first){
        int stage=t.f.phase();
        if(stage!=AIM && stage!=THROW) return;
        var mat=m.peek();
        float contact=t.time()-t.chargedAt;
        int f=((int)(contact/2))%8;
        // 32 sprite pixels per model unit. Leave the weapon face exposed.
        int tint=0xffffffff;
        for(int sign=-1;sign<=1;sign+=2){
            frame(mat,buffers,GRIP,new Vec3d(0,-.75,sign*.038),
                    new Vec3d(.75,0,0),new Vec3d(0,1.5,0),f,tint);
        }
        if(stage!=AIM || contact>=7) return;
        // Invert the wrist transform so the room's bolt stays upright as the
        // wrist kicks back. Anchor the bottom row to the top of the mace.
        var inv=new org.joml.Matrix4f(mat.getPositionMatrix()).invert();
        var vertical=new org.joml.Vector3f(0,1,0);
        if(!first) vertical.rotate(new org.joml.Quaternionf(MinecraftClient.getInstance().gameRenderer.getCamera().getRotation()).conjugate());
        inv.transformDirection(vertical);
        var side=inv.transformDirection(new org.joml.Vector3f(1,0,0));
        Vec3d up=new Vec3d(vertical.x,vertical.y,vertical.z).multiply(first?1.85:10);
        Vec3d right=new Vec3d(side.x,side.y,side.z).multiply(first?.44:2.35);
        frame(mat,buffers,STRIKE,new Vec3d(.23,.23,.047*hand),right,up,
                Math.min(7,(int)(age*8/7)),age<4?0xffd3afba:0xff865464);
    }

    // World axes only. The footprint runs over the ground and the bolt follows
    // a stepped path in depth, so walking around the strike reveals its sides.
    private static void groundStrike(MatrixStack.Entry mat,VertexConsumerProvider buffers,Vec3d foot,float age,int seed){
        int f=Math.min(7,(int)(age*.8f));
        double theta=(seed&31)*Math.PI/64;
        Vec3d x=new Vec3d(Math.cos(theta),0,Math.sin(theta)),z=new Vec3d(-x.z,0,x.x);
        Vec3d y=new Vec3d(0,1,0);
        for(int i=0;i<2;i++){
            Vec3d axis=i==0?x:z,depth=i==0?z:x.multiply(-1);
            // Two broken, orthogonal shock fronts. Offset their ground planes
            // slightly to avoid depth fighting at the centre.
            Vec3d base=foot.add(0,.016*i,0);
            frame(mat,buffers,FAULT,base.subtract(depth.multiply(.68)),axis.multiply(i==0?4.1:-4.1),
                    depth.multiply(2.73),f,0xffffffff);
        }
        if(age>=8) return;
        int cell=(int)age;
        var out=buffers.getBuffer(BURST);
        float v=(cell+.002f)/8, bottom=(cell+.998f)/8;
        for(int wing=0;wing<4;wing++){
            Vec3d axis=switch(wing){case 0->x;case 1->z;case 2->x.multiply(-1);default->z.multiply(-1);};
            Vec3d normal=new Vec3d(-axis.z,0,axis.x);
            Vec3d a=foot.add(0,-.1,0);
            double sign=wing<2?1:-1;
            // Follow the original 64-pixel burst UVs in four-pixel sections.
            // Endpoints never depend on the viewer or change between frames.
            for(int j=1;j<=8;j++){
                double depth=(j==8?0:Math.sin(j*1.8+wing)*.29)*j/8;
                Vec3d b=foot.add(axis.multiply(2.65*j/8)).add(normal.multiply(depth)).add(0,-.1,0);
                Vec3d h=y.multiply(2.65).add(axis.multiply(.34*j/8));
                Vec3d prev=y.multiply(2.65).add(axis.multiply(.34*(j-1)/8));
                Dominion.tile(mat,out,a.add(prev),b.add(h),b,a,
                        (float)(.5+sign*(j-1)/16),v,(float)(.5+sign*j/16),bottom,0xffa282a0);
                a=b;
            }
        }
    }
    // The smaller Armament contact retains its original flat presentation.
    static void impact(MatrixStack.Entry mat,VertexConsumerProvider buffers,Vec3d foot,float age,boolean heavy){
        if(age>=10 || age<0) return;
        int f=Math.min(7,(int)(age*.8f));
        double size=heavy?1:.61;
        Vec3d right=new Vec3d(-foot.z,0,foot.x).normalize();
        if(right.lengthSquared()<.1) right=new Vec3d(1,0,0);
        Vec3d up=foot.normalize().crossProduct(right).multiply(-1);
        if(up.lengthSquared()<.1) up=new Vec3d(0,1,0);
        Vec3d base=foot.subtract(foot.normalize().multiply(.055));
        frame(mat,buffers,FAULT,base.subtract(up.multiply(.68*size)),right.multiply(4.1*size),
                up.multiply(2.73*size),f,0xffffffff);
        if(age<8) frame(mat,buffers,BURST,base.subtract(foot.normalize().multiply(.024)).subtract(up.multiply(.1*size)),
                right.multiply(2.65*size),up.multiply(2.65*size),(int)age,0xffa282a0);
    }

    private static int blendLight(int world,int hand,float mix){
        // Sky and block light occupy different channels. Never interpolate a packed integer.
        int block=Math.round(MathHelper.lerp(mix,(float)(world&65535),(float)(hand&65535)));
        int sky=Math.round(MathHelper.lerp(mix,(float)(world>>>16),(float)(hand>>>16)));
        return block | sky<<16;
    }
    private static double launchFade(int phase,float age){
        return phase==RETURN?1-ease((age-9)/3):phase==RISE?ease(age/1.2f):1;
    }
    private static Vec3d axis(Camera camera,float x,float y){
        var v=new org.joml.Vector3f(x,y,0).rotate(camera.getRotation());
        return new Vec3d(v.x,v.y,v.z);
    }
    private static void pressure(MatrixStack.Entry mat,VertexConsumerProvider buffers,Camera camera,
                                 Vec3d at,float age,int direction){
        if(age<0 || age>=7) return;
        double t=age/7, radius=.15+(direction<0?3.3:2.3)*t*(2-t);
        Vec3d right=axis(camera,1,0).multiply(radius);
        Vec3d length=axis(camera,0,direction).multiply(radius*1.2);
        // A stepped wedge widens away from the leading point. Invert on descent.
        frame(mat,buffers,PRESSURE,at.subtract(length.multiply(.86)),right,length,(int)(8*t),0xffffffff);
    }
}
