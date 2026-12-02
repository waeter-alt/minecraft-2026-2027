package fr.kodistan.interregne.mixin;

import com.mojang.serialization.Lifecycle;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.WorldLoader;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The GameTest server builds its world from the flat preset alone and ignores the dimensions of the data packs, where
 * a normal server adds them. Our arena dimensions (interregne:arene_*) are added back so the arena GameTests run in
 * them. Only loaded by the GameTest server.
 */
@Mixin(GameTestServer.class)
public abstract class GameTestServerMixin
{
    @Redirect(method = "lambda$create$1", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/level/levelgen/WorldDimensions;bake(Lnet/minecraft/core/Registry;)Lnet/minecraft/world/level/levelgen/WorldDimensions$Complete;"))
    private static WorldDimensions.Complete interregne$withOurDimensions(final WorldDimensions dimensions, final Registry<LevelStem> empty,
      final LevelSettings settings, final WorldLoader.DataLoadContext context)
    {
        final MappedRegistry<LevelStem> ours = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        context.datapackDimensions().registryOrThrow(Registries.LEVEL_STEM).holders()
          .filter(stem -> InterregneMod.MODID.equals(stem.key().location().getNamespace()))
          .forEach(stem -> ours.register(stem.key(), stem.value(), RegistrationInfo.BUILT_IN));
        return dimensions.bake(ours.freeze());
    }
}
