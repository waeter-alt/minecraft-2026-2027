package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteScene;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.decor.Foule;
import fr.kodistan.interregne.cite.foule.FouleGraphe.Voie;
import fr.kodistan.interregne.cite.rues.Rues;
import fr.kodistan.interregne.cite.shop.Vendors;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The crowd without entities, on the whole city in memory (CiteScene, real markers): its ways keep out of the buildings
 * and of the vendors' zones, a long walk never enters a zone, a vendor moved by the editor takes its zone along, the
 * guards' keys do not depend on the order of the streets, and the crowd is at least four times the old one.
 */
class FouleVoiesTest
{
    private static final CiteScene SCENE = CiteScene.get();

    private static List<Marker> markers;
    private static FouleGraphe brut;

    private static synchronized List<Marker> markers()
    {
        if (markers == null)
        {
            markers = new ArrayList<>();
            final Set<String> inScene = new HashSet<>();
            for (final CiteScene.Part part : SCENE.parts)
            {
                inScene.add(part.job().name());
                markers.addAll(part.canvas().markers());
            }
            for (final CiteRegistry.Job job : CiteRegistry.get().allJobs(SCENE.plan))
            {
                if (!inScene.contains(job.name()))
                {
                    markers.addAll(job.build(SCENE.plan, SCENE.terrain).markers());
                }
            }
        }
        return markers;
    }

    /** Feet free (a slab or carpet as floor), head free, no water, something to stand on: the scene's answer. */
    static boolean debout(final int x, final int y, final int z)
    {
        final double feet = SCENE.collision(x, y, z);
        if (feet > 0.5 || SCENE.fluid(x, y, z) || SCENE.fluid(x, y + 1, z) || SCENE.fluid(x, y - 1, z))
        {
            return false;
        }
        if (SCENE.collision(x, y + 1, z) > 0 || SCENE.solidState(x, y + 1, z) != null)
        {
            return false;
        }
        return feet > 0 || SCENE.collision(x, y - 1, z) > 0;
    }

    private static synchronized FouleGraphe brut()
    {
        if (brut == null)
        {
            brut = FouleVoies.build(SCENE.plan, SCENE.terrain, FouleVoiesTest::debout);
        }
        return brut;
    }

    private static FouleZones zones(final FouleZones.Ecarts ecarts)
    {
        return FouleZones.de(FouleZones.reperes(markers()), ecarts);
    }

    @Test
    void theWaysAreLongAndTheZonesMany()
    {
        final FouleGraphe g = brut();
        final FouleZones z = zones(FouleZones.Ecarts.AUCUN);
        System.out.printf(Locale.ROOT, "Foule : %d voies, %d cases, %.0f blocs de voie, %d zones%n", g.voies().size(), g.points(), g.longueur(), z.zones().size());
        assertTrue(g.longueur() > 2000, "the crowd's ways are too short: " + g.longueur());
        assertTrue(z.zones().size() > 30, "too few vendors and counters: " + z.zones().size());
    }

    @Test
    void noWayCellInAVendorsZone()
    {
        final FouleZones zones = zones(FouleZones.Ecarts.AUCUN);
        final FouleGraphe clipped = FouleVoies.clip(brut(), zones);
        final List<String> problems = new ArrayList<>();
        for (final Voie v : clipped.voies())
        {
            for (int i = 0; i < v.size(); i++)
            {
                final double d = zones.distanceMin(v.x()[i] + 0.5, v.z()[i] + 0.5);
                if (d < FouleZones.R)
                {
                    problems.add(v.x()[i] + " " + v.z()[i] + " à " + d);
                }
                // Between two cells as well: the walk goes along the segment
                if (i > 0 && zones.distanceMin((v.x()[i] + v.x()[i - 1]) / 2.0 + 0.5, (v.z()[i] + v.z()[i - 1]) / 2.0 + 0.5) < FouleZones.R)
                {
                    problems.add("entre " + v.x()[i - 1] + " " + v.z()[i - 1] + " et " + v.x()[i] + " " + v.z()[i]);
                }
            }
        }
        assertTrue(problems.isEmpty(), problems.size() + " cases de voie dans une zone : " + problems.subList(0, Math.min(20, problems.size())));
        assertTrue(clipped.longueur() > brut().longueur() * 0.7, "the zones cut too much: " + clipped.longueur() + " of " + brut().longueur());
    }

