package fr.kodistan.interregne.music;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.zone.DetecteurPalais;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The three dungeons' and the palace's music: which dimension is which dungeon, where the palace begins and ends, and the place of
 * both among the sources.
 */
class ZonesDonjonsPalaisTest
{
    private static final String DIM = "minecraft:overworld";
    /** A palace: 100 wide, from z -300 (north) to z -100, with its stair's upper half reaching down to z -50 between x -15 and 15. */
    private static final List<CityZone.Point> PALAIS = List.of(
      new CityZone.Point(-50, -300), new CityZone.Point(50, -300), new CityZone.Point(50, -100),
      new CityZone.Point(15, -100), new CityZone.Point(15, -50), new CityZone.Point(-15, -50), new CityZone.Point(-15, -100),
      new CityZone.Point(-50, -100));
    private static final CityZone CITE = new CityZone(DIM, List.of(), List.of(), List.of(new CityZone.Box(-400, -400, 400, 400)), PALAIS);

    @Test
    void uneDimensionDeDonjonEstReconnueParSonPortailOuParSonNom()
    {
        final List<String> portails = List.of("interregne:racines", "", "interregne:nuees");
        assertEquals(1, DonjonMusique.numero("interregne:racines", portails));
        assertEquals(3, DonjonMusique.numero("interregne:nuees", portails));
        assertEquals(2, DonjonMusique.numero("interregne:donjon_2", portails), "par son nom avant que son portail soit réglé");
        assertEquals(0, DonjonMusique.numero(DIM, portails));
        assertEquals(0, DonjonMusique.numero(DIM, List.of(DIM, DIM, DIM)), "un portail qui mène à la dimension normale ne fait pas du monde un donjon");
        assertEquals(0, DonjonMusique.numero("interregne:arene_feu", List.of()));
    }

    @Test
    void lePalaisCommenceAuMilieuDeLEscalier()
    {
        final DetecteurPalais d = new DetecteurPalais();
        assertFalse(d.update(CITE, DIM, 0, 0), "à la fontaine");
        assertFalse(d.update(CITE, DIM, 0, -40), "au pied de l'escalier");
        assertFalse(d.update(CITE, DIM, 0, -49.5), "juste avant le milieu");
        assertTrue(d.update(CITE, DIM, 0, -50.5), "au milieu de l'escalier : dedans, tout de suite");
    }

    @Test
    void lesDonjonsEtLePalaisPassentAvantLaCite()
    {
        final ZoneTracker t = new ZoneTracker();
        final String ow = "interregne:donjon_1";
        assertEquals(MusicSource.DONJON_1, t.update(null, ow, 0, 0, false, true, true, false, false, false, 0, false, 1, true, true));
        assertEquals(MusicSource.DONJON_3, t.update(null, "interregne:donjon_3", 0, 0, true, true, true, false, false, false, 0, false, 3, true, true));
        assertEquals(MusicSource.SURVIVAL, t.update(null, ow, 0, 0, false, true, true, false, false, false, 0, false, 1, false, true), "sans fichier, un donjon ne gagne pas");
        assertEquals(MusicSource.ARENE, t.update(null, ow, 0, 0, false, true, true, false, true, true, 0, false, 1, true, true), "l'arène passe devant");
        assertEquals(MusicSource.MINIGAME, t.update(null, ow, 0, 0, false, true, true, true, true, true, 0, false, 1, true, true));
    }

    @Test
    void lePalaisSeJoueDansLaCiteEtSeSignale()
    {
        final ZoneTracker t = new ZoneTracker();
        assertEquals(MusicSource.CITY, t.update(CITE, DIM, 0, 0, false, true, true, false, false, false, 300, true, 0, false, true));
        assertFalse(t.inPalace());
        assertEquals(MusicSource.CITY, t.update(CITE, DIM, 0, -40, false, true, true, false, false, false, 300, true, 0, false, true), "devant l'escalier");
        assertEquals(MusicSource.PALAIS, t.update(CITE, DIM, 0, -60, false, true, true, false, false, false, 300, true, 0, false, true), "au milieu de l'escalier");
        assertTrue(t.inPalace());
        assertEquals(MusicSource.PALAIS, t.update(CITE, DIM, 0, -200, false, true, true, false, false, false, 300, true, 0, false, true), "dans la plateforme");
        assertEquals(MusicSource.CITY, t.update(CITE, DIM, 0, -200, false, true, true, false, false, false, 300, true, 0, false, false), "sans fichier du palais, la cité");
    }

    @Test
    void leDetecteurDePalaisAUneHysteresisEtSaitSeTeleporter()
    {
        final DetecteurPalais d = new DetecteurPalais();
        assertTrue(d.update(CITE, DIM, 0, -200), "connexion dans le palais : tout de suite");
        // Quelques blocs hors de la plateforme (x 50 est le bord) : encore dedans par la marge, puis dehors après un délai
        for (double x = 2; x <= 53; x += 2)
        {
            assertTrue(d.update(CITE, DIM, x, -200), "à pied vers le bord, x " + x);
        }
        assertTrue(d.update(CITE, DIM, 53, -200), "dans la marge");
        for (int i = 0; i < DetecteurPalais.DELAI_SORTIE - 2; i++)
        {
            assertTrue(d.update(CITE, DIM, 56, -200), "hors du palais depuis " + i + " ticks : pas encore sorti");
        }
        boolean dedans = true;
        for (int i = 0; i < 4; i++)
        {
            dedans = d.update(CITE, DIM, 56, -200);
        }
        assertFalse(dedans, "sorti après le délai");
        assertTrue(d.update(CITE, DIM, 49, -200), "rentré : tout de suite");
        assertFalse(d.update(CITE, "minecraft:the_nether", 0, -200), "autre dimension : dehors tout de suite");
        assertTrue(d.update(CITE, DIM, 0, -200), "retour par téléportation : dedans tout de suite");
        assertFalse(d.update(CITE, DIM, 0, 300), "téléportation hors du palais : dehors tout de suite");
        assertFalse(d.update(null, DIM, 0, -200), "monde sans cité");
    }

    @Test
    void lesPointsDeBoucleDesQuatreMorceauxExistent() throws IOException
    {
        final JsonObject points;
        try (Reader r = new InputStreamReader(getClass().getResourceAsStream("/assets/interregne/music_loops.json"), StandardCharsets.UTF_8))
        {
            points = JsonParser.parseReader(r).getAsJsonObject();
        }
        for (final String piste : List.of("music.donjon_1.deku_tree", "music.donjon_2.great_bay_temple", "music.donjon_3.city_in_the_sky", "music.palais.daggerfall_palace"))
        {
            final var p = points.getAsJsonObject(piste);
            assertNotNull(p, piste);
            final int debut = p.get("loopStart").getAsInt();
            final int fin = p.get("loopEnd").getAsInt();
            final int fondu = p.get("crossfade").getAsInt();
            assertTrue(fondu <= debut && debut < fin && fin <= p.get("frames").getAsInt(), piste + " : points dans le fichier");
            assertTrue(TrackPools.belongs(piste.substring(0), piste.split("\\.")[1]), piste);
        }
    }

    @Test
    void lEntreeDansLePalaisCoupeNet()
    {
        final Passage entree = Passage.entre(MusicSource.CITY, MusicSource.PALAIS);
        assertFalse(entree.croise(), "pas de fondu croisé en entrant au palais");
        assertTrue(entree.sortie() <= 5 && entree.entree() <= 2, entree.toString());
        assertTrue(Passage.entre(MusicSource.PALAIS, MusicSource.CITY).croise(), "en redescendant, les thèmes se croisent encore");
    }
}
