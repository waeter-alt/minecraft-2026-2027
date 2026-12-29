package fr.kodistan.interregne.client.tutorial;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceFlecheTest
{
    private static final int W = 427;
    private static final int H = 240;
    private static final int TEXTE = 110;
    /** Scale 3: the G tab, a banner beside it, the hotbar, the action bar line. */
    private static final int[] ONGLET = {406, 109, 427, 131};
    private static final int[] BANDEAU = {132, 73, 296, 94};
    private static final int[] BARRE = {122, 190, 304, 240};
    private static final int[] LIGNE = {53, 158, 373, 186};
    private static final int[] CARTE = {4, 4, 212, 62};
    private static final List<int[]> TOUT = List.of(CARTE, ONGLET, LIGNE, BARRE, BANDEAU);

    @Test
    void jamaisSurLOngletNiLeBandeau()
    {
        final float[] p = PlaceFleche.fleche(W - 22, H / 2f, 1, 0, TEXTE, W, H, TOUT);
        assertTrue(PlaceFleche.libre(PlaceFleche.boite(p[0], p[1]), TOUT));
        assertTrue(PlaceFleche.libre(PlaceFleche.texte(p[0], p[1], 1, 0, TEXTE, W, H), TOUT));
        assertTrue(p[0] > W / 2f, "la cible est à droite");
    }

    @Test
    void uneCibleAGaucheResteAGauche()
    {
        final double cos = Math.cos(Math.toRadians(150));
        final double sin = Math.sin(Math.toRadians(150));
        final float[] p = PlaceFleche.fleche(22, 218, cos, sin, TEXTE, W, H, TOUT);
        assertTrue(p[0] <= W / 2f);
        assertTrue(PlaceFleche.libre(PlaceFleche.boite(p[0], p[1]), TOUT));
    }

    @Test
    void laOuOnLaDemandeQuandRienNeGene()
    {
        assertArrayEquals(new float[] {22, 120}, PlaceFleche.fleche(22, 120, -1, 0, TEXTE, W, H, List.of(CARTE)));
    }

    @Test
    void leNomDUnBatimentSousLaPointe()
    {
        final int[] nom = {180, 100, 250, 109};
        final int[] ici = PlaceFleche.sous(215, 94, 80, W, H, List.of(nom));
        assertTrue(PlaceFleche.libre(ici, List.of(nom)));
        // Nowhere near: no label rather than a label over a text
        assertNull(PlaceFleche.sous(215, 94, 80, W, H, List.of(new int[] {0, 0, W, H})));
    }

    /** cv6, 136: the rival's town hall behind the card, the assault's bar above, the spell under the crosshair: only its label showed. */
    @Test
    void unButCacheParLaCarteGardeUneFleche()
    {
        final List<int[]> zones = List.of(new int[] {4, 28, 213, 82}, new int[] {122, 0, 304, 27}, new int[] {201, 135, 225, 167}, new int[] {122, 190, 304, 240}, new int[] {209, 116, 217, 124});
        for (int px = 20; px <= 213; px += 10)
        {
            final double[] p = PlaceFleche.vers(px, 75, 106, 426, 240, zones);
            assertNotNull(p, "sans flèche en " + px);
            assertTrue(PlaceFleche.libre(PlaceFleche.boite((float) p[0], (float) p[1]), zones), "sur une zone prise en " + px);
            assertFalse(PlaceFleche.barre(p[0], p[1], PlaceFleche.texte((float) p[0], (float) p[1], Math.cos(p[2]), Math.sin(p[2]), 106, 426, 240)), "barrée par son étiquette en " + px);
            final double loin = Math.hypot(px - p[0], 75 - p[1]);
            assertEquals(px, p[0] + Math.cos(p[2]) * loin, 0.01, "ne montre pas le but");
            assertEquals(75, p[1] + Math.sin(p[2]) * loin, 0.01, "ne montre pas le but");
        }
    }
}
