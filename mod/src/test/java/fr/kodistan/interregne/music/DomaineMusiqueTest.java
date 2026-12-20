package fr.kodistan.interregne.music;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The imperial domain's music: its place among the sources, its fades, and the place each theme is taken up again from.
 */
class DomaineMusiqueTest
{
    private static final String DIM = "minecraft:overworld";
    private static final CityZone CITE = CityZone.square(DIM, 0, 0, 100);

    private final ZoneTracker tracker = new ZoneTracker();

    private MusicSource a(final double x, final boolean colonie, final boolean jeu, final boolean arene, final boolean morceau)
    {
        return tracker.update(CITE, DIM, x, 0, colonie, true, true, jeu, arene, true, 300, morceau);
    }

    @Test
    void leDomainePasseApresLaCiteEtAvantLaVille()
    {
        assertEquals(MusicSource.CITY, a(0, true, false, false, true));
        assertEquals(MusicSource.DOMAINE, a(250, true, false, false, true));
        assertTrue(tracker.silencesVanilla());
        assertEquals(MusicSource.COLONY, a(900, true, false, false, true));
        assertEquals(MusicSource.SURVIVAL, a(2000, false, false, false, true));
        assertEquals(MusicSource.MINIGAME, a(250, false, true, true, true));
        assertEquals(MusicSource.ARENE, a(250, false, false, true, true));
    }

    @Test
    void sansLeFichierToutResteCommeAvant()
    {
        assertEquals(MusicSource.SURVIVAL, a(250, false, false, false, false));
        assertFalse(tracker.silencesVanilla(), "la musique de Minecraft joue");
        assertEquals(MusicSource.COLONY, a(250, true, false, false, false));
    }

    private static Voice pleine()
    {
        final Voice v = new Voice(false);
        for (int i = 0; i < Fade.IN_TICKS; i++)
        {
            v.tick();
        }
        return v;
    }

    private static double puissance(final Voice a, final Voice b)
    {
        return a.volume() * a.volume() + b.volume() * b.volume();
    }

    @Test
    void leFonduEnchaineGardeLaPuissanceMemeRetourneEnRoute()
    {
        final Passage p = Passage.entre(MusicSource.CITY, MusicSource.DOMAINE);
        assertTrue(p.croise());
        assertEquals(p, Passage.entre(MusicSource.DOMAINE, MusicSource.CITY));
        final Voice cite = pleine();
        final Voice domaine = new Voice(true);
        domaine.fadeIn(p.entree(), true);
        domaine.hold(false);
        cite.fadeOut(p.sortie(), true);
        for (int i = 0; i < 50 + p.sortie(); i++)
        {
            final float c = cite.volume();
            final float d = domaine.volume();
            if (i == 50)
            {
                // the player turns round
                cite.fadeIn(p.entree(), true);
                domaine.fadeOut(p.sortie(), true);
                assertEquals(c, cite.volume(), 1e-5);
                assertEquals(d, domaine.volume(), 1e-5);
            }
            cite.tick();
            domaine.tick();
            assertEquals(1.0, puissance(cite, domaine), 0.001, "tick " + i);
            assertTrue(Math.abs(cite.volume() - c) < 0.021 && Math.abs(domaine.volume() - d) < 0.021, "sans saut");
        }
        assertEquals(1F, cite.volume(), 1e-5);
        assertTrue(domaine.gone());
    }

    @Test
    void changerDeCourbeNeChangePasLeVolume()
    {
        final Voice v = new Voice(false);
        v.fadeIn(80, true);
        for (int i = 0; i < 30; i++)
        {
            v.tick();
        }
        final float avant = v.volume();
        v.fadeOut(60);
        assertEquals(avant, v.volume(), 1e-4);
        v.fadeIn(80, true);
        assertEquals(avant, v.volume(), 1e-4);
    }

    @Test
    void unePisteDejaEntendueNEstJamaisCoupeeParLAttente()
    {
        final Voice v = pleine();
        v.hold(true);
        assertEquals(1F, v.volume());
    }

    @Test
    void leDomaineEstEteintAvantLeRetourDeLaMusiqueDeMinecraft()
    {
        final Passage sortie = Passage.entre(MusicSource.DOMAINE, MusicSource.SURVIVAL);
        assertTrue(sortie.sortie() > Passage.CROISE_TICKS, "plus long qu'entre cité et Domaine");
        assertTrue(sortie.sortie() < ZoneTracker.RELEASE_HOLD_TICKS);
        assertEquals(Voice.YIELD_TICKS, Passage.entre(MusicSource.DOMAINE, MusicSource.MINIGAME).sortie());
    }

    @Test
    void leMorceauReprendOuIlEnEtait()
    {
        final Reprise places = new Reprise();
        assertEquals(0, places.position("music.domaine.x", 10));
        places.entendu("music.domaine.x", 500, 1000);
        places.entendu("music.cite.y", 80, 1100);
        assertEquals(500, places.position("music.domaine.x", 1000 + Reprise.OUBLI_TICKS));
        assertEquals(80, places.position("music.cite.y", 1200));
        assertEquals(0, places.position("music.domaine.x", 1001 + Reprise.OUBLI_TICKS), "trop tard : du début");
        places.oublier();
        assertEquals(0, places.position("music.cite.y", 1200));
    }
}
