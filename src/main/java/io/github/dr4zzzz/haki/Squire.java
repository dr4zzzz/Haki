package io.github.dr4zzzz.haki;

import java.util.List;
import net.minecraft.entity.*;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;

/** The Iron Squire, a training dummy. Not a living thing: hitting it never costs or charges Haki. */
public final class Squire extends Entity {
    /** Has taken a full punch. Its helm stays crooked. */
    private static final TrackedData<Boolean> STRUCK=DataTracker.registerData(Squire.class,TrackedDataHandlerRegistry.BOOLEAN);
    static final EntityType<Squire> TYPE=EntityType.Builder.<Squire>create(Squire::new,SpawnGroup.MISC)
            .dimensions(.9f,2.1f).maxTrackingRange(10).trackingTickInterval(5).build();
    /** Entity statuses from here on carry one of sixteen hit directions. */
    private static final int KNOCK=64;
    // Client only: the last ordinary hit.
    int knockAge=99;
    float knockYaw;

    public Squire(EntityType<? extends Squire> type,World world) { super(type,world); }

    @Override protected void initDataTracker(DataTracker.Builder data) { data.add(STRUCK,false); }
    @Override protected void readCustomDataFromNbt(NbtCompound nbt) { dataTracker.set(STRUCK,nbt.getBoolean("Struck") || nbt.getBoolean("Print")); }
    @Override protected void writeCustomDataToNbt(NbtCompound nbt) { nbt.putBoolean("Struck",struck()); }
    boolean struck() { return dataTracker.get(STRUCK); }
    void strike() { dataTracker.set(STRUCK,true); }

    @Override protected double getGravity() { return .04; }
    @Override public boolean canHit() { return !isRemoved(); }
    @Override public boolean isCollidable() { return true; }
    @Override public boolean damage(DamageSource source,float amount) { return false; }
    @Override public ItemStack getPickBlockStack() { return new ItemStack(Place.ITEM); }

    @Override public void tick() {
        super.tick();
        if (knockAge<99) knockAge++;
        if (getWorld().isClient()) return;
        applyGravity();
        move(MovementType.SELF,getVelocity());
        setVelocity(isOnGround() ? Vec3d.ZERO : getVelocity().multiply(.9,.98,.9));
    }

    @Override public boolean handleAttack(Entity attacker) {
        if (attacker instanceof ServerPlayerEntity p) Trial.hit(p,this);
        return true; // No vanilla damage, cooldown or knockback.
    }
    void knock(float yaw) {
        int way=Math.floorMod(Math.round(yaw/22.5f),16);
        getWorld().sendEntityStatus(this,(byte)(KNOCK+way));
    }
    @Override public void handleStatus(byte status) {
        if (status<KNOCK || status>=KNOCK+16) { super.handleStatus(status); return; }
        knockYaw=(status-KNOCK)*22.5f;
        knockAge=0;
    }

    static final class Place extends Item {
        static final Item ITEM=new Place();
        private Place() { super(new Item.Settings().maxCount(16)); }

        @Override public ActionResult useOnBlock(ItemUsageContext use) {
            if (use.getSide()==Direction.DOWN) return ActionResult.FAIL;
            World world=use.getWorld();
            Vec3d at=Vec3d.ofBottomCenter(new ItemPlacementContext(use).getBlockPos());
            Box room=TYPE.getDimensions().getBoxAt(at);
            if (!world.isSpaceEmpty(null,room) || !world.getOtherEntities(null,room).isEmpty()) return ActionResult.FAIL;
            if (world instanceof ServerWorld server) {
                var squire=new Squire(TYPE,server);
                // Faces whoever sets it up, in eighths of a turn.
                float yaw=MathHelper.floor((MathHelper.wrapDegrees(use.getPlayerYaw()-180)+22.5f)/45f)*45f;
                squire.refreshPositionAndAngles(at.x,at.y,at.z,yaw,0);
                server.spawnEntity(squire);
                server.playSound(null,at.x,at.y,at.z,SoundEvents.ENTITY_ARMOR_STAND_PLACE,SoundCategory.BLOCKS,.8f,.7f);
                squire.emitGameEvent(GameEvent.ENTITY_PLACE,use.getPlayer());
            }
            use.getStack().decrement(1);
            return ActionResult.success(world.isClient());
        }
        @Override public void appendTooltip(ItemStack stack,TooltipContext context,List<Text> lines,TooltipType type) {
            lines.add(Text.translatable("haki.squire.use").formatted(Formatting.GRAY));
            lines.add(Text.translatable("haki.squire.take").formatted(Formatting.DARK_GRAY));
        }
    }
}
