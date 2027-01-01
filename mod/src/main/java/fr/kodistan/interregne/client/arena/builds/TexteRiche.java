package fr.kodistan.interregne.client.arena.builds;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A sheet's text with its figures in colour (the mock-up's {@code riche}): <code>{D:14}</code> damage, <code>{H:9}</code>
 * healing, <code>{V:4}</code> a value that level 2 changes, <code>[gèle]</code> a control. Wrapped by words, never cut;
 * a figure stays with what touches it.
 */
final class TexteRiche
{
    static final int DEGATS = 0xFFB3261E;
    static final int SOIN = 0xFF2E7D32;
    static final int VALEUR = 0xFF8A5A00;
    static final int CONTROLE = 0xFF1F5FA8;
    private static final int ESPACE = 4;
    static final int LIGNE = 10;

    private static final Pattern MORCEAU = Pattern.compile("\\{([DHV]):([^}]*)}|\\[|]|[^{\\[\\]]+");

    private record Mot(String texte, int couleur, boolean gras)
    {
        int largeur(final Font font)
        {
            return gras ? font.width(Component.literal(texte).withStyle(ChatFormatting.BOLD)) : font.width(texte);
        }
    }

    private TexteRiche()
    {
    }

    /** A space that never breaks before a unit or a French punctuation mark, nor after an opening quote. */
    static String insecables(final String texte)
    {
        return texte.replaceAll(" ([:?!;»%])", "\u00A0$1").replace("« ", "«\u00A0").replaceAll("([\\d}]) (s|bloc|blocs)(?![\\p{L}])", "$1\u00A0$2");
    }

    /** Groups of pieces with no space between them. */
    private static List<List<Mot>> groupes(final String texte, final int base)
    {
        final List<List<Mot>> groupes = new ArrayList<>();
        boolean colle = false;
        int couleur = base;
        final Matcher m = MORCEAU.matcher(insecables(texte));
        while (m.find())
        {
            if (m.group(1) != null)
            {
                final int c = switch (m.group(1))
                {
                    case "D" -> DEGATS;
                    case "H" -> SOIN;
                    default -> VALEUR;
                };
                ajouter(groupes, new Mot(m.group(2), c, true), colle);
                colle = true;
                continue;
            }
            final String brut = m.group();
            if (brut.equals("[") || brut.equals("]"))
            {
                couleur = brut.equals("[") ? CONTROLE : base;
                continue;
            }
            for (final String q : brut.split("(?<= )|(?= )"))
            {
                if (q.equals(" "))
                {
                    colle = false;
                }
                else if (!q.isEmpty())
                {
                    ajouter(groupes, new Mot(q, couleur, false), colle);
                    colle = true;
                }
            }
        }
        return groupes;
    }

    private static void ajouter(final List<List<Mot>> groupes, final Mot mot, final boolean colle)
    {
        if (!colle || groupes.isEmpty())
        {
            groupes.add(new ArrayList<>());
        }
        groupes.getLast().add(mot);
    }

    static int hauteur(final Font font, final String texte, final int w)
    {
        return dessiner(null, font, texte, 0, 0, w, 0);
    }

    /**
     * @param g null to measure only
     * @return the y below the text
     */
    static int dessiner(final GuiGraphics g, final Font font, final String texte, final int x, final int y0, final int w, final int base)
    {
        int y = y0;
        int dx = 0;
        for (final List<Mot> groupe : groupes(texte, base))
        {
            final int l = groupe.stream().mapToInt(mot -> mot.largeur(font)).sum();
            if (dx > 0 && dx + ESPACE + l > w)
            {
                dx = 0;
                y += LIGNE;
            }
            else if (dx > 0)
            {
                dx += ESPACE;
            }
            for (final Mot mot : groupe)
            {
                if (g != null)
                {
                    final Component c = mot.gras() ? Component.literal(mot.texte()).withStyle(ChatFormatting.BOLD) : Component.literal(mot.texte());
                    g.drawString(font, c, x + dx, y, mot.couleur(), false);
                }
                dx += mot.largeur(font);
            }
        }
        return y + LIGNE;
    }
}
