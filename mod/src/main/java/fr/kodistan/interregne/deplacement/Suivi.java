package fr.kodistan.interregne.deplacement;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;

/**
 * Ce qui change dans le monde pendant qu'un déplacement se prépare (conception sans arrêt, § 4). Une seule préparation à la fois ;
 * sans elle, chaque bloc posé ne coûte qu'une comparaison à null.
 */
public final class Suivi
{
    @Nullable
    private static Suivi actif;

    private final Level level;
    private final Set<BlockPos> blocs = new HashSet<>();
    private final Set<BlockPos> contenus = new HashSet<>();

    private Suivi(final Level level)
    {
        this.level = level;
    }

    static Suivi ouvrir(final Level level)
    {
        actif = new Suivi(level);
        return actif;
    }

    static void fermer()
    {
        actif = null;
    }

    /** Appelé par le jeu à chaque bloc changé. */
    public static void bloc(final Level level, final BlockPos pos)
    {
        if (actif != null && actif.level == level)
        {
            actif.blocs.add(pos.immutable());
        }
    }

    /** Appelé par le jeu quand une entité de bloc change. */
    public static void contenu(@Nullable final Level level, final BlockPos pos)
    {
        if (actif != null && actif.level == level)
        {
            actif.contenus.add(pos.immutable());
        }
    }

    Set<BlockPos> blocs()
    {
        return blocs;
    }

    Set<BlockPos> contenus()
    {
        return contenus;
    }
}
