package fr.kodistan.interregne.deplacement;

import com.ldtteam.structurize.blocks.ModBlocks;
import com.minecolonies.api.blocks.AbstractBlockMinecoloniesGrave;
import com.minecolonies.api.blocks.AbstractBlockMinecoloniesRack;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.colony.buildingextensions.PlantationField;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingBeekeeper;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingFlorist;
import fr.kodistan.interregne.economy.RegionalBanks;
import fr.kodistan.interregne.region.BuildingDepotRegional;
import fr.kodistan.interregne.region.DepotDecor;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ChangeOverTimeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Les blocs que le joueur a ajoutés ou changés dans un bâtiment. Ils le suivront ; on l'en avertit. Ce que le jeu, MineColonies
 * ou le mod posent d'eux-mêmes ne compte pas : une alerte à chaque déplacement apprendrait à ne plus la lire.
 */
public final class BlocsDuJoueur
{
    /** Un producteur du mod : ce bloc, à cette place, est-il de lui ? */
    private interface Producteur
    {
        boolean pose(BlockPos pos, BlockState etat);
    }

    private BlocsDuJoueur()
    {
    }

    /**
     * Une porte ou un lit compte pour un. Trié du bas vers le haut.
     *
     * @throws CaptureBatiment.PlanIntrouvable si le plan manque
     */
    public static List<BlockPos> chercher(final ServerLevel level, final List<IBuilding> ensemble)
    {
        final CaptureBatiment.Masque masque = CaptureBatiment.Masque.lire(level, ensemble);
        final List<Producteur> producteurs = producteurs(level, ensemble);
        final List<BlockPos> trouves = new ArrayList<>();
        for (final BlockPos p : masque.prises())
        {
            final BlockState monde = level.getBlockState(p);
            if (masque.huttes.contains(p) || secondeMoitie(monde) || Terrain.natural(monde) || Terrain.clearable(level, p, monde) || change(monde)
                  || pareil(monde, masque.prevuReel(p)) || producteurs.stream().anyMatch(q -> q.pose(p, monde))
                  || masque.resteDAvant(p, prevu -> pareil(monde, prevu)))
            {
                continue;
            }
            trouves.add(p);
        }
        trouves.sort(Comparator.naturalOrder());
        return trouves;
    }

    private static boolean secondeMoitie(final BlockState s)
    {
        return s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER
                 || s.getBlock() instanceof BedBlock && s.getValue(BedBlock.PART) == BedPart.HEAD;
    }

    /** Ce qui vient tout seul : pousses, terre labourée, feu, tombe d'un habitant. */
    private static boolean change(final BlockState s)
    {
        final Block b = s.getBlock();
        return b instanceof BushBlock || b instanceof StemBlock || b instanceof GrowingPlantBlock || b instanceof FarmBlock || b instanceof BaseFireBlock
                 || b instanceof AbstractBlockMinecoloniesGrave;
    }

    private static boolean pareil(final BlockState monde, @Nullable final BlockState prevu)
    {
        if (prevu == null)
        {
            return false;
        }
        final Block a = monde.getBlock();
        final Block b = prevu.getBlock();
        return a == b || range(a) && range(b) || a instanceof AbstractCauldronBlock && b instanceof AbstractCauldronBlock
                 || a instanceof ChangeOverTimeBlock<?> && b instanceof ChangeOverTimeBlock<?> && WeatheringCopper.getFirst(a) == WeatheringCopper.getFirst(b)
                 || prevu.is(ModBlocks.blockFluidSubstitution.get()) && !monde.getFluidState().isEmpty();
    }

    /** MineColonies pose ses étagères à la place des coffres du plan. */
    private static boolean range(final Block b)
    {
        return b instanceof ChestBlock || b instanceof AbstractBlockMinecoloniesRack<?>;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Ce que le mod pose lui-même, un producteur par règle

    private static List<Producteur> producteurs(final ServerLevel level, final List<IBuilding> ensemble)
    {
        final List<Producteur> tous = new ArrayList<>();
        // Vault et MinePiles : le tas d'or de la banque et de la mine à couronnes
        tous.add((p, s) -> s.is(RegionalBanks.HOARD.get()));
        for (final IBuilding b : ensemble)
        {
            if (b instanceof BuildingDepotRegional depot)
            {
                final Set<BlockPos> decor = DepotDecor.positions(level, depot);
                tous.add((p, s) -> decor.contains(p));
            }
            if (b instanceof BuildingFlorist fleuriste)
            {
                final Set<BlockPos> fleurs = new HashSet<>();
                fleuriste.getPlantGround().forEach(sol -> fleurs.add(sol.above()));
                tous.add((p, s) -> fleurs.contains(p));
            }
        }
        // Apiary : ses ruches sont autour du rucher, donc parfois dans la cour d'un voisin ; ses fleurs sont de la végétation
        final Set<BlockPos> ruches = new HashSet<>();
        ensemble.getFirst().getColony().getBuildingManager().getBuildings().values().stream().filter(BuildingBeekeeper.class::isInstance)
          .forEach(b -> ruches.addAll(((BuildingBeekeeper) b).getHives()));
        tous.add((p, s) -> s.getBlock() instanceof BeehiveBlock && ruches.contains(p));
        final Set<BlockPos> plantations = new HashSet<>();
        ensemble.getFirst().getColony().getBuildingManager().getBuildingExtensions(e -> e instanceof PlantationField)
          .forEach(e -> ((PlantationField) e).getWorkingPositions().forEach(q -> plantations.add(q.atY(0))));
        // Plantations : seulement ce qui y pousse et que rien au-dessus ne reconnaît déjà
        tous.add((p, s) -> plantations.contains(p.atY(0)) && (s.is(Blocks.COCOA) || s.is(Blocks.CHORUS_PLANT) || s.is(Blocks.CHORUS_FLOWER)
                                                                || s.is(Blocks.VINE) || s.is(Blocks.GLOW_LICHEN)));
        // Forest (pousses, terre grossière) et WaterSeal (terre) ne posent que du terrain et de la végétation
        return tous;
    }
}
