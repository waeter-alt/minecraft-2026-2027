package fr.kodistan.interregne.mixin.client;

import com.minecolonies.core.client.gui.WindowReactivateBuilding;
import com.minecolonies.core.client.gui.WindowSuggestBuildTool;
import com.minecolonies.core.client.gui.WindowSupplyStory;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Where an old window was opened.
 */
@Mixin(value = {WindowReactivateBuilding.class, WindowSuggestBuildTool.class, WindowSupplyStory.class}, remap = false)
public interface AnciennePositionAccessor
{
    @Accessor("pos")
    BlockPos interregne$pos();
}
