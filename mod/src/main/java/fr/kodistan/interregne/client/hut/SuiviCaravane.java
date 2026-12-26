package fr.kodistan.interregne.client.hut;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Where the caravans to the Empire are, between two answers of the server (twice a second): each walks on at its own speed,
 * so its icon slides instead of jumping, and never goes back. Positions are blocks walked since the town, both ways added.
 */
final class SuiviCaravane
{
    /** Without news for longer than that, the caravan is no longer moved: the server may have stopped it. */
    private static final long SILENCE_MS = 1_500;
    /** Too far behind to catch up by walking faster (the window was closed meanwhile): straight there. */
    private static final double SAUT = 20;
    private static final double RATTRAPAGE = 1.5;

    private static final class Suivie
    {
        private double recu;
        private long recuA;
        private double vitesse;
        private double fin;
        private double montre;
        private long montreA;
    }

    private final Map<Long, Suivie> caravanes = new HashMap<>();

    /**
     * The server's word on one caravan.
     *
     * @param position blocks walked since the town
     * @param vitesse  blocks per second, 0 while it stands still (its escort fights, it waits at the warehouse)
     * @param fin      blocks of the whole trip
     */
    void recu(final long id, final double position, final double vitesse, final double fin, final long maintenant)
    {
        final boolean neuve = !caravanes.containsKey(id);
        final Suivie suivie = caravanes.computeIfAbsent(id, k -> new Suivie());
        if (!neuve)
        {
            position(id, vitesse, maintenant);
        }
        suivie.recu = position;
        suivie.recuA = maintenant;
        suivie.vitesse = vitesse;
        suivie.fin = fin;
        if (neuve)
        {
            suivie.montre = position;
            suivie.montreA = maintenant;
        }
    }

    /** Forgets the caravans that are over. */
    void garder(final Set<Long> ids)
    {
        caravanes.keySet().retainAll(ids);
    }

    /**
     * The blocks walked to show now.
     *
     * @param marche the speed caravans walk at, by which one behind the server's word catches up
     */
    double position(final long id, final double marche, final long maintenant)
    {
        final Suivie suivie = caravanes.get(id);
        if (suivie == null)
        {
            return 0;
        }
        final double cible = Math.min(suivie.fin, suivie.recu + suivie.vitesse * Math.clamp(maintenant - suivie.recuA, 0, SILENCE_MS) / 1000.0);
        final double pas = marche * RATTRAPAGE * Math.max(0, maintenant - suivie.montreA) / 1000.0;
        if (Math.abs(cible - suivie.montre) > SAUT)
        {
            suivie.montre = cible;
        }
        else if (cible > suivie.montre)
        {
            suivie.montre = Math.min(cible, suivie.montre + pas);
        }
        suivie.montreA = maintenant;
        return suivie.montre;
    }

    /** Whole minutes left for these blocks, rounded up, never under one. */
    static int minutes(final double blocs, final double vitesse)
    {
        return (int) Math.max(1, Math.ceil(blocs / Math.max(0.01, vitesse) / 60.0 - 1.0E-6));
    }
}
