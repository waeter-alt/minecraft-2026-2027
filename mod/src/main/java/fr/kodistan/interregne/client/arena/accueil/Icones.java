package fr.kodistan.interregne.client.arena.accueil;

import net.minecraft.client.gui.GuiGraphics;

/** The welcome's 12 by 12 icons, drawn pixel by pixel so they stay sharp at any size. */
final class Icones
{
    static final String[] EPEES = {"##........##", "###......###", ".###....###.", "..###..###..", "...######...", "....####....", "....####....",
      ".#.######.#.", ".####..####.", "..##....##..", ".####..####.", "##..#..#..##"};
    static final String[] COEUR = {"............", ".###...###..", "#####.#####.", "###########.", "###########.", "###########.", ".#########..",
      "..#######...", "...#####....", "....###.....", ".....#......", "............"};
    private static final String[] ENCLUME = {"............", "###########.", ".###########", "..#########.", "....#####...", ".....###....", ".....###....",
      "....#####...", "..#########.", "..#########.", "............", "............"};
    private static final String[] RELIQUE = {".##########.", "############", "##..####..##", "##..####..##", "############", "#####..#####", "############",
      "##.#.##.#.##", "##.#.##.#.##", "############", ".##########.", "............"};
    private static final String[] FLAMME = {".....#......", ".....##.....", "....###.....", "...####.#...", "..#####.##..", "..########..", ".##########.",
      ".##########.", ".####..####.", "..###..###..", "...##..##...", "............"};
    private static final String[] ECLAIR = {"......####..", ".....####...", "....####....", "...####.....", "..########..", ".....####...", "....####....",
      "...###......", "..###.......", "..##........", ".#..........", "............"};
    private static final String[] PORTE = {"...######...", ".##########.", ".###....###.", "###......###", "##........##", "##........##", "##........##",
      "##........##", "##........##", "##........##", "###......###", "............"};

    private Icones()
    {
    }

    static String[] objectif(final String id)
    {
        return switch (id)
        {
            case "forge" -> ENCLUME;
            case "relique" -> RELIQUE;
            case "noyau" -> ECLAIR;
            case "porte_doree" -> PORTE;
            case "coeur" -> COEUR;
            default -> FLAMME;
        };
    }

    /** At (x, y), {@code pixel} wide each, with the maquette's soft shadow. */
    static void dessiner(final GuiGraphics g, final String[] icone, final int x, final int y, final int pixel, final int argb)
    {
        final int decalage = Math.max(1, pixel / 2);
        final int ombre = (int) ((argb >>> 24) * 0.55) << 24;
        // The whole shadow first: laid pixel by pixel it would darken the icon itself
        passe(g, icone, x + decalage, y + decalage, pixel, ombre);
        passe(g, icone, x, y, pixel, argb);
    }

    private static void passe(final GuiGraphics g, final String[] icone, final int x, final int y, final int pixel, final int argb)
    {
        for (int j = 0; j < icone.length; j++)
        {
            final String ligne = icone[j];
            for (int i = 0; i < ligne.length(); i++)
            {
                if (ligne.charAt(i) != '#')
                {
                    continue;
                }
                int fin = i;
                while (fin < ligne.length() && ligne.charAt(fin) == '#')
                {
                    fin++;
                }
                g.fill(x + i * pixel, y + j * pixel, x + fin * pixel, y + (j + 1) * pixel, argb);
                i = fin;
            }
        }
    }
}
