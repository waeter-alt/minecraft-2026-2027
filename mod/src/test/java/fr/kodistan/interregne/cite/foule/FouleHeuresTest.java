package fr.kodistan.interregne.cite.foule;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.LongUnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The crowd by the hour (Duncan, 2027-01-01), on the finished city's own ways and doors (couronne_vacante_foule.dat is the
 * world's saved crowd): 30 % fewer by day, everybody home one by one at dusk, 15 % left at night, most of them in front of
 * the tavern and the casino, no child; out again at dawn; and nobody ever appears or vanishes but behind a door, even when
 * the hour jumps.
 */
class FouleHeuresTest
{
    private static final int MIDI = 6000;
    private static final int MINUIT = 18000;
    private static FouleGraphe enregistre;
    private static FouleGraphe brut;
    private static FouleZones zones;
    private static FouleGraphe voies;

    private static synchronized void lire()
    {
        if (voies != null)
        {
            return;
        }
        try (InputStream in = FouleHeuresTest.class.getResourceAsStream("/cite/couronne_vacante_foule.dat"))
        {
            final CompoundTag tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap()).getCompound("data");
            enregistre = FouleGraphe.deOctets(tag.getByteArray("voies"));
            brut = FoulePortes.auSol(enregistre);
            final List<FouleZones.Repere> reperes = new ArrayList<>();
            for (final Tag t : tag.getList("reperes", Tag.TAG_COMPOUND))
            {
                final CompoundTag r = (CompoundTag) t;
                reperes.add(new FouleZones.Repere(r.getString("cle"), r.getInt("x"), r.getInt("y"), r.getInt("z"), r.getBoolean("vendeur")));
            }
            zones = FouleZones.de(reperes, FouleZones.Ecarts.AUCUN);
            voies = FouleVoies.clip(brut, zones);
        }
        catch (final IOException e)
        {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static int jour()
    {
        lire();
        return (int) Math.round(FouleSim.nombre(voies) * FouleDensiteTest.FACTEUR);
    }

    private static FouleSim sim(final long heure)
    {
        final int n = jour();
        return new FouleSim(voies, zones, FouleDensiteTest.GRAINE_CLIENT, n, FoulePortes.de(brut), heure);
    }

    private static int dehors(final FouleSim sim)
    {
        return (int) sim.passants().stream().filter(p -> !p.dedans()).count();
    }

    private static boolean devantLaVeillee(final FouleSim sim, final FouleSim.Passant p)
    {
        return sim.portes().stream().filter(FoulePortes.Porte::veillee)
          .anyMatch(d -> Math.hypot(p.x() - d.chemin().x()[0], p.z() - d.chemin().z()[0]) < FouleSim.RAYON_VEILLEE + 4);
    }

    /** Walks the crowd and checks, at every tick, that whoever comes or goes does it behind a door and that nobody jumps. */
    private static void marcher(final FouleSim sim, final long debut, final int ticks, final LongUnaryOperator heure, final int[] effectifs)
    {
        final FouleLissage lissage = new FouleLissage(sim);
        final int n = sim.passants().size();
        final boolean[] avant = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            avant[i] = sim.passants().get(i).dedans();
        }
        for (int t = 0; t < ticks; t++)
        {
            final double[] x = new double[n];
            final double[] z = new double[n];
            for (int i = 0; i < n; i++)
            {
                x[i] = lissage.x1(i);
                z[i] = lissage.z1(i);
            }
            sim.heure(heure.applyAsLong(debut + t));
            sim.step();
            lissage.pas(t, 1e6, 1e6, 1e9, (a, b, c) -> !zones.dedans(a, c));
            for (int i = 0; i < n; i++)
            {
                final FouleSim.Passant p = sim.passants().get(i);
                if (p.dedans() != avant[i])
                {
                    avant[i] = p.dedans();
                    // Gone: the last place drawn; back: the first one. Either is behind the leaf of a door
                    final double px = p.dedans() ? x[i] : lissage.x1(i);
                    final double pz = p.dedans() ? z[i] : lissage.z1(i);
                    final boolean derriere = java.util.stream.IntStream.range(0, sim.portes().size()).anyMatch(k -> {
                        final FoulePortes.Porte d = sim.portes().get(k);
                        final int m = d.chemin().size() - 1;
                        return sim.masquee(k) && Math.hypot(px - d.chemin().x()[m] - 0.5, pz - d.chemin().z()[m] - 0.5) < 0.15;
                    });
                    assertTrue(derriere, String.format(Locale.ROOT, "tick %d, passant %d : %s à %.2f %.2f, pas caché derrière une porte", t, i, p.dedans() ? "disparaît" : "surgit", px, pz));
                }
                else if (!p.dedans())
                {
                    final double pas = Math.hypot(lissage.x1(i) - lissage.x0(i), lissage.z1(i) - lissage.z0(i));
                    assertTrue(pas <= FouleSautsTest.PLAN && Math.abs(lissage.y1(i) - lissage.y0(i)) <= FouleSautsTest.HAUTEUR,
                      String.format(Locale.ROOT, "tick %d, passant %d : pas de %.3f", t, i, pas));
                }
            }
            if (effectifs != null)
            {
                effectifs[t] = dehors(sim);
            }
        }
        assertEquals(0, sim.refus(), "steps refused at a zone's edge");
    }