    @Test
    void noWayCellInABuilding()
    {
        final List<Element> hors = SCENE.plan.elements.stream().filter(e -> FouleVoies.HORS.contains(e.kind())).toList();
        final List<String> problems = new ArrayList<>();
        for (final Voie v : brut().voies())
        {
            for (int i = 0; i < v.size(); i++)
            {
                final int x = v.x()[i];
                final int y = v.y()[i];
                final int z = v.z()[i];
                if (Rues.within(hors, x + 0.5, z + 0.5))
                {
                    problems.add(x + " " + y + " " + z + " : dans un élément du plan");
                }
                else if (!debout(x, y, z))
                {
                    problems.add(x + " " + y + " " + z + " : pas de place pour un corps");
                }
                if (i > 0)
                {
                    assertTrue(Math.abs(v.x()[i] - v.x()[i - 1]) <= 1 && Math.abs(v.y()[i] - v.y()[i - 1]) <= 1 && Math.abs(v.z()[i] - v.z()[i - 1]) <= 1,
                      "two cells in a row are not neighbours at " + x + " " + z);
                }
            }
        }
        assertTrue(problems.isEmpty(), problems.size() + " cases de voie dans un bâtiment : " + problems.subList(0, Math.min(20, problems.size())));
    }

    @Test
    void twentyThousandTicksWithoutEnteringAZone()
    {
        final FouleZones zones = zones(FouleZones.Ecarts.AUCUN);
        final FouleSim sim = new FouleSim(FouleVoies.clip(brut(), zones), zones, 42L);
        assertTrue(sim.passants().size() > 100, "too few passers-by: " + sim.passants().size());
        final Set<Integer> moved = new HashSet<>();
        final double[] start = new double[sim.passants().size() * 2];
        for (final FouleSim.Passant p : sim.passants())
        {
            start[p.index * 2] = p.x();
            start[p.index * 2 + 1] = p.z();
        }
        for (int t = 0; t < 20_000; t++)
        {
            sim.step();
            for (final FouleSim.Passant p : sim.passants())
            {
                if (zones.dedans(p.x(), p.z()))
                {
                    throw new AssertionError(String.format(Locale.ROOT, "tick %d: passer-by %d in a zone at %.2f %.2f", t, p.index, p.x(), p.z()));
                }
                if (Math.abs(p.x() - start[p.index * 2]) + Math.abs(p.z() - start[p.index * 2 + 1]) > 2)
                {
                    moved.add(p.index);
                }
            }
        }
        assertEquals(0, sim.refus(), "steps refused at a zone's edge (the clipped ways should never lead into one)");
        assertTrue(moved.size() > sim.passants().size() * 0.8, "only " + moved.size() + " of " + sim.passants().size() + " passers-by walked away");
    }

