package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.*;
import net.minecraft.particle.DustColorTransitionParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import org.joml.Vector3f;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import static io.github.dr4zzzz.haki.KnotPull.*;
import static io.github.dr4zzzz.haki.Ritual.ease;

public final class KnotView {
    private static final Identifier ROPE=Identifier.of("haki","textures/entity/cinch.png");
    private static final Identifier CORD=Identifier.of("haki","textures/entity/cord.png");
    private static final float WORLD_SCALE=.84f;
    private static final Map<Integer,Pull> active=new HashMap<>();
    private static class Pull {
        int age,wait;
        boolean confirmed;
        float time(float dt){
            // Hold the tension without replaying the last tick if FINISH arrives late.
            return age==CLOSE-1 && wait>0 ? CLOSE-.001f : age+dt;
        }
    }
    static void init(){
        ClientPlayConnectionEvents.DISCONNECT.register((h,mc)->active.clear());
        ClientPlayNetworking.registerGlobalReceiver(Cue.ID,(cue,ctx)->ctx.client().execute(()->{
            if(cue.event()==START)active.put(cue.actor(),new Pull());
            else if(cue.event()==CANCEL)active.remove(cue.actor());
            else {
                Pull a=active.get(cue.actor());
                if(a!=null)a.confirmed=true;
            }
        }));
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(mc.world==null){active.clear();return;}
            if(mc.isPaused())return;
            active.entrySet().removeIf(entry->{
                var actor=mc.world.getEntityById(entry.getKey());
                var a=entry.getValue();
                if(actor==null || !actor.isAlive() || actor.isSpectator())return true;
                if(a.age==CLOSE-1 && !a.confirmed)return ++a.wait>100;
                ++a.age;
                if(actor instanceof PlayerEntity p && (actor==mc.player || !actor.isInvisible()))
                    effects(mc,p,a.age);
                if(actor==mc.player && a.age==CLOSE)HakiHud.awaken(mc);
                return a.age>=CLOSE+10;
            });
        });
        WorldRenderEvents.AFTER_ENTITIES.register(ctx->{
            if(active.isEmpty() || ctx.matrixStack()==null || ctx.consumers()==null)return;
            var mc=MinecraftClient.getInstance();
            float dt=ctx.tickCounter().getTickDelta(false);
            for(var entry:active.entrySet()){
                if(!(ctx.world().getEntityById(entry.getKey()) instanceof PlayerEntity p)
                    || (p==mc.player && mc.options.getPerspective().isFirstPerson()) || p.isInvisible())continue;
                float t=entry.getValue().time(dt);
                float yaw=MathHelper.lerpAngleDegrees(dt,p.prevBodyYaw,p.bodyYaw);
                var pos=p.getLerpedPos(dt).subtract(ctx.camera().getPos());
                var m=ctx.matrixStack();
                m.push();
                m.translate(pos.x,pos.y+handHeight(p,t),pos.z);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180-yaw));
                m.translate(0,0,-depth(t));
                rope(m,ctx.consumers(),t,WORLD_SCALE,false);
                m.pop();
            }
        });
    }
    public static boolean playing(Entity p){return p!=null && active.containsKey(p.getId());}
    static boolean closing(Entity p){return playing(p) && active.get(p.getId()).age<CLOSE;}
    // The grip and the centre have separate tracks. Both sides take up slack,
    // brace briefly, then pull hard through the last five ticks.
    private static float pull(float t){
        return .40f*ease((t-9)/7)+.07f*ease((t-16)/3)+.53f*ease((t-19)/5);
    }
    private static float reach(float t){return ease(t/7)*(1-ease((t-CLOSE-3)/7));}
    private static float recoil(float t){
        return ease((t-CLOSE)/1.8f)*(1-ease((t-CLOSE-2)/6));
    }
    private static float grip(float t){return .322f+.39f*pull(t)+.09f*recoil(t);}
    private static float core(float t){return .322f-.17f*pull(t);}
    private static float armYaw(float t){
        return (float)Math.asin((WORLD_SCALE*grip(t)-.375f)/.625f);
    }
    private static float depth(float t){
        return .625f*MathHelper.cos(armYaw(t))-.0625f*MathHelper.sin(armYaw(t));
    }
    private static float handHeight(PlayerEntity p,float t){
        return (p.isInSneakingPose()?.97f:1.20f)-.44f*(1-reach(t))+.045f*pull(t);
    }

    // Anchor the crossing on the rope axis as the loops shrink. Odd-width
    // frames start half a texel left of centre in the original sheet.
    private static final int[] WIDTH={16,15,14,13,11,10};
    private static final float[] AXIS={8.5f,9.5f,9.5f,9,9.5f,9.5f};
    private static void rope(MatrixStack m,VertexConsumerProvider out,float t,float scale,boolean first){
        float after=t-CLOSE;
        float center=scale*core(t),hand=scale*grip(t);
        if(after<3){
            int frame=t<12?0:t<15?1:t<18?2:t<21.5f?3:t<CLOSE?4:5;
            float pixel=2*center/WIDTH[frame];
            float inner=Math.max(0,center-pixel*.95f);
            if(t>9){
                // Reveal more braid at a fixed pixel pitch. The weave stays
                // pinned to each hand, even as the centre gets smaller.
                inner=MathHelper.lerp(ease((after-1)/2),inner,hand);
                float pitch=.029f*scale;
                var cord=out.getBuffer(RenderLayer.getEntityCutoutNoCull(CORD));
                for(int h:new int[]{-1,1}){
                    for(float start=hand;start>inner;start-=16*pitch){
                        float width=Math.min(start-inner,16*pitch);
                        rect(m,cord,h*start,h*(start-width),0,2*pitch,-.006f,
                                width/(16*pitch),0,1);
                    }
                }
            }
            if(after>=1 && inner<hand){
                // A short hot edge races from the knot to the fists as the braid disappears.
                var edge=out.getBuffer(fx("tension"));
                for(int h:new int[]{-1,1})
                    rect(m,edge,h*(inner-.12f*scale),h*(inner+.12f*scale),0,
                            .115f*scale,.012f,1,4,8);
            }
            if(after<1.35f){
                float r=pixel*8, x=(WIDTH[frame]%2)*pixel*.5f;
                rect(m,out.getBuffer(RenderLayer.getEntityCutoutNoCull(ROPE)),x-r,x+r,
                    (AXIS[frame]-8)*pixel,r,0,1,frame,6);
            }
            if(t>=15 && after<0){
                var sparks=out.getBuffer(fx("tension"));
                int n=(int)((t-15)*8/9);
                for(int h:new int[]{-1,1})
                    rect(m,sparks,h*hand,h*center*.35f,0,.13f*scale,.009f,1,n,8);
            }
        }
        if(after>=0 && after<10){
            // Start behind the last closed frame, then break through the rope.
            float r=(first?1.04f:1.74f)*(.87f+.13f*ease(after/4));
            rect(m,out.getBuffer(fx("awakening")),-r,r,0,r*.625f,after<1?-.02f:.024f,
                    1,(int)after,10);
        }
    }
    private static RenderLayer fx(String name){
        return RenderLayer.getEntityCutoutNoCull(HakiPalette.texture(Dominion.texture(name)));
    }
    private static void rect(MatrixStack m,VertexConsumer out,float left,float right,float y,float halfHeight,
                             float z,float u,int frame,int rows){
        Dominion.tile(m.peek(),out,new Vec3d(left,y+halfHeight,z),new Vec3d(right,y+halfHeight,z),
                new Vec3d(right,y-halfHeight,z),new Vec3d(left,y-halfHeight,z),
                0,(frame+.002f)/rows,u,(frame+.998f)/rows,0xffffffff);
    }

    public static boolean hands(net.minecraft.client.network.AbstractClientPlayerEntity p,Hand hand,float dt,
                                MatrixStack m,VertexConsumerProvider out,int light){
        Pull a=active.get(p.getId());
        if(a==null)return false;
        if(hand!=Hand.MAIN_HAND)return true;
        float t=a.time(dt),r=reach(t),tight=pull(t),kick=recoil(t);
        float y=-.12f-.67f*(1-ease(t/7))-.035f*ease((t-9)/6)+.075f*tight;
        m.push();
        // Keep the full span in frame on tall and narrow windows too.
        var projection=com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix();
        m.translate(0,y,-Math.max(.97f,.96f*Math.abs(projection.m00())));
        rope(m,out,t,1,true);
        var dispatcher=MinecraftClient.getInstance().getEntityRenderDispatcher();
        if(!p.isInvisible() && dispatcher.getRenderer(p) instanceof PlayerEntityRenderer renderer){
            for(int h:new int[]{-1,1}){
                m.push();
                m.translate(h*grip(t),-.018-.74*(1-r)-.045*kick,.044+.055*kick);
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(h*(34-22*tight-8*kick)));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-48-9*tight+12*kick));
                m.scale(.87f,.87f,.87f);
                m.translate(h*.375,-.68,0);
                if(h>0)renderer.renderRightArm(m,out,light,p);
                else renderer.renderLeftArm(m,out,light,p);
                m.pop();
            }
        }
        m.pop();
        return true;
    }
    public static void pose(LivingEntity p,BipedEntityModel<?> model,float anim){
        Pull a=active.get(p.getId());
        if(a==null || (p==MinecraftClient.getInstance().player && MinecraftClient.getInstance().options.getPerspective().isFirstPerson()))return;
        float t=a.time(MathHelper.clamp(anim-p.age,0,1)),r=reach(t);
        for(int h:new int[]{-1,1}){
            var arm=h>0?model.rightArm:model.leftArm;
            arm.pitch=MathHelper.lerp(r,arm.pitch,-1.28f-.07f*pull(t));
            arm.yaw=MathHelper.lerp(r,arm.yaw,h*armYaw(t));
            arm.roll=MathHelper.lerp(r,arm.roll,0);
        }
    }

    public static float shake(Entity focus,float dt){
        if(focus==null || focus!=MinecraftClient.getInstance().player)return 0;
        Pull a=active.get(focus.getId());
        if(a==null)return 0;
        float u=a.time(dt)-CLOSE;
        if(u<0 || u>=5)return 0;
        return -.94f*MathHelper.sin(u*2.5f)*(1-ease(u/5));
    }

    private static void effects(MinecraftClient mc,PlayerEntity p,int age){
        if(age<10 || age>CLOSE)return;
        boolean first=p==mc.player && mc.options.getPerspective().isFirstPerson();
        Vec3d forward=first?p.getRotationVec(1):Vec3d.fromPolar(0,p.bodyYaw);
        Vec3d right=Vec3d.fromPolar(0,(first?p.getYaw():p.bodyYaw)+90);
        Vec3d up=right.crossProduct(forward).normalize();
        Vec3d centre=first?p.getEyePos().add(forward.multiply(1.33)).add(up.multiply(-.115))
                :p.getPos().add(0,handHeight(p,age),0).add(forward.multiply(depth(age)));
        var world=mc.world;
        int color=HakiPalette.accent(0xffb30e31);
        var ash=new DustColorTransitionParticleEffect(
            new Vector3f((color>>16&255)/255f,(color>>8&255)/255f,(color&255)/255f),
            new Vector3f(.055f,.019f,.049f),.62f);
        if(age<CLOSE){
            // Sparks travel down each strand and disappear into the knot.
            float u=((age-10)%7)/6f;
            double x=MathHelper.lerp(u,grip(age),core(age)*.45f)*(first?1.38:WORLD_SCALE);
            for(int h:new int[]{-1,1}){
                Vec3d pos=centre.add(right.multiply(h*x)).add(up.multiply(.05*h*Math.sin(u*Math.PI*2)));
                Vec3d v=right.multiply(-h*.035);
                world.addParticle(ash,pos.x,pos.y,pos.z,v.x,v.y,v.z);
            }
        }else if(age==CLOSE){
            world.playSound(p.getX(),p.getY(),p.getZ(),Skyfall.crush,SoundCategory.PLAYERS,.78f,.93f,false);
            // Carry the burst off the rope plane, including for side-on observers.
            for(int i=0;i<24;i++){
                double a=i*2.39996;
                Vec3d v=right.multiply(1.38*Math.cos(a)).add(up.multiply(Math.sin(a)))
                        .add(forward.multiply(.34*((i%5)-2)));
                Vec3d pos=centre.add(v.multiply(.11));
                Vec3d vel=v.multiply(.045+.022*(i%3));
                world.addParticle(i%6==0?ParticleTypes.END_ROD:ash,
                        pos.x,pos.y,pos.z,vel.x,vel.y,vel.z);
            }
        }
    }
}
