package fr.kodistan.interregne.mixin.client;

import com.minecolonies.core.client.gui.WindowSuggestBuildTool;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The hut set down by hand.
 */
@Mixin(value = WindowSuggestBuildTool.class, remap = false)
public interface WindowSuggestBuildToolAccessor
{
    @Accessor("building")
    BlockState interregne$building();
}
