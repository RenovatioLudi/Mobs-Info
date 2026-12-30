package gtnhqol.mobsinfo.mixin;

import net.minecraft.world.level.storage.loot.functions.ExplorationMapFunction;
import org.spongepowered.asm.mixin.Mixin;
//#if >=26.3
import gtnhqol.mobsinfo.server.WorldSearch;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

/**
 * From 26.3 an exploration map first looks up the structure it is made in, which loads chunks and marks it as found.
 * Older versions have no such step, so the mixin is empty there.
 */
@Mixin(ExplorationMapFunction.class)
public abstract class ExplorationMapSearchMixin {

    //#if >=26.3
    @Inject(method = "claimStructureAt", at = @At("HEAD"), cancellable = true)
    private void mobsinfo$noStructureClaim(CallbackInfo ci) {
        if (WorldSearch.off()) ci.cancel();
    }
    //#endif
}
