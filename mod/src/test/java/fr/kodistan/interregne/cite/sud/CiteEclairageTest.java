package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Site;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The city has no muraille, so WallSpawnGuard does not keep monsters out of it, and the test world (peaceful, no mob
 * spawning) would hide it: every building, as {@link Job#build} hands it to the generator, must leave no covered cell
 * where a monster could stand without block light.
 */
class CiteEclairageTest
{
    @Test
    void noDarkCellUnderAnyRoof()
    {
        final CitePlan plan = CitePlan.load();
        final CiteTerrain terrain = new CiteTerrain(plan);
        final List<String> dark = new ArrayList<>();
        int buildings = 0;
        int lights = 0;
        for (final Job job : CiteRegistry.get().allJobs(plan))
        {
            if (job.element() == null || !job.structure().layer().equals(CiteRegistry.BATIMENTS))
            {
                continue;
            }
            final MemoryCanvas c = job.build(plan, terrain);
            final Site.Area area = job.element().shape()::containsBlock;
            final int[] left = Bati.releverObscurite(c, area, terrain::ground);
            buildings++;
            lights += count(c);
            if (left[0] > 0)
            {
                dark.add(job.name() + ": " + left[0] + " cases sombres où un monstre tient");
            }
        }
        System.out.println("Éclairage : " + buildings + " bâtiments, " + lights + " sources de lumière en tout");
        assertTrue(buildings > 0, "aucun bâtiment construit");
        assertTrue(dark.isEmpty(), String.join("\n", dark));
    }

    /**
     * Reliquat B2 (R12): the open terraces of the towers (about 390 dark cells on the corner ones) get no cell where a monster
     * could stand without block light, as the tower pass hands them to the generator.
     */
    @Test
    void noDarkCellOnTheTowersTerraces()
    {
        final fr.kodistan.interregne.cite.build.CiteScene scene = fr.kodistan.interregne.cite.build.CiteScene.get();
        final fr.kodistan.interregne.cite.murailles.Rempart rempart = new fr.kodistan.interregne.cite.murailles.Rempart(scene.plan, scene.terrain::ground);
        final MemoryCanvas towers = scene.part("tours").canvas();
        final List<String> dark = new ArrayList<>();
        int terraces = 0;
        for (final fr.kodistan.interregne.cite.murailles.Rempart.Round t : rempart.rounds)
        {
            if (t.kind() == fr.kodistan.interregne.cite.murailles.Rempart.Kind.PORTE || !fr.kodistan.interregne.cite.murailles.Tour.terrace(t))
            {
                continue;
            }
            terraces++;
            final List<int[]> cells = fr.kodistan.interregne.cite.murailles.Terrasses.relever(towers, t, fr.kodistan.interregne.cite.murailles.Tour.deck(t, rempart));
            if (!cells.isEmpty())
            {
                dark.add(t.id() + " (" + t.kind() + ") : " + cells.size() + " cases à lumière 0, dont " + cells.get(0)[0] + " " + cells.get(0)[1] + " " + cells.get(0)[2]);
            }
        }
        System.out.println("Terrasses des tours : " + terraces + " relevées");
        assertTrue(terraces >= 5, "the corner towers and the bastion have terraces: " + terraces);
        assertTrue(dark.isEmpty(), String.join("\n", dark));
    }

    private static int count(final MemoryCanvas c)
    {
        final int[] b = c.bounds();
        int n = 0;
        if (b == null)
        {
            return 0;
        }
        for (int x = b[0]; x <= b[3]; x++)
        {
            for (int y = b[1]; y <= b[4]; y++)
            {
                for (int z = b[2]; z <= b[5]; z++)
                {
                    if (c.drawn(x, y, z) && c.get(x, y, z).getLightEmission(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO) > 0)
                    {
                        n++;
                    }
                }
            }
        }
        return n;
    }
}
