package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.cite.foule.FouleGraphe.Voie;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Nobody walks through anybody (control of retouches n°3: a child melted into an adult at the fountain, two guards made
 * one in a street): on the city's real ways, the clients' whole crowd walked by {@link FouleSim} then
 * {@link FouleLissage}, with a player crossing it, and the places drawn compared two by two at every tick. Two bodies
 * closer than {@link #CORPS} in plan, at the same height, are one inside the other. Measured with the crowd's avoidance
 * off (the walk as it was) then on.
 */
class FouleChevauchementTest
{
    /** Centre to centre, in plan: a body is 0.6 wide, two closer than this are inside each other. */
    static final double CORPS = 0.4;
    private static final int TICKS = 3000;
    /** Only those near the player count: the close-ups Duncan looks at. */
    private static final double VU = 24;

    private record Mesure(long pairesTicks, int rencontres, long attentes, long demiTours, long bifurcations)
    {
    }

    @Test
    void nobodyWalksThroughAnybody()
    {
        final Mesure avant = mesurer(false, false);
        final Mesure apres = mesurer(true, false);
        final Mesure apresDur = mesurer(true, true);
        final Mesure avantDur = mesurer(false, true);
        System.out.printf(Locale.ROOT, "Chevauchements à moins de %.0f blocs du joueur, %d ticks : avant %d paires×ticks (%d rencontres), après %d (%d) ; "
            + "rues étroites (1 case sur 3 refusée au pas de côté) : avant %d (%d), après %d (%d) ; %d ticks d'attente, %d demi-tours%n",
          VU, TICKS, avant.pairesTicks, avant.rencontres, apres.pairesTicks, apres.rencontres, avantDur.pairesTicks, avantDur.rencontres,
          apresDur.pairesTicks, apresDur.rencontres, apres.attentes, apres.demiTours);
        assertTrue(avant.rencontres > 20, "the walk as it was crossed nobody: the measure does not tell anything");
        assertTrue(apres.rencontres * 10 <= avant.rencontres, "still " + apres.rencontres + " bodies inside each other (were " + avant.rencontres + ")");
        // Where blocks shorten the side steps, the simulation does not see them (it reads no block): only halved there
        assertTrue(apresDur.rencontres * 2 <= avantDur.rencontres, "narrow streets: still " + apresDur.rencontres + " (were " + avantDur.rencontres + ")");
        assertTrue(apres.bifurcations >= 300, "the crowd stood still to avoid itself: " + apres.bifurcations + " turns");
        final double part = apres.attentes / (double) (passants() * (long) TICKS);
        assertTrue(part < 0.25, String.format(Locale.ROOT, "%.0f %% of the ticks spent waiting: a crowd that stands about", part * 100));
    }

    /** The crowd of before 2027-01-01 (30 % more): with today's, too few cross each other to compare the two walks. */
    private static int passants()
    {
        return (int) Math.round(FouleDensiteTest.client(FouleDensiteTest.voies()) / 0.7);
    }

    private static Mesure mesurer(final boolean evite, final boolean etroit)
    {
        final FouleGraphe voies = FouleDensiteTest.voies();
        final FouleZones zones = FouleDensiteTest.zones();
        final FouleSim sim = new FouleSim(voies, zones, FouleDensiteTest.GRAINE_CLIENT, passants());
        sim.evite = evite;
        final FouleLissage lissage = new FouleLissage(sim);
        final FouleLissage.Libre libre = etroit
          ? (x, y, z) -> !zones.dedans(x, z) && Math.floorMod((long) Math.floor(x) * 31 + (long) Math.floor(y) * 7 + (long) Math.floor(z) * 17, 3L) != 0
          : (x, y, z) -> !zones.dedans(x, z);

        Voie route = voies.voies().get(0);
        for (final Voie v : voies.voies())
        {
            route = v.size() > route.size() ? v : route;
        }
        double s = 0;
        int sens = 1;
        long pairesTicks = 0;
        final LongOpenHashSet avant = new LongOpenHashSet();
        LongOpenHashSet maintenant = new LongOpenHashSet();
        int rencontres = 0;
        for (int t = 0; t < TICKS; t++)
        {
            s += sens * 0.1;
            if (s <= 0 || s >= route.size() - 1)
            {
                s = Math.max(0, Math.min(route.size() - 1, s));
                sens = -sens;
            }
            final int i = Math.min(route.size() - 2, (int) Math.floor(s));
            final double px = route.x()[i] + 0.5 + (route.x()[i + 1] - route.x()[i]) * (s - i);
            final double pz = route.z()[i] + 0.5 + (route.z()[i + 1] - route.z()[i]) * (s - i);
            sim.step();
            lissage.pas(t, px, pz, 128, libre);
            // The first 200 ticks let the side steps open out from the middle of the way, where everybody starts
            if (t < 200)
            {
                continue;
            }
            final Long2ObjectOpenHashMap<IntArrayList> grille = new Long2ObjectOpenHashMap<>();
            for (int k = 0; k < lissage.nombre(); k++)
            {
                if (Math.hypot(lissage.x1(k) - px, lissage.z1(k) - pz) < VU)
                {
                    grille.computeIfAbsent(cle((int) Math.floor(lissage.x1(k)), (int) Math.floor(lissage.z1(k))), c -> new IntArrayList()).add(k);
                }
            }
            maintenant = new LongOpenHashSet();
            for (final var e : grille.long2ObjectEntrySet())
            {
                final int cx = (int) (e.getLongKey() >> 32);
                final int cz = (int) e.getLongKey();
                for (final int a : e.getValue())
                {
                    for (int dx = -1; dx <= 1; dx++)
                    {
                        for (int dz = -1; dz <= 1; dz++)
                        {
                            final IntArrayList la = grille.get(cle(cx + dx, cz + dz));
                            if (la == null)
                            {
                                continue;
                            }
                            for (final int b : la)
                            {
                                if (b > a && Math.hypot(lissage.x1(a) - lissage.x1(b), lissage.z1(a) - lissage.z1(b)) < CORPS
                                      && Math.abs(lissage.y1(a) - lissage.y1(b)) < 1)
                                {
                                    final long paire = (long) a << 32 | b;
                                    pairesTicks++;
                                    maintenant.add(paire);
                                    if (!avant.contains(paire))
                                    {
                                        rencontres++;
                                    }
                                }
                            }
                        }
                    }
                }
            }
            avant.clear();
            avant.addAll(maintenant);
        }
        return new Mesure(pairesTicks, rencontres, sim.attentes(), sim.demiTours(), sim.bifurcations());
    }

    private static long cle(final int x, final int z)
    {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }
}
