package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.SkyView;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/** A thrown mace leaves an empty hotbar slot and no item name. */
@Mixin(InGameHud.class)
abstract class HotbarMixin {
    @Shadow private ItemStack currentStack;

    @Inject(method="renderHotbarItem",at=@At("HEAD"),cancellable=true)
    private void haki$empty(DrawContext draw,int x,int y,RenderTickCounter ticks,PlayerEntity player,
                            ItemStack stack,int seed,CallbackInfo ci) {
        if (SkyView.away(stack)) ci.cancel();
    }
    /** Nothing but the picture while the punch plays. The pop-up needs the HUD back for the last second. */
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private void haki$cinema(DrawContext draw,RenderTickCounter ticks,CallbackInfo ci) {
        if (io.github.dr4zzzz.haki.PunchScene.cinema()) ci.cancel();
    }
    @Inject(method="renderCrosshair",at=@At("HEAD"),cancellable=true)
    private void haki$noCrosshair(DrawContext draw,RenderTickCounter ticks,CallbackInfo ci) {
        if (io.github.dr4zzzz.haki.PunchScene.playing(net.minecraft.client.MinecraftClient.getInstance().player)) ci.cancel();
    }
    @Inject(method="renderHeldItemTooltip",at=@At("HEAD"),cancellable=true)
    private void haki$unnamed(DrawContext draw,CallbackInfo ci) {
        if (SkyView.away(currentStack)) ci.cancel();
    }
}
