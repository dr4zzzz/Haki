package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.enchantment.*;
import net.minecraft.entity.*;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.util.*;
import net.minecraft.util.hit.*;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;

/**
 * The airborne mace is a rendering of a cast. The real stack never leaves its slot, so
 * death, disconnects and crashes cannot lose or copy it. The slot is hidden and locked.
 */
public final class Skyfall {
    static final int BEGIN=0, KEEP=1, CANCEL=2, FIRE=3;
    static final int OFF=0, CHARGE=1, AIM=2, THROW=3, DIRECT=4, RISE=5, HANG=6, FALL=7,
            HIT=8, RETURN=9, CATCH=10, MISS=11;
    static final int WINDUP=26, RANGE=32, APEX_TICKS=2;
    // Low four bits are phase, next 20 are ticks. The high byte is the
    // release clock during THROW/DIRECT or the actual rise duration during RISE.
    private static final int DURATION_SHIFT=24;
    record Input(int action,int target) implements CustomPayload {
        static final Id<Input> ID=new Id<>(Identifier.of("haki","sky_input_v2"));
        public Id<Input> getId(){return ID;}
    }
    record Frame(int owner,int stage,int target,double x,double y,double z) implements CustomPayload {
        static final Id<Frame> ID=new Id<>(Identifier.of("haki","sky_frame_v2"));
        public Id<Frame> getId(){return ID;}
        int phase(){return stage & 15;}
        int tick(){return (stage & 0xffffff) >>> 4;}
        int release(){return stage >>> DURATION_SHIFT;}
        int flight(){return MaceSpin.flight(release());}
        int riseTicks(){return Math.max(1,stage >>> DURATION_SHIFT);}
        Vec3d point(){return new Vec3d(x,y,z);}
    }
    static final RegistryKey<net.minecraft.entity.damage.DamageType> DAMAGE=
            RegistryKey.of(RegistryKeys.DAMAGE_TYPE,Identifier.of("haki","mace"));
    private static int level(ServerWorld world,ItemStack stack,RegistryKey<Enchantment> key){
        return world.getRegistryManager().get(RegistryKeys.ENCHANTMENT).getEntry(key)
                .map(e->EnchantmentHelper.getLevel(e,stack)).orElse(0);
    }
    private static final Map<ServerPlayerEntity,Cast> casts=new IdentityHashMap<>();
    static SoundEvent breach,crush,rebound,cast,recall,catchGrip;
    static final SoundEvent[] swings=new SoundEvent[8];
    static boolean busy(ServerPlayerEntity p){return casts.containsKey(p);}
    // Set by the client, which has no cast of its own to consult.
    static java.util.function.BiPredicate<PlayerEntity,ItemStack> clientLock=(p,s)->false;
    /** True for the thrown stack from launch until the catch has finished. */
    public static boolean locked(PlayerEntity p,ItemStack stack){
        if(stack.isEmpty()) return false;
        if(!(p instanceof ServerPlayerEntity owner)) return clientLock.test(p,stack);
        Cast c=casts.get(owner);
        return c!=null && c.phase>=DIRECT && c.weapon==stack;
    }
    private static SoundEvent sound(String name){
        Identifier id=Identifier.of("haki",name);
        return Registry.register(Registries.SOUND_EVENT,id,SoundEvent.of(id));
    }
    static void init(){
        breach=sound("breach"); crush=sound("crush"); rebound=sound("rebound"); cast=sound("cast");
        recall=sound("recall"); catchGrip=sound("catch_grip");
        for(int i=0;i<swings.length;i++) swings[i]=sound(i==0?"swing":"swing_"+i);
        PayloadTypeRegistry.playC2S().register(Input.ID,PacketCodec.tuple(
                PacketCodecs.VAR_INT,Input::action,PacketCodecs.VAR_INT,Input::target,Input::new));
        PayloadTypeRegistry.playS2C().register(Frame.ID,PacketCodec.tuple(
                PacketCodecs.VAR_INT,Frame::owner,PacketCodecs.VAR_INT,Frame::stage,
                PacketCodecs.VAR_INT,Frame::target,PacketCodecs.DOUBLE,Frame::x,
                PacketCodecs.DOUBLE,Frame::y,PacketCodecs.DOUBLE,Frame::z,Frame::new));
        ServerPlayNetworking.registerGlobalReceiver(Input.ID,(msg,ctx)->
            ctx.server().execute(()->input(ctx.player(),msg)));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for(var p:new ArrayList<>(casts.keySet())){
                Cast c=casts.get(p);
                if(c==null) continue;
                if(!c.advance()){
                    casts.remove(p);
                    c.phase=OFF;
                }
                c.broadcast();
            }
        });
        AttackEntityCallback.EVENT.register((player,world,hand,entity,hit)->
                player instanceof ServerPlayerEntity p && busy(p) && p.getMainHandStack().isOf(Items.MACE)
                        ? ActionResult.FAIL : ActionResult.PASS);
        ServerPlayConnectionEvents.DISCONNECT.register((h,s)->casts.remove(h.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(s->casts.clear());
    }

    static boolean valid(PlayerEntity p,LivingEntity e){
        return e!=p && (e instanceof MobEntity || e instanceof PlayerEntity)
                && e.isAlive() && !e.isRemoved() && !e.isSpectator() && e.canHit()
                && !e.isInvulnerable() && !e.isInvisibleTo(p) && !p.isTeammate(e)
                && (!(e instanceof PlayerEntity other) || (!other.isCreative() && p.shouldDamagePlayer(other)));
    }
    static boolean clear(PlayerEntity p,Vec3d from,Vec3d to){
        return p.getWorld().raycast(new RaycastContext(from,to,RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,p)).getType()==HitResult.Type.MISS;
    }
    static final int GRACE=10;
    private static final double CONE=Math.tan(Math.toRadians(5));
    static boolean visible(PlayerEntity p,LivingEntity e){
        return e!=null && e.getWorld()==p.getWorld() && valid(p,e)
                && p.squaredDistanceTo(e)<=RANGE*RANGE
                && (p.canSee(e) || clear(p,p.getEyePos(),e.getBoundingBox().getCenter()));
    }
    private static int riseDuration(Vec3d release,Vec3d hit,Vec3d foot,int charge){
        double distance=hit.distanceTo(foot.add(0,MaceSpin.altitude(charge),0));
        return MaceSpin.riseTicks(charge,distance,release.distanceTo(hit));
    }
    private static Vec3d rise(Vec3d start,Vec3d foot,int tick,int ticks,int charge){
        double remaining=ticks-tick;
        double u=remaining>=2 ? tick/(ticks-1.0) : 1-remaining*remaining/(4*(ticks-1.0));
        double side=Math.max(0,(tick-2)/(ticks-2.0));
        Vec3d peak=foot.add(0,MaceSpin.altitude(charge),0);
        Vec3d to=start.lerp(peak,side*side*(3-2*side));
        return new Vec3d(to.x,start.y+(peak.y-start.y)*u,to.z);
    }
    private static boolean open(ServerPlayerEntity p,LivingEntity e,int charge){
        if(!visible(p,e) || e instanceof ServerPlayerEntity && !p.getServer().isPvpEnabled()) return false;
        var world=p.getWorld();
        Vec3d release=releasePoint(p),foot=e.getPos(),start=contact(e,release),point=start;
        if(!clear(p,p.getEyePos(),release) || !clear(p,release,start)) return false;
        int duration=riseDuration(release,start,foot,charge);
        for(int k=1;k<=duration;k++){
            Vec3d next=rise(start,foot,k,duration,charge);
            var cell=BlockPos.ofFloored(next);
            if(!world.isChunkLoaded(cell) || !world.getWorldBorder().contains(cell) || !clear(p,point,next)) return false;
            point=next;
        }
        return clear(p,point,foot.add(0,.08,0));
    }
    private static final class Aim {
        LivingEntity last;
        int touched;
        LivingEntity select(ServerPlayerEntity p,int tick){
            Vec3d eye=p.getEyePos(),dir=p.getRotationVec(1),end=eye.add(dir.multiply(RANGE));
            double depth=Double.MAX_VALUE,score=Double.MAX_VALUE;
            LivingEntity direct=null,assist=null;
            for(var e:p.getWorld().getEntitiesByClass(LivingEntity.class,new Box(eye,end).expand(4),
                    e->valid(p,e) && p.squaredDistanceTo(e)<=RANGE*RANGE)){
                var box=e.getBoundingBox().expand(.075);
                Vec3d hit=box.contains(eye)?eye:box.raycast(eye,end).orElse(null);
                if(hit!=null){
                    double d=hit.squaredDistanceTo(eye);
                    if(d<depth && clear(p,eye,hit) && open(p,e,tick)){direct=e;depth=d;}
                    continue;
                }
                if(direct!=null) continue;
                // Angular distance to the nearest edge, so tall and small mobs both work.
                double along=box.getCenter().subtract(eye).dotProduct(dir);
                if(along<=0) continue;
                Vec3d q=eye.add(dir.multiply(along));
                double dx=q.x-MathHelper.clamp(q.x,box.minX,box.maxX);
                double dy=q.y-MathHelper.clamp(q.y,box.minY,box.maxY);
                double dz=q.z-MathHelper.clamp(q.z,box.minZ,box.maxZ);
                double err=(dx*dx+dy*dy+dz*dz)/(along*along);
                if(err>CONE*CONE) continue;
                double rank=err+along*.000001;
                if(rank<score && open(p,e,tick)){score=rank;assist=e;}
            }
            if(direct!=null){last=direct;touched=tick;}
            else if(last!=null && last!=assist && tick-touched<=GRACE && open(p,last,tick)) return last;
            else {last=assist;touched=tick;}
            return last;
        }
    }
    // Release from the throwing shoulder. Both the reticle and flight use
    // the same origin, including when the player's main hand is the left.
    private static Vec3d releasePoint(PlayerEntity p){
        double h=p.getMainArm()==Arm.RIGHT?1:-1;
        return p.getEyePos().add(Vec3d.fromPolar(0,p.getYaw()).multiply(.65))
                .add(Vec3d.fromPolar(0,p.getYaw()+90).multiply(.21*h)).add(0,-.09,0);
    }
    private static Vec3d contact(LivingEntity victim,Vec3d from){
        Box b=victim.getBoundingBox();
        return b.contains(from)?from:b.raycast(from,b.getCenter()).orElse(b.getCenter());
    }
    static Vec3d grip(PlayerEntity p){
        double hand=p.getMainArm()==Arm.RIGHT?1:-1;
        return p.getEyePos().add(p.getRotationVec(1).multiply(.72))
                .add(Vec3d.fromPolar(0,p.getYaw()+90).multiply(.32*hand)).add(0,-.18,0);
    }
    private static void input(ServerPlayerEntity p,Input in){
        Cast c=casts.get(p);
        if(c==null){
            if(in.action==BEGIN && !p.isRemoved() && p.isAlive() && !p.isSpectator()
                    && p.getMainHandStack().isOf(Items.MACE) && !p.isUsingItem()
                    && !Conqueror.busy(p)){
                String refusal=!Willpower.advanced(p) ? "haki.mace_locked" : !Armament.active(p) ? "haki.mace_armament"
                        : !KnotItem.training(p) && Willpower.arm(p)<Balance.MACE_TAP ? "haki.mace_cost" : null;
                if(refusal!=null){
                    p.sendMessage(net.minecraft.text.Text.translatable(refusal),true);
                    return;
                }
                casts.put(p,new Cast(p));
            }
            return;
        }
        if(c.phase>AIM) return;
        if(in.action==KEEP){c.lease=45;return;}
        if(in.action==FIRE && c.phase==AIM && c.held() && c.requested==-1 && in.target>=0){
            // The look packet for this click can arrive after the custom payload.
            c.requested=in.target;
            return;
        }
        c.lease=0;
    }

    static final class Cast {
        final ServerPlayerEntity p;
        final ServerWorld world;
        final ItemStack weapon;
        int phase=CHARGE,tick=0,lease=45,requested=-1;
        final Aim aim=new Aim();
        final Map<LivingEntity,Integer> seen=new IdentityHashMap<>();
        LivingEntity target;
        Vec3d at,start,anchor;
        int release,riseTicks;
        double power; // What the Armament reserve paid for, never more than the charge.
        Cast(ServerPlayerEntity p){
            this.p=p; world=(ServerWorld)p.getWorld(); weapon=p.getMainHandStack();
            start=at=anchor=grip(p);
        }
        boolean held(){return p.getMainHandStack()==weapon && weapon.isOf(Items.MACE);}
        boolean allowed(LivingEntity e){
            return e!=null && e.getWorld()==world && valid(p,e) && p.squaredDistanceTo(e)<64*64
                    && (!(e instanceof ServerPlayerEntity) || p.getServer().isPvpEnabled());
        }
        void enter(int next){phase=next; tick=0; start=at;}
        boolean pay(){
            power=MaceSpin.power(release);
            if(KnotItem.training(p)) return true;
            int reserve=Willpower.arm(p);
            double most=Balance.affordable(reserve);
            if(most<0){
                p.sendMessage(net.minecraft.text.Text.translatable("haki.mace_cost"),true);
                return false;
            }
            power=Math.min(power,most);
            Willpower.setArm(p,reserve-Balance.maceCost(power));
            Willpower.sync(p,false);
            return true;
        }
        /** Face the throw to stop the first hit. Look up at the falling mace to stop the second. */
        boolean parried(boolean slam){
            if(!target.isBlocking()) return false;
            Vec3d from=start.subtract(target.getEyePos());
            double need=Math.cos(Math.toRadians(Balance.SHIELD_LOOK));
            boolean facing=slam ? target.getRotationVec(1).dotProduct(from.normalize())>=need
                    : Vec3d.fromPolar(0,target.getHeadYaw()).dotProduct(new Vec3d(from.x,0,from.z))>0;
            if(!facing) return false;
            world.sendEntityStatus(target,EntityStatuses.BLOCK_WITH_SHIELD);
            float stopped=slam?Balance.maceSlam(power,0,0,true):Balance.maceTouch(power,true);
            target.getActiveItem().damage(1+(int)stopped,target,LivingEntity.getSlotForHand(target.getActiveHand()));
            return true;
        }
        // The thrower is the direct source and holds the weapon, so vanilla applies the
        // victim's armour, and Breach against it, without further work here.
        boolean strike(boolean slam){
            var source=world.getDamageSources().create(DAMAGE,p,p);
            boolean player=target instanceof PlayerEntity;
            if(!slam) return target.damage(source,Balance.maceTouch(power,player));
            float extra=EnchantmentHelper.getDamage(world,weapon,target,source,0); // Smite, Bane of Arthropods
            if(!target.damage(source,Balance.maceSlam(power,level(world,weapon,Enchantments.DENSITY),extra,player)))
                return false;
            int fire=level(world,weapon,Enchantments.FIRE_ASPECT);
            if(fire>0) target.setOnFireFor(fire*Balance.FIRE_SECONDS);
            int wind=level(world,weapon,Enchantments.WIND_BURST);
            if(wind>0) gust(wind);
            return true;
        }
        void gust(int level){
            for(var e:world.getEntitiesByClass(LivingEntity.class,new Box(at,at).expand(Balance.WIND_RADIUS),
                    e->allowed(e) && (e==target || e instanceof PlayerEntity || e instanceof MobEntity m && Foes.hostile(p,m)))){
                Vec3d out=new Vec3d(e.getX()-at.x,0,e.getZ()-at.z).normalize().multiply(.3);
                Vec3d v=e.getVelocity();
                e.setVelocity(v.x+out.x,Math.max(v.y,Balance.wind(level)),v.z+out.z);
                e.velocityModified=true;
            }
            world.spawnParticles(net.minecraft.particle.ParticleTypes.GUST_EMITTER_SMALL,at.x,at.y+.3,at.z,1,0,0,0,0);
            world.playSound(null,at.x,at.y,at.z,SoundEvents.ENTITY_WIND_CHARGE_WIND_BURST.value(),SoundCategory.PLAYERS,1f,1f);
        }
        void miss(){target=null;enter(MISS);}
        boolean move(Vec3d to){
            if(!world.isChunkLoaded(BlockPos.ofFloored(to)) || !world.getWorldBorder().contains(BlockPos.ofFloored(to))
                    || !clear(p,at,to)){miss();return false;}
            at=to;return true;
        }
        boolean advance(){
            if(p.isRemoved() || !p.isAlive() || p.isSpectator() || p.getWorld()!=world) return false;
            tick++;
            // Armament has to stay on until the mace leaves the hand.
            if(phase<=THROW && (!held() || !Armament.active(p))) return false;
            if(phase>=DIRECT && phase<=FALL && !held()){miss();return true;}
            if(phase<=AIM){
                at=grip(p);
                if(--lease<=0) return false;
                if(phase==CHARGE && tick>=WINDUP) enter(AIM);
                if(phase==AIM){
                    target=aim.select(p,tick);
                    seen.entrySet().removeIf(entry->tick-entry.getValue()>GRACE);
                    // Retaining an outline must not renew its grace period.
                    if(target!=null) seen.put(target,aim.touched);
                    if(requested>=0){
                        if(!(world.getEntityById(requested) instanceof LivingEntity hit)
                                || !seen.containsKey(hit) || !allowed(hit) || !open(p,hit,tick)) return false;
                        // Freeze power and angular phase on confirmation. Never charge
                        // through the follow-through or accept a client damage value.
                        release=MaceSpin.clock(tick);
                        target=hit;enter(THROW);
                    }
                }
                return true;
            }
            if(phase==RISE && !allowed(target)){
                target=null;enter(RETURN);return true;
            }
            if(phase>=THROW && phase<=FALL && (!allowed(target)
                    || (phase>=DIRECT && target.getPos().squaredDistanceTo(anchor)>24*24))){
                if(phase==THROW) return false;
                miss();return true;
            }
            switch(phase){
                case THROW -> {
                    at=grip(p);
                    if(tick>=MaceSpin.duration(release)){
                        at=releasePoint(p);
                        anchor=target.getPos();
                        if(!clear(p,p.getEyePos(),at) || !pay()) return false;
                        enter(DIRECT);
                    }
                }
                case DIRECT -> {
                    // A stationary target gets a straight, constant-speed shot. Re-aim
                    // the remaining segment at a moving target without adding loft.
                    int flight=MaceSpin.flight(release);
                    Vec3d end=contact(target,at);
                    Vec3d next=at.lerp(end,1.0/(flight+1-tick));
                    if(!move(next)) break;
                    if(tick==flight){
                        if(!target.getBoundingBox().expand(.01).contains(at)
                                || !parried(false) && !strike(false)){
                            miss();break;
                        }
                        anchor=target.getPos();
                        riseTicks=riseDuration(start,at,anchor,release);
                        enter(RISE);
                    }
                }
                case RISE -> {
                    // One beat of contact before the upward rebound.
                    if(tick>1 && move(rise(start,target.getPos(),tick-1,riseTicks,release)) && tick==riseTicks+1) enter(HANG);
                }
                case HANG -> {
                    if(move(target.getPos().add(0,MaceSpin.altitude(release),0)) && tick==APEX_TICKS){
                        enter(FALL);
                    }
                }
                case FALL -> {
                    double u=tick/8.0;
                    Vec3d foot=target.getPos().add(0,.08,0);
                    if(!move(start.lerp(foot,.08*u+.92*u*u))) break;
                    if(tick==8){
                        if(!allowed(target) || parried(true) || !strike(true)){
                            miss();break;
                        }
                        enter(HIT);
                    }
                }
                case HIT,MISS -> {if(tick>=(phase==HIT?20:3)) enter(RETURN);}
                case RETURN -> {
                    Vec3d hand=grip(p);
                    // A recall can begin from the full 100-block apex if the target dies.
                    if(hand.squaredDistanceTo(at)>160*160) return false;
                    double u=tick/12.0;
                    // Recall carries no hitbox or damage. Occluding blocks hide the model
                    // while the energy projection returns on its original clock.
                    Vec3d to=start.lerp(hand,u*u*(3-2*u)).add(0,Math.sin(u*Math.PI)*2.4,0);
                    if(tick>=12){
                        at=hand;enter(CATCH);
                    } else at=to;
                }
                case CATCH -> {if(tick>=12) return false;}
            }
            return true;
        }
        void broadcast(){
            int data=phase==RISE ? riseTicks : phase==THROW || phase==DIRECT ? release : 0;
            int age=phase==AIM ? MaceSpin.clock(tick) : tick;
            int stage=phase | (age<<4) | (data<<DURATION_SHIFT);
            Frame f=new Frame(p.getId(),stage,target==null?-1:target.getId(),at.x,at.y,at.z);
            for(var viewer:PlayerLookup.around(world,p.getPos(),112))
                if(ServerPlayNetworking.canSend(viewer,Frame.ID)) ServerPlayNetworking.send(viewer,f);
        }
    }
}
