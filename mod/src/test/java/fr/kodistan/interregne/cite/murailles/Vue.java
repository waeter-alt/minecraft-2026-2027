package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.CiteShots;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * Isometric view in true colours of a crop of a canvas, from any of four corners, to judge a build by eye: blocks are
 * painted back to front, three faces each, with slabs at half height.
 */
final class Vue
{
    private Vue()
    {
    }

    static int rgb(final BlockState s)
    {
        final String n = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        if (n.contains("moss")) return 0x6E8C5E;
        if (n.contains("cracked")) return 0x8A8A86;
        if (n.equals("polished_andesite") || n.contains("chainage")) return 0xB8B8B2;
        if (n.contains("andesite")) return 0x8D8D88;
        if (n.contains("merlon")) return 0xC4C4BC;
        if (n.contains("stone_brick") || n.contains("pierre")) return 0xA3A39C;
        if (n.equals("stone") || n.equals("cobblestone")) return 0x7E7E7A;
        if (n.contains("pave")) return 0xA89C86;
        if (n.contains("tuile_rouge") || n.equals("bricks")) return 0xB5483A;
        if (n.contains("ardoise") || n.contains("deepslate")) return 0x4A5068;
        if (n.contains("tuile_violette") || n.contains("purpur")) return 0x7E55A0;
        if (n.contains("brune") || n.contains("spruce")) return 0x7A5A34;
        if (n.contains("dark_oak") || n.contains("colombage")) return 0x4A3722;
        if (n.contains("planks") || n.contains("plancher") || n.contains("oak")) return 0xA98652;
        if (n.contains("red_terracotta")) return 0xA8382E; if (n.contains("white_terracotta")) return 0xE6E0D6; if (n.contains("crepi") || n.contains("terracotta")) return 0xE6DBC0;
        if (n.contains("iron") || n.contains("chain")) return 0x606468;
        if (n.contains("lantern") || n.contains("lanterne") || n.contains("campfire") || n.contains("glow")) return 0xFFC93C;
        if (n.contains("banniere") || n.contains("banner")) return 0xC82838;
        if (n.contains("girouette") || n.contains("gold")) return 0xE8B820;
        if (n.contains("leaves") || n.contains("vine") || n.contains("haie") || n.contains("grass") || n.contains("jardiniere")) return 0x4E8A3A;
        if (n.contains("flower") || n.contains("tulip") || n.contains("poppy") || n.contains("rose")) return 0xD65A8C;
        if (n.contains("glass") || n.contains("vitre")) return 0x9EC8E0;
        if (n.contains("barrel") || n.contains("tonneau")) return 0x8A6A3A;
        if (n.contains("hay")) return 0xD8B83A;
        if (n.contains("water")) return 0x3F76E4;
        if (n.contains("dirt") || n.contains("path") || n.contains("farmland")) return 0x7A5A3A;
        if (n.contains("wool") || n.contains("concrete")) return 0xCC3344;
        final int col = CiteShots.color(s);
        return col >= 0 ? col : 0xFF00FF;
    }

