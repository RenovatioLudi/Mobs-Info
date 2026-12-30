package gtnhqol.mobsinfo.mixin;

import com.mojang.datafixers.util.Pair;
import gtnhqol.mobsinfo.server.WorldSearch;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** For mods that ask the generator directly. */
@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorSearchMixin {

    @Inject(method = "findNearestMapStructure", at = @At("HEAD"), cancellable = true)
    private void mobsinfo$noStructureSearch(ServerLevel level, HolderSet<Structure> wanted, BlockPos origin, int radius,
            boolean skipKnown, CallbackInfoReturnable<Pair<BlockPos, Holder<Structure>>> cir) {
        if (!WorldSearch.off()) return;
        //#if >=26.3
        // this generator check comes after the hook
        if (!level.getServer().getWorldGenSettings().options().generateStructures()) {
            cir.setReturnValue(null);
            return;
        }
        //#endif
        cir.setReturnValue(wanted.size() == 0 ? null : Pair.of(BlockPos.ZERO, wanted.get(0)));
    }
}
