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

    static void activate(ServerPlayerEntity server) {
        if (Conqueror.locked(server) || !server.isAlive() || server.isSpectator()) return;
        if (training(server)) {
            apply(server);
            return;
        }
        if (Armament.active(server) || server.getItemCooldownManager().isCoolingDown(Haki.KNOT)) {
            server.sendMessage(Text.translatable("haki.busy"), true);
            return;
        }
        var inventory = server.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            var stack = inventory.getStack(i);
            if (!stack.isOf(Haki.KNOT) || Haki.charge(stack) != Haki.MAX) continue;
            Haki.setCharge(stack, 0);
            inventory.markDirty();
            server.getItemCooldownManager().set(Haki.KNOT, DURATION);
            apply(server);
            return;
        }
        server.sendMessage(Text.translatable("haki.empty"), true);
    }
    private static void apply(ServerPlayerEntity server) {
        server.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, DURATION, 0, false, false, true));
        server.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, DURATION, 0, false, false, true));
        server.getWorld().playSound(null, server.getBlockPos(), SoundEvents.ENTITY_WARDEN_SONIC_BOOM,
                SoundCategory.PLAYERS, 0.45f, 1.5f);
        Armament.start(server, DURATION);
        Haki.notifyPlayer(server, server, Haki.MAX, 0);
    }
}
