package fr.kodistan.interregne.mixin;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import fr.kodistan.interregne.garrison.BuildingCaserne;
import fr.kodistan.interregne.garrison.Caserne;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * The barracks becomes a guard building ({@link BuildingCaserne}) with the knight and archer places, instead of MineColonies'
 * barracks that only spawned tower buildings. NeoForge cannot register {@code minecolonies:barracks} again, so its entry is
 * rewired as it is built: the hut block stays MineColonies'. No druid (not sold), no minimum stock and no spies (raids are
 * off), no beds (guards never sleep here). Runs on both sides, like the entry itself.
 */
@Mixin(value = BuildingEntry.class, remap = false)
public abstract class BuildingEntryMixin
{
    @Shadow
    @Final
    private ResourceLocation registryName;

    @Shadow
    @Final
    @Mutable
    private BiFunction<IColony, BlockPos, IBuilding> buildingProducer;

    @Shadow
    @Final
    @Mutable
    private Supplier<BiFunction<IColonyView, BlockPos, IBuildingView>> buildingViewProducer;

    @Shadow
    private List<BuildingEntry.ModuleProducer> buildingModuleProducers;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void interregne$caserne(final CallbackInfo ci)
    {
        if (!"minecolonies".equals(registryName.getNamespace()) || !Caserne.ID.equals(registryName.getPath()))
        {
            return;
        }
        buildingProducer = BuildingCaserne::new;
        buildingViewProducer = () -> BuildingCaserne.View::new;
        final List<BuildingEntry.ModuleProducer> modules = new ArrayList<>();
        modules.add(BuildingModules.KNIGHT_BARRACKS_WORK);
        modules.add(BuildingModules.RANGER_BARRACKS_WORK);
        modules.add(BuildingModules.GUARD_TOOL);
        modules.add(BuildingModules.GUARD_ENTITY_LIST);
        modules.add(BuildingModules.GUARD_SETTINGS);
        modules.add(BuildingModules.STATS_MODULE);
        buildingModuleProducers = modules;
    }
}
