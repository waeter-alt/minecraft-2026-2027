package fr.kodistan.interregne.mixin;

import com.minecolonies.core.blocks.MinecoloniesCropBlock;
import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A farm yields its crop whatever the biome (Farms), so a field sown with that crop must hold it too: MineColonies'
 * vegetables no longer wither outside their biome (rice in plains broke as soon as a neighbour changed). Planting one by
 * hand still asks for the right biome, as MineColonies wrote it.
 */
@Mixin(value = MinecoloniesCropBlock.class, remap = false)
public abstract class MinecoloniesCropBlockMixin
{
    @Redirect(method = "canSurvive", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Holder;is(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean interregne$anyBiome(final Holder<Biome> biome, final TagKey<Biome> preferred)
    {
        return true;
    }
}
