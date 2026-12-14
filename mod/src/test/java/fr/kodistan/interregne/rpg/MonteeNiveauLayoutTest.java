package fr.kodistan.interregne.rpg;

import fr.kodistan.interregne.client.rpg.niveau.MonteeNiveauHud;
import fr.kodistan.interregne.client.rpg.niveau.MonteeNiveauHud.Boite;
import fr.kodistan.interregne.client.rpg.niveau.MonteeNiveauHud.Mise;
import fr.kodistan.interregne.network.MonteeNiveauPayload.Montee;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The level-up layer's layout (docs/rpg-niveau.md) on the two tightest GUI screens the project checks: 1553×1011 at GUI
 * scale 4 (388×252) and 1708×960 at scale 4 (427×240). Text is measured with a worst-case fixed-width font (every
 * character as wide as Minecraft's widest common glyph, 6), so the real font only does better.
 */
class MonteeNiveauLayoutTest
{
    private static final ToIntFunction<String> PIRE = s -> s.codePointCount(0, s.length()) * 6;
    private static final ResourceLocation CLASSE = ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "class_skills");
    private static final ResourceLocation ARME = ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "weapon_skills");
    private static final int[][] ECRANS = {{388, 252}, {427, 240}};

    private static List<String> lignes(final Montee... montees)
    {
        return MonteeNiveauHud.lignesBanniere(List.of(montees));
    }

    /** Hearts row top with armour, or two rows of hearts (absorption) plus armour: the highest status stack. */
    private static int[] statuts(final int h)
    {
        return new int[] {h - 29, h - 49, h - 39 - 8 - 10};
    }

    private static void verifier(final String cas, final int w, final int h, final int statut, final boolean gaucher, final Mise m)
    {
        final String ou = cas + " " + w + "x" + h + " statut " + statut + (gaucher ? " gaucher" : "");
        final Boite hotbar = new Boite(w / 2.0 - 91, h - 22, 182, 22);
        final Boite mainSeconde = new Boite(w / 2.0 + 91, h - 23, 29, 24);
        final List<Boite> toutes = List.of(m.barre(), m.banniere(), m.plaque(), m.badge(), m.pastille());
        for (final Boite b : toutes)
        {
            assertTrue(b.dans(w, h), ou + " : hors écran " + b);
        }
        assertEquals(1.0, m.echelleBanniere(), 1e-9, ou + " : la bannière ne devrait pas avoir à rétrécir");
        assertEquals(1.0, m.echellePlaque(), 1e-9, ou + " : la plaque ne devrait pas avoir à rétrécir");

        // Top to bottom: banner, plate, tree bar, status rows; nothing crosses
        assertTrue(m.banniere().bas() <= m.plaque().y(), ou + " : bannière sur la plaque");
        assertTrue(m.plaque().bas() <= m.barre().y(), ou + " : plaque sur la barre de l'arbre");
        assertTrue(m.barre().bas() <= statut, ou + " : barre de l'arbre sur les cœurs ou l'armure");

        // Badge and its counter: beside the hotbar, never on it nor on the off-hand slot, nor on the rest
        for (final Boite b : List.of(m.badge(), m.pastille()))
        {
            assertFalse(b.coupe(hotbar), ou + " : badge sur la barre d'action");
            if (gaucher)
            {
                assertFalse(b.coupe(mainSeconde), ou + " : badge sur la main secondaire");
            }
            assertFalse(b.coupe(m.barre()), ou + " : badge sur la barre de l'arbre");
            assertFalse(b.coupe(m.plaque()), ou + " : badge sur la plaque");
            assertFalse(b.coupe(m.banniere()), ou + " : badge sur la bannière");
        }
    }

    @Test
    void uneCategorieTientSurLesEcransLesPlusSerres()
    {
        for (final int[] e : ECRANS)
        {
            for (final int statut : statuts(e[1]))
            {
                for (final boolean gaucher : new boolean[] {false, true})
                {
                    final Mise m = Mise.calculer(e[0], e[1], statut, gaucher, PIRE, 6, 7, lignes(new Montee(CLASSE, 6, 7)), 1, "K", 1);
                    verifier("une catégorie", e[0], e[1], statut, gaucher, m);
                }
            }
        }
    }

    @Test
    void annonceFusionneeEtGrosNombresTiennent()
    {
        for (final int[] e : ECRANS)
        {
            for (final int statut : statuts(e[1]))
            {
                for (final boolean gaucher : new boolean[] {false, true})
                {
                    // Two trees at three-digit levels, +12 points, a long key name, 100 points on the badge
                    final Mise m = Mise.calculer(e[0], e[1], statut, gaucher, PIRE, 99, 112,
                      lignes(new Montee(CLASSE, 99, 112), new Montee(ARME, 98, 105)), 12, "Maj D", 100);
                    verifier("fusionnée", e[0], e[1], statut, gaucher, m);
                }
            }
        }
    }

    @Test
    void lignesDeLaBanniere()
    {
        assertEquals(List.of("Ton personnage : compétences de classe"), lignes(new Montee(CLASSE, 6, 7)));
        // Merged: whose levels these are, then one line per tree, class first whatever the order received
        assertEquals(List.of("Ton personnage", "Compétences de classe — Niv. 7", "Compétences d'arme — Niv. 5"), lignes(new Montee(ARME, 4, 5), new Montee(CLASSE, 6, 7)));
        assertEquals("+1 point de compétence", Mise.texteGain(1));
        assertEquals("+3 points de compétence", Mise.texteGain(3));
    }

    @Test
    void lignesDeChat()
    {
        assertEquals("✦ Niveau 7 (classe) — 1 point de compétence à dépenser : touche [K]",
          MonteeNiveauHud.ligneChat(List.of(new Montee(CLASSE, 6, 7)), 1, "K").getString());
        assertEquals("✦ Classe niv. 7, arme niv. 5 — 2 points de compétence à dépenser : touche [K]",
          MonteeNiveauHud.ligneChat(List.of(new Montee(ARME, 4, 5), new Montee(CLASSE, 6, 7)), 2, "K").getString());
        // Points already spent: the level alone
        assertEquals("✦ Niveau 7 (arme)", MonteeNiveauHud.ligneChat(List.of(new Montee(ARME, 6, 7)), 0, "K").getString());
    }
}
