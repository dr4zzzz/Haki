package io.github.dr4zzzz.haki.stun;

import io.github.dr4zzzz.haki.Skyfall;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.*;
import net.minecraft.util.collection.DefaultedList;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/** No click, number key or shift-click may move a mace that is in the air. */
@Mixin(ScreenHandler.class)
abstract class SlotLockMixin {
    @Shadow @Final public DefaultedList<Slot> slots;

    @Inject(method="onSlotClick",at=@At("HEAD"),cancellable=true)
    private void haki$lock(int index,int button,SlotActionType action,PlayerEntity player,CallbackInfo ci) {
        boolean clicked=index>=0 && index<slots.size() && Skyfall.locked(player,slots.get(index).getStack());
        boolean swapped=action==SlotActionType.SWAP && button>=0 && button<player.getInventory().size()
                && Skyfall.locked(player,player.getInventory().getStack(button));
        if (clicked || swapped) ci.cancel();
    }
}
