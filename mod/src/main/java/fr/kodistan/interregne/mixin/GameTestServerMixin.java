package fr.kodistan.interregne.mixin;

import com.mojang.serialization.Lifecycle;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.Util;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.WorldLoader;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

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

    /**
     * No catching up: a server behind schedule runs its ticks back to back until it is on time again, and the vanilla
     * loop only gives up past 2 s late, once every 15 s. On a loaded machine the GameTest server then ran 200 ticks in
     * under a second, and every test that waits a number of ticks for something real (a chunk loaded on another thread,
     * entities seen by a lookup) failed at random (2026-12-17: hearts, hammer wave, bat). Late, the next tick is simply
     * due a tick from now, as in a game that lags.
     */
    @Inject(method = "tickServer", at = @At("HEAD"))
    private void interregne$noCatchUp(final BooleanSupplier hasTimeLeft, final CallbackInfo info)
    {
        final MinecraftServerTickAccessor server = (MinecraftServerTickAccessor) this;
        final long now = Util.getNanos();
        if (server.interregne$nextTick() < now)
        {
            server.interregne$setNextTick(now);
        }
    }

    /** {@code ./gradlew runGameTestServer -Ptests=<regex>}: only the tests whose name matches, to try one again in two minutes. */
    @ModifyVariable(method = "create", at = @At("HEAD"), argsOnly = true)
    private static Collection<TestFunction> interregne$onlyThese(final Collection<TestFunction> tests)
    {
        final String voulus = System.getProperty("interregne.gametests", "");
        final Pattern motif = Pattern.compile(voulus, Pattern.CASE_INSENSITIVE);
        return voulus.isEmpty() ? tests : tests.stream().filter(test -> motif.matcher(test.testName()).find()).toList();
    }
}
