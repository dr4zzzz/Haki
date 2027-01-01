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
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import static io.github.dr4zzzz.haki.KnotPull.*;
import static io.github.dr4zzzz.haki.Ritual.ease;

public final class KnotView {
    private static final Identifier ROPE=Identifier.of("haki","textures/entity/cinch.png");
    private static final Map<Integer,Pull> active=new HashMap<>();
    private static class Pull {
        int age,wait;
        boolean confirmed;
        float time(float dt){return Math.min(confirmed?CLOSE+10:CLOSE-.01f,age+dt);}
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
                if(actor==mc.player)HakiHud.pullTick(mc,a.age);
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
                m.translate(pos.x,pos.y+(p.isInSneakingPose()?.99:1.27),pos.z);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180-yaw));
                m.translate(0,0,-.61);
                rope(m,ctx.consumers(),t,.80f);
                m.pop();
            }
        });
    }
    public static boolean playing(Entity p){return p!=null && active.containsKey(p.getId());}
    static boolean closing(Entity p){return playing(p) && active.get(p.getId()).age<CLOSE;}
    private static float pull(float t){return .18f*ease((t-9)/8)+.82f*ease((t-17)/7);}
    private static float reach(float t){return ease(t/9)*(1-ease((t-CLOSE-3)/7));}

    // Endpoints of the visible rope in each 16-pixel cell, measured from the centre.
    private static final float[] WIDTH={16,15,14,13,11,10};
    private static void rope(MatrixStack m,VertexConsumerProvider out,float t,float scale){
        float after=t-CLOSE;
        if(after>=8)return;
        int frame=after>=0?5:Math.min(4,(int)(pull(t)*5.3f));
        float half=scale*(.34f-.13f*pull(t))*(1-ease((after-1)/3));
        if(half>0){
            float size=half*16/WIDTH[frame],shift=WIDTH[frame]%2==1?size/16:0;
            tile(m,out,RenderLayer.getEntityCutoutNoCull(ROPE),size,shift,frame,6);
        }
        if(after>=0){
            var burst=RenderLayer.getEntityCutoutNoCull(HakiPalette.texture(Dominion.texture("burst")));
            m.push();
            m.translate(0,0,.045);
            tile(m,out,burst,scale*(.32f+.46f*ease(after/4)),0,(int)after,8);
            m.pop();
        }
    }
    private static void tile(MatrixStack m,VertexConsumerProvider out,RenderLayer layer,
                             float r,float x,int frame,int count){
        Dominion.tile(m.peek(),out.getBuffer(layer),new Vec3d(x-r,r,0),new Vec3d(x+r,r,0),
            new Vec3d(x+r,-r,0),new Vec3d(x-r,-r,0),0,(frame+.002f)/count,1,(frame+.998f)/count,0xffffffff);
    }

    public static boolean hands(PlayerEntity p,Hand hand,float dt,MatrixStack m,VertexConsumerProvider out,int light){
        Pull a=active.get(p.getId());
        if(a==null)return false;
        if(hand!=Hand.MAIN_HAND)return true;
        float t=a.time(dt),r=reach(t),tight=pull(t);
        float kick=ease((t-CLOSE)/2)*(1-ease((t-CLOSE-2)/6));
        float y=-.09f-.64f*(1-ease(t/7))-.035f*ease((t-9)/6)+.055f*tight;
        m.push();
        m.translate(0,y,-.94+.055*tight);
        rope(m,out,t,1);
        var dispatcher=MinecraftClient.getInstance().getEntityRenderDispatcher();
        if(!p.isInvisible() && dispatcher.getRenderer(p) instanceof PlayerEntityRenderer renderer
                && p instanceof net.minecraft.client.network.AbstractClientPlayerEntity skin){
            for(int h:new int[]{-1,1}){
                m.push();
                m.translate(h*(.36-.13*tight+.33*(1-r)+.09*kick),-.036-.63*(1-r)-.045*kick,.012+.1*kick);
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(h*(35+10*tight)));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-47-8*tight));
                m.scale(.87f,.87f,.87f);
                m.translate(h*.375,-.68,0);
                if(h>0)renderer.renderRightArm(m,out,light,skin);
                else renderer.renderLeftArm(m,out,light,skin);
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
            arm.pitch=MathHelper.lerp(r,arm.pitch,-1.28f);
            arm.yaw=MathHelper.lerp(r,arm.yaw,-h*(.055f+.19f*pull(t)));
            arm.roll=MathHelper.lerp(r,arm.roll,0);
        }
    }
}
