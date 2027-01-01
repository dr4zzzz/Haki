package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.block.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.*;
import net.minecraft.particle.*;
import net.minecraft.sound.*;
import net.minecraft.util.*;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;

/** Plays the punch on the Iron Squire. PunchPose holds every number; this class puts it in the world. */
public final class PunchScene {
    private static final Map<Integer,PunchScene> playing=new HashMap<>();
    private static final Set<BipedEntityModel<?>> posed=Collections.newSetFromMap(new WeakHashMap<>());
    private static int clock;

    final int user, squire, start;
    final float yaw, squireYaw;
    final boolean printed, mirror;
    final Vec3d feet, base, forward, right;
    final double distance;
    /** Small differences between two plays of the same scene. */
    final double orbit, far, helm;
    final int peel;
    final float pitch;
    private final float viewYaw, viewPitch;

    private PunchScene(AbstractClientPlayerEntity p,Squire s,float yaw,int seed) {
        user=p.getId();
        squire=s.getId();
        start=clock;
        this.yaw=yaw;
        squireYaw=s.getYaw();
        printed=s.printed();
        mirror=p.getMainArm()==Arm.LEFT;
        feet=p.getPos();
        base=s.getPos();
        forward=Vec3d.fromPolar(0,yaw);
        right=Vec3d.fromPolar(0,yaw+90).multiply(mirror ? -1 : 1);
        distance=base.subtract(feet).horizontalLength()*16;
        viewYaw=p.getYaw();
        viewPitch=p.getPitch();
        var random=new Random(seed);
        orbit=random.nextDouble()*16-8;
        far=.95+random.nextDouble()*.12;
        helm=.8+random.nextDouble()*.5;
        peel=random.nextInt(32);
        pitch=.94f+random.nextFloat()*.10f;
    }

