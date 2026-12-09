package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.decor.Abords;
import fr.kodistan.interregne.cite.maisons.QuartierMaisons;
import fr.kodistan.interregne.cite.place.Fontaine;
import fr.kodistan.interregne.cite.place.Marche;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The square, its decor and the palace with the kit pieces Duncan criticised (conception B2b §5.2 to §5.4, task T9):
 * combined awnings, big banners with room around them, spouts with or without their basin. The square's, the decor's and
 * the palace's structures are held to the rules now; the whole city only with CITE_B2B_STRICT=1, while the shops of the
 * other tasks are being rebuilt.
 */
class CiteKitDecorTest
{
    /** The structures this task rebuilt: market, fountain, church forecourt, houses' quarter, palace and its stair and canals. */
    private static final Set<String> MINE = Set.of(Marche.ID, Fontaine.ID, Abords.Parvis.ID, QuartierMaisons.ID, "palais_imperial", "grand_escalier",
      "canaux_palais", "jardin_palais");

    private static final Predicate<String> OWN = name -> MINE.contains(name.contains("/") ? name.substring(0, name.indexOf('/')) : name);

    private final CiteScene scene = CiteScene.get();

    @Test
    void awningsCombineSlopedAndFlat()
    {
        final int[] seen = {0};
        final List<String> problems = CiteKitChecks.auventsCombines(scene, OWN, seen);
        assertTrue(seen[0] >= 8, "only " + seen[0] + " sloped awnings on the square and in the decor: the kit's awnings are missing");
        assertTrue(problems.isEmpty(), problems.size() + " sloped awnings alone:\n  " + String.join("\n  ", problems));
    }

    @Test
    void awningsCombineSlopedAndFlatInTheWholeCity()
    {
        Assumptions.assumeTrue(CiteDoorsTest.STRICT, "CITE_B2B_STRICT=1 : règle B2b, sautée tant que les structures sont refaites");
        final List<String> problems = CiteKitChecks.auventsCombines(scene, name -> true, new int[1]);
        assertTrue(problems.isEmpty(), problems.size() + " sloped awnings alone:\n  " + String.join("\n  ", problems));
    }

    @Test
    void bigBannersHaveRoom() throws IOException
    {
        final int[] seen = {0};
        final List<String> problems = CiteKitChecks.bannieresDegagees(scene, OWN, seen);
        writeSmallBanners();
        assertTrue(seen[0] > 0, "no big imperial banner in the palace");
        assertTrue(problems.isEmpty(), problems.size() + " big banners without room:\n  " + String.join("\n  ", problems));
    }

    @Test
    void bigBannersHaveRoomInTheWholeCity()
    {
        Assumptions.assumeTrue(CiteDoorsTest.STRICT, "CITE_B2B_STRICT=1 : règle B2b, sautée tant que les structures sont refaites");
        final List<String> problems = CiteKitChecks.bannieresDegagees(scene, name -> true, new int[1]);
        assertTrue(problems.isEmpty(), problems.size() + " big banners without room:\n  " + String.join("\n  ", problems));
    }

    /** Spouts that pour into a pool or a canal have no basin; the others keep theirs. */
    @Test
    void spoutsPouringIntoWaterHaveNoBasin()
    {
        final int[] seen = {0, 0};
        final List<String> problems = CiteKitChecks.becs(scene, seen);
        System.out.println("[spouts] without basin " + seen[0] + ", with basin " + seen[1]);
        assertTrue(seen[0] >= 4, "only " + seen[0] + " spouts without a basin: the fountain's four should have none");
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    /** The arches of the market stand at both tips of the crescent, with their board. */
    @Test
    void marketArchesHaveTheirBoard()
    {
        final CiteScene.Part market = scene.part(Marche.ID);
        assertTrue(market != null, "no market");
        final net.minecraft.world.level.block.Block stand = Geant.repli(Geant.piece(Marche.ARCH_BOARD)).getBlock();
        final int[] cells = {0};
        market.canvas().forEach((x, y, z, s) -> {
            final String id = CiteChecks.blockId(s);
            if (Math.abs(x) > 60 && (id.equals(Marche.ARCH_BOARD) || id.equals("geant_plein") || s.getBlock() == stand))
            {
                cells[0]++;
            }
        });
        assertTrue(cells[0] >= 24, "the market's arch boards are missing (" + cells[0] + " cells)");
    }

    /**
     * The small kit banners left in the city (where the big one has no room, or in a structure not rebuilt yet), written to
     * build/cite-shots/bannieres-petites.txt for the task's report.
     */
    private void writeSmallBanners() throws IOException
    {
        final List<String> lines = new ArrayList<>();
        for (final CiteScene.Part part : scene.parts)
        {
            part.canvas().forEach((x, y, z, s) -> {
                if ("banniere_imperiale".equals(CiteChecks.blockId(s)))
                {
                    lines.add(part.job().name() + " " + x + " " + y + " " + z);
                }
            });
        }
        Files.writeString(new File(CiteShots.folder(""), "bannieres-petites.txt").toPath(), lines.size() + " small banners\n" + String.join("\n", lines) + "\n",
          StandardCharsets.UTF_8);
        System.out.println("[banners] " + lines.size() + " small banners left, see build/cite-shots/bannieres-petites.txt");
    }
}