    @Test
    void aMovedVendorTakesItsZoneAlong()
    {
        final List<FouleZones.Repere> reperes = FouleZones.reperes(markers());
        final FouleZones before = FouleZones.de(reperes, FouleZones.Ecarts.AUCUN);
        for (final FouleZones.Repere r : reperes)
        {
            if (!r.vendeur())
            {
                continue;
            }
            final double ox = r.x() + 0.5;
            final double oz = r.z() + 0.5;
            final double nx = ox + 10;
            // A cell of the raw ways near the vendor's old place, near no other zone and far from the new place
            int[] freed = null;
            for (final Voie v : brut().voies())
            {
                for (int i = 0; i < v.size() && freed == null; i++)
                {
                    final double cx = v.x()[i] + 0.5;
                    final double cz = v.z()[i] + 0.5;
                    if (Math.hypot(cx - ox, cz - oz) < FouleZones.R && Math.hypot(cx - nx, cz - oz) > FouleZones.R + 1 && others(before, r.cle(), cx, cz))
                    {
                        freed = new int[] {v.x()[i], v.z()[i]};
                    }
                }
            }
            if (freed == null)
            {
                continue;
            }
            final FouleZones after = FouleZones.de(reperes, cle -> cle.equals(r.cle()) ? new double[] {10, 0, 0} : null);
            final FouleGraphe clipped = FouleVoies.clip(brut(), after);
            boolean back = false;
            for (final Voie v : clipped.voies())
            {
                for (int i = 0; i < v.size(); i++)
                {
                    assertTrue(Math.hypot(v.x()[i] + 0.5 - nx, v.z()[i] + 0.5 - oz) >= FouleZones.R, "a way cell near the moved vendor " + r.cle());
                    back |= v.x()[i] == freed[0] && v.z()[i] == freed[1];
                }
            }
            assertTrue(back, "the old place of " + r.cle() + " stays closed at " + freed[0] + " " + freed[1]);
            return;
        }
        throw new AssertionError("no vendor stands near a way: nothing to move");
    }

    private static boolean others(final FouleZones zones, final String except, final double x, final double z)
    {
        for (final FouleZones.Zone zone : zones.zones())
        {
            if (!zone.cle().equals(except) && zone.distance(x, z) < FouleZones.R + FouleVoies.MARGE + 0.5)
            {
                return false;
            }
        }
        return true;
    }

    @Test
    void theGuardsKeysDoNotDependOnTheOrderOfTheStreets()
    {
        final CitePlan plan = SCENE.plan;
        final List<Foule.Pose> all = Foule.poses(plan, plan.roads, false);
        final Set<String> keys = keys(all);
        final long slots = Foule.poses(plan, plan.roads, true).stream().filter(p -> !p.tag().endsWith("b")).count();
        System.out.println("Foule : " + all.size() + " gardes de rue sur " + slots + " emplacements");
        assertTrue(all.size() * 18 >= slots, "fewer than one slot in eighteen holds a guard: " + all.size() + " of " + slots);
        assertEquals(all.size(), keys.size(), "two guards of the streets share a key");
        assertTrue(all.stream().allMatch(p -> p.who().equals("garde_imperial")), "without the switch, the streets have guards only");
        assertTrue(all.stream().allMatch(p -> p.tag().equals("rue:" + p.x() + ":" + p.z())), "a guard's key is not its place");

        final List<Line> reversed = new ArrayList<>(plan.roads);
        java.util.Collections.reverse(reversed);
        assertEquals(keys, keys(Foule.poses(plan, reversed, false)), "the streets taken in another order");

        // A street drawn anew (here: left out) changes nothing on the others
        final Line gone = plan.roads.stream().filter(road -> !Foule.poses(plan, List.of(road), false).isEmpty()).findFirst().orElseThrow();
        final List<Line> without = new ArrayList<>(plan.roads);
        without.remove(gone);
        final Set<String> rest = keys(Foule.poses(plan, without, false));
        final Set<String> expected = new HashSet<>(keys);
        expected.removeAll(keys(Foule.poses(plan, List.of(gone), false)));
        assertEquals(expected, rest, "one street left out moved the others' guards");

        final Set<String> strollers = keys(Foule.poses(plan, plan.roads, true));
        assertTrue(strollers.containsAll(keys), "the switch changed the guards' keys");
    }

    private static Set<String> keys(final List<Foule.Pose> poses)
    {
        final Set<String> keys = new HashSet<>();
        for (final Foule.Pose p : poses)
        {
            keys.add(p.who() + "#" + p.tag());
        }
        return keys;
    }