    @Test
    void theWaysAreOnTheGroundInFrontOfTheTavern()
    {
        lire();
        int corrigees = 0;
        boolean taverne = false;
        for (int v = 0; v < brut.voies().size(); v++)
        {
            final FouleGraphe.Voie w = brut.voies().get(v);
            for (int i = 0; i < w.size(); i++)
            {
                corrigees += w.y()[i] != enregistre.voies().get(v).y()[i] ? 1 : 0;
                taverne |= w.x()[i] == -19 && w.z()[i] == 1966 && w.y()[i] == 81;
                assertTrue(i == 0 || Math.abs(w.y()[i] - w.y()[i - 1]) <= 1, "a way climbs more than a step at " + w.x()[i] + " " + w.z()[i]);
            }
        }
        assertEquals(35, corrigees, "cells put back on the ground");
        assertTrue(taverne, "the crowd walks sunk in front of the tavern");
    }

    @Test
    void whoStaysUpDoesNotQueue()
    {
        final FouleSim sim = sim(MINUIT);
        for (int t = 0; t < 2400; t++)
        {
            sim.step(p -> true, 1);
        }
        int arretes = 0;
        for (int t = 0; t < 1200; t++)
        {
            sim.step(p -> true, 1);
            final List<FouleSim.Passant> la = sim.passants().stream().filter(p -> sim.veille(p) && p.pause > 0).toList();
            arretes += la.size();
            for (final FouleSim.Passant a : la)
            {
                for (final FouleSim.Passant b : la)
                {
                    assertTrue(a == b || Math.abs(a.y - b.y) >= 1.5 || Math.hypot(a.x - b.x, a.z - b.z) > 0.9,
                      "two stand glued to each other at " + a.x + " " + a.z);
                }
            }
        }
        System.out.println("Foule : " + arretes / 1200 + " arrêtés devant la taverne et le casino en moyenne");
        assertTrue(arretes / 1200 >= 12, "nobody stands about in front of the tavern and the casino");
    }

    @Test
    void theCityHasItsDoors()
    {
        final FouleSim sim = sim(MIDI);
        System.out.println("Foule : " + FoulePortes.de(brut).size() + " portes relevées, " + sim.portes().size() + " hors des zones des vendeurs");
        assertTrue(sim.portes().size() >= 25, "too few doors: " + sim.portes().size());
        assertEquals(4, sim.portes().stream().filter(FoulePortes.Porte::veillee).count(), "the tavern's and the casino's doors");
        assertTrue(FoulePortes.de(voies).isEmpty() || voies.voies().size() == brut.voies().size(), "another city's ways must have no door");
    }

    @Test
    void whoArrivesFindsTheCrowdOfTheHour()
    {
        final int n = jour();
        assertEquals(n, dehors(sim(MIDI)), "the day's crowd");
        final FouleSim nuit = sim(MINUIT);
        final int reste = dehors(nuit);
        final long veillee = nuit.passants().stream().filter(p -> !p.dedans() && devantLaVeillee(nuit, p)).count();
        System.out.println("Foule : " + n + " dehors à midi, " + reste + " à minuit dont " + veillee + " devant la taverne et le casino");
        assertEquals(n * 0.15, reste, 1, "15 % of the day's crowd at night");
        assertTrue(veillee > reste / 2, "most of them in front of the tavern and the casino: " + veillee);
        assertTrue(veillee < reste, "and a few elsewhere");
        assertTrue(nuit.passants().stream().noneMatch(p -> p.enfant && !p.dedans()), "a child out at midnight");
        marcher(nuit, MINUIT, 1500, t -> t, null);
        assertEquals(reste, dehors(nuit), "a wave of departures on arriving at night");
    }

    @Test
    void duskEmptiesTheStreetsLittleByLittleAndDawnFillsThem()
    {
        final FouleSim sim = sim(11000);
        final int n = jour();
        final int debut = 11000;
        final int[] e = new int[16500];
        marcher(sim, debut, e.length, t -> t, e);
        final StringBuilder courbe = new StringBuilder("Foule dehors par heure :");
        for (int t = 0; t < e.length; t += 500)
        {
            courbe.append(' ').append((debut + t) % 24000).append('=').append(e[t]);
        }
        System.out.println(courbe);
        // No more than a seventh of the crowd comes or goes in ten seconds
        for (int t = 200; t < e.length; t++)
        {
            assertTrue(Math.abs(e[t] - e[t - 200]) <= n / 7, "a wave at " + (debut + t) + ": " + e[t - 200] + " then " + e[t]);
        }
        assertTrue(e[12800 - debut] > n * 0.3 && e[12800 - debut] < n * 0.95, "dusk in the middle: " + e[12800 - debut]);
        assertEquals(n * 0.15, e[MINUIT - debut], n * 0.01, "midnight");
        assertTrue(e[24000 - debut] > n * 0.25 && e[24000 - debut] < n * 0.9, "dawn in the middle: " + e[24000 - debut]);
        assertEquals(n, e[e.length - 1], n * 0.01, "the next morning");
    }

