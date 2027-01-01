package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.SkyView;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/** The same empty slot inside every inventory screen. */
@Mixin(HandledScreen.class)
abstract class SlotMixin {
    @Shadow protected Slot focusedSlot;

    @Inject(method="drawSlot",at=@At("HEAD"),cancellable=true)
    private void haki$empty(DrawContext draw,Slot slot,CallbackInfo ci) {
        if (SkyView.away(slot.getStack())) ci.cancel();
    }
    @Inject(method="drawMouseoverTooltip",at=@At("HEAD"),cancellable=true)
    private void haki$unnamed(DrawContext draw,int x,int y,CallbackInfo ci) {
        if (focusedSlot!=null && SkyView.away(focusedSlot.getStack())) ci.cancel();
    }
}
