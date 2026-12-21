package fr.kodistan.interregne.terrain;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

/**
 * La règle commune au client (aperçu, T3) et au serveur (terrassement, T2) : chacun fournit ses propres boîtes de
 * bâtiments, la règle est la même.
 */
public final class RegleSol
{
    /**
     * Part des colonnes du plan (en %) qui doivent avoir de l'eau à P ou dessous pour qu'il soit « fait pour l'eau » : un
     * abreuvoir ou un puits de deux blocs ne coupe pas le sol automatique (partie j1 : la dalle de l'hôtel de ville Forteresse
     * flottait à cause de 2 blocs d'eau décoratifs).
     */
    public static final int EAU_DU_PLAN_POUR_CENT = 15;

    private RegleSol()
    {
    }

    /** Le rectangle XZ d'un plan au niveau max. */
    public static Sol.Emprise emprise(final BoundingBox max)
    {
        return new Sol.Emprise(max.minX(), max.minZ(), max.maxX(), max.maxZ());
    }

    /**
     * Intouchable = hors de la ville, ou dans la boîte au niveau max d'un AUTRE bâtiment élargie d'un bloc.
     *
     * @param dansLaVille    vrai si la colonne peut être écrite côté ville (seuls x et z comptent, y = 0). Null : aucune
     *                       limite de ville. Pour un hôtel de ville (la ville n'existe pas encore), l'appelant passe
     *                       « pas dans le territoire d'une AUTRE ville » (arbitrage, point 3)
     * @param boitesVoisines boîtes des autres bâtiments, telles quelles (l'élargissement d'un bloc est fait ici)
     */
    public static SondeSol.Intouchable intouchable(@Nullable final Predicate<BlockPos> dansLaVille, final List<BoundingBox> boitesVoisines)
    {
        final List<BoundingBox> boites = List.copyOf(boitesVoisines);
        return (x, z) -> {
            for (final BoundingBox b : boites)
            {
                if (x >= b.minX() - 1 && x <= b.maxX() + 1 && z >= b.minZ() - 1 && z <= b.maxZ() + 1)
                {
                    return true;
                }
            }
            return dansLaVille != null && !dansLaVille.test(new BlockPos(x, 0, z));
        };
    }

    /**
     * Un plan fait pour l'eau (ferme d'algues, pêcherie…) : au moins {@link #EAU_DU_PLAN_POUR_CENT} % de ses colonnes ont de
     * l'eau dans sa couche de sol ou dessous. Ni terrassement ni refus pour l'eau. Le même calcul chez le client (bouton
     * « Construire » / « Aplanir et construire ») et chez le serveur (le sol fait ou non) ; la rotation n'y change rien.
     *
     * @param coucheP la couche du plan posée à P : {@code primaryOffset.y − (ancre.y − P)}
     */
    public static boolean pourLEau(final Blueprint blueprint, final int coucheP)
    {
        return partEau(blueprint, coucheP) >= EAU_DU_PLAN_POUR_CENT;
    }

    /** La part (en %, arrondie en dessous) des colonnes du plan qui ont de l'eau dans sa couche {@code coucheP} ou dessous. */
    public static int partEau(final Blueprint blueprint, final int coucheP)
    {
        final BlockState[] palette = blueprint.getPalette();
        final short[][][] structure = blueprint.getStructure();
        if (structure.length == 0 || structure[0].length == 0 || structure[0][0].length == 0)
        {
            return 0;
        }
        final int sz = structure[0].length;
        final int sx = structure[0][0].length;
        int mouillees = 0;
        for (int z = 0; z < sz; z++)
        {
            for (int x = 0; x < sx; x++)
            {
                for (int y = 0; y <= Math.min(coucheP, structure.length - 1); y++)
                {
                    if (palette[structure[y][z][x]].getFluidState().is(FluidTags.WATER))
                    {
                        mouillees++;
                        break;
                    }
                }
            }
        }
        return (int) (mouillees * 100L / ((long) sx * sz));
    }
}
