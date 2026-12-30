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
    private static final int DURATION = 20 * 30;

    KnotItem() { super(new Settings().maxCount(1)); }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> lines, TooltipType type) {
        int amount = Haki.charge(stack);
        lines.add(Text.translatable("haki.charge", amount, Haki.MAX).formatted(Formatting.GOLD));
        lines.add(Text.translatable(amount == Haki.MAX ? "haki.ready" : "haki.carry")
                .formatted(Formatting.GRAY));
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (Haki.charge(stack) != Haki.MAX) return TypedActionResult.pass(stack);
        if (player instanceof ServerPlayerEntity server) {
            Haki.setCharge(stack, 0);
            player.getInventory().markDirty();
            player.getItemCooldownManager().set(this, DURATION);
            server.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, DURATION, 0, false, false, true));
            server.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, DURATION, 0, false, false, true));
            world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_WARDEN_SONIC_BOOM,
                    SoundCategory.PLAYERS, 0.45f, 1.5f);
            ((ServerWorld) world).spawnParticles(ParticleTypes.CRIT, player.getX(), player.getBodyY(0.5),
                    player.getZ(), 32, 0.4, 0.5, 0.4, 0.35);
            Armament.start(server, DURATION);
            Haki.notifyPlayer(server, player, Haki.MAX, 0);
        }
        return TypedActionResult.success(stack, world.isClient());
    }
}
