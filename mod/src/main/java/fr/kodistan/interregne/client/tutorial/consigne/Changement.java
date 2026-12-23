package fr.kodistan.interregne.client.tutorial.consigne;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Mesure;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Mise;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Place;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Style;
import fr.kodistan.interregne.client.ui.Palette;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A change of task seen (conception tuto-interface, P5 and section 8, points 2, 5 and 12), on one leather plate at the
 * top centre: the success and its reward when an objective was paid, then the new task with its reason, then the plate
 * glides to the card's place and becomes the card. A pure function of the time elapsed: no clock, no state.
 */
public final class Changement
{
    public static final long ENTREE_MS   = 220;
    /** The success and its reward: short, the task is what the player waits for (naif-1b). */
    public static final long REUSSITE_MS = 1300;
    public static final long BASCULE_MS  = 200;
    public static final long GLISSE_MS   = 400;
    /** Between the success and the task, the words never fade under this: the plate was caught empty (naif-3, 141). */
    private static final float PLANCHER  = 0.3f;
    private static final long COCHE_MS   = 350;
    private static final ResourceLocation PIECE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_coin.png");
    private static final int PAD_X = 10;
    private static final int PAD_Y = 7;

    /**
     * @param reussite   what was just done (« Construis un entrepôt »), or null when nothing was paid
     * @param recompense « +10 Couronnes, 16 pains, 3 outils », or null
     * @param nouvelle   the task from now on, or null when nothing follows (the success alone, then the plate fades)
     */
    public record Sequence(@Nullable String reussite, @Nullable String recompense, @Nullable Consigne nouvelle)
    {
    }

    private Changement()
    {
    }

    /** How long the new task stays at the centre: time to read it, 350 ms a word, 2.5 s at least. */
    public static long annonce(final Consigne c)
    {
        final String tout = c.texte() + (c.raison() == null ? "" : " " + c.raison());
        return Math.max(2500, 350L * tout.trim().split("\\s+").length);
    }

    /** When the new task takes the plate. */
    public static long debutAnnonce(final Sequence s)
    {
        return s.reussite() == null ? 0 : REUSSITE_MS;
    }

    /** When the plate starts gliding to the card's place. */
    public static long debutGlisse(final Sequence s)
    {
        if (s.nouvelle() == null)
        {
            return REUSSITE_MS;
        }
        return debutAnnonce(s) + (s.reussite() == null ? 0 : BASCULE_MS) + annonce(s.nouvelle());
    }

    public static long duree(final Sequence s)
    {
        return debutGlisse(s) + GLISSE_MS;
    }

    /**
     * The central plate's box {x0, y0, x1, y1} for this sequence, wherever it is in time: what the rest of the HUD keeps off.
     */
    public static int[] plaque(final Mesure m, final Place place, final Sequence s)
    {
        final int centre = place.largeur() / 2;
        final int max = 2 * Math.min(centre - 8, place.droiteLibre() - 4 - centre);
        final Consigne n = s.nouvelle();
        final int col2 = n != null && n.icone() != null ? ConsigneMise.COLONNE : 0;
        final int col1 = 12;
        int texte = n == null ? 0 : col2 + Math.max(m.largeur(n.texte(), true), n.raison() == null ? 0 : m.largeur(n.raison(), false));
        if (s.reussite() != null)
        {
            texte = Math.max(texte, col1 + Math.max(m.largeur(s.reussite(), true), s.recompense() == null ? 0 : 11 + m.largeur(s.recompense(), false)));
        }
        final int w = Math.max(Math.min(150, max), Math.min(max, texte + 2 * PAD_X));
        final int inner = w - 2 * PAD_X;
        final int lignes = Math.max(titre1(m, s, inner).size() + sous1(m, s, inner).size(), titre2(m, n, inner).size() + sous2(m, n, inner).size());
        final int h = 2 * PAD_Y + Math.max(ConsigneMise.ICONE, lignes * ConsigneMise.LIGNE + 2);
        final int y0 = place.sousBarres() > 0 ? place.sousBarres() : 6;
        return new int[] {centre - w / 2, y0, centre - w / 2 + w, y0 + h};
    }

