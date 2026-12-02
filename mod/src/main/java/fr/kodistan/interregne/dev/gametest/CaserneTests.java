package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.core.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.core.colony.buildings.modules.GuardBuildingModule;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.garrison.BuildingCaserne;
import fr.kodistan.interregne.garrison.Caserne;
import fr.kodistan.interregne.garrison.Garrison;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.util.constant.TypeConstants;

import java.lang.reflect.Proxy;
import java.util.List;

/**
 * The barracks is one guard building (point 15), built the way MineColonies builds it ({@code BuildingEntry.produceBuilding})
 * so the registry swap of {@code BuildingEntryMixin} is what is tested. The GameTest server has no colony: the barracks sits
 * in a stand-in colony that answers every call with an empty value. Guards walking, assaults and their return need a real
 * colony and are left to a scenario or a playtest, and so is loading a barracks saved before
 * (its full save goes through the colony's request system, which a stand-in cannot fake).
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class CaserneTests
{
    private CaserneTests()
    {
    }

    /** Any interface, every call answered with nothing (a nested interface answered by another stand-in). */
    @SuppressWarnings("unchecked")
    private static <T> T stub(final Class<T> type)
    {
        return (T) Proxy.newProxyInstance(CaserneTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            final Class<?> returned = method.getReturnType();
            return switch (method.getName())
            {
                case "getID" -> 9301;
                case "getDimension" -> Level.OVERWORLD;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString", "getName" -> "colonie-test-caserne";
                default -> returned == boolean.class ? false
                  : returned == int.class ? 0 : returned == long.class ? 0L : returned == double.class ? 0.0 : returned == float.class ? 0f
                  : returned == List.class ? List.of()
                  // A real token (saved with the building), a stand-in of the type asked for by a generic getter
                  : returned == IToken.class ? StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN)
                  : args != null && args.length > 1 && args[args.length - 1] instanceof TypeToken<?> token && token.getRawType().isInterface()
                    ? stub(token.getRawType())
                  : returned.isInterface() && returned.getName().startsWith("com.minecolonies") ? stub(returned) : null;
            };
        });
    }

    private static IBuilding barracks(final int level)
    {
        final IBuilding building = ModBuildings.barracks.get().produceBuilding(new BlockPos(100, 64, 100), stub(IColony.class));
        building.setBuildingLevel(level);
        // Set by the hut block in a real colony; a save needs it
        building.setRotationMirror(com.ldtteam.structurize.api.RotationMirror.NONE);
        return building;
    }

    private static int places(final IBuilding building)
    {
        int places = 0;
        for (final GuardBuildingModule module : building.getModulesByType(GuardBuildingModule.class))
        {
            places = Math.max(places, module.getModuleMax());
        }
        return places;
    }

    private static void check(final GameTestHelper helper, final boolean ok, final String what)
    {
        if (!ok)
        {
            helper.fail(what);
        }
    }

    /** MineColonies' barracks entry now makes our guard building, with a légionnaire and an archère pool and nothing else hiring. */
    @GameTest(template = "empty")
    public static void barracksIsAGuardBuilding(final GameTestHelper helper)
    {
        final IBuilding building = barracks(1);
        check(helper, building instanceof BuildingCaserne, "the barracks entry must make a BuildingCaserne, got " + building.getClass().getName());
        check(helper, building instanceof AbstractBuildingGuards, "a guard's AI drops its job outside an AbstractBuildingGuards");
        final List<GuardBuildingModule> modules = building.getModulesByType(GuardBuildingModule.class);
        check(helper, modules.size() == 2, "two guard pools (légionnaires, archères), got " + modules.size());
        check(helper, modules.stream().anyMatch(m -> m.getJobEntry() == Garrison.job(Garrison.LEGIONNAIRE))
          && modules.stream().anyMatch(m -> m.getJobEntry() == Garrison.job(Garrison.ARCHERE)), "one pool per kind");
        check(helper, Caserne.is(building), "Caserne.is must know it");
        helper.succeed();
    }

    /**
     * Structurize reads our merged barracks in place of MineColonies' (StructurePacksMixin): one blueprint, its raw bytes and the
     * folder listing all show the four towers and no tower hut, in Medieval Spruce and in Nordic (box grown for its towers).
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void mergedBlueprintIsRead(final GameTestHelper helper)
    {
        final var provider = helper.getLevel().registryAccess();
        com.ldtteam.structurize.storage.StructurePacks.waitUntilFinishedLoading();
        check(helper, com.ldtteam.structurize.storage.StructurePacks.getStructurePack("Medieval Spruce") != null, "the Medieval Spruce pack is not loaded");
        final var tower = com.minecolonies.api.blocks.ModBlocks.blockHutBarracksTower;
        for (int level = 1; level <= 5; level++)
        {
            final var blueprint = com.ldtteam.structurize.storage.StructurePacks.getBlueprint("Medieval Spruce", "military/barracks" + level + ".blueprint", provider);
            check(helper, blueprint != null, "barracks" + level + " does not load");
            check(helper, blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).getBlock() == com.minecolonies.api.blocks.ModBlocks.blockHutBarracks,
              "barracks" + level + ": the anchor must be the barracks hut");
            check(helper, blueprint.getBlockInfoAsList().stream().noneMatch(info -> info.getState().getBlock() == tower), "barracks" + level + ": a tower hut is left");
        }
        final var listed = com.ldtteam.structurize.storage.StructurePacks.getBlueprints("Medieval Spruce", "military", provider).stream()
          .filter(b -> b.getFileName().equals("barracks1")).findFirst().orElse(null);
        check(helper, listed != null && listed.getBlockInfoAsList().stream().noneMatch(info -> info.getState().getBlock() == tower),
          "the folder listing (catalogue) must show the merged barracks");
        final byte[] data = com.ldtteam.structurize.storage.StructurePacks.getBlueprintData("Medieval Spruce", "military/barracks1.blueprint");
        try (var in = Caserne.class.getResourceAsStream("/interregne_caserne/medievalspruce/military/barracks1.blueprint"))
        {
            check(helper, in != null && java.util.Arrays.equals(in.readAllBytes(), data), "the bytes sent to clients must be the merged file");
        }
        catch (final java.io.IOException e)
        {
            helper.fail(e.toString());
        }
        final var nordic = com.ldtteam.structurize.storage.StructurePacks.getBlueprint("Nordic Spruce", "military/barracks5.blueprint", provider);
        check(helper, nordic != null && nordic.getBlockInfoAsList().stream().noneMatch(info -> info.getState().getBlock() == tower),
          "Nordic Spruce (tower out of MineColonies' box) must read its merged barracks too");
        final var cavern = com.ldtteam.structurize.storage.StructurePacks.getBlueprint("Cavern", "military/default/barracks5.blueprint", provider);
        check(helper, cavern != null && cavern.getBlockInfoAsList().stream().noneMatch(info -> info.getState().getBlock() == tower),
          "Cavern (barracks in a subfolder) must read its merged barracks too");
        helper.succeed();
    }

    /** Level 1 → 8 places, level 2 → 16, up to 40 at level 5; and the claim follows the level alone. */
    @GameTest(template = "empty")
    public static void placesByLevel(final GameTestHelper helper)
    {
        check(helper, places(barracks(1)) == 8, "level 1: 8 places, got " + places(barracks(1)));
        check(helper, places(barracks(2)) == 16, "level 2: 16 places, got " + places(barracks(2)));
        check(helper, places(barracks(5)) == 40, "level 5: 40 places, got " + places(barracks(5)));
        check(helper, places(barracks(0)) == 0, "not built: no place");
        check(helper, barracks(1).getClaimRadius(1) == Caserne.claimRadius(1) && barracks(5).getClaimRadius(5) == Caserne.claimRadius(5),
          "claim radius from Caserne.RAYON_REVENDICATION");
        helper.succeed();
    }
}