    @Test
    void everyChildIsHomeBeforeTheNight()
    {
        final FouleSim sim = sim(11000);
        double loin = 0;
        for (final FouleSim.Passant p : sim.passants())
        {
            loin = Math.max(loin, sim.jusquaLaPorte(p));
        }
        System.out.printf(Locale.ROOT, "Foule : porte la plus lointaine à %.0f blocs de marche%n", loin);
        marcher(sim, 11000, 4500, t -> t, null);
        final long enfants = sim.passants().stream().filter(p -> p.enfant && !p.dedans()).count();
        assertEquals(0, enfants, "children still out at 15500");
        assertTrue(sim.passants().stream().anyMatch(p -> p.enfant), "no child at all");
    }

    @Test
    void aSkippedNightAndASkippedDayAreSeamless()
    {
        final int n = jour();
        final FouleSim nuit = sim(MINUIT);
        final int[] matin = new int[2400];
        marcher(nuit, 0, matin.length, t -> 1000 + t, matin);
        System.out.println("Foule, nuit sautée : " + matin[0] + " dehors, puis " + matin[200] + " après 10 s, " + matin[600] + " après 30 s, " + matin[1200] + " après 1 min, " + matin[2399] + " après 2 min");
        assertTrue(matin[20] < n * 0.3, "they all come out at once");
        assertTrue(matin[1200] > n * 0.6, "they take too long to come out: " + matin[1200]);
        assertEquals(n, matin[2399], n * 0.02);

        final FouleSim midi = sim(MIDI);
        final int[] soir = new int[3600];
        marcher(midi, 0, soir.length, t -> MINUIT + t, soir);
        System.out.println("Foule, jour sauté : " + soir[0] + " dehors, puis " + soir[600] + " après 30 s, " + soir[1200] + " après 1 min, " + soir[3599] + " après 3 min");
        assertTrue(soir[20] > n * 0.95, "they all vanish at once");
        assertTrue(soir[3599] < n * 0.2, "they take too long to go home: " + soir[3599]);
    }

    @Test
    void twoClientsAgree()
    {
        for (final long heure : new long[] {MIDI, 12700, MINUIT, 23900})
        {
            final FouleSim a = sim(heure);
            final FouleSim b = sim(heure + 24000 * 3);
            marcher(a, heure, 400, t -> t, null);
            marcher(b, heure, 400, t -> t + 24000 * 3, null);
            for (int i = 0; i < a.passants().size(); i++)
            {
                final FouleSim.Passant p = a.passants().get(i);
                final FouleSim.Passant q = b.passants().get(i);
                assertEquals(p.dedans(), q.dedans(), "passant " + i + " à " + heure);
                assertEquals(p.x(), q.x(), 1e-9);
                assertEquals(p.z(), q.z(), 1e-9);
            }
        }
    }

    @Test
    void oneWhoTalksFinishesFirst()
    {
        final FouleSim sim = sim(11000);
        final FouleSim.Passant p = sim.passants().stream().filter(q -> q.habitude == FouleHeures.Habitude.JOUR).findFirst().orElseThrow();
        p.arreter(60);
        final double x = p.x();
        final double z = p.z();
        for (int t = 0; t < 60; t++)
        {
            sim.heure(MINUIT);
            sim.step();
            assertEquals(x, p.x(), 1e-9);
            assertEquals(z, p.z(), 1e-9);
            assertFalse(p.dedans());
        }
    }

    @Test
    void nobodyUsesADoorAPlayerStandsBehind()
    {
        final FouleSim sim = sim(MINUIT);
        sim.fermer(d -> true);
        final int avant = dehors(sim);
        for (int t = 0; t < 2000; t++)
        {
            sim.heure(1000 + t);
            sim.step();
        }
        assertTrue(dehors(sim) <= avant, "somebody came out in front of the player");
        sim.fermer(d -> false);
        for (int t = 0; t < 2000; t++)
        {
            sim.heure(3000 + t);
            sim.step();
        }
        assertTrue(dehors(sim) > avant * 3, "they did not come out once the player had left");
    }

    @Test
    void withoutDoorsNobodyGoesHome()
    {
        final int n = jour();
        final FouleSim sim = new FouleSim(voies, zones, FouleDensiteTest.GRAINE_CLIENT, n, List.of(), MINUIT);
        sim.heure(MIDI);
        sim.step();
        assertEquals(n, dehors(sim));
    }
}
