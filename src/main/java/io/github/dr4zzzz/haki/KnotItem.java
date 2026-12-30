package io.github.dr4zzzz.haki;

import java.util.List;
import net.minecraft.entity.effect.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.world.World;

final class KnotItem extends Item {
    static final int DURATION = 20 * 30;

    KnotItem() { super(new Settings().maxCount(1)); }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> lines, TooltipType type) {
        int amount = Haki.charge(stack);
        lines.add(Text.translatable("haki.charge", amount, Haki.MAX).formatted(Formatting.GOLD));
        lines.add(Text.translatable(stack.isOf(Haki.TEST_KNOT) ? "haki.practice" : amount == Haki.MAX ? "haki.ready" : "haki.carry")
                .formatted(Formatting.GRAY));
    }

    static boolean training(PlayerEntity player) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.size(); i++)
            if (inventory.getStack(i).isOf(Haki.TEST_KNOT)) return true;
        return false;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world,PlayerEntity player,Hand hand) {
        ItemStack stack=player.getStackInHand(hand);
        if (player.isSpectator() || !player.isAlive()) return TypedActionResult.fail(stack);
        if (Haki.charge(stack)<Haki.MAX) {
            if (!world.isClient()) player.sendMessage(Text.translatable("haki.charge",Haki.charge(stack),Haki.MAX),true);
            return TypedActionResult.fail(stack);
        }
        if (player instanceof ServerPlayerEntity p) {
            if (Conqueror.locked(p)) return TypedActionResult.fail(stack);
            if (!stack.isOf(Haki.TEST_KNOT)) {
                if (Willpower.unlocked(p)) {
                    p.sendMessage(Text.translatable("haki.known"),true);
                    return TypedActionResult.fail(stack);
                }
                Willpower.set(p,Haki.MAX);
                stack.decrement(1);
                player.getInventory().markDirty();
            }
            Willpower.sync(p,true);
            world.playSound(null,p.getBlockPos(),SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
                    SoundCategory.PLAYERS,0.9f,0.72f);
        }
        return TypedActionResult.success(stack,world.isClient());
    }

    static void activate(ServerPlayerEntity server) {
        if (Conqueror.locked(server) || !server.isAlive() || server.isSpectator()) return;
        if (training(server)) {
            apply(server);
            return;
        }
        if (Armament.active(server)) {
            server.sendMessage(Text.translatable("haki.busy"), true);
            return;
        }
        if (Willpower.spend(server)) {
            apply(server);
            Willpower.sync(server,false);
        }
    }
    private static void apply(ServerPlayerEntity server) {
        server.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, DURATION, 0, false, false, true));
        server.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, DURATION, 0, false, false, true));
        server.getWorld().playSound(null, server.getBlockPos(), SoundEvents.ENTITY_WARDEN_SONIC_BOOM,
                SoundCategory.PLAYERS, 0.45f, 1.5f);
        Armament.start(server, DURATION);
    }
}
