package fr.kodistan.interregne.client.hut;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * No old window of MineColonies or Structurize opens for a player (retour S2 de Duncan). The guard decides by class name;
 * here every window of the mods' own jars is looked for, so that an update adding one is noticed before a player sees it.
 */
class EcransConnusTest
{
    /** One class of each library: it tells where its jar is. */
    private static final String[] TEMOINS = {"com/minecolonies/core/client/gui/WindowBuildBuilding", "com/ldtteam/structurize/client/gui/WindowSwitchPack",
      "com/ldtteam/blockui/views/BOWindow"};
    private static final String FENETRE = "com/ldtteam/blockui/views/BOWindow";

    private record Classe(String parent, int acces)
    {
    }

    private static final Map<String, Classe> CLASSES = new HashMap<>();

    @BeforeAll
    static void lireLesJars() throws IOException, URISyntaxException
    {
        for (final String temoin : TEMOINS)
        {
            final URL url = EcransConnusTest.class.getClassLoader().getResource(temoin + ".class");
            assertTrue(url != null, temoin + " introuvable");
            if (url.openConnection() instanceof JarURLConnection jar)
            {
                for (final JarEntry entry : Collections.list(jar.getJarFile().entries()))
                {
                    if (entry.getName().endsWith(".class") && entry.getName().startsWith("com/"))
                    {
                        lire(jar.getJarFile().getInputStream(entry).readAllBytes());
                    }
                }
                continue;
            }
            // NeoForge's test launcher opens the mods as its own file system
            try (Stream<Path> fichiers = Files.walk(Path.of(url.toURI()).getRoot().resolve("com")))
            {
                for (final Path each : (Iterable<Path>) fichiers.filter(f -> f.toString().endsWith(".class"))::iterator)
                {
                    lire(Files.readAllBytes(each));
                }
            }
        }
    }

    private static void lire(final byte[] classe)
    {
        final ClassReader lu = new ClassReader(classe);
        CLASSES.put(lu.getClassName(), new Classe(lu.getSuperName(), lu.getAccess()));
    }

    private static boolean ecran(final String nom)
    {
        for (String n = nom; n != null; n = CLASSES.containsKey(n) ? CLASSES.get(n).parent() : null)
        {
            if (n.equals(FENETRE) || n.startsWith("net/minecraft/client/gui/screens/"))
            {
                return true;
            }
        }
        return false;
    }

    @Test
    void everyWindowOfTheModsIsKnown()
    {
        final TreeSet<String> inconnus = new TreeSet<>();
        int vus = 0;
        for (final Map.Entry<String, Classe> each : CLASSES.entrySet())
        {
            final String nom = each.getKey();
            // BOWindow and BOScreen are the frame every window is made in
            if ((each.getValue().acces() & Opcodes.ACC_ABSTRACT) != 0 || nom.equals(FENETRE) || nom.equals("com/ldtteam/blockui/BOScreen") || !ecran(nom))
            {
                continue;
            }
            vus++;
            if (!EcransConnus.connu(nom.replace('/', '.')))
            {
                inconnus.add(nom.replace('/', '.'));
            }
        }
        assertTrue(vus > 60, vus + " fenêtres trouvées : la recherche ne voit plus rien");
        assertTrue(inconnus.isEmpty(), "fenêtres que personne n'a regardées (à classer dans EcransConnus) : " + inconnus);
    }

    @Test
    void theWindowOfTheRepairButtonIsReplaced()
    {
        assertEquals(EcransConnus.Sort.REMPLACE, EcransConnus.sort("com.minecolonies.core.client.gui.WindowBuildBuilding"));
        assertEquals(EcransConnus.Sort.REMPLACE, EcransConnus.sort("com.minecolonies.core.client.gui.WindowDecorationController"));
    }

    /** The flag's window, until Duncan's new screen is there: no other may slip in beside it. */
    @Test
    void onlyTheFlagsWindowIsStillLetThrough()
    {
        assertEquals(java.util.Set.of("com.minecolonies.core.client.gui.WindowBannerPicker"), EcransConnus.PROVISOIRES);
    }

    @Test
    void aWindowNobodyLookedAtStaysClosed()
    {
        assertTrue(EcransConnus.surveille("com.minecolonies.core.client.gui.WindowOfTheNextVersion"));
        assertEquals(EcransConnus.Sort.REFUSE, EcransConnus.sort("com.minecolonies.core.client.gui.WindowOfTheNextVersion"));
        assertFalse(EcransConnus.surveille("fr.kodistan.interregne.client.hut.HutScreen"));
    }

    @Test
    void noRefusalNamesAScreenThePlayerNeverSaw()
    {
        assertFalse(EcransConnus.refus("com.minecolonies.core.client.gui.questlog.WindowQuestLog").isBlank());
    }
}
