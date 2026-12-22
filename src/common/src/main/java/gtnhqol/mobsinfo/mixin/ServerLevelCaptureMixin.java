package gtnhqol.mobsinfo.mixin;

import gtnhqol.mobsinfo.server.CodeDrops;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While drops are being simulated on this thread, nothing they spawn reaches the world. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelCaptureMixin {

    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void mobsinfo$capture(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (CodeDrops.capture(entity)) cir.setReturnValue(true);
    }
}
