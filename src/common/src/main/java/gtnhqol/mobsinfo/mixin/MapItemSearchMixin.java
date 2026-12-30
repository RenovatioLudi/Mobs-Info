package gtnhqol.mobsinfo.mixin;

import gtnhqol.mobsinfo.server.WorldSearch;
import net.minecraft.world.item.MapItem;
//#if >=1.21.1
import net.minecraft.world.level.saveddata.maps.MapId;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A map made while {@link WorldSearch} is off gets an id that names no saved map, so the world stores nothing. */
@Mixin(MapItem.class)
public abstract class MapItemSearchMixin {

    @Inject(method = "createNewSavedData", at = @At("HEAD"), cancellable = true)
    //#if >=1.21.1
    private static void mobsinfo$noSavedMap(CallbackInfoReturnable<MapId> cir) {
        if (WorldSearch.off()) cir.setReturnValue(new MapId(-1));
    }
    //#else
    private static void mobsinfo$noSavedMap(CallbackInfoReturnable<Integer> cir) {
        if (WorldSearch.off()) cir.setReturnValue(-1);
    }
    //#endif
}