    @Test
    void atLeastFourTimesMorePassersBy()
    {
        final long old = Foule.poses(SCENE.plan, SCENE.plan.roads, true).stream().filter(p -> Vendors.STROLLERS.contains(p.who())).count();
        final int now = FouleSim.nombre(FouleVoies.clip(brut(), zones(FouleZones.Ecarts.AUCUN)));
        System.out.println("Foule : " + old + " marcheurs en entités avec l'interrupteur, " + now + " passants hors entités");
        assertTrue(old > 0, "the old crowd is empty");
        assertTrue(now >= 4 * old, now + " passers-by, less than four times the " + old + " old strollers");
    }

    @Test
    void theCrowdTravelsAndComesBackWhole()
    {
        final FouleZones zones = zones(FouleZones.Ecarts.AUCUN);
        final FoulePayload.Donnees sent = new FoulePayload.Donnees(brut(), zones);
        final byte[] bytes = sent.octets();
        System.out.println("Foule : " + bytes.length + " octets envoyés");
        final List<FoulePayload> pieces = new ArrayList<>(FoulePayload.decouper(7, sent));
        assertTrue(pieces.stream().allMatch(p -> p.octets().length <= FoulePayload.MORCEAU));
        final FoulePayload.Donnees[] got = new FoulePayload.Donnees[1];
        FouleReception.ecouteur = d -> got[0] = d;
        java.util.Collections.reverse(pieces);
        pieces.forEach(FouleReception::recevoir);
        FouleReception.ecouteur = d -> {
        };
        assertTrue(got[0] != null, "the pieces were not put back together");
        assertEquals(brut().voies().size(), got[0].graphe().voies().size());
        for (int k = 0; k < brut().voies().size(); k++)
        {
            assertArrayEquals(brut().voies().get(k).x(), got[0].graphe().voies().get(k).x());
            assertArrayEquals(brut().voies().get(k).y(), got[0].graphe().voies().get(k).y());
            assertArrayEquals(brut().voies().get(k).z(), got[0].graphe().voies().get(k).z());
        }
        assertEquals(zones.zones(), got[0].zones().zones());

        // Pieces cut small: same result
        final byte[] all = sent.octets();
        assertArrayEquals(all, got[0].octets());
    }

    @Test
    void theSameSeedWalksTheSameWay()
    {
        final FouleZones zones = zones(FouleZones.Ecarts.AUCUN);
        final FouleGraphe clipped = FouleVoies.clip(brut(), zones);
        final FouleSim a = new FouleSim(clipped, zones, 9L);
        final FouleSim b = new FouleSim(clipped, zones, 9L);
        for (int t = 0; t < 600; t++)
        {
            a.step();
            b.step();
        }
        for (int i = 0; i < a.passants().size(); i++)
        {
            assertEquals(a.passants().get(i).x(), b.passants().get(i).x());
            assertEquals(a.passants().get(i).z(), b.passants().get(i).z());
            assertEquals(a.passants().get(i).role, b.passants().get(i).role);
        }
    }

    @Test
    void oneWhoCatchesUpSlowsDownBehind()
    {
        final int n = 40;
        final int[] x = new int[n];
        final int[] y = new int[n];
        final int[] z = new int[n];
        for (int i = 0; i < n; i++)
        {
            x[i] = i;
        }
        final FouleGraphe line = new FouleGraphe(List.of(new Voie(x, y, z)));
        final FouleSim sim = new FouleSim(line, FouleZones.AUCUNE, 1L, 2);
        final FouleSim.Passant front = sim.passants().get(0);
        final FouleSim.Passant back = sim.passants().get(1);
        front.s = 20.5;
        back.s = 20;
        front.sens = 1;
        back.sens = 1;
        front.pause = 0;
        back.pause = 0;
        sim.step();
        assertTrue(back.ralenti(), "the one behind did not slow down");
        assertTrue(!front.ralenti(), "the one ahead slowed down for nobody");
    }
}
