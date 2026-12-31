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
    private static boolean held;
    private static int clock,started,choice=-1,kick=-100,selectedAt;
    private static net.minecraft.client.world.ClientWorld scene;
    private static float dim,force;
    private static final RenderLayer INK=RenderLayer.getEntityCutoutNoCull(Identifier.of("haki","textures/entity/fleck.png"));
    private static final class Track {
        Frame f;
        Vec3d previous;
        ItemStack mace;
        int last;
        float heading;
        final List<Wake> wakes=new ArrayList<>();
        Track(Frame frame,ItemStack stack){
            previous=frame.point(); mace=stack.isOf(Items.MACE)?stack.copy():new ItemStack(Items.MACE);
        }
        float age(float dt){return f.tick()+dt;}
        boolean flying(){return f.phase()>=RISE && f.phase()!=CATCH;}
    }
    private record Wake(Vec3d at,int born,int direction){}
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
        if(!busy() && !Ritual.playing(p) && !p.isUsingItem() && mc.options.useKey.isPressed()){
            held=true;started=clock;
            ClientPlayNetworking.send(new Input(BEGIN,-1));
        }
        return true;
    }
    public static int color(Entity e){return e.getWorld().isClient()?outlines.getOrDefault(e.getId(),-1):-1;}
    private static void reset(){
        tracks.clear();outlines.clear();held=false;dim=force=0;choice=-1;
    }
    static void init(){
        ClientPlayConnectionEvents.DISCONNECT.register((h,mc)->reset());
        ClientPlayNetworking.registerGlobalReceiver(Frame.ID,(f,ctx)->ctx.client().execute(()->receive(ctx.client(),f)));
        ClientTickEvents.END_CLIENT_TICK.register(SkyView::tick);
        WorldRenderEvents.AFTER_ENTITIES.register(SkyView::draw);
        WorldRenderEvents.END.register(ctx->{
            if(dim>.001f) InkFrame.shade(dim);
            Track t=local();
            if(t==null || !Ritual.flash) return;
            int phase=t.f.phase(),age=t.f.tick();
            if((phase==RISE && age<5) || (phase==HIT && age<5))
                InkFrame.render(-1-(age+ctx.tickCounter().getTickDelta(false))/5f);
        });
    }
    private static void receive(MinecraftClient mc,Frame f){
        if(mc.world==null || mc.player==null) return;
        if(scene!=mc.world){reset();scene=mc.world;}
        if(f.phase()==OFF){
            tracks.remove(f.owner());
            if(f.owner()==mc.player.getId()) held=false;
            return;
        }
        var source=mc.world.getEntityById(f.owner());
        if(!(source instanceof PlayerEntity user)) return;
        Track t=tracks.computeIfAbsent(f.owner(),id->new Track(f,user.getMainHandStack()));
        if(t.f==null || f.phase()<=THROW) t.heading=-user.getYaw();
        if(t.f!=null) t.previous=t.f.point();
        t.f=f;t.last=clock;
        if((f.phase()==RISE && f.tick()==0) || f.phase()==FALL && (f.tick()==3 || f.tick()==5 || f.tick()==7))
            t.wakes.add(new Wake(f.point(),clock,f.phase()==RISE?1:-1));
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
        var target=aiming?pick(p):null;
        int next=target==null?-1:target.getId();
        if(held){
            boolean cancel=mc.currentScreen!=null || !mc.isWindowFocused() || !p.getMainHandStack().isOf(Items.MACE)
                    || (t==null && clock-started>35);
            if(cancel || !mc.options.useKey.isPressed()){
                if(ClientPlayNetworking.canSend(Input.ID))
                    ClientPlayNetworking.send(new Input(!cancel && next>=0?FIRE:CANCEL,next));
                held=false;aiming=false;
            } else if((clock-started)%12==0) ClientPlayNetworking.send(new Input(KEEP,-1));
        }
        dim=MathHelper.clamp(dim+(aiming?.095f:-.16f),0,1);
        outlines.clear();
        if(aiming){
            for(var e:mc.world.getEntitiesByClass(LivingEntity.class,p.getBoundingBox().expand(RANGE),
                    e->valid(p,e) && p.squaredDistanceTo(e)<=RANGE*RANGE)){
                if(e.getId()!=next && !p.canSee(e)) continue;
                int rgb=0x746665;
                if(e.getId()==next){
                    if(next!=choice) selectedAt=clock;
                    float focus=ease((clock-selectedAt+1)/4f);
                    int red=(int)(116+focus*(69+18*Math.sin(clock*.52)));
                    rgb=(red<<16)|((int)(102-95*focus)<<8)|(int)(101-71*focus);
                }
                outlines.put(e.getId(),rgb);
            }
        }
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
            case AIM -> 84+4*(1-ease(a/5));
            case THROW -> 84-29*ease(a/3)+113*ease((a-3)/3);
            case RISE -> 168-137*ease((a-1)/10);
            case HANG,FALL,HIT,MISS -> 31;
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
        float a=t.age(MathHelper.clamp(anim-user.age,0,1));
        float weight=t.f.phase()==CHARGE?ease(a/6):t.f.phase()==CATCH?1-ease((a-7)/5):1;
        arm.pitch=MathHelper.lerp(weight,arm.pitch,-lift(t,a)*.0174533f);
        arm.yaw=(right?-.13f:.13f)*weight;
        arm.roll=(right?.09f:-.09f)*weight;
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
        float a=t.age(dt),angle=lift(t,a);
        float weight=phase==CHARGE?ease(a/17):phase==CATCH?1-ease((a-6)/6):1;
        boolean left=p.getMainArm()==Arm.LEFT;
        float h=left?-1:1;
        float bend=(float)Math.toRadians(angle);
        float pull=phase==THROW?ease(a/3)*(1-ease((a-3)/3)):0;
        float recoil=phase==CATCH?ease(a/3)*(1-ease((a-3)/5)):0;
        float x=h*(.56f-weight*.18f+.09f*pull);
        float y=-.52f+weight*(.29f-.43f*(float)Math.cos(bend))-.08f*recoil;
        if(phase==AIM && a<5) y-=.052f*(1-ease(a/5));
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
            float age=t.age(dt);
            int phase=t.f.phase();
            Vec3d point=t.previous.lerp(t.f.point(),dt).subtract(eye);

            if(t.flying()){
                m.push();
                float raised=switch(phase){
                    case HIT -> .31f;
                    case RETURN -> .31f*(1-ease(age/4));
                    default -> 0;
                };
                m.translate(point.x,point.y+raised,point.z);
                float spin=switch(phase){
                    case RISE -> 360*ease(age/11);
                    case HANG -> 180*ease((age-14)/6);
                    case RETURN -> 180+540*ease(age/12);
                    default -> 180;
                };
                // Keep the flight orientation independent of where the caster looks after release.
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t.heading+28));
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(45+spin));
                float size=phase==RETURN?1.18f-.5f*ease((age-8)/4):
                        phase==RISE?.68f+.5f*ease(age/3):1.18f;
                m.scale(size,size,size);
                mc.getItemRenderer().renderItem(p,t.mace,ModelTransformationMode.NONE,false,m,ctx.consumers(),
                        ctx.world(),LightmapTextureManager.MAX_LIGHT_COORDINATE,OverlayTexture.DEFAULT_UV,p.getId());
                m.pop();
            }
            var out=ctx.consumers().getBuffer(INK);
            var mat=m.peek();

            if(phase==RISE && age<4){
                for(int i=0;i<3;i++){
                    double q=i*Math.PI*2/3;
                    fork(mat,out,point,point.add(1.25*Math.cos(q),-2.8,1.25*Math.sin(q)),
                            i+clock/2,.051*(1-age/4));
                }
            }
            if(phase==RISE || phase==FALL || phase==RETURN || phase==HANG){
                Vec3d velocity=t.f.point().subtract(t.previous);
                int density=phase==FALL?5:phase==RISE?3:2;
                for(int i=0;i<density;i++){
                    double q=2*Math.PI*i/density+clock*.17;
                    Vec3d tail=point.subtract(velocity.multiply(.35+.14*i))
                            .add(Math.cos(q)*.44,(phase==HANG?.37:0),Math.sin(q)*.44);
                    fork(mat,out,point,tail,clock/2+i,phase==FALL?.061:.028);
                }
                if(phase==FALL || phase==RISE){
                    for(int i=0;i<9;i++){
                        double q=i*2.4,d=.22+((clock+i*7)%9)*.068;
                        Vec3d tip=point.add(d*Math.cos(q),0,d*Math.sin(q));
                        Vec3d end=tip.subtract(velocity.multiply(.21+.052*i));
                        Vec3d w=new Vec3d(-.035*Math.sin(q),0,.035*Math.cos(q));
                        Dominion.quad(mat,out,tip.add(w),tip.subtract(w),end,end,i%3==1?0xff820e20:0xff22131b);
                    }
                }
            }
            t.wakes.removeIf(w->clock-w.born>7);
            for(var w:t.wakes) wave(mat,out,w.at.subtract(eye),clock-w.born+dt,w.direction);
            if(phase==HIT && age<10) impact(mat,ctx.consumers(),t.f.point().subtract(eye),age,true);
        }
    }

    private static final RenderLayer GRIP=sprite("grip"), FAULT=sprite("fault"),
            STRIKE=sprite("fork"), BURST=sprite("burst");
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
        charge(m,buffers,t,t.f.tick(),left?-1:1,false);
        m.pop();
    }
    private static void charge(MatrixStack m,VertexConsumerProvider buffers,Track t,float age,double hand,boolean first){
        int stage=t.f.phase();
        if(stage!=AIM && stage!=THROW && !(stage==CHARGE && age>=15)) return;
        var mat=m.peek();
        int f=((stage==CHARGE?t.f.tick():stage==THROW?t.f.tick()+3:t.f.tick())/2)%8;
        // 32 sprite pixels per model unit. Leave the weapon face exposed.
        int tint=stage==CHARGE?0xff81636c:0xffffffff;
        for(int sign=-1;sign<=1;sign+=2){
            frame(mat,buffers,GRIP,new Vec3d(0,-.75,sign*.038),
                    new Vec3d(.75,0,0),new Vec3d(0,1.5,0),f,tint);
        }
        if(stage!=AIM || age>=7) return;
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

    // A single camera-facing plane per layer avoids crossed panels and cone geometry.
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

    private static void fork(MatrixStack.Entry m,VertexConsumer out,Vec3d a,Vec3d b,int seed,double width){
        double amp=Math.min(.48,b.distanceTo(a)*.23);
        Vec3d last=a;
        for(int i=1;i<=8;i++){
            Vec3d next=i==8?b:a.lerp(b,i/8.).add(amp*Math.sin(seed+4*i),
                    amp*.6*Math.cos(seed+2*i),amp*.63*Math.sin(seed-2*i));
            Vec3d normal=next.subtract(last).crossProduct(last.add(next)).normalize().multiply(width*(1-i*.055));
            Vec3d core=normal.multiply(.64);
            Dominion.quad(m,out,last.subtract(normal),next.subtract(normal),next.subtract(core),last.subtract(core),0xffa30c26);
            Dominion.quad(m,out,last.subtract(core),next.subtract(core),next.add(core),last.add(core),0xff08040a);
            Dominion.quad(m,out,last.add(core),next.add(core),next.add(normal),last.add(normal),0xff71091c);
            last=next;
        }
    }
    // Broken conical pressure fronts. Their trailing vanes point against travel.
    private static void wave(MatrixStack.Entry m,VertexConsumer out,Vec3d at,float age,int dir){
        double t=age/7;
        if(t>=1) return;
        double radius=.12+(dir<0?3.3:2.3)*(1-(1-t)*(1-t));
        for(int i=0;i<32;i++){
            if((i*13)%17<4) continue;
            double a=i*Math.PI/16,b=a+.204,k=.91+.09*Math.cos(i*7);
            Vec3d u=new Vec3d(Math.cos(a),0,Math.sin(a)),v=new Vec3d(Math.cos(b),0,Math.sin(b));
            double r=radius*k, inner=r*(.78+.22*t),dy=-dir*r*.47;
            Vec3d front=at.add(0,dy,0),back=front.add(0,(dir*.42)*(1-t),0);
            int ink=i%3==0?0xffb2a5ae:0xffeee5db;
            Dominion.quad(m,out,front.add(u.multiply(r)),front.add(v.multiply(r)),back.add(v.multiply(inner)),back.add(u.multiply(inner)),ink);
            if(i%4==0){
                Vec3d tail=front.add(u.multiply(r*1.13)).add(0,(-dir*1.6)*(1-t),0);
                Dominion.quad(m,out,front.add(u.multiply(r)),front.add(v.multiply(r)),tail,tail,ink);
            }
        }
    }
}
