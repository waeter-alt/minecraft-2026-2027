package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.CiteBounds;
import fr.kodistan.interregne.cite.build.CiteScene.Part;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * No one of the city appears in the water or in a wall (retour 11 : the town crier stood in the fountain's basin). For every
 * vendor and figurant marker of the whole city in memory (crier, guards and the crowd of the streets included): the cells of its feet and head are
 * neither full ({@link CiteScene#solidState}, or a collision a body cannot share) nor liquid ({@link CiteScene#fluid}, canals drawn by any part and the
 * terrain's water alike), the cell under its feet is something to stand on and dry, and the marker is inside the area the
 * generator works on. The animals are only listed: a cat on a roof or a duck on the canal is not a mistake.
 */
class CiteSpawnsClearTest
{
    private static final CiteScene SCENE = CiteScene.get();

    /** A marker and the job that put it there. */
    private record Placed(String job, Marker marker)
    {
    }

    private static List<Placed> markers;

    /**
     * Every marker of the city: the scene's parts, and the jobs the scene leaves out because they draw no block at all (the
     * crowd of the streets, foule_rues, is only markers: an empty canvas has no bounds and is not a part of the scene, so
     * its figurants went unchecked while two of them stood in a step of the street in every generated world).
     */
    private static synchronized List<Placed> markers()
    {
        if (markers == null)
        {
            markers = new ArrayList<>();
            final Set<String> inScene = new HashSet<>();
            for (final Part part : SCENE.parts)
            {
                inScene.add(part.job().name());
                part.canvas().markers().forEach(m -> markers.add(new Placed(part.job().name(), m)));
            }
            for (final CiteRegistry.Job job : CiteRegistry.get().allJobs(SCENE.plan))
            {
                if (!inScene.contains(job.name()))
                {
                    job.build(SCENE.plan, SCENE.terrain).markers().forEach(m -> markers.add(new Placed(job.name(), m)));
                }
            }
        }
        return markers;
    }

    private static String name(final BlockState s)
    {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }

    private static boolean seat(final BlockState s)
    {
        return s != null && (s.getBlock() instanceof StairBlock && s.getValue(StairBlock.HALF) == Half.BOTTOM || name(s).equals("banc"));
    }

    /** What is wrong with a body standing at this cell, or null. */
    static String problem(final int x, final int y, final int z)
    {
        if (x < CiteBounds.MIN_X || x > CiteBounds.MAX_X || z < CiteBounds.MIN_Z || z > CiteBounds.MAX_Z)
        {
            return "hors de la zone générée";
        }
        for (final int h : new int[] {0, 1})
        {
            final String where = h == 0 ? "pieds" : "tête";
            // Full: a block that hides the view, or one a body cannot share its cell with (a fence, a wall, leaves); the
            // feet may stand on a slab or a carpet laid in their own cell, the head shares its cell with nothing
            final BlockState solid = SCENE.solidState(x, y + h, z);
            final double top = SCENE.collision(x, y + h, z);
            if (h == 0 && seat(SCENE.drawnState(x, y, z)))
            {
                // Seated on a bench or a stair used as one (a bar stool, the bank's benches): the body sits on it
                continue;
            }
            if (h == 0 ? top > 0.5 : top > 0 || solid != null)
            {
                final BlockState s = solid != null ? solid : SCENE.drawnState(x, y + h, z);
                return where + " dans un bloc plein (" + (s == null ? "terrain" : name(s)) + ")";
            }
            if (SCENE.fluid(x, y + h, z))
            {
                return where + " dans l'eau";
            }
        }
        if (SCENE.fluid(x, y - 1, z))
        {
            return "sol mouillé";
        }
        // Something to stand on under the feet (a block, a carpet, a bench), or a slab, a carpet or a seat in their own cell
        final double under = SCENE.collision(x, y - 1, z);
        final double feet = SCENE.collision(x, y, z);
        if (under <= 0 && !(feet > 0 && feet <= 0.5) && !seat(SCENE.drawnState(x, y, z)))
        {
            return "rien de plein sous les pieds (" + (SCENE.drawnState(x, y - 1, z) == null ? "vide" : name(SCENE.drawnState(x, y - 1, z))) + ")";
        }
        return null;
    }

    @Test
    void noOneAppearsInTheWaterOrInABlock()
    {
        final List<String> problems = new ArrayList<>();
        final List<String> animals = new ArrayList<>();
        int checked = 0;
        int crowd = 0;
        for (final Placed p : markers())
        {
            final Marker m = p.marker();
            if (m.kind() == Marker.Kind.COMPTOIR)
            {
                continue;
            }
            if (p.job().equals(fr.kodistan.interregne.cite.decor.Foule.ID))
            {
                crowd++;
            }
            final String why = problem(m.x(), m.y(), m.z());
            if (why == null)
            {
                checked++;
                continue;
            }
            final String line = String.format(Locale.ROOT, "%s %s (%s) en %d %d %d : %s", p.job(), m.id(), m.key(), m.x(), m.y(), m.z(), why);
            (m.kind() == Marker.Kind.PNJ ? problems : animals).add(line);
        }
        if (!animals.isEmpty())
        {
            System.out.println("AVERTISSEMENT animaux (" + animals.size() + ") :\n  " + String.join("\n  ", animals));
        }
        System.out.println("PNJ vérifiés : " + checked + ", dont la foule des rues : " + crowd);
        assertTrue(checked > 50, "too few markers checked: " + checked);
        // Outside the measuring switch the crowd of the streets is its guards only (the passers-by walk on the clients,
        // FouleVoiesTest checks their ways): every one of them must have been checked
        final long expected = fr.kodistan.interregne.cite.decor.Foule.poses(SCENE.plan, SCENE.plan.roads, fr.kodistan.interregne.cite.foule.FouleMode.entites()).size();
        assertTrue(crowd > 0 && crowd == expected, "the crowd of the streets is not checked: " + crowd + " markers for " + expected + " figurants");
        assertTrue(problems.isEmpty(), problems.size() + " PNJ mal placés :\n" + String.join("\n", problems));
    }

    /**
     * Reliquat B2 (R13): the cat of a corner tower's terrace was set inside the turret, in its floor. The animals of the
     * ramparts stand on something full, out of any block.
     */
    @Test
    void theRampartsAnimalsStandOnSolidGround()
    {
        final List<String> problems = new ArrayList<>();
        int cats = 0;
        for (final Placed p : markers())
        {
            final Marker m = p.marker();
            if (m.kind() != Marker.Kind.ANIMAL || !(p.job().equals("tours") || p.job().startsWith("courtine_") || p.job().startsWith("peage")
              || p.job().startsWith("porte_sud") || p.job().startsWith("pont_levis") || p.job().startsWith(fr.kodistan.interregne.cite.murailles.PortesDeVille.ID)))
            {
                continue;
            }
            if (m.key().startsWith("mur_chat_tour_"))
            {
                cats++;
            }
            final String why = problem(m.x(), m.y(), m.z());
            if (why != null)
            {
                problems.add(String.format(Locale.ROOT, "%s %s (%s) en %d %d %d : %s", p.job(), m.id(), m.key(), m.x(), m.y(), m.z(), why));
            }
        }
        assertTrue(cats >= 5, "the cats of the towers' terraces: " + cats);
        assertTrue(problems.isEmpty(), problems.size() + " animaux des remparts mal placés :\n" + String.join("\n", problems));
    }

    @Test
    void theTownCrierStandsOutOfTheFountain()
    {
        boolean found = false;
        for (final Placed p : markers())
        {
            final Marker m = p.marker();
            if (m.kind() == Marker.Kind.PNJ && m.id().equals("crieur_marche"))
            {
                found = true;
                // The fountain's decor is a disc of radius 14 (Fontaine.build)
                assertTrue(Math.hypot(m.x() + 0.5, m.z() + 0.5) > 14, "the crier stands in the fountain at " + m.x() + " " + m.z());
                assertTrue(problem(m.x(), m.y(), m.z()) == null, "crier: " + problem(m.x(), m.y(), m.z()));
            }
        }
        assertTrue(found, "no town crier in the city");
    }
}
