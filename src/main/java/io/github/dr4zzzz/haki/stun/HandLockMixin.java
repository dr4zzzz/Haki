package io.github.dr4zzzz.haki.stun;

import io.github.dr4zzzz.haki.Skyfall;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.server.network.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/** Refuse to drop or offhand a mace that is in the air, and correct the client's guess. */
@Mixin(ServerPlayNetworkHandler.class)
abstract class HandLockMixin {
    @Shadow public ServerPlayerEntity player;

    @Inject(method="onPlayerAction",at=@At("HEAD"),cancellable=true)
    private void haki$lock(PlayerActionC2SPacket packet,CallbackInfo ci) {
        // Runs first on the network thread; vanilla then repeats the call on the server thread.
        if (!player.getServer().isOnThread()) return;
        switch (packet.getAction()) {
            case DROP_ITEM, DROP_ALL_ITEMS, SWAP_ITEM_WITH_OFFHAND -> {
                if (!Skyfall.locked(player,player.getMainHandStack())) return;
                player.currentScreenHandler.syncState();
                ci.cancel();
            }
            default -> {}
        }
    }
}
