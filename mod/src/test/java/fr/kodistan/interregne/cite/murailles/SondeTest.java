package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.MemoryCanvas;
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
        final MemoryCanvas c = MurailleVueTest.build("courtine_6");
        for (int x = -87; x <= -83; x++)
        {
            for (int z = -35; z <= -31; z++)
            {
                final StringBuilder sb = new StringBuilder("x" + x + " z" + z + " g" + MurailleVueTest.TERRAIN.ground(x, z) + ":");
                for (int y = 84; y <= 91; y++)
                {
                    sb.append(' ').append(c.get(x, y, z).getBlock().getName().getString().replace(' ', '_'));
                }
                out.add(sb.toString());
            }
        }
        Files.write(fr.kodistan.interregne.cite.build.CiteShots.folder("").toPath().resolve("sonde.txt"), out);
    }
}
