package io.github.dr4zzzz.haki;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.item.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

/** Build server only. Sets up a yard, plays the punch for real and checks what the server remembers. */
public final class DemoServer implements ModInitializer {
    static volatile String stage="";
    private int n, began=-1, second=-1;
    private Squire squire;
    private boolean failed;

    private static void run(MinecraftServer s,String... lines) {
        for (String line : lines) s.getCommandManager().executeWithPrefix(s.getCommandSource(),line);
    }
    /** Time for the previews of the other three looks. */
    private static final int LOOKS=385;
    private void check(boolean ok,String what) {
        System.out.println((ok ? "DEMO ok: " : "DEMO FAILED: ")+what);
        failed|=!ok;
    }

    @Override public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!server.isSingleplayer() || server.getPlayerManager().getPlayerList().isEmpty()) return;
            tick(server,server.getPlayerManager().getPlayerList().get(0));
        });
    }

    private void tick(MinecraftServer s,ServerPlayerEntity p) {
        n++;
        if (n==40) {
            run(s,"gamerule doDaylightCycle false","gamerule doWeatherCycle false","gamerule doMobSpawning false","gamerule sendCommandFeedback false",
                    "time set 4200","weather clear","gamemode survival @a","gamerule doImmediateRespawn true",
                    "fill -30 -60 -30 30 -50 30 air","fill -30 -61 -30 30 -61 30 grass_block","fill -2 -61 -2 2 -61 3 coarse_dirt","fill -3 -61 -1 3 -61 1 coarse_dirt",
                    "fill -9 -60 -6 6 -60 -6 spruce_fence","fill -9 -60 -6 -9 -60 8 spruce_fence",
                    "setblock -5 -60 -5 hay_block","setblock -4 -60 -5 hay_block","setblock -5 -59 -5 hay_block",
                    "fill -7 -60 2 -7 -60 4 cobblestone","setblock -7 -59 3 cobblestone","setworldspawn 0 -60 6",
                    "tp @a 0.5 -60 3.4 180 6","kill @e[type=!player]","item replace entity @a weapon.mainhand with iron_sword");
            squire=new Squire(Squire.TYPE,s.getOverworld());
            squire.refreshPositionAndAngles(.5,-60,.5,0,0);
            check(s.getOverworld().spawnEntity(squire),"the Iron Squire stands");
            var S=new ItemStack(Items.STRING); var T=new ItemStack(Items.STICK); var L=new ItemStack(Items.LEATHER);
            var grid=net.minecraft.recipe.input.CraftingRecipeInput.create(3,3,java.util.List.of(S,new ItemStack(Items.IRON_INGOT),S,T,new ItemStack(Items.HAY_BLOCK),T,L,new ItemStack(Items.SPRUCE_LOG),L));
            var made=s.getRecipeManager().getFirstMatch(net.minecraft.recipe.RecipeType.CRAFTING,grid,s.getOverworld());
            check(made.isPresent() && made.get().value().craft(grid,s.getRegistryManager()).isOf(Squire.Place.ITEM),"crafting makes an Iron Squire");
        }
        if (n==60) { // Place one by hand and pick it up again.
            var ground=new net.minecraft.util.math.BlockPos(5,-61,5);
            var stack=new ItemStack(Squire.Place.ITEM);
            stack.useOnBlock(new ItemUsageContext(s.getOverworld(),p,Hand.MAIN_HAND,stack,new net.minecraft.util.hit.BlockHitResult(
                    Vec3d.ofCenter(ground).add(0,.5,0),net.minecraft.util.math.Direction.UP,ground,false)));
            var near=s.getOverworld().getEntitiesByClass(Squire.class,new net.minecraft.util.math.Box(ground).expand(2),e -> true);
            check(near.size()==1 && stack.isEmpty(),"the item places a Squire and is used up");
            p.setSneaking(true);
            if (!near.isEmpty()) Trial.hit(p,near.get(0));
            p.setSneaking(false);
            check(!near.isEmpty() && near.get(0).isRemoved() && !s.getOverworld().getEntitiesByClass(net.minecraft.entity.ItemEntity.class,
                    new net.minecraft.util.math.Box(ground).expand(2),e -> e.getStack().isOf(Squire.Place.ITEM)).isEmpty(),"sneak and hit gives it back");
        }
        if (n==70) {
            Trial.hit(p,squire);
            check(!Trial.busy(p),"a hit without Haki does nothing special");
            Willpower.awaken(p);
            check(!Willpower.mastered(p) && Trial.steps(p)==0,"a fresh player has no steps");
        }
        if (n==100) { run(s,"tp @a 4.5 -60 5.5 0 4","tick rate 5"); stage="coat"; }
        if (n==103) Armament.start(p);
        if (n==134) {
            run(s,"tp @a 0.5 -60 3.4 180 12");
            stage="";
            Willpower.setArm(p,Willpower.CAP/2);
            Trial.hit(p,squire);
            check(!Trial.busy(p),"half a meter does nothing special");
            Willpower.setArm(p,Willpower.CAP);
        }
        if (n==142) stage="punch"; // The client now left-clicks whatever its crosshair is on.
        if (n>142 && began==-1) {
            if (Trial.busy(p)) { began=n; check(true,"a real left click with full, active Armament starts the punch"); }
            else if (n>190) { check(false,"the click did not start the punch"); began=n; }
        }
        int t=began<0 ? -99 : n-began;
        if (t==20) {
            float health=p.getHealth();
            p.damage(p.getDamageSources().generic(),4);
            check(p.getHealth()==health,"the puncher cannot be hurt");
            check(Trial.steps(p)==0 && Willpower.arm(p)==Willpower.CAP,"nothing is spent before it lands");
        }
        // No graphics card here: give the two impact drawings time to reach the screen.
        if (t==PunchPose.HIT-1) run(s,"tick rate 1");
        if (t==PunchPose.HIT+2) run(s,"tick rate 5");
        if (t==PunchPose.HIT+5) {
            check(Trial.steps(p)==1,"the first punch saves step 1");
            check(Willpower.arm(p)==0 && !Armament.active(p),"the meter is empty and Armament is off");
            check(squire.struck(),"the helm stays crooked");
        }
        if (t==PunchPose.END+12) check(DemoClient.step()==1,"the look at the hand follows the scene");
        if (t==PunchPose.END+45) {
            check(!Trial.busy(p) && DemoClient.step()==0,"control is back and the hand is down");
            check(DemoClient.inked(),"both impact drawings were on screen");
            Trial.preview(p,2);
            stage="look2";
        }
        if (t==PunchPose.END+90) { Trial.preview(p,3); stage="look3"; }
        if (t==PunchPose.END+150) { Trial.preview(p,4); stage="look4"; }
        if (t==PunchPose.END+LOOKS) {
            check(DemoClient.step()==0 && Trial.steps(p)==1,"previews earn nothing");
            check(DemoClient.chests()==1 && !ChestView.running(),"the treasure chest came up once, opened and left");
            stage="again";
            run(s,"tick rate 20");
            Willpower.setArm(p,Willpower.CAP);
            Armament.start(p);
        }
        if (t==PunchPose.END+LOOKS+10) { Trial.hit(p,squire); check(Trial.busy(p),"it can be punched again"); }
        if (t==2*PunchPose.END+LOOKS+20) check(Trial.steps(p)==3 && DemoClient.step()==2,"the second punch saves step 2 and shows look 2");
        if (t==2*PunchPose.END+LOOKS+30) {
            var saved=new net.minecraft.nbt.NbtCompound();
            p.writeNbt(saved);
            check(saved.toString().contains("haki:advanced_steps"),"the step is in the player's save file");
            stage="dead";
            run(s,"kill @a");
        }
        if (t==2*PunchPose.END+LOOKS+100) {
            check(p.isAlive() && Trial.steps(p)==3,"both steps survive death");
            began=-2;
            second=n;
        }
        if (second>=0) commands(s,p,n-second);
    }

    /** Four real punches unlock Advanced Armament. Then the commands, and five punches with the Training Knot. */
    private void commands(MinecraftServer s,ServerPlayerEntity p,int t) {
        if (t==1) {
            run(s,"tp @a 0.5 -60 3.4 180 12","execute as @a run haki reset");
            check(Trial.steps(p)==0,"/haki reset takes back the steps");
        }
        int from=10;
        for (int i=1;i<=5;i++) { // The fifth earns nothing.
            if (i==5) { // The chest has had its time. Advanced Armament, switched on, for a picture of the HUD.
                from+=110;
                if (t==from-40) {
                    check(DemoClient.chests()==2,"the real unlock brings up the chest");
                    run(s,"execute as @a run haki full");
                    Armament.start(p);
                    stage="adv";
                }
                if (t==from-2) stage="";
            }
            int done=Math.min(i,4), look=i<5 ? i : 0;
            if (t==from) {
                run(s,"execute as @a run haki full");
                check(Willpower.arm(p)==Willpower.CAP,"/haki full fills Armament");
                Armament.start(p);
                Trial.hit(p,squire);
                check(Trial.busy(p),"punch "+i+" of 4 starts");
            }
            if (t==from+PunchPose.END+10) check(Integer.bitCount(Trial.steps(p))==done && DemoClient.step()==look
                    && Willpower.mastered(p)==(i>=4),"punch "+i+": "+done+" of 4 saved, look "+look+(i==4 ? ", Advanced Armament unlocked" : ""));
            from+=PunchPose.END+HandPose.length(Math.max(1,look))+20;
        }
        if (t==from) {
            run(s,"execute as @a run haki reset");
            check(Trial.steps(p)==0 && !Willpower.mastered(p),"/haki reset takes back Advanced Armament too");
            run(s,"execute as @a run haki step");
            check(Trial.steps(p)==1,"/haki step saves a step");
            run(s,"execute as @a run haki reset");
            p.giveItemStack(new ItemStack(Haki.TEST_KNOT));
        }
        if (t==from+45) Armament.start(p);
        from+=50;
        for (int i=0;i<5;i++) {
            int look=i%4+1;
            if (t==from) { Trial.hit(p,squire); check(Trial.busy(p),"Training Knot: punch "+(i+1)); }
            if (t==from+PunchPose.END+10) check(DemoClient.step()==look && Trial.steps(p)==0,"Training Knot: look "+look+", nothing saved");
            from+=PunchPose.END+HandPose.length(look)+20;
        }
        if (t==from) {
            System.out.println(failed ? "DEMO ENDED WITH FAILURES" : "DEMO PASSED");
            stage="end";
        }
    }
}
