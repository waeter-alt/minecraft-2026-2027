package fr.kodistan.interregne.client.tutorial.consigne;

import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Bloc;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Genre;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Mesure;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Mise;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Style;
import fr.kodistan.interregne.client.ui.Palette;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Draws a {@link Consigne} laid out by {@link ConsigneMise}. Pure: it reads no state of the game, everything comes from
 * its arguments (the clock too), so the same call draws the same picture. Fills and the game's font only, in GUI units.
 */
public final class ConsigneDessin
{
    /** The pale ink of what is not to be done now. */
    private static final int PALE = Palette.MUTED;
    private static final int FIL = 0xFFD9A93A;
    private static final int CUIR_VIDE = 0xFFA5825A;

    private ConsigneDessin()
    {
    }

    /** The game's font as a measure, bold included. */
    public static Mesure mesure(final Font font)
    {
        return (texte, gras) -> font.width(texte(texte, gras));
    }

    private static Component texte(final String texte, final boolean gras)
    {
        return gras ? Component.literal(texte).withStyle(ChatFormatting.BOLD) : Component.literal(texte);
    }

    /**
     * The whole card.
     *
     * @param maintenant the clock, for the dot that breathes
     * @param pulse      0..1, the gold halo of the nudge (P10); 0 for none
     */
    public static void dessiner(final GuiGraphics g, final Font font, final Mise mise, final Consigne consigne, final long maintenant, final float pulse)
    {
        final int[] b = mise.boite();
        if (pulse > 0.02f)
        {
            final int halo = Dessin.alpha(Dessin.GOLD, pulse);
            g.fill(b[0] - 1, b[1] - 2, b[2] + 1, b[1] - 1, halo);
            g.fill(b[0] - 1, b[3] + 1, b[2] + 1, b[3] + 2, halo);
            g.fill(b[0] - 2, b[1] - 1, b[0] - 1, b[3] + 1, halo);
            g.fill(b[2] + 1, b[1] - 1, b[2] + 2, b[3] + 1, halo);
        }
        onglets(g, mise, 1);
        plaque(g, b[0], b[1], b[2], b[3], Palette.PAPER, Palette.EDGE, FIL, 1, true);
        contenu(g, font, mise, consigne, maintenant, 1);
    }

    /**
     * A rounded plate with its soft shadow, every colour times {@code alpha}; no pixel is painted twice, so it fades evenly.
     */
    public static void plaque(final GuiGraphics g, final int x0, final int y0, final int x1, final int y1, final int fond, final int bord, final int haut,
      final float alpha, final boolean ombre)
    {
        if (alpha < 0.03f)
        {
            return;
        }
        final int f = Dessin.alpha(fond, alpha);
        final int e = Dessin.alpha(bord, alpha);
        if (ombre)
        {
            final int o = Dessin.alpha(0x40000000, alpha);
            g.fill(x0 + 2, y1, x1 + 1, y1 + 2, o);
            g.fill(x1, y0 + 2, x1 + 2, y1, o);
        }
        g.fill(x0 + 2, y0, x1 - 2, y0 + 1, e);
        g.fill(x0 + 1, y0 + 1, x0 + 2, y0 + 2, e);
        g.fill(x1 - 2, y0 + 1, x1 - 1, y0 + 2, e);
        g.fill(x0 + 2, y0 + 1, x1 - 2, y0 + 2, Dessin.alpha(haut, alpha));
        g.fill(x0, y0 + 2, x0 + 1, y1 - 2, e);
        g.fill(x1 - 1, y0 + 2, x1, y1 - 2, e);
        g.fill(x0 + 1, y0 + 2, x1 - 1, y1 - 2, f);
        g.fill(x0 + 1, y1 - 2, x0 + 2, y1 - 1, e);
        g.fill(x1 - 2, y1 - 2, x1 - 1, y1 - 1, e);
        g.fill(x0 + 2, y1 - 2, x1 - 2, y1 - 1, f);
        g.fill(x0 + 2, y1 - 1, x1 - 2, y1, e);
    }

    /** The leather tags under the plate of style C. */
    public static void onglets(final GuiGraphics g, final Mise mise, final float alpha)
    {
        for (final int[] o : mise.onglets())
        {
            plaque(g, o[0], o[1], o[2], o[3], Palette.LEATHER, Palette.EDGE, Palette.LEATHER, alpha, true);
        }
    }

