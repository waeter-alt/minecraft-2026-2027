package fr.kodistan.interregne.terrain;

import net.minecraft.core.BlockPos;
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
}
