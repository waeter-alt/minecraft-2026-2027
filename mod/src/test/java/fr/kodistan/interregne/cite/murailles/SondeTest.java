package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.murailles.Rempart.Cote;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

class SondeTest
{
    @Test
    void sonde() throws Exception
    {
        final List<String> out = new ArrayList<>();
        final Rempart r = new Rempart(MurailleVueTest.PLAN, MurailleVueTest.TERRAIN::ground);
        out.add("flancs: " + r.rounds(Rempart.Kind.FLANC).size() + " jonctions " + r.rounds(Rempart.Kind.JONCTION).size());
        for (final Cote w : r.cotes)
        {
            out.add("cote " + w.index + " len " + (int) w.seg.length + " runs " + Escaliers.runs(r, w));
        }
        final Cote w = r.cotes.get(6);
        final MemoryCanvas c = MurailleVueTest.build("courtine_6");
        final Escaliers.Run run = Escaliers.runs(r, w).get(0);
        for (int i = -2; i <= 3; i++)
        {
            final double s0 = run.s0() + run.dir() * (i + 0.5);
            for (int k = -1; k <= 4; k++)
            {
                final double[] p = w.at(s0, k - 2 + 0.5);
                final int x = (int) Math.floor(p[0]);
                final int z = (int) Math.floor(p[1]);
                final StringBuilder sb = new StringBuilder("i" + i + " k" + k + " (" + x + "," + z + ") g" + MurailleVueTest.TERRAIN.ground(x, z) + ":");
                for (int y = run.ground() - 1; y <= run.ground() + 5; y++)
                {
                    sb.append(' ').append(c.get(x, y, z).getBlock().getName().getString().replace(' ', '_').replace("block.interregne.", ""));
                }
                out.add(sb.toString());
            }
        }
        Files.write(fr.kodistan.interregne.cite.build.CiteShots.folder("").toPath().resolve("sonde.txt"), out);
    }
}
