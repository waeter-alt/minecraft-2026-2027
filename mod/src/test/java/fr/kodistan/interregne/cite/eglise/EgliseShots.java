package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.build.CiteShots;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.awt.image.BufferedImage;
import java.util.function.Predicate;

/**
 * Pictures of the church that tell the blocks apart (the city's own shots colour by map colour, where the kit's roof
 * tiles are invisible): roofs red or slate, glass in its colours, portals glowing, and cut-away views to look inside.
 */
final class EgliseShots
{
    interface Cell
    {
        boolean keep(int x, int y, int z);
    }

    private EgliseShots()
    {
    }

    static int color(final BlockState s)
    {
        if (s.isAir())
        {
            return -1;
        }
        final String path = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        if (path.startsWith("tuile_rouge") || path.equals("bricks") || path.endsWith("brick_stairs") && path.startsWith("brick"))
        {
            return 0xB8402E;
        }
        if (path.startsWith("tuile_ardoise") || path.startsWith("deepslate_tile"))
        {
            return 0x4C5E7E;
        }
        if (path.startsWith("tuile_violette"))
        {
            return 0x7A4C9C;
        }
        if (path.equals("vitrail_bleu"))
        {
            return 0x3A6AE8;
        }
        if (path.equals("vitrail_rouge"))
        {
            return 0xE03A30;
        }
        if (path.equals("vitrail_or"))
        {
            return 0xF2C230;
        }
        if (path.equals("vitrail_vert"))
        {
            return 0x38B848;
        }
        if (path.equals("vitrail_violet"))
        {
            return 0x9848D8;
        }
        if (path.equals("portail_surface"))
        {
            final PortalDefs.Def def = PortalDefs.byIndex(s.getValue(PortalBlock.PORTAIL));
            return def == null || !def.dungeon() ? 0xFF8A30 : 0x9A5CFF;
        }
        if (path.equals("pierre_runique"))
        {
            return 0x58DCEC;
        }
        if (path.equals("cadran_horloge") || path.equals("smooth_quartz") || path.equals("quartz_block"))
        {
            return 0xF2EAD0;
        }
        if (path.equals("tableau_groupes"))
        {
            return 0xB88A50;
        }
        if (path.contains("planks") || path.contains("log") || path.contains("door") || path.contains("trapdoor") || path.contains("fence") || path.equals("lectern"))
        {
            return 0x7A5232;
        }
        if (path.contains("carpet"))
        {
            return path.startsWith("red") ? 0xB02828 : 0xE8C030;
        }
        if (path.contains("stone_brick") || path.contains("stone") && !path.contains("black"))
        {
            return path.contains("mossy") ? 0x7C8C70 : 0x9A9892;
        }
        if (path.contains("andesite"))
        {
            return 0xB0B0AA;
        }
        if (path.contains("gold"))
        {
            return 0xF0C020;
        }
        if (path.contains("lantern") || path.contains("candle") || path.contains("campfire"))
        {
            return 0xFFD060;
        }
        if (path.contains("cherry_leaves"))
        {
            return 0xF0A8C8;
        }
        if (path.contains("leaves") || path.contains("grass") || path.contains("azalea") || path.contains("moss"))
        {
            return 0x4C9A3C;
        }
        if (path.equals("lightning_rod") || path.equals("bell"))
        {
            return 0xE08A40;
        }
        final int c = CiteShots.color(s);
        return c >= 0 ? c : s.getBlock() == Blocks.AIR ? -1 : 0x909090;
    }

    static MemoryCanvas cut(final MemoryCanvas c, final Cell keep)
    {
        final MemoryCanvas out = new MemoryCanvas();
        c.forEach((x, y, z, s) -> {
            if (keep.keep(x, y, z))
            {
                out.set(x, y, z, s);
            }
        });
        return out;
    }

    /**
     * Quarter turn about the vertical axis, so every side of the building can be seen by the same isometric view.
     */
    static MemoryCanvas turn(final MemoryCanvas c, final int quarters)
    {
        MemoryCanvas cur = c;
        for (int i = 0; i < quarters; i++)
        {
            final MemoryCanvas next = new MemoryCanvas();
            cur.forEach((x, y, z, s) -> next.set(-z, y, x, s));
            cur = next;
        }
        return cur;
    }

