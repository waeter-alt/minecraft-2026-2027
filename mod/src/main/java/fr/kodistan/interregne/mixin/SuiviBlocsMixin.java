package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.deplacement.Suivi;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Un bloc change pendant qu'un bâtiment se prépare à partir : voir {@link Suivi}. */
@Mixin(LevelChunk.class)
public abstract class SuiviBlocsMixin
{
    @Shadow
    @Final
    Level level;

    @Inject(method = "setBlockState", at = @At("HEAD"))
    private void interregne$suivre(final BlockPos pos, final BlockState etat, final boolean pousse, final CallbackInfoReturnable<BlockState> cir)
    {
        Suivi.bloc(level, pos);
    }
}
