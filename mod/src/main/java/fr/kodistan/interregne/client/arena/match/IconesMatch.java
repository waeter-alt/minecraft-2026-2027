package fr.kodistan.interregne.client.arena.match;

import net.minecraft.client.gui.GuiGraphics;

import java.util.Map;

/**
 * The match screen's 12 by 12 icons, by objective and event id, so that each one has its own and the same everywhere
 * (panel, clock, announcement, marker). The first six come as they are from the mock-up Duncan approved.
 */
public final class IconesMatch
{
    public static final String COFFRE = "coffre";
    public static final String CRANE = "crane";
    public static final String COURONNE = "couronne";

    private static final Map<String, String[]> ICONES = Map.ofEntries(
      // From the mock-up
      Map.entry("forge", new String[] {"............", "###########.", ".###########", "..#########.", "....#####...", ".....###....", ".....###....",
        "....#####...", "..#########.", "..#########.", "............", "............"}),
      Map.entry("eruption", new String[] {".....#......", "...#...#....", ".....#......", "....###.....", "....###.....", "...#####....", "...#####....",
        "..#######...", ".#########..", ".#########..", "###########.", "............"}),
      Map.entry(COFFRE, new String[] {"............", ".##########.", "############", "############", "#####..#####", "............", "#####..#####",
        "############", "############", "############", ".##########.", "............"}),
      Map.entry(CRANE, new String[] {"...######...", "..########..", ".##########.", ".##..##..##.", ".##..##..##.", ".##########.", "..####.###..",
        "...######...", "...#.##.#...", "...#.##.#...", "............", "............"}),
      Map.entry(COURONNE, new String[] {"............", ".#...##...#.", ".#...##...#.", ".##.####.##.", ".##########.", ".##########.", ".##########.",
        ".##########.", "............", ".##########.", "............", "............"}),
      Map.entry("flamme", new String[] {".....#......", ".....##.....", "....###.....", "...####.#...", "..#####.##..", "..########..", ".##########.",
        ".##########.", ".####..####.", "..###..###..", "...##..##...", "............"}),
      // Objectives
      Map.entry("feu_tour", new String[] {"......#.....", ".....##.....", "....####....", "....#.##....", ".....##.....", "..##.##.##..", "..########..",
        "...######...", "...##..##...", "...##..##...", "...######...", "..########.."}),
      Map.entry("noyau", new String[] {"....####....", "..##....##..", ".#........#.", ".#...##...#.", "#...####...#", "#..######..#", "#..######..#",
        "#...####...#", ".#...##...#.", ".#........#.", "..##....##..", "....####...."}),
      Map.entry("coeur", new String[] {"............", ".###...###..", "#####.#####.", "###########.", "###########.", "###########.", ".#########..",
        "..#######...", "...#####....", "....###.....", ".....#......", "............"}),
      Map.entry("relique", new String[] {".##########.", "############", "##..####..##", "##..####..##", "############", "#####..#####", "############",
        "##.#.##.#.##", "##.#.##.#.##", "############", ".##########.", "............"}),
      Map.entry("porte_doree", new String[] {"...######...", ".##########.", ".###....###.", "###......###", "##........##", "##........##",
        "##........##", "##........##", "##........##", "##........##", "###......###", "............"}),
      // Events
      Map.entry("blizzard", new String[] {"....#..#....", ".....##.....", ".#...##...#.", "..#..##..#..", "#..#.##.#..#", ".####..####.", ".####..####.",
        "#..#.##.#..#", "..#..##..#..", ".#...##...#.", ".....##.....", "....#..#...."}),
      Map.entry("orage", new String[] {"....####....", "..########..", ".##########.", "############", "############", ".##########.", ".....###....",
        "....###.....", "...######...", ".....###....", "....##......", "....#......."}),
      Map.entry("surtension", new String[] {"............", "...###..###.", "..###..###..", ".###..###...", ".#########..", "...###..###.", "..###..###..",
        ".###..###...", ".##...##....", ".#....#.....", "............", "............"}),
      Map.entry("brouillage", new String[] {"............", ".........#..", "###.....###.", "####..######", "...####.##..", "....##..#...", "....##..#...",
        "...####.##..", "####..######", "###.....###.", ".........#..", "............"}),
      Map.entry("panne", new String[] {"#...####....", ".#.######...", "..#.######..", ".#.#.#####..", ".##.#.####..", ".###.#.###..", "..###.#.#...",
        "...###.#....", "....##..#...", "....####.#..", ".....##...#.", "....####...#"}),
      Map.entry("maelstrom", new String[] {"...######...", "..#......#..", ".#..####..#.", "#..#....#..#", "#.#..##..#.#", "#.#.#.#..#.#", "#.#.#...#..#",
        "#.#..###..#.", "#..#.....#..", ".#..#####...", "..#.........", "...#######.."}),
      Map.entry("frenesie", new String[] {".....##.....", ".#...##...#.", "..#..##..#..", "...######...", "...######...", "############", "############",
        "...######...", "...######...", "..#..##..#..", ".#...##...#.", ".....##....."}));

    /** The side of every icon, in its own pixels. */
    public static final int COTE = 12;

    private IconesMatch()
    {
    }

    public static boolean existe(final String id)
    {
        return ICONES.containsKey(id);
    }

    static Map<String, String[]> toutes()
    {
        return ICONES;
    }

    /** At (x, y), each of its pixels {@code pixel} wide, with the mock-up's soft shadow. Nothing for an unknown id. */
    public static void dessiner(final GuiGraphics graphics, final String id, final float x, final float y, final float pixel, final int argb)
    {
        final String[] icone = ICONES.get(id);
        if (icone == null)
        {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(pixel, pixel, 1);
        graphics.pose().pushPose();
        graphics.pose().translate(0.5F, 0.5F, 0);
        // In one draw: out of drawManaged, each fill is a draw call of its own
        graphics.drawManaged(() -> {
            passe(graphics, icone, (int) ((argb >>> 24) * 0.55F) << 24);
            graphics.pose().popPose();
            passe(graphics, icone, argb);
        });
        graphics.pose().popPose();
    }

    private static void passe(final GuiGraphics graphics, final String[] icone, final int argb)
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
                graphics.fill(i, j, fin, j + 1, argb);
                i = fin;
            }
        }
    }
}
