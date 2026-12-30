package fr.kodistan.interregne.client.dev;

import com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.tileentities.AbstractTileEntityPlantationField;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingTownHall;
import com.minecolonies.core.tileentities.TileEntityDecorationController;
import fr.kodistan.interregne.client.catalogue.StyleScreen;
import fr.kodistan.interregne.client.colony.NomVilleScreen;
import fr.kodistan.interregne.client.colony.QuestionScreen;
import fr.kodistan.interregne.client.hut.DecorationScreen;
import fr.kodistan.interregne.client.hut.DrapeauScreen;
import fr.kodistan.interregne.client.hut.RenommerScreen;
import fr.kodistan.interregne.client.hut.TravauxScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.Comparator;
import java.util.List;

/**
 * UiShot {@code remplacants}: the screens that took the place of the last MineColonies windows (retour S2), and those very
 * windows asked for ({@code ancien-…}): the guard must put ours up, or leave the game's view alone.
 */
public final class RemplacantsShots
{
    private RemplacantsShots()
    {
    }

    public static void add(final List<UiScenarios.Target> targets, final IColonyView colony)
    {
        final Minecraft mc = Minecraft.getInstance();
        final IBuildingView hutte = colony.getBuildings().stream().filter(b -> b != colony.getTownHall() && b.getBuildingLevel() > 0)
          .min(Comparator.comparing(b -> b.getPosition().asLong())).orElseThrow();
        targets.add(new UiScenarios.Target("travaux", 10, () -> TravauxScreen.open(hutte, null)));
        targets.add(new UiScenarios.Target("travaux-demolir", 10, () -> {
            TravauxScreen.open(hutte, null);
            ((TravauxScreen) mc.screen).confirmer();
        }));
        targets.add(new UiScenarios.Target("travaux-hotel", 10, () -> TravauxScreen.open(colony.getTownHall(), null)));
        targets.add(new UiScenarios.Target("renommer", 10, () -> RenommerScreen.batiment(hutte, null)));
        targets.add(new UiScenarios.Target("renommer-ville", 10, () -> RenommerScreen.ville(colony, null)));
        targets.add(new UiScenarios.Target("style-changer", 60, () -> mc.setScreen(StyleScreen.changer("Style de la ville", colony.getStructurePack(), null, () -> { }))));
        for (final int motif : new int[] {0, 3})
        {
            targets.add(new UiScenarios.Target("drapeau-" + motif, 10,
              () -> mc.setScreen(DrapeauScreen.pourUiShot((BuildingTownHall.View) colony.getTownHall(), null, motif))));
        }
        targets.add(new UiScenarios.Target("question", 10, () -> mc.setScreen(new QuestionScreen("Bâtiment à l'abandon", "Il garde son niveau.", "Remettre en service", () -> { }))));
        targets.add(new UiScenarios.Target("ville-deja", 10, () -> NomVilleScreen.dejaUneVille(mc.player.blockPosition(), colony.getName())));
        final BlockPos decoration = proche(TileEntityDecorationController.class);
        if (decoration != null)
        {
            targets.add(new UiScenarios.Target("decoration", 40, () -> DecorationScreen.decoration(decoration)));
        }
        final BlockPos champ = proche(AbstractTileEntityPlantationField.class);
        if (champ != null)
        {
            targets.add(new UiScenarios.Target("champ", 40, () -> DecorationScreen.champ((AbstractTileEntityPlantationField) mc.level.getBlockEntity(champ))));
        }
        targets.add(new UiScenarios.Target("ancien-reparer", 10, () -> new com.minecolonies.core.client.gui.WindowBuildBuilding(colony, hutte).open(),
          screen -> screen instanceof TravauxScreen));
        targets.add(new UiScenarios.Target("ancien-renommer", 10, () -> new com.minecolonies.core.client.gui.WindowHutNameEntry(hutte).open(),
          screen -> screen instanceof RenommerScreen));
    }

    /** The closest block of this kind with a plan of its own, in the chunks around the player. */
    private static BlockPos proche(final Class<? extends BlockEntity> type)
    {
        final Minecraft mc = Minecraft.getInstance();
        final BlockPos ici = mc.player.blockPosition();
        BlockPos best = null;
        for (int cx = (ici.getX() >> 4) - 12; cx <= (ici.getX() >> 4) + 12; cx++)
        {
            for (int cz = (ici.getZ() >> 4) - 12; cz <= (ici.getZ() >> 4) + 12; cz++)
            {
                final LevelChunk chunk = mc.level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null)
                {
                    continue;
                }
                for (final BlockEntity each : chunk.getBlockEntities().values())
                {
                    if (type.isInstance(each) && each instanceof IBlueprintDataProviderBE plan && !plan.getBlueprintPath().isEmpty()
                          && (best == null || each.getBlockPos().distSqr(ici) < best.distSqr(ici)))
                    {
                        best = each.getBlockPos();
                    }
                }
            }
        }
        return best;
    }
}
