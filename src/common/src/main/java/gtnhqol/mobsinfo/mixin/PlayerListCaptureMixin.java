package gtnhqol.mobsinfo.mixin;

import gtnhqol.mobsinfo.server.CodeDrops;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A mod that announces a drop must not announce the simulated ones. */
@Mixin(PlayerList.class)
public abstract class PlayerListCaptureMixin {

    @Inject(method = "broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Ljava/util/function/Function;Z)V",
            at = @At("HEAD"), cancellable = true)
    private void mobsinfo$capture(CallbackInfo ci) {
        if (CodeDrops.simulating()) ci.cancel();
    }
}
