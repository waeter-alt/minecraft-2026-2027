package fr.kodistan.interregne.client.tutorial;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
}
