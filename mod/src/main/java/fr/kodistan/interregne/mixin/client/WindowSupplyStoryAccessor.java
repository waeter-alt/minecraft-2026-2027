package fr.kodistan.interregne.mixin.client;

import com.minecolonies.core.client.gui.WindowSupplyStory;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The starting camp or ship whose story is skipped.
 */
@Mixin(value = WindowSupplyStory.class, remap = false)
public interface WindowSupplyStoryAccessor
{
    @Accessor("type")
    String interregne$type();

    @Accessor("hand")
    InteractionHand interregne$hand();
}