    private static List<String> titre1(final Mesure m, final Sequence s, final int inner)
    {
        return s.reussite() == null ? List.of() : ConsigneMise.envelopper(m, s.reussite(), inner - 12, true);
    }

    private static List<String> sous1(final Mesure m, final Sequence s, final int inner)
    {
        return s.recompense() == null ? List.of() : ConsigneMise.envelopper(m, s.recompense(), inner - 12 - 11, false);
    }

    private static List<String> titre2(final Mesure m, @Nullable final Consigne n, final int inner)
    {
        return n == null ? List.of() : ConsigneMise.envelopper(m, n.texte(), inner - (n.icone() != null ? ConsigneMise.COLONNE : 0), true);
    }

    private static List<String> sous2(final Mesure m, @Nullable final Consigne n, final int inner)
    {
        return n == null || n.raison() == null ? List.of() : ConsigneMise.envelopper(m, n.raison(), inner - (n.icone() != null ? ConsigneMise.COLONNE : 0), false);
    }

    /**
     * The sequence at {@code t} ms; past {@link #duree}, the card alone.
     */
    public static void dessiner(final GuiGraphics g, final Font font, final Style style, final Place place, final Sequence s, final long t,
      final long maintenant)
    {
        final Mesure m = ConsigneDessin.mesure(font);
        final Consigne n = s.nouvelle();
        final Mise finale = n == null ? null : ConsigneMise.calculer(m, style, n, place, false);
        if (t >= duree(s))
        {
            if (finale != null)
            {
                ConsigneDessin.dessiner(g, font, finale, n, maintenant, 0);
            }
            return;
        }
        final int[] plaque = plaque(m, place, s);
        final int inner = plaque[2] - plaque[0] - 2 * PAD_X;
        final List<String> titre2 = titre2(m, n, inner);
        final List<String> sous2 = sous2(m, n, inner);
        final List<String> titre1 = titre1(m, s, inner);
        final List<String> sous1 = sous1(m, s, inner);
        if (n == null)
        {
            // Nothing follows: the success alone, which fades where it stands
            final float fin = Math.min(1f, (duree(s) - t) / (float) GLISSE_MS);
            final float a0 = Dessin.doux(t / (float) ENTREE_MS) * fin;
            ConsigneDessin.plaque(g, plaque[0], plaque[1], plaque[2], plaque[3], Palette.LEATHER, Palette.EDGE, Dessin.GOLD_DARK, a0, true);
            reussite(g, font, m, plaque, titre1, sous1, t, a0);
            return;
        }

        final long a = debutAnnonce(s);
        final long glisse = debutGlisse(s);
        final float entree = Dessin.doux(t / (float) ENTREE_MS);
        if (t < glisse)
        {
            g.pose().pushPose();
            g.pose().translate(0, (1 - entree) * -10, 0);
            ConsigneDessin.plaque(g, plaque[0], plaque[1], plaque[2], plaque[3], Palette.LEATHER, Palette.EDGE, Dessin.GOLD_DARK, entree, true);
            final float bascule = s.reussite() == null ? 1 : Math.min(1, Math.max(0, (t - a) / (float) BASCULE_MS));
            // One leaves, then the other comes: drawn together they were two lines of text over each other (naif-1b, 089)
            if (bascule < 0.5f)
            {
                reussite(g, font, m, plaque, titre1, sous1, t, entree * Math.max(PLANCHER, 1 - 2 * bascule));
            }
            else
            {
                annonce(g, font, m, plaque, n, titre2, sous2, entree * Math.max(PLANCHER, 2 * bascule - 1));
            }
            g.pose().popPose();
            return;
        }
        // The plate becomes the card: its box and colour slide, the task's words give way to the card's
        final float k = Dessin.doux((t - glisse) / (float) GLISSE_MS);
        final int[] b = finale.boite();
        final int x0 = Math.round(plaque[0] + (b[0] - plaque[0]) * k);
        final int y = Math.round(plaque[1] + (b[1] - plaque[1]) * k);
        final int x1 = Math.round(plaque[2] + (b[2] - plaque[2]) * k);
        final int y1 = Math.round(plaque[3] + (b[3] - plaque[3]) * k);
        final float carte = Math.max(0, 2 * k - 1);
        ConsigneDessin.onglets(g, finale, carte);
        ConsigneDessin.plaque(g, x0, y, x1, y1, Dessin.mix(Palette.LEATHER, Palette.PAPER, k), Palette.EDGE, Dessin.mix(Dessin.GOLD_DARK, 0xFFD9A93A, k), 1, true);
        if (k < 0.5f)
        {
            annonce(g, font, m, new int[] {x0, y, x1, y1}, n, titre2, sous2, 1 - 2 * k);
        }
        else
        {
            g.pose().pushPose();
            g.pose().translate(x0 - b[0], y - b[1], 0);
            ConsigneDessin.contenu(g, font, finale, n, maintenant, carte);
            g.pose().popPose();
        }
    }

