package gtnhqol.mobsinfo.mixin;

import gtnhqol.mobsinfo.server.CodeDrops;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The same for a message sent to one player. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerCaptureMixin {

    @Inject(method = "sendSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("HEAD"), cancellable = true)
    private void mobsinfo$capture(CallbackInfo ci) {
        if (CodeDrops.simulating()) ci.cancel();
    }
}
