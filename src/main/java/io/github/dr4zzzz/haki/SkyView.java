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
        FloorStrike floor;
        int segment=-1;
        Vec3d control;
        double cursor=-1.84, stamp=Double.NaN;
        int serial;
        float fraction,chargedAt;
        int lastPass=Integer.MIN_VALUE;
        int loops;
        float launchedAt=-100;
        int release;
        float since(){return time()-launchedAt;}
        // The 40-tick repeat carries exactly seven turns. Only the audio
        // crossing counter needs an unwrapped revolution number.
        void wrap(Frame next){
            if(f.phase()!=AIM) return;
            int age=next.phase()==THROW?next.release():next.tick();
            if((next.phase()==AIM || next.phase()==THROW) && age<f.tick()) loops++;
        }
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
        boolean returningFromHit,earlyRecall;
        float baseSize=1.18f;
        ItemStack mace;
        int slot=-1; // Hotbar slot the mace was thrown from, for the local player only.
        int last;
        float heading;
        boolean aligned;
        // Lock the spin axis to the outgoing segment, even if the caster turns.
        void align(){
            if(aligned || f.phase()!=DIRECT) return;
            Frame next=pending.peekFirst();
            if(next==null || next.phase()==MISS || next.phase()==OFF) return;
            Vec3d delta=next.point().subtract(f.point());
            if(delta.horizontalLengthSquared()>.00001){
                heading=(float)Math.toDegrees(Math.atan2(delta.x,delta.z));
                aligned=true;
            }
        }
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
            Vec3d before=prior==null || (f.phase()==DIRECT || f.phase()==RISE) && f.tick()==0 ? a : prior.point();
            Vec3d c=control;
            return new Vec3d(curve(before.x,a.x,b.x,c.x,fraction),
                    curve(before.y,a.y,b.y,c.y,fraction),curve(before.z,a.z,b.z,c.z,fraction));
        }
        boolean flying(){return f.phase()>=DIRECT && f.phase()!=CATCH;}
    }
    private record Wake(Vec3d at,int born,Vec3d normal){}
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
    private static boolean thrown(Track t,ItemStack stack){
        var p=MinecraftClient.getInstance().player;
        return t!=null && p!=null && t.slot>=0 && t.f.phase()>=DIRECT && stack.isOf(Items.MACE)
                && p.getInventory().getStack(t.slot)==stack;
    }
    /** The slot draws empty while the mace is in the air, and fills again at the catch. */
    public static boolean away(ItemStack stack){
        Track t=local();
        return thrown(t,stack) && t.flying();
    }
    public static boolean busy(){return held || local()!=null;}
    /** The throw button is still down from the last throw. */
    public static boolean spent(){return waitRelease;}
    /** Power of the throw being charged, or -1. Drives the cost shown on the HUD. */
    static double charging(){
        Track t=local();
        if(t==null || t.f.phase()>THROW || t.f.phase()==OFF) return -1;
        return t.f.phase()==CHARGE?0:MaceSpin.power(t.f.phase()==AIM?t.f.tick():t.f.release());
    }
    // Called once the game has found no door, chest or villager to use instead.
    public static boolean use(){
        var mc=MinecraftClient.getInstance();
        var p=mc.player;
        if(p==null || p.isSpectator() || !p.getMainHandStack().isOf(Items.MACE)
                || !HakiHud.advanced() || !ClientPlayNetworking.canSend(Input.ID)) return false;
        ItemStack other=p.getOffHandStack();
        if(!other.isEmpty() && (p.isSneaking() || other.getItem() instanceof BlockItem
                && mc.crosshairTarget!=null && mc.crosshairTarget.getType()==net.minecraft.util.hit.HitResult.Type.BLOCK)) return false;
        // A throw already under way keeps the click, whatever the meter says.
        if(!busy() && (!Coating.active(p) || !HakiHud.affordsThrow())){
            if(other.isEmpty()) p.sendMessage(net.minecraft.text.Text.translatable(
                    Coating.active(p)?"haki.mace_cost":"haki.mace_armament"),true);
            return false;
        }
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
        clientLock=(p,stack)->p==MinecraftClient.getInstance().player && thrown(local(),stack);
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
            if(user==mc.player) t.slot=user.getInventory().selectedSlot;
            if(f.phase()==AIM) t.chargedAt=-f.tick();
            else if(f.phase()==THROW) t.chargedAt=-f.release()-f.tick();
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
                if(next.phase()==RETURN && next.tick()==0){
                    t.returningFromHit=t.f.phase()==HIT;
                    t.earlyRecall=t.f.phase()==RISE;
                    if(t.earlyRecall) t.missRotation=t.lastFlight;
                }
                t.wrap(next);
                t.prior=t.f;t.f=next;t.cursor--;t.serial++;
                if(next.phase()==DIRECT && next.tick()==0){t.launchedAt=t.serial;t.release=next.release();}
                cue(mc,t,next);
            }
            if(t.f.phase()<=THROW && mc.world.getEntityById(t.f.owner()) instanceof PlayerEntity user)
                t.heading=-user.getYaw();
            if(t.pending.isEmpty()) t.cursor=Math.min(t.cursor,0);
            t.fraction=(float)Math.max(t.cursor,0);
            if(t.f.phase()==AIM || t.f.phase()==THROW) swish(mc,t);
        }
    }
    // The forward and return passes use separate cuts. Read the same interpolated
    // sample as both held renderers, including the last partial turn on release.
    private static void swish(MinecraftClient mc,Track t){
        Frame f=t.f;
        float age=t.age();
        double value=f.phase()==AIM?age:f.release();
        int pass=MaceSpin.pass(f.phase()==AIM,age,f.release())+14*t.loops;
        if(t.lastPass!=Integer.MIN_VALUE && pass>t.lastPass){
            int sample=2*MaceSpin.bank(value)+(pass&1);
            float volume=mc.player.getId()==f.owner()?.95f:.74f;
            sound(mc,f,Skyfall.swings[sample],volume,MaceSpin.pitch(value));
        }
        // A new packet may shorten the projected arc. Never replay an old sound.
        t.lastPass=Math.max(t.lastPass,pass);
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
        // The compact aim clock wraps. Only an actual crossing can re-strike,
        // including when the release packet arrives on the exact cap tick.
        if(t.serial>0 && (f.phase()==AIM || f.phase()==THROW)
                && t.serial-t.chargedAt==MaceSpin.FULL
                && MaceSpin.burst(f.phase()==AIM,f.release(),t.serial-t.chargedAt))
            sound(mc,f,Conqueror.STRIKE,.96f,1.17f);
        if(f.tick()==0){
            switch(f.phase()){
                case DIRECT -> sound(mc,f,Skyfall.cast,.78f,1f);
                case RISE -> {
                    // One local accent for the thrower even at max range. Bystanders hear it at contact.
                    if(mc.player==source){
                        mc.getSoundManager().play(new net.minecraft.client.sound.PositionedSoundInstance(
                                Skyfall.rebound.getId(),net.minecraft.sound.SoundCategory.PLAYERS,.98f,
                                .98f+mc.world.random.nextFloat()*.04f,
                                net.minecraft.client.sound.SoundInstance.createRandom(),false,0,
                                net.minecraft.client.sound.SoundInstance.AttenuationType.NONE,0,0,0,true));
                    }else sound(mc,f,Skyfall.rebound,1.35f,1f);
                }
                case MISS -> sound(mc,f,Skyfall.breach,.62f,1.35f);
                case HIT -> sound(mc,f,Skyfall.crush,1.9f,.89f);
                case RETURN -> {
                    // The return lasts 12 ticks at every range. Anchor the incoming
                    // cue to the catcher so the owner can hear distant recalls.
                    if(source!=null) mc.world.playSound(source.getX(),source.getY(),source.getZ(),
                            Skyfall.recall,net.minecraft.sound.SoundCategory.PLAYERS,.84f,1f,false);
                }
                case CATCH -> sound(mc,f,Skyfall.catchGrip,.84f,1f);
            }
        }
        if(f.phase()==FALL && (f.tick()==0 || f.tick()==5))
            sound(mc,f,Skyfall.breach,f.tick()==0?7.5f:5.2f,f.tick()==0?.76f:1.18f);
        if(f.phase()==DIRECT && f.tick()==1 && t.prior!=null){
            Vec3d normal=f.point().subtract(t.prior.point()).normalize();
            if(normal.lengthSquared()>.01) t.wakes.add(new Wake(f.point(),t.serial,normal));
        }
        if((f.phase()==RISE && f.tick()==1) || f.phase()==FALL && (f.tick()==3 || f.tick()==5 || f.tick()==7))
        {
            // Freeze the normal and the location when the wave breaks.
            Vec3d normal=f.phase()==RISE?new Vec3d(0,1,0):t.prior==null?new Vec3d(0,-1,0)
                    :f.point().subtract(t.prior.point()).normalize();
            if(normal.lengthSquared()<.01) normal=new Vec3d(0,-1,0);
            Vec3d at=f.phase()==RISE?f.point().add(0,2.5,0):f.point();
            t.wakes.add(new Wake(at,t.serial,normal));
        }
        if(f.phase()==HIT && f.tick()==0){
            float power=(float)Math.max(0,1-mc.player.getPos().distanceTo(f.point())/38);
            if(power>0){kick=clock;force=power;}
            if(mc.player==source && Ritual.flash && mc.world.getEntityById(f.target()) instanceof LivingEntity mob
                    && mc.player.canSee(mob)) TargetFrame.start(mc.world,f.target(),true);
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
    // Draw back over the throwing shoulder. The elbow leads the forward
    // swing and the hand carries through for the first part of the flight.
    private static float load(float a){return ease(a/3.5f)*(1-ease((a-3.5f)/2.5f));}
    private static float follow(float a){return ease((a-3.5f)/2.5f)*(1-ease((a-6)/6));}
    private static float throwLift(float a,float drive){return 84+(48+26*drive)*load(a)+8*follow(a);}
    private static float drive(Frame f,float age){
        if(f.phase()==AIM) return (float)MaceSpin.drive(age);
        return f.phase()==THROW || f.phase()==DIRECT ? (float)MaceSpin.drive(f.release()) : 0;
    }
    private static float carry(Frame f,float age){
        if(f.phase()==THROW) return MaceSpin.carry(f.release(),age-MaceSpin.duration(f.release()));
        return f.phase()==DIRECT ? MaceSpin.carry(f.release(),age) : 0;
    }
    private static float sweepTime(Frame f,float a){
        if(f.phase()==THROW) return MaceSpin.stroke(f.release(),a);
        return f.phase()==DIRECT?6+6*a/f.flight():0;
    }
    private static float spin(Frame f,float a){
        double turns=switch(f.phase()){
            case AIM -> MaceSpin.turns(a);
            case THROW -> MaceSpin.finish(f.release(),a);
            default -> 0;
        };
        return (float)(2*Math.PI*(turns-Math.rint(turns)));
    }
    private static float swingWeight(Frame f,float a){
        if(f.phase()==AIM) return ease(a/8);
        if(f.phase()==THROW) return ease((f.release()+a)/8)*(1-ease((sweepTime(f,a)-1)/5));
        return 0;
    }
    private static float shock(Frame f,float a){
        if(f.phase()==THROW) a+=f.release();
        else if(f.phase()!=AIM) return 0;
        return ease(a/1.3f)*(1-ease((a-1.3f)/3.7f));
    }
    private static MaceRig.Pose rig(Track t,float a,float h){
        return switch(t.f.phase()){
            case CHARGE -> MaceRig.charge(a,h);
            case AIM -> MaceRig.swing(a,h);
            case THROW -> MaceRig.release(t.f.release(),a,h);
            case RETURN -> MaceRig.reach(t.release,t.since(),a,h);
            case CATCH -> MaceRig.caught(a,h);
            default -> MaceRig.follow(t.release,t.since(),h);
        };
    }
    // Local +Y runs along the handle to the head, +Z is the face of the sprite.
    private static org.joml.Quaternionf grip(MaceRig.Pose r){
        return new org.joml.Quaternionf().rotationZ(r.lean()).rotateY(r.plane()).rotateZ((float)Math.PI/4+r.theta());
    }
    // Model +Y runs down the arm to the fist. Square the box to the swing plane.
    private static org.joml.Quaternionf forearm(MaceRig.Pose r){
        var y=new org.joml.Vector3f(r.dx(),r.dy(),r.dz());
        var x=new org.joml.Vector3f(0,0,1).rotateY(r.plane());
        x.sub(new org.joml.Vector3f(y).mul(x.dot(y))).normalize();
        var z=new org.joml.Vector3f(x).cross(y);
        return new org.joml.Quaternionf().setFromNormalized(new org.joml.Matrix3f(x,y,z)).rotateY(r.twist());
    }
    private static float lift(Track t,float a){
        return switch(t.f.phase()){
            case CHARGE -> 84*ease(a/22)-8*(float)Math.sin(Math.PI*ease(a/9));
            case AIM,THROW -> throwLift(sweepTime(t.f,a),drive(t.f,a))+4*shock(t.f,a);
            case DIRECT -> {
                float u=6*a/t.f.flight();
                yield 92-61*ease(u/6)-15*ease(u/2)*(1-ease((u-2)/4));
            }
            case RISE -> 31;
            case HANG,FALL,HIT -> 31;
            case MISS -> MathHelper.lerp(ease(a/3),t.missLift,31f);
            case RETURN -> 31+62*ease((a-3)/9);
            case CATCH -> 93-39*ease(a/3)+23*ease((a-3)/4)-77*ease((a-7)/5);
            default -> 0;
        };
    }
    // renderArm runs the full body pose, then clears only the pitch. Without this
    // the third-person yaw, roll and pivot pull the fist off the handle.
    private static boolean firstArm;
    public static void pose(LivingEntity user,BipedEntityModel<?> model,float anim){
        if(firstArm){
            for(var part:new net.minecraft.client.model.ModelPart[]{model.rightArm,model.leftArm}){
                part.pitch=part.yaw=part.roll=part.pivotZ=0;
                part.pivotX=part==model.rightArm?-5:5;
            }
            return;
        }
        Track t=tracks.get(user.getId());
        if(t==null || !(user instanceof PlayerEntity) || !user.getMainHandStack().isOf(Items.MACE)) return;
        boolean right=user.getMainArm()==Arm.RIGHT;
        var arm=right?model.rightArm:model.leftArm;
        float a=t.age();
        float weight=t.f.phase()==CHARGE?ease(a/6):t.f.phase()==CATCH?1-ease((a-7)/5):1;
        arm.pitch=MathHelper.lerp(weight,arm.pitch,-lift(t,a)*.0174533f);
        float time=sweepTime(t.f,a),back=load(time),push=follow(time);
        float h=right?1:-1;
        float theta=spin(t.f,a),w=swingWeight(t.f,a);
        float power=drive(t.f,a),drag=carry(t.f,a),orbit=w*(.65f+.7f*power);
        float across=orbit*(float)Math.sin(theta),down=orbit*(float)Math.cos(theta);
        arm.pitch+=.083f*down-.088f*w+.23f*drag;
        float yaw=h*(-.13f+.28f*back-.06f*push+.085f*across-.24f*drag);
        float roll=h*(.09f+.19f*back-.07f*push-.13f*across+.05f*down-.18f*drag);
        arm.yaw=MathHelper.lerp(weight,arm.yaw,yaw);
        arm.roll=MathHelper.lerp(weight,arm.roll,roll);
        if(time>0){
            arm.pivotZ=(.78f+.65f*power)*back-.98f*push-1.2f*drag;
            var balance=right?model.leftArm:model.rightArm;
            balance.pitch+=.31f*push-(.43f+.36f*power)*back+.21f*drag;
            balance.roll-=h*(.19f*back+.12f*push);
        }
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
        float a=t.age();
        float weight=(float)(phase==CHARGE?MaceRig.raised(a):phase==CATCH?MaceRig.lowered(a):1);
        boolean left=p.getMainArm()==Arm.LEFT;
        float h=left?-1:1,idle=1-weight;
        var r=rig(t,a,h);
        var mc=MinecraftClient.getInstance();
        m.push();
        m.translate(MathHelper.lerp(weight,h*.56f,r.x()),MathHelper.lerp(weight,-.52f,r.y()),
                MathHelper.lerp(weight,-.72f,r.z()));
        // The forearm, the fist and the handle all pivot on this one point.
        if(weight>.02f && !p.isInvisible() && mc.getEntityRenderDispatcher().getRenderer(p) instanceof PlayerEntityRenderer renderer){
            boolean slim=p.getSkinTextures().model()==net.minecraft.client.util.SkinTextures.Model.SLIM;
            m.push();
            m.translate(0,-.75f*idle*idle*idle,.3f*idle*idle*idle);
            m.multiply(forearm(r));
            m.scale(MaceRig.ARM,MaceRig.ARM*MaceRig.STRETCH,MaceRig.ARM);
            m.translate(h*(slim?.34375f:.375f),-.64f,0);
            firstArm=true;
            try{
                if(left) renderer.renderLeftArm(m,buffers,light,p); else renderer.renderRightArm(m,buffers,light,p);
            }finally{firstArm=false;}
            m.pop();
        }
        if(!t.flying()){
            // Blend the pack's actual idle transform into a wrist-pivoted grip.
            var renderer=mc.getItemRenderer();
            var mode=left?ModelTransformationMode.FIRST_PERSON_LEFT_HAND:ModelTransformationMode.FIRST_PERSON_RIGHT_HAND;
            var pose=renderer.getModel(item,p.getWorld(),p,p.getId()).getTransformation().getTransformation(mode);
            m.translate(h*pose.translation.x*idle,pose.translation.y*idle,pose.translation.z*idle);
            var rotation=new org.joml.Quaternionf().rotationXYZ(
                    pose.rotation.x*.0174533f,h*pose.rotation.y*.0174533f,h*pose.rotation.z*.0174533f);
            m.multiply(rotation.slerp(grip(r),weight));
            float scale=MaceRig.MACE*weight;
            m.scale(pose.scale.x*idle+scale,pose.scale.y*idle+scale,pose.scale.z*idle+scale);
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
            t.align();
            Vec3d worldPoint=t.point();
            Vec3d point=worldPoint.subtract(eye);
            if(t.flying()){
                boolean first=p==mc.player && mc.options.getPerspective().isFirstPerson();
                boolean recall=phase==RETURN,launch=phase==DIRECT;
                float grip=launch?1-ease(age/1.25f):recall?ease((age-9)/3):0;
                float height=switch(phase){
                    case RISE -> ease((age-1)/t.f.riseTicks());
                    case HANG -> 1;
                    case FALL -> 1-ease(age/8);
                    default -> 0;
                };
                float spin=switch(phase){
                    case DIRECT -> 0;
                    case RISE -> 540*ease((age-1)/t.f.riseTicks());
                    case HANG -> 180;
                    case RETURN -> 180+540*ease(age/12);
                    default -> 180;
                };
                float size=launch?.68f+.5f*ease(age/3):1.18f;
                if(phase==MISS) size=MathHelper.lerp(ease(age/3),t.baseSize,size);
                // The sprite's local Z is its face normal. Put it across the
                // throw, then tumble around that normal so the head goes forward.
                float turn=launch?(float)(360*MaceSpin.airborne(t.f.release(),age)):spin;
                var orientation=new org.joml.Quaternionf().rotationY((t.heading+90)*.0174533f)
                        .rotateX(-1.18f*height).rotateZ((45+turn)*.0174533f);
                if((phase==MISS || recall && t.earlyRecall) && t.missRotation!=null)
                    orientation=new org.joml.Quaternionf(t.missRotation).slerp(orientation,ease(age/3));
                float raise=phase==HIT?.31f:recall && t.returningFromHit?.31f*(1-ease(age/4)):
                        phase==FALL?.31f*ease((age-7)):0;
                point=point.add(0,raise,0);
                if(first && grip>0){
                    // Match the held renderer's FOV, pivot and wrist at both boundaries.
                    float ratio=MathHelper.clamp(t.handFov/Math.abs(ctx.projectionMatrix().m11()),.45f,2.5f);
                    float h=p.getMainArm()==Arm.RIGHT?1:-1;
                    // Leave from the release pose, already turning. Arrive in the catch pose.
                    var held=launch?MaceRig.follow(t.release,0,h):MaceRig.caught(0,h);
                    var wrist=launch?new org.joml.Quaternionf().rotationZ(held.lean()).rotateY(held.plane()).rotateZ((45+turn)*.0174533f):grip(held);
                    var offset=new org.joml.Vector3f(.22f,.22f,0).mul(MaceRig.MACE).rotate(wrist)
                            .add(held.x(),held.y(),held.z());
                    offset.x*=ratio;offset.y*=ratio;
                    offset.rotate(ctx.camera().getRotation());
                    point=point.lerp(new Vec3d(offset.x,offset.y,offset.z),grip);
                    orientation.slerp(new org.joml.Quaternionf(ctx.camera().getRotation()).mul(wrist),grip);
                    size=MathHelper.lerp(grip,size,MaceRig.MACE*ratio);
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
            if(phase==DIRECT || phase==RISE || phase==FALL || phase==HANG || phase==RETURN){
                flightTrail(mat,ctx.consumers(),t,worldPoint.subtract(eye),age);
            }
            t.wakes.removeIf(w->t.time()-w.born>=7);
            for(var w:t.wakes) PressureRing.draw(mat,ctx.consumers(),w.at.subtract(eye),w.normal,t.time()-w.born);
            if(phase==HIT && age<10){
                if(t.floor==null) t.floor=new FloorStrike(ctx.world(),p,t.f.point());
                t.floor.draw(mat,ctx.consumers(),eye,age,sprite("fault"),sprite("burst"));
            }
        }
    }

    private static RenderLayer sprite(String name){
        return RenderLayer.getEntityCutoutNoCull(HakiPalette.texture(Dominion.texture(name)));
    }
    private static void frame(MatrixStack.Entry mat,VertexConsumerProvider buffers,RenderLayer layer,
                              Vec3d origin,Vec3d right,Vec3d height,int frame,int color){
        Vec3d a=origin.subtract(right),b=origin.add(right);
        Dominion.tile(mat,buffers.getBuffer(layer),a.add(height),b.add(height),b,a,
                0,(frame+.002f)/8,1,(frame+.998f)/8,color);
    }
    // Both held views use the baked item plane, including the player's handedness.
    public static boolean third(LivingEntity owner,ItemStack stack,ModelTransformationMode mode,
                                boolean left,MatrixStack m,VertexConsumerProvider buffers,int light){
        if(!stack.isOf(Items.MACE) || (mode!=ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                && mode!=ModelTransformationMode.THIRD_PERSON_RIGHT_HAND)
                || left!=(owner.getMainArm()==Arm.LEFT)) return false;
        Track t=tracks.get(owner.getId());
        if(t==null || (t.f.phase()!=AIM && t.f.phase()!=THROW)) return false;
        var renderer=MinecraftClient.getInstance().getItemRenderer();
        var model=renderer.getModel(stack,owner.getWorld(),owner,owner.getId());
        // Rotate in the actual held item's plane around its handle. Submit the
        // mace and its charge once under one transform, for either main arm.
        m.push();
        model.getTransformation().getTransformation(mode).apply(left,m);
        m.translate(-.22,-.22,0);
        m.multiply(RotationAxis.POSITIVE_Z.rotation(spin(t.f,t.age())));
        m.translate(.22,.22,0);
        renderer.renderItem(owner,stack,ModelTransformationMode.NONE,false,m,buffers,
                owner.getWorld(),light,OverlayTexture.DEFAULT_UV,owner.getId());
        charge(m,buffers,t,t.age(),left?-1:1,false);
        m.pop();
        return true;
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
            frame(mat,buffers,sprite("grip"),new Vec3d(0,-.75,sign*.038),
                    new Vec3d(.75,0,0),new Vec3d(0,1.5,0),f,tint);
        }
        boolean full=MaceSpin.burst(stage==AIM,t.f.release(),contact);
        if(full && contact<MaceSpin.FULL+3){
            var out=buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(Coating.FLECK));
            double s=1.0/32, r=(5-2*(int)(contact-MaceSpin.FULL))*s;
            for(int sign=-1;sign<=1;sign+=2){
                Vec3d head=new Vec3d(.23,.23,sign*.043);
                glint(mat,out,head,r,s*.5);
                glint(mat,out,head,s*.5,r);
            }
        }
        if(!full && (stage!=AIM || contact>=7)) return;
        // Invert the wrist transform so the room's bolt stays upright as the
        // wrist kicks back. Anchor the bottom row to the top of the mace.
        var inv=new org.joml.Matrix4f(mat.getPositionMatrix()).invert();
        var vertical=new org.joml.Vector3f(0,1,0);
        var lateral=new org.joml.Vector3f(1,0,0);
        if(!first){
            var mc=MinecraftClient.getInstance();
            var camera=new org.joml.Quaternionf(mc.gameRenderer.getCamera().getRotation()).conjugate();
            // Use the caster's axis in the world so observers see the same flash.
            lateral.rotateY(t.heading*.0174533f);
            lateral.rotate(camera);
            vertical.rotate(camera);
        }
        inv.transformDirection(vertical);
        inv.transformDirection(lateral);
        Vec3d up=new Vec3d(vertical.x,vertical.y,vertical.z);
        Vec3d right=new Vec3d(lateral.x,lateral.y,lateral.z);
        if(full){
            // At ten seconds the twentieth revolution ends with the head up.
            // Undo subsequent spin for the shed branches, keeping the cross on the metal.
            float elapsed=contact-MaceSpin.FULL;
            double theta=spin(t.f,age),c=Math.cos(theta),s=Math.sin(theta);
            Vec3d origin=new Vec3d(.45*(c+s)-.22,.45*(c-s)-.22,0);
            if(elapsed<4){
                frame(mat,buffers,sprite("fork"),origin,right.multiply(first?.38:1.95),
                        up.multiply(first?1.6:8),Math.min(7,(int)(elapsed*2)),0xffffffff);
            }
            // The same ten cutout cells as the Alpha 60 outward knot break.
            double width=first?.53:1.68, height=width*80/128;
            int cell=Math.min(9,(int)(elapsed*10/MaceSpin.BURST));
            Vec3d x=right.multiply(width),y=up.multiply(height);
            Vec3d l=origin.subtract(x),r=origin.add(x);
            Dominion.tile(mat,buffers.getBuffer(sprite("awakening")),
                    l.add(y),r.add(y),r.subtract(y),l.subtract(y),0,(cell+.002f)/10,1,(cell+.998f)/10,0xffffffff);
        } else {
            frame(mat,buffers,sprite("fork"),new Vec3d(.23,.23,.047*hand),
                    right.multiply(first?.44:2.35),up.multiply(first?1.85:10),
                    Math.min(7,(int)(age*8/7)),HakiPalette.lightning<0?(age<4?0xffd3afba:0xff865464):(age<4?0xffffffff:0xff999999));
        }
    }

    private static void glint(MatrixStack.Entry mat,VertexConsumer out,Vec3d p,double x,double y){
        Dominion.tile(mat,out,p.add(-x,y,0),p.add(x,y,0),p.add(x,-y,0),p.add(-x,-y,0),
                0,0,1,1,0xfffff3cc);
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
        frame(mat,buffers,sprite("fault"),base.subtract(up.multiply(.68*size)),right.multiply(4.1*size),
                up.multiply(2.73*size),f,0xffffffff);
        if(age<8) frame(mat,buffers,sprite("burst"),base.subtract(foot.normalize().multiply(.024)).subtract(up.multiply(.1*size)),
                right.multiply(2.65*size),up.multiply(2.65*size),(int)age,HakiPalette.lightning<0?0xffa282a0:0xffdedede);
    }

    private static int blendLight(int world,int hand,float mix){
        // Sky and block light occupy different channels. Never interpolate a packed integer.
        int block=Math.round(MathHelper.lerp(mix,(float)(world&65535),(float)(hand&65535)));
        int sky=Math.round(MathHelper.lerp(mix,(float)(world>>>16),(float)(hand>>>16)));
        return block | sky<<16;
    }
    private static double launchFade(int phase,float age){
        return phase==RETURN?1-ease((age-9)/3):phase==DIRECT?ease(age/1.2f):phase==RISE?ease((age-1)/1.2f):1;
    }
    private static void flightTrail(MatrixStack.Entry mat,VertexConsumerProvider buffers,
                                    Track t,Vec3d origin,float age){
        int phase=t.f.phase(),cell=(int)(t.time()*1.4)%8;
        double yaw=Math.toRadians(t.heading);
        Vec3d side=new Vec3d(Math.cos(yaw),0,-Math.sin(yaw));
        Vec3d forward=new Vec3d(Math.sin(yaw),0,Math.cos(yaw));
        if(phase==HANG){
            var grip=sprite("grip");
            Vec3d up=new Vec3d(0,2.16,0);
            Vec3d base=origin.add(0,-.94,0);
            frame(mat,buffers,grip,base,side.multiply(1.08),up,cell,0xffffffff);
            frame(mat,buffers,grip,base,forward.multiply(1.08),up,(cell+4)%8,0xffffffff);
            return;
        }
        // The eye is only subtracted from the origin. Both wake strips share
        // the true velocity axis and never swivel to follow the viewer.
        Vec3d delta=t.pending.isEmpty()?Vec3d.ZERO:t.pending.getFirst().point().subtract(t.f.point());
        if(delta.lengthSquared()<1e-6 && t.prior!=null && t.prior.phase()==phase)
            delta=t.f.point().subtract(t.prior.point());
        double speed=delta.length();
        if(speed<.001)return;
        Vec3d tail=delta.multiply(-1/speed);
        Vec3d u=side.subtract(tail.multiply(side.dotProduct(tail)));
        if(u.lengthSquared()<.001) u=forward.subtract(tail.multiply(forward.dotProduct(tail)));
        u=u.normalize();
        Vec3d v=tail.crossProduct(u).normalize();
        boolean down=phase==FALL;
        double width=down?1.42:phase==RETURN?.54:.94;
        double length=down?2.45+.37*speed:1.1+.36*speed;
        double fade=launchFade(phase,age);
        if(fade<=.01)return;
        var wake=sprite("wake");
        Vec3d end=tail.multiply(length*fade);
        frame(mat,buffers,wake,origin.add(end),u.multiply(width*fade),end.multiply(-1),cell,0xffffffff);
        Vec3d branch=end.multiply(.78);
        frame(mat,buffers,wake,origin.add(branch),v.multiply(.72*width*fade),branch.multiply(-1),(cell+3)%8,0xffffffff);
    }
}