    private static void reussite(final GuiGraphics g, final Font font, final Mesure m, final int[] plaque, final List<String> titre, final List<String> sous,
      final long t, final float alpha)
    {
        if (alpha < 0.06f)
        {
            return;
        }
        final int col = 12;
        final List<Integer> largeurs = new ArrayList<>();
        titre.forEach(l -> largeurs.add(m.largeur(l, true)));
        sous.forEach(l -> largeurs.add(11 + m.largeur(l, false)));
        final int bloc = col + largeurs.stream().mapToInt(Integer::intValue).max().orElse(0);
        final int lignes = titre.size() + sous.size();
        final int x = (plaque[0] + plaque[2] - bloc) / 2;
        int y = (plaque[1] + plaque[3] - lignes * ConsigneMise.LIGNE - (sous.isEmpty() ? 0 : 2)) / 2 + 1;
        final float pose = 1.6f - 0.6f * Dessin.doux(t / (float) COCHE_MS);
        Dessin.coche(g, x + 4, y + 4, pose, Dessin.alpha(0xFF8FD14F, alpha));
        for (final String ligne : titre)
        {
            g.drawString(font, Component.literal(ligne).withStyle(ChatFormatting.BOLD), x + col, y, Dessin.alpha(Dessin.GOLD, alpha), false);
            y += ConsigneMise.LIGNE;
        }
        y += 2;
        boolean piece = alpha > 0.6f;
        for (final String ligne : sous)
        {
            if (piece)
            {
                g.blit(PIECE, x + col, y - 1, 9, 9, 0, 0, 16, 16, 16, 16);
                piece = false;
            }
            g.drawString(font, ligne, x + col + 11, y, Dessin.alpha(Palette.GOLD_TEXT, alpha), false);
            y += ConsigneMise.LIGNE;
        }
    }

    private static void annonce(final GuiGraphics g, final Font font, final Mesure m, final int[] plaque, final Consigne n, final List<String> titre,
      final List<String> sous, final float alpha)
    {
        if (alpha < 0.06f)
        {
            return;
        }
        final int col = n.icone() != null ? ConsigneMise.COLONNE : 0;
        int large = 0;
        for (final String l : titre)
        {
            large = Math.max(large, m.largeur(l, true));
        }
        for (final String l : sous)
        {
            large = Math.max(large, m.largeur(l, false));
        }
        final int lignes = titre.size() + sous.size();
        final int x = (plaque[0] + plaque[2] - col - large) / 2;
        final int haut = lignes * ConsigneMise.LIGNE + (sous.isEmpty() ? 0 : 2);
        int y = (plaque[1] + plaque[3] - haut) / 2 + 1;
        if (n.icone() != null && alpha > 0.6f)
        {
            ConsigneDessin.icone(g, n.icone(), x, (plaque[1] + plaque[3] - ConsigneMise.ICONE) / 2, 1f);
        }
        for (final String ligne : titre)
        {
            g.drawString(font, Component.literal(ligne).withStyle(ChatFormatting.BOLD), x + col, y, Dessin.alpha(Dessin.GOLD, alpha), false);
            y += ConsigneMise.LIGNE;
        }
        y += 2;
        for (final String ligne : sous)
        {
            g.drawString(font, ligne, x + col, y, Dessin.alpha(Palette.GOLD_TEXT, alpha), false);
            y += ConsigneMise.LIGNE;
        }
    }
}
