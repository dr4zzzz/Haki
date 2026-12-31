package io.github.dr4zzzz.haki;

import java.util.List;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/** A renderer test only. Charge belongs to this stack, independent of player unlocks. */
final class KnotTester extends Item {
    KnotTester() { super(new Settings().maxCount(1)); }

    private static Text percentage(ItemStack stack) {
        return Text.translatable("haki.tester.charge", Haki.charge(stack) + "%");
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> lines, TooltipType type) {
        lines.add(percentage(stack).copy().formatted(Formatting.GOLD));
        lines.add(Text.translatable("haki.tester.controls").formatted(Formatting.GRAY));
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (!world.isClient()) {
            int step = player.isSneaking() ? 0 : (Haki.charge(stack) / 25 + 1) % 5;
            stack.set(Haki.CHARGE, step * 25);
            stack.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(step));
            player.getInventory().markDirty();
            player.sendMessage(percentage(stack), true);
        }
        return TypedActionResult.success(stack, world.isClient());
    }
}
