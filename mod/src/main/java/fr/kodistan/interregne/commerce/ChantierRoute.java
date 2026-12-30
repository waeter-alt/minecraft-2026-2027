package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.routes.RouteStep;
import fr.kodistan.interregne.routes.RouteWork;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An imperial road's works, wrapped to count the cells laid: what the Relais shows while the road rises. The count is in
 * cells of the road's line, the number the chat already announces; the blocks of a cell are only known when its turn comes.
 * Nothing is saved: a site is finished by the server's stop.
 */
public final class ChantierRoute implements RouteWork
{
    /**
     * Where a site stands.
     *
     * @param poses              cells laid
     * @param total              cells of the line
     * @param secondesRestantes  seconds left
     */
    public record Etat(int poses, int total, int secondesRestantes)
    {
    }

    /** By road ({@link ImperialRoutes#cle}). */
    private static final Map<String, ChantierRoute> EN_COURS = new HashMap<>();

    private final String cle;
    private final RouteWork travaux;
    private final int secondes;
    private int poses;
    private boolean oublie;

    private ChantierRoute(final String cle, final RouteWork travaux, final int secondes)
    {
        this.cle = cle;
        this.travaux = travaux;
        this.secondes = secondes;
    }

    /** The works of this road, followed from now on. */
    public static ChantierRoute ouvrir(final int colony, final BlockPos market, final RouteWork travaux, final int secondes)
    {
        final String cle = ImperialRoutes.cle(colony, market);
        final ChantierRoute chantier = new ChantierRoute(cle, travaux, secondes);
        EN_COURS.put(cle, chantier);
        return chantier;
    }

    /** Null while the way is still being studied, and once the road is open or given up. */
    @Nullable
    public static Etat etat(final int colony, final BlockPos market)
    {
        final ChantierRoute chantier = EN_COURS.get(ImperialRoutes.cle(colony, market));
        return chantier == null ? null : new Etat(chantier.poses, chantier.cells(), restantes(chantier.poses, chantier.cells(), chantier.secondes));
    }

    static void fermer(final String cle)
    {
        EN_COURS.remove(cle);
    }

    /** The server stops: its sites are finished by the stop itself, a world opened next must not show their count. */
    static void toutFermer()
    {
        EN_COURS.clear();
    }

    /** The town is gone: its sites finish their blocks, but the road must not be recorded for the next town of this id. */
    static void oublier(final int colony)
    {
        EN_COURS.entrySet().removeIf(entry -> {
            if (!entry.getKey().startsWith(colony + "|"))
            {
                return false;
            }
            entry.getValue().oublie = true;
            return true;
        });
    }

    boolean oublie()
    {
        return oublie;
    }

    /** Rounded up: 0 only once everything is laid. */
    static int restantes(final int poses, final int total, final int secondes)
    {
        return total <= 0 ? 0 : (int) Math.ceilDiv((long) Math.max(0, total - poses) * secondes, (long) total);
    }

    @Override
    public int cells()
    {
        return travaux.cells();
    }

    /** Without it the ground under an imperial road would not be put back once the road is gone. */
    @Override
    public int memoire()
    {
        return travaux.memoire();
    }

    @Override
    public BlockPos cell(final int i)
    {
        return travaux.cell(i);
    }

    @Override
    public List<RouteStep> slice(final int i)
    {
        // Counted first: the site never asks again for a cell that failed
        poses = Math.min(cells(), poses + 1);
        if (poses * 10L / cells() > (poses - 1) * 10L / cells())
        {
            // One line in ten steps: what the window shows is checked against it
            InterregneMod.LOGGER.info("[route impériale] chantier {} : {}/{} blocs, {} s restantes", cle, poses, cells(), restantes(poses, cells(), secondes));
        }
        return travaux.slice(i);
    }
}