    /**
     * Everything written on the card, without its plates.
     */
    public static void contenu(final GuiGraphics g, final Font font, final Mise mise, final Consigne c, final long maintenant, final float alpha)
    {
        if (alpha < 0.06f)
        {
            return;
        }
        final int[] box = mise.boite();
        if (mise.icone() != null && c.icone() != null && alpha > 0.6f)
        {
            icone(g, c.icone(), mise.icone()[0], mise.icone()[1], 1f);
        }
        if (mise.pilule() != null && mise.piluleTexte() != null)
        {
            final int[] p = mise.pilule();
            plaque(g, p[0], p[1], p[2], p[3], Palette.AMBER_SOFT, Palette.AMBER, Palette.PAPER_LIGHT, alpha, false);
            g.drawString(font, mise.piluleTexte(), p[0] + 4, p[1] + 2, Dessin.alpha(Palette.AMBER_TEXT, alpha), false);
        }
        if (mise.filet() != null)
        {
            g.fill(mise.filet()[0], mise.filet()[1], mise.filet()[2], mise.filet()[1] + 1, Dessin.alpha(Palette.RULE, alpha * 0.7f));
        }
        if (mise.separateur() != null)
        {
            g.fill(mise.separateur()[0], mise.separateur()[1], mise.separateur()[0] + 1, mise.separateur()[2], Dessin.alpha(Palette.RULE, alpha));
        }
        for (final Bloc b : mise.blocs())
        {
            final int col = b.x() - box[0] - ConsigneMise.PAD;
            final int cx = mise.style() == Style.C ? b.x() - 5 : b.x() - (col >= ConsigneMise.ICONE ? 12 : 7);
            int couleur = switch (b.genre())
            {
                case CONSIGNE -> c.attente() ? PALE : Palette.INK;
                case LONG, IDEE -> Palette.INK;
                case OU, CIBLE -> Palette.AMBER_TEXT;
                default -> PALE;
            };
            if (b.surCuir())
            {
                couleur = Palette.GOLD_TEXT;
            }
            switch (b.genre())
            {
                case FAIT -> Dessin.coche(g, cx, b.y() + 4, 1f, Dessin.alpha(Palette.GREEN, alpha));
                case IDEE -> {
                    g.fill(cx - 1, b.y() + 2, cx + 2, b.y() + 5, Dessin.alpha(Dessin.GOLD_DARK, alpha));
                    g.fill(cx, b.y() + 3, cx + 1, b.y() + 4, Dessin.alpha(Dessin.GOLD, alpha));
                }
                case OU -> {
                    if (c.ou() != null && c.ou().categorie() != null && alpha > 0.6f)
                    {
                        icone(g, new Consigne.Icone(null, c.ou().categorie()), b.x() - 11, b.y() - 1, 0.625f);
                    }
                }
                case CIBLE -> fleche(g, b.x() - 10, b.y(), Dessin.alpha(b.surCuir() ? Dessin.GOLD : Palette.AMBER, alpha));
                case PIED -> pastilles(g, b.x() - 5 - (c.total() * (ConsigneMise.PASTILLE + 2) - 2), b.y() + 1, c, b.surCuir(), maintenant, alpha);
                default -> {
                }
            }
            int y = b.y();
            for (final String ligne : b.lignes())
            {
                g.drawString(font, texte(ligne, b.gras()), b.x(), y, Dessin.alpha(couleur, alpha), false);
                y += ConsigneMise.LIGNE;
            }
        }
    }

    /** An item or a catalogue category's icon, 16 px times {@code echelle}. */
    public static void icone(final GuiGraphics g, final Consigne.Icone icone, final int x, final int y, final float echelle)
    {
        final ItemStack stack = stack(icone);
        if (stack == null || stack.isEmpty())
        {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(echelle, echelle, 1);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    @Nullable
    private static ItemStack stack(final Consigne.Icone icone)
    {
        if (icone.objet() != null)
        {
            return icone.objet();
        }
        try
        {
            return icone.categorie() == null ? null : CatalogueIndex.Need.valueOf(icone.categorie()).icon();
        }
        catch (final IllegalArgumentException e)
        {
            return null;
        }
    }

    /** A small arrow pointing right, 8 by 7. */
    private static void fleche(final GuiGraphics g, final int x, final int y, final int couleur)
    {
        g.fill(x, y + 3, x + 5, y + 5, couleur);
        g.fill(x + 4, y + 1, x + 5, y + 7, couleur);
        g.fill(x + 5, y + 2, x + 6, y + 6, couleur);
        g.fill(x + 6, y + 3, x + 7, y + 5, couleur);
    }

    /**
     * The chapter's dots: done full and green, the one in progress gold and breathing, the ones to come hollow. The last
     * one turns gold when the chapter can be closed now.
     */
    private static void pastilles(final GuiGraphics g, final int x, final int y, final Consigne c, final boolean cuir, final long maintenant, final float alpha)
    {
        final float souffle = 0.5f + 0.5f * Mth.sin((float) (maintenant % 1600) / 1600f * Mth.TWO_PI);
        for (int i = 0; i < c.total(); i++)
        {
            final int px = x + i * (ConsigneMise.PASTILLE + 2);
            final boolean derniere = c.pret() && i == c.total() - 1;
            if (i < c.faites())
            {
                pastille(g, px, y, Dessin.alpha(cuir ? Palette.GREEN_LIGHT : Palette.GREEN, alpha), 0);
            }
            else if (i == c.faites() || derniere)
            {
                pastille(g, px, y, Dessin.alpha(cuir ? Dessin.GOLD_EDGE : Dessin.GOLD_DARK, alpha),
                  Dessin.alpha(Dessin.mix(cuir ? Dessin.GOLD : 0xFFE9B020, 0xFFFFE9A0, i == c.faites() ? souffle : 0), alpha));
            }
            else
            {
                pastille(g, px, y, Dessin.alpha(cuir ? CUIR_VIDE : Palette.RULE, alpha), -1);
            }
        }
    }

    /** A 5 px dot: {@code coeur} 0 = full, -1 = hollow, else the colour of its heart. */
    private static void pastille(final GuiGraphics g, final int x, final int y, final int couleur, final int coeur)
    {
        g.fill(x + 1, y, x + 4, y + 1, couleur);
        g.fill(x + 1, y + 4, x + 4, y + 5, couleur);
        g.fill(x, y + 1, x + 1, y + 4, couleur);
        g.fill(x + 4, y + 1, x + 5, y + 4, couleur);
        if (coeur != -1)
        {
            g.fill(x + 1, y + 1, x + 4, y + 4, coeur == 0 ? couleur : coeur);
        }
    }
}
