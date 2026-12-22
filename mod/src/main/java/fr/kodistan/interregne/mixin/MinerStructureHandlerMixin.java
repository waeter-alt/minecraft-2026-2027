package fr.kodistan.interregne.mixin;

import com.minecolonies.core.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.core.entity.ai.workers.AbstractEntityAIStructure;
import com.minecolonies.core.entity.ai.workers.util.BuildingStructureHandler;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * The miner's galleries and shaft need no material: planks, fences, ladders, torches and stone are found on the spot
 * (Duncan, 2026-12-22). Blocks are still mined with their drops; only the placed ones ask for nothing.
 */
@Mixin(value = BuildingStructureHandler.class, remap = false)
public abstract class MinerStructureHandlerMixin
{
    @Shadow
    @Final
    private AbstractEntityAIStructure<?, ?> structureAI;

    @Inject(method = "hasRequiredItems", at = @At("HEAD"), cancellable = true)
    private void interregne$minerNeedsNothing(final List<ItemStack> requiredItems, final CallbackInfoReturnable<Boolean> cir)
    {
        if (structureAI.building instanceof BuildingMiner)
        {
            cir.setReturnValue(true);
        }
    }
}
