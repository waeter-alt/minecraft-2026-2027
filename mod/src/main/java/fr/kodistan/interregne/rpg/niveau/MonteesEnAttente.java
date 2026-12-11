package fr.kodistan.interregne.rpg.niveau;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The last skill tree levels seen for each player, and what changed since (docs/rpg-niveau.md). No Minecraft or Puffish
 * type here: MonteeNiveauServeur reads the levels, this class decides whether there is something to announce.
 * <p>
 * Why a cache rather than Puffish's NewPoint event: Puffish fires it once per operation, whatever the number of points,
 * and also when a skill is given back (lockSkill refunds its points). Only a level that went up is a level-up.
 */
public final class MonteesEnAttente
{
    /** One category that went up, from {@code avant} to {@code apres}. */
    public record Montee(String categorie, int avant, int apres)
    {
        public int niveaux()
        {
            return apres - avant;
        }
    }

    /**
     * Everything that went up for one player in one window, merged into a single announcement: colony XP feeds both
     * trees at once, and two 5-second banners in a row for one action would be noise.
     */
    public record Annonce(List<Montee> montees, int pointsGagnes)
    {
        public int niveaux()
        {
            int total = 0;
            for (final Montee m : montees)
            {
                total += m.niveaux();
            }
            return total;
        }
    }

    private record Etat(Map<String, Integer> niveaux, int pointsRestants)
    {
    }

    private final Map<UUID, Etat> etats = new HashMap<>();

    /** At login: the levels the player already has are never announced. */
    public void initialiser(final UUID joueur, final Map<String, Integer> niveaux, final int pointsRestants)
    {
        etats.put(joueur, new Etat(Map.copyOf(niveaux), pointsRestants));
    }

    public boolean connait(final UUID joueur)
    {
        return etats.containsKey(joueur);
    }

    /** At logout. */
    public void oublier(final UUID joueur)
    {
        etats.remove(joueur);
    }

    /**
     * Compares with the cache, then stores the current state. A player never seen before is only recorded (same as a
     * login). Empty when no category went up: points refunded, a point spent, a level taken away by an admin command
     * (the cache just follows), a category newly unlocked.
     */
    public Optional<Annonce> comparer(final UUID joueur, final Map<String, Integer> niveaux, final int pointsRestants)
    {
        final Etat avant = etats.put(joueur, new Etat(Map.copyOf(niveaux), pointsRestants));
        if (avant == null)
        {
            return Optional.empty();
        }
        return annonce(avant.niveaux(), niveaux, avant.pointsRestants(), pointsRestants);
    }

    /**
     * The announcement between two states of one player. {@code pointsGagnes} is the rise of unspent points over the
     * window when there is one, else the number of levels gained: a player who spends a point within the same second
     * still sees "+N".
     */
    public static Optional<Annonce> annonce(
      final Map<String, Integer> avant,
      final Map<String, Integer> apres,
      final int pointsAvant,
      final int pointsApres)
    {
        final List<Montee> montees = new ArrayList<>();
        // Sorted, so the client always lists the trees in the same order
        for (final Map.Entry<String, Integer> e : new TreeMap<>(apres).entrySet())
        {
            final Integer ancien = avant.get(e.getKey());
            if (ancien != null && e.getValue() > ancien)
            {
                montees.add(new Montee(e.getKey(), ancien, e.getValue()));
            }
        }
        if (montees.isEmpty())
        {
            return Optional.empty();
        }
        int niveaux = 0;
        for (final Montee m : montees)
        {
            niveaux += m.niveaux();
        }
        final int hausse = pointsApres - pointsAvant;
        return Optional.of(new Annonce(List.copyOf(montees), hausse > 0 ? hausse : niveaux));
    }
}