    /**
     * A vertical cut through the canvas, seen from the south (cut at z = fixed, x from a0 to a1) or from the east (cut at x = fixed, z from a0 to a1), several
     * cuts side by side separated by a thin line.
     */
    static BufferedImage coupe(final MemoryCanvas c, final boolean alongX, final int[] fixed, final int a0, final int a1, final int y0, final int y1, final int scale)
    {
        final int w = a1 - a0 + 1;
        final int h = y1 - y0 + 1;
        final BufferedImage img = new BufferedImage((w * scale + 6) * fixed.length, h * scale, BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = img.createGraphics();
        g.setColor(new Color(0xDCE8F2));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        for (int i = 0; i < fixed.length; i++)
        {
            final int ox = i * (w * scale + 6);
            for (int a = a0; a <= a1; a++)
            {
                for (int y = y0; y <= y1; y++)
                {
                    final BlockState s = alongX ? c.get(a, y, fixed[i]) : c.get(fixed[i], y, a);
                    if (s.isAir())
                    {
                        continue;
                    }
                    final int top = y1 - y;
                    double hh = 1;
                    double off = 0;
                    if (s.getBlock() instanceof SlabBlock)
                    {
                        final SlabType t = s.getValue(SlabBlock.TYPE);
                        hh = t == SlabType.DOUBLE ? 1 : 0.5;
                        off = t == SlabType.TOP ? 0 : (t == SlabType.BOTTOM ? 0.5 : 0);
                    }
                    g.setColor(new Color(rgb(s)));
                    g.fillRect(ox + (a - a0) * scale, (int) (top * scale + off * scale), scale, (int) (hh * scale));
                    g.setColor(new Color(0, 0, 0, 40));
                    g.drawRect(ox + (a - a0) * scale, (int) (top * scale + off * scale), scale - 1, (int) (hh * scale) - 1);
                }
            }
            g.setColor(Color.RED);
            g.fillRect(ox + w * scale, 0, 6, img.getHeight());
        }
        g.dispose();
        return img;
    }

    static BufferedImage iso(final MemoryCanvas c, final int x0, final int z0, final int x1, final int z1, final int y0, final int y1, final int rot, final int scale)
    {
        final int w = (rot & 1) == 0 ? x1 - x0 + 1 : z1 - z0 + 1;
        final int d = (rot & 1) == 0 ? z1 - z0 + 1 : x1 - x0 + 1;
        final int h = y1 - y0 + 1;
        final double ex = scale * 0.866;
        final double ey = scale * 0.5;
        final int width = (int) ((w + d) * ex) + 20;
        final int height = (int) ((w + d) * ey + h * scale) + 20;
        final BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xDCE8F2));
        g.fillRect(0, 0, width, height);
        for (int u = 0; u < w; u++)
        {
            for (int v = 0; v < d; v++)
            {
                final int wx;
                final int wz;
                switch (rot & 3)
                {
                    case 0 -> { wx = x0 + u; wz = z0 + v; }
                    case 1 -> { wx = x0 + v; wz = z1 - u; }
                    case 2 -> { wx = x1 - u; wz = z1 - v; }
                    default -> { wx = x1 - v; wz = z0 + u; }
                }
                for (int y = y0; y <= y1; y++)
                {
                    final BlockState s = c.get(wx, y, wz);
                    if (s.isAir())
                    {
                        continue;
                    }
                    double top = 1;
                    double bottom = 0;
                    if (s.getBlock() instanceof SlabBlock)
                    {
                        final SlabType t = s.getValue(SlabBlock.TYPE);
                        if (t == SlabType.BOTTOM) top = 0.5;
                        if (t == SlabType.TOP) bottom = 0.5;
                    }
                    else if (s.getBlock() instanceof TrapDoorBlock)
                    {
                        top = 0.2;
                    }
                    cube(g, rgb(s), (u - v) * ex + (d * ex) + 10, (u + v) * ey + h * scale - (y - y0 + 1) * scale + 10, ex, ey, scale, bottom, top);
                }
            }
        }
        g.dispose();
        return img;
    }

    private static void cube(final Graphics2D g, final int col, final double cx, final double cy, final double ex, final double ey, final int sc, final double bottom,
      final double top)
    {
        final double yTop = cy + (1 - top) * sc;
        final double yBot = cy + (1 - bottom) * sc;
        final int[] tx = {(int) cx, (int) (cx + ex), (int) cx, (int) (cx - ex)};
        final int[] ty = {(int) yTop, (int) (yTop + ey), (int) (yTop + 2 * ey), (int) (yTop + ey)};
        final int[] lx = {(int) (cx - ex), (int) cx, (int) cx, (int) (cx - ex)};
        final int[] ly = {(int) (yTop + ey), (int) (yTop + 2 * ey), (int) (yBot + 2 * ey), (int) (yBot + ey)};
        final int[] rx = {(int) cx, (int) (cx + ex), (int) (cx + ex), (int) cx};
        final int[] ry = {(int) (yTop + 2 * ey), (int) (yTop + ey), (int) (yBot + ey), (int) (yBot + 2 * ey)};
        g.setColor(shade(col, 0.82));
        g.fillPolygon(lx, ly, 4);
        g.setColor(shade(col, 0.62));
        g.fillPolygon(rx, ry, 4);
        g.setColor(shade(col, 1.08));
        g.fillPolygon(tx, ty, 4);
        g.setColor(new Color(0, 0, 0, 30));
        g.drawPolygon(tx, ty, 4);
    }

    private static Color shade(final int rgb, final double f)
    {
        final int r = (int) Math.min(255, (rgb >> 16 & 255) * f);
        final int gr = (int) Math.min(255, (rgb >> 8 & 255) * f);
        final int b = (int) Math.min(255, (rgb & 255) * f);
        return new Color(r, gr, b);
    }
}
