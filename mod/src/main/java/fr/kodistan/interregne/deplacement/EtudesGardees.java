package fr.kodistan.interregne.deplacement;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.terrain.SolAuto;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * L'étude du sol d'arrivée sert trois fois : à l'accord donné au joueur, à sa vérification et à la pose. Sur un vrai relief elle
 * prenait la moitié de l'arrêt du serveur. Elle est reprise tant que le terrain qu'elle a lu et les bâtiments de la ville sont les
 * mêmes ; sinon elle est refaite.
 */
final class EtudesGardees
{
    private static final int MAX = 8;
    /** Au-delà, ce qui change sous la surface sans se voir du dessus compterait trop. */
    private static final int GARDE = SolAuto.GARDE;

    private record Cle(ResourceKey<Level> monde, int ville, BlockPos arrivee, List<BlockPos> partis, String pack, String chemin, RotationMirror sens)
    {
    }

    private record Gardee(SolAuto.Etude etude, long tick, long empreinte)
    {
    }

    private static final Map<Cle, Gardee> GARDEES = new LinkedHashMap<>(MAX, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<Cle, Gardee> eldest)
        {
            return size() > MAX;
        }
    };

    private EtudesGardees()
    {
    }

    /** @param sansEux la ville sans l'ensemble déplacé */
    static SolAuto.Etude etudier(final ServerLevel level, final IColony ville, final IColony sansEux, final List<IBuilding> ensemble, final Blueprint plan,
      final BlockPos arrivee, final RotationMirror sens)
    {
        final IBuilding racine = ensemble.getFirst();
        final Cle cle = new Cle(level.dimension(), ville.getID(), arrivee.immutable(), ensemble.stream().map(IBuilding::getPosition).toList(),
          racine.getStructurePack(), racine.getBlueprintPath(), sens);
        final Gardee gardee = GARDEES.get(cle);
        final long tick = level.getGameTime();
        if (gardee != null && tick - gardee.tick() <= GARDE && tick >= gardee.tick() && gardee.empreinte() == empreinte(level, sansEux, gardee.etude().carte()))
        {
            return gardee.etude();
        }
        final SolAuto.Etude etude = SolAuto.etudier(level, sansEux, plan, racine.getStructurePack(), racine.getBlueprintPath(), arrivee, sens);
        GARDEES.put(cle, new Gardee(etude, tick, empreinte(level, sansEux, etude.carte())));
        return etude;
    }

    static void oublier()
    {
        GARDEES.clear();
    }

    /** La surface de tout ce que l'étude a lu, et les autres bâtiments. */
    private static long empreinte(final ServerLevel level, final IColony sansEux, final Sol.Carte carte)
    {
        long h = 17;
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = carte.minX(); x < carte.minX() + carte.largeur(); x++)
        {
            for (int z = carte.minZ(); z < carte.minZ() + carte.profondeur(); z++)
            {
                final int haut = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                final int plein = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                h = h * 31 + haut;
                h = h * 31 + plein;
                h = h * 31 + Block.getId(level.getBlockState(p.set(x, haut - 1, z)));
                h = h * 31 + Block.getId(level.getBlockState(p.set(x, plein - 1, z)));
            }
        }
        for (final IBuilding b : sansEux.getBuildingManager().getBuildings().values())
        {
            h += (b.getPosition().asLong() * 31 + b.getBuildingLevel()) * 0x9E3779B97F4A7C15L;
        }
        return h;
    }
}
