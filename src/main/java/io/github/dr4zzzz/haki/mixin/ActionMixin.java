package io.github.dr4zzzz.haki.mixin;

import io.github.dr4zzzz.haki.*;
import net.minecraft.entity.Entity;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(MinecraftClient.class)
abstract class ActionMixin {
    @Inject(method="hasOutline",at=@At("HEAD"),cancellable=true)
    private void haki$aim(Entity e,CallbackInfoReturnable<Boolean> ci) {
        if(SkyView.color(e)>=0) ci.setReturnValue(true);
    }
    @Inject(method="doAttack",at=@At("HEAD"),cancellable=true)
    private void haki$noAttack(CallbackInfoReturnable<Boolean> ci) {
        SkyView.confirm();
        if (SkyView.busy() || Ritual.rooted(MinecraftClient.getInstance().player)) ci.setReturnValue(false);
    }
    @Inject(method="doItemUse",at=@At("HEAD"),cancellable=true)
    private void haki$noUse(CallbackInfo ci) {
        if (SkyView.busy() || SkyView.spent() || Ritual.rooted(MinecraftClient.getInstance().player)) ci.cancel();
    }
    // Entities and blocks have already had their turn when the held item is used.
    @Inject(method="doItemUse",at=@At(value="INVOKE",target="Lnet/minecraft/client/network/ClientPlayerInteractionManager;interactItem(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/util/Hand;)Lnet/minecraft/util/ActionResult;"),cancellable=true)
    private void haki$throw(CallbackInfo ci) {
        if (SkyView.use()) ci.cancel();
    }
    @Inject(method="handleBlockBreaking",at=@At("HEAD"),cancellable=true)
    private void haki$noMining(boolean down,CallbackInfo ci) {
        if (SkyView.busy() || Ritual.rooted(MinecraftClient.getInstance().player)) ci.cancel();
    }
}