    static BufferedImage side(final MemoryCanvas c, final int[] b, final int view, final int scale)
    {
        final boolean alongX = view <= 1;
        final int w = alongX ? b[3] - b[0] + 1 : b[5] - b[2] + 1;
        final int depth = alongX ? b[5] - b[2] + 1 : b[3] - b[0] + 1;
        final int h = b[4] - b[1] + 1;
        final BufferedImage img = new BufferedImage(w * scale, h * scale, BufferedImage.TYPE_INT_RGB);
        for (int u = 0; u < w; u++)
        {
            for (int y = 0; y < h; y++)
            {
                int col = 0xDDE8F0;
                for (int k = 0; k < depth; k++)
                {
                    final int x;
                    final int z;
                    switch (view)
                    {
                        case 0 -> {
                            x = b[0] + u;
                            z = b[5] - k;
                        }
                        case 1 -> {
                            x = b[3] - u;
                            z = b[2] + k;
                        }
                        case 2 -> {
                            x = b[3] - k;
                            z = b[5] - u;
                        }
                        default -> {
                            x = b[0] + k;
                            z = b[2] + u;
                        }
                    }
                    final int found = color(c.get(x, b[1] + y, z));
                    if (found >= 0)
                    {
                        col = CiteShots.shade(found, 1.0 - 0.45 * k / Math.max(1.0, depth));
                        break;
                    }
                }
                CiteShots.fill(img, u * scale, (h - 1 - y) * scale, scale, scale, col);
                if (scale >= 8)
                {
                    CiteShots.fill(img, u * scale, (h - 1 - y) * scale, scale, 1, CiteShots.shade(col, 0.93));
                    CiteShots.fill(img, u * scale, (h - 1 - y) * scale, 1, scale, CiteShots.shade(col, 0.93));
                }
            }
        }
        return img;
    }

    static BufferedImage top(final MemoryCanvas c, final int[] b, final int scale)
    {
        final int w = b[3] - b[0] + 1;
        final int d = b[5] - b[2] + 1;
        final BufferedImage img = new BufferedImage(w * scale, d * scale, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                int col = 0xE8E4D8;
                for (int y = b[4]; y >= b[1]; y--)
                {
                    final int found = color(c.get(b[0] + x, y, b[2] + z));
                    if (found >= 0)
                    {
                        col = CiteShots.shade(found, 0.7 + 0.3 * (y - b[1]) / Math.max(1.0, b[4] - b[1]));
                        break;
                    }
                }
                CiteShots.fill(img, x * scale, z * scale, scale, scale, col);
                if (scale >= 8)
                {
                    CiteShots.fill(img, x * scale, z * scale, scale, 1, CiteShots.shade(col, 0.92));
                    CiteShots.fill(img, x * scale, z * scale, 1, scale, CiteShots.shade(col, 0.92));
                }
            }
        }
        return img;
    }

    static BufferedImage iso(final MemoryCanvas c, final int[] b, final int s)
    {
        final int w = b[3] - b[0] + 1;
        final int d = b[5] - b[2] + 1;
        final int h = b[4] - b[1] + 1;
        final int imgW = (w + d) * s + 2 * s;
        final int imgH = (w + d) * s / 2 + h * s + 2 * s;
        final BufferedImage img = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_RGB);
        CiteShots.fill(img, 0, 0, imgW, imgH, 0xEEF2F5);
        final int ox = d * s + s;
        final int oy = h * s + s;
        for (int sum = 0; sum <= w + d - 2; sum++)
        {
            for (int y = 0; y < h; y++)
            {
                for (int x = Math.max(0, sum - d + 1); x <= Math.min(w - 1, sum); x++)
                {
                    final int z = sum - x;
                    final int col = color(c.get(b[0] + x, b[1] + y, b[2] + z));
                    if (col < 0)
                    {
                        continue;
                    }
                    final boolean topOpen = color(c.get(b[0] + x, b[1] + y + 1, b[2] + z)) < 0;
                    final boolean southOpen = color(c.get(b[0] + x, b[1] + y, b[2] + z + 1)) < 0;
                    final boolean eastOpen = color(c.get(b[0] + x + 1, b[1] + y, b[2] + z)) < 0;
                    if (!topOpen && !southOpen && !eastOpen)
                    {
                        continue;
                    }
                    cube(img, ox + (x - z) * s, oy + (x + z) * s / 2 - y * s, s, col);
                }
            }
        }
        return img;
    }

    private static void cube(final BufferedImage img, final int sx, final int sy, final int s, final int col)
    {
        final int top = CiteShots.shade(col, 1.1);
        final int left = CiteShots.shade(col, 0.82);
        final int right = CiteShots.shade(col, 0.6);
        for (int i = 0; i < s; i++)
        {
            final int half = i < s / 2 ? i * 2 + 1 : (s - i) * 2 - 1;
            CiteShots.fill(img, sx - half, sy - s + i, half * 2, 1, top);
        }
        for (int i = 0; i < s; i++)
        {
            for (int k = 0; k < s; k++)
            {
                put(img, sx - s + k, sy - s / 2 + i + k / 2, left);
                put(img, sx + k, sy - k / 2 + i, right);
            }
        }
    }

    private static void put(final BufferedImage img, final int x, final int y, final int col)
    {
        if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight())
        {
            img.setRGB(x, y, col);
        }
    }
}
