package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.Skyfall;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/** Do not predict a drop the server is going to refuse. */
@Mixin(ClientPlayerEntity.class)
abstract class DropMixin {
    @Inject(method="dropSelectedItem",at=@At("HEAD"),cancellable=true)
    private void haki$keep(boolean all,CallbackInfoReturnable<Boolean> ci) {
        var player=(ClientPlayerEntity)(Object)this;
        if (Skyfall.locked(player,player.getMainHandStack())) ci.setReturnValue(false);
    }
}