    static void init() {
        EntityRendererRegistry.register(Squire.TYPE,SquireRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(Trial.Scene.ID,(scene,ctx) -> ctx.client().execute(() -> {
            var world=ctx.client().world;
            if (world==null) return;
            if (scene.squire()<0) { playing.remove(scene.player()); return; }
            if (world.getEntityById(scene.player()) instanceof AbstractClientPlayerEntity p
                    && world.getEntityById(scene.squire()) instanceof Squire s) {
                playing.put(p.getId(),new PunchScene(p,s,scene.yaw(),scene.seed()));
                face(p,scene.yaw(),p==ctx.client().player);
            }
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> playing.clear());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.world==null) { playing.clear(); return; }
            if (mc.isPaused()) return;
            clock++;
            playing.values().removeIf(s -> s.tick(mc));
        });
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
            for (var s : playing.values()) s.draw(ctx);
        });
        WorldRenderEvents.END.register(ctx -> {
            var s=local();
            if (s==null) return;
            float dim=s.dim(s.time(ctx.tickCounter().getTickDelta(false)));
            if (dim>0) InkFrame.shade(dim);
        });
        QuarterPopup.init();
    }

    private static PunchScene local() {
        var p=MinecraftClient.getInstance().player;
        return p==null ? null : playing.get(p.getId());
    }
    public static boolean playing(Entity e) { return e!=null && playing.containsKey(e.getId()); }
    /** True while only the scene should be on screen. */
    public static boolean cinema() {
        var s=local();
        return s!=null && clock-s.start>=1 && clock-s.start<PunchPose.BACK;
    }
    static PunchScene of(Squire s) {
        for (var scene : playing.values()) if (scene.squire==s.getId()) return scene;
        return null;
    }
    double time(float delta) { return clock-start+delta; }
    private static float delta() { return MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false); }

    private static void face(AbstractClientPlayerEntity p,float yaw,boolean own) {
        p.bodyYaw=p.prevBodyYaw=p.headYaw=p.prevHeadYaw=yaw;
        if (!own) return;
        // Look at the chest plate, so the view is already on it when first person returns.
        yaw=p.getYaw()+MathHelper.wrapDegrees(yaw-p.getYaw());
        p.setYaw(yaw);
        p.prevYaw=yaw;
    }

    // ---- once a tick

    private boolean tick(MinecraftClient mc) {
        int t=clock-start;
        if (!(mc.world.getEntityById(user) instanceof AbstractClientPlayerEntity p)
                || !(mc.world.getEntityById(squire) instanceof Squire)) return true;
        if (t>=PunchPose.END) {
            Coating.again(p); // Armament may still be on, as with the Training Knot.
            return true;
        }
        face(p,yaw,p==mc.player);
        if (p==mc.player) {
            Vec3d to=base.add(0,1.1,0).subtract(p.getEyePos());
            float look=(float)-Math.toDegrees(Math.atan2(to.y,to.horizontalLength()));
            p.setPitch(look);
            p.prevPitch=look;
        }
        var floor=mc.world.getBlockState(BlockPos.ofFloored(base.add(0,-.2,0)));
        if (t==PunchPose.WIND) sound(mc,Trial.WIND,.95f,pitch);
        if (t==PunchPose.HIT) sound(mc,Trial.TOUCH,.9f,pitch);
        if (t==PunchPose.BOOM) sound(mc,Trial.HIT,1.7f,pitch);
        if (t==PunchPose.BOOM+9) sound(mc,SoundEvents.BLOCK_LADDER_STEP,.55f,.55f);
        if (t>=PunchPose.WIND && t<PunchPose.HOLD && !floor.isAir()) {
            // Loose ground starts to lift around the feet.
            double u=PunchPose.ease((t-PunchPose.WIND)/15.0);
            for (int i=0;i<3;i++) {
                Vec3d at=place(rand(-18,18),.6,rand(-6,44));
                fleck(mc,new BlockStateParticleEffect(ParticleTypes.BLOCK,floor),at,new Vec3d(0,.03+.10*u*rand(.3,1),0),14);
            }
        }
        int b=t-PunchPose.BOOM;
        if (b>=0 && b<9) {
            // Straw from the back, then dust pushed along the floor with the rings.
            var hay=new BlockStateParticleEffect(ParticleTypes.BLOCK,Blocks.HAY_BLOCK.getDefaultState());
            if (b<4) for (int i=0;i<12;i++)
                fleck(mc,hay,place(rand(-4,4),rand(11,24),-4),forward.multiply(rand(.10,.52)).add(spread(.10)),28);
            if (!floor.isAir()) for (int i=0;i<11;i++) {
                double d=6+b*7+rand(0,8);
                fleck(mc,new BlockStateParticleEffect(ParticleTypes.BLOCK,floor),place(rand(-7,7)*(1+d/40),1,-d),
                        forward.multiply(rand(.10,.32)).add(right.multiply(rand(-.10,.10))).add(0,rand(.03,.16),0),18);
            }
        }
        return false;
    }
    private void sound(MinecraftClient mc,SoundEvent event,float volume,float pitch) {
        mc.world.playSound(base.x,base.y+1.1,base.z,event,SoundCategory.PLAYERS,volume,pitch,false);
    }
    private static double rand(double a,double b) { return a+Math.random()*(b-a); }
    private static Vec3d spread(double s) { return new Vec3d(rand(-s,s),rand(-s*.4,s),rand(-s,s)); }
    private static void fleck(MinecraftClient mc,ParticleEffect kind,Vec3d at,Vec3d speed,int age) {
        var p=mc.particleManager.addParticle(kind,at.x,at.y,at.z,0,0,0);
        if (p==null) return;
        p.setVelocity(speed.x,speed.y,speed.z);
        p.setMaxAge((int)(age*rand(.6,1)));
    }

    // ---- where things are

    /** Local units (see PunchPose) to the world. */
    private Vec3d place(double x,double y,double z) {
        return base.add(right.multiply(x/16)).add(0,y/16,0).subtract(forward.multiply(z/16));
    }
    private Vec3d place(double[] v) { return place(v[0],v[1],v[2]); }

    /** Distance between the real player and where the scene draws them. */
    public static Vec3d shift(AbstractClientPlayerEntity p,float delta) {
        var s=playing.get(p.getId());
        if (s==null) return Vec3d.ZERO;
        double t=s.time(delta);
        var pose=PunchPose.at(t,s.distance);
        Vec3d at=s.place(pose.x(),-pose.drop(),pose.z());
        // A step up or down between the two is crossed during the wind-up and the walk back.
        double level=PunchPose.ease((t-PunchPose.WIND)/12)*(1-PunchPose.ease((t-PunchPose.SETTLE)/9));
        return at.add(0,(s.feet.y-s.base.y)*(1-level),0).subtract(p.getLerpedPos(delta));
    }
    /** The camera starts and ends inside the player's own head. */
    public static boolean hidden(AbstractClientPlayerEntity p,float delta) {
        var mc=MinecraftClient.getInstance();
        var s=playing.get(p.getId());
        if (p!=mc.player || s==null) return false;
        if (s.time(delta)<PunchPose.WIND-.5) return true;
        Vec3d head=p.getLerpedPos(delta).add(shift(p,delta)).add(0,1.5,0);
        return mc.gameRenderer.getCamera().getPos().squaredDistanceTo(head)<1.7;
    }
    /** Cell of the coating sheet during the scene, or PunchPose.NORMAL. */
    static int cell(Entity e) {
        var s=playing.get(e.getId());
        return s==null ? PunchPose.NORMAL : PunchPose.cell(s.time(delta()));
    }
    private float dim(double t) {
        double hold=PunchPose.ease((t-PunchPose.HOLD)/2)*(t<PunchPose.SWING ? 1 : 0);
        return (float)(t>=PunchPose.HIT && t<PunchPose.BOOM ? .34 : .26*hold);
    }

    // ---- player model

    public static void pose(LivingEntity e,BipedEntityModel<?> m) {
        var s=playing.get(e.getId());
        if (s==null) {
            // All players of one kind share a model. Clear what vanilla does not set itself.
            if (!posed.remove(m)) return;
            for (var part : List.of(m.head,m.hat,m.body)) { part.pivotX=part.pivotZ=part.roll=0; }
            m.rightLeg.pivotX=-1.9f; m.leftLeg.pivotX=1.9f;
            return;
        }
        posed.add(m);
        var p=PunchPose.at(s.time(delta()),s.distance);
        boolean mirror=s.mirror;
        set(m.body,PunchPose.upper(p,mirror,0,0,0,0,0));
        set(m.head,PunchPose.upper(p,mirror,0,0,0,p.head(),p.nod()));
        m.hat.copyTransform(m.head);
        set(mirror ? m.leftArm : m.rightArm,PunchPose.upper(p,mirror,mirror ? 5 : -5,2,0,p.armYaw(),p.arm()));
        set(mirror ? m.rightArm : m.leftArm,PunchPose.upper(p,mirror,mirror ? -5 : 5,2,0,p.offYaw(),p.off()));
        float stride=(float)Math.toRadians(p.legs());
        leg(m.rightLeg,-1.9f,mirror ? -stride : stride);
        leg(m.leftLeg,1.9f,mirror ? stride : -stride);
    }
    private static void set(ModelPart m,PunchPose.Part p) {
        m.pivotX=p.x(); m.pivotY=p.y(); m.pivotZ=p.z();
        m.pitch=p.pitch(); m.yaw=p.yaw(); m.roll=p.roll();
    }
    private static void leg(ModelPart m,float x,float pitch) {
        m.pivotX=x; m.pivotY=12; m.pivotZ=0;
        m.pitch=pitch; m.yaw=m.roll=0;
    }

    // ---- camera

    public record View(Vec3d at,float yaw,float pitch) {}
    public static View view(Entity focus,float delta,Vec3d eye,float yaw,float pitch) {
        var s=playing.get(focus.getId());
        var mc=MinecraftClient.getInstance();
        if (s==null || focus!=mc.player) return null;
        double t=s.time(delta);
        var shot=PunchPose.shot(t,s.distance);
        // Composed for a narrower lens: step closer until things are as large as in the design.
        double lens=Math.tan(Math.toRadians(shot.fov()/2))/Math.tan(Math.toRadians(MathHelper.clamp(mc.options.getFov().getValue(),30,110)/2.0));
        double ex=shot.ex(),ey=shot.ey(),ez=shot.ez(),lx=shot.lx(),ly=shot.ly(),lz=shot.lz();
        double ax=lx,ay=ly,az=lz;
        if (shot.onFist()) {
            double[] f=PunchPose.fist(PunchPose.at(t,s.distance));
            ax=f[0]; ay=f[1]; az=f[2];
        }
        double k=lens*(shot.onFist() ? 1 : s.far), turn=Math.toRadians(shot.onFist() ? 0 : s.orbit);
        double dx=(ex-ax)*k,dy=(ey-ay)*k,dz=(ez-az)*k;
        Vec3d anchor=s.place(ax,ay,az), look=s.place(lx,ly,lz);
        Vec3d at=s.place(ax+dx*Math.cos(turn)+dz*Math.sin(turn),Math.max(ay+dy,2),az-dx*Math.sin(turn)+dz*Math.cos(turn));
        var wall=mc.world.raycast(new RaycastContext(anchor,at,RaycastContext.ShapeType.VISUAL,RaycastContext.FluidHandling.NONE,focus));
        if (wall.getType()!=HitResult.Type.MISS) at=wall.getPos().add(anchor.subtract(at).normalize().multiply(.2));
        Vec3d to=look.subtract(at);
        float y=(float)Math.toDegrees(Math.atan2(-to.x,to.z)), x=(float)-Math.toDegrees(Math.atan2(to.y,to.horizontalLength()));
        double own=t<PunchPose.WIND ? 1-PunchPose.ease(t/PunchPose.WIND) : PunchPose.ease((t-PunchPose.BACK)/(PunchPose.END-PunchPose.BACK-1.0));
        if (own>0) {
            float fromYaw=t<PunchPose.WIND ? s.viewYaw : yaw, fromPitch=t<PunchPose.WIND ? s.viewPitch : pitch;
            at=at.lerp(eye,own);
            y=MathHelper.lerpAngleDegrees((float)own,y,fromYaw);
            x=MathHelper.lerp((float)own,x,fromPitch);
        }
        return new View(at,y,x);
    }

    // ---- flat effects

    private void draw(WorldRenderContext ctx) {
        if (ctx.matrixStack()==null || ctx.consumers()==null) return;
        double t=time(ctx.tickCounter().getTickDelta(false));
        Vec3d eye=ctx.camera().getPos();
        var mat=ctx.matrixStack().peek();
        for (double[] r : PunchPose.RINGS)
            PressureRing.dark(mat,ctx.consumers(),place(0,17.5,-r[1]).subtract(eye),forward,t-PunchPose.BOOM-r[0],r[2],peel);
        if (t>=PunchPose.HOLD+3 && t<PunchPose.SWING) glint(ctx,eye,place(PunchPose.fist(PunchPose.at(t,distance))),7,.13);
        if (t>=PunchPose.HIT && t<PunchPose.BOOM) glint(ctx,eye,place(PunchPose.TARGET),11,.20);
    }
    /** A small stepped cross that faces the camera, drawn just in front of the knuckles. */
    private static void glint(WorldRenderContext ctx,Vec3d eye,Vec3d at,int n,double pixel) {
        Vec3d to=at.subtract(eye), ahead=to.normalize();
        to=to.subtract(ahead.multiply(.20));
        Vec3d side=ahead.crossProduct(new Vec3d(0,1,0)).normalize(), up=side.crossProduct(ahead);
        side=side.multiply(pixel/16);
        up=up.multiply(pixel/16);
        var out=ctx.consumers().getBuffer(RenderLayer.getEntityCutoutNoCull(Coating.FLECK));
        var mat=ctx.matrixStack().peek();
        int half=n/2;
        bar(mat,out,to,side,up,-half,0,half,0,0xff100a19);
        bar(mat,out,to,side,up,0,-half,0,half,0xff100a19);
        Vec3d near=ahead.multiply(-.002);
        bar(mat,out,to.add(near),side,up,-1,-1,1,1,0xff4e3f66);
        bar(mat,out,to.add(near.multiply(2)),side,up,0,0,0,0,0xffcbbfd9);
    }
    private static void bar(net.minecraft.client.util.math.MatrixStack.Entry mat,VertexConsumer out,Vec3d o,Vec3d side,Vec3d up,
                            int x0,int y0,int x1,int y1,int color) {
        Vec3d a=o.add(side.multiply(x0-.5)).add(up.multiply(y0-.5)), w=side.multiply(x1-x0+1), h=up.multiply(y1-y0+1);
        Dominion.quad(mat,out,a,a.add(w),a.add(w).add(h),a.add(h),color);
    }
}
