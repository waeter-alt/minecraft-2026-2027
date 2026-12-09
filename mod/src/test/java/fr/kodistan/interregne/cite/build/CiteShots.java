package fr.kodistan.interregne.cite.build;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Pictures of a memory canvas, coloured by each block's map colour: seen from above (shaded by height), from the four
 * sides, and in a small isometric view from the south-east. Written to build/cite-shots/.
 */
public final class CiteShots
{
    private static final int GLASS = 0xB8DCEB;

    private CiteShots()
    {
    }

    /**
     * build/cite-shots/&lt;folder&gt;, created.
     */
    public static File folder(final String folder)
    {
        File build = new File(java.net.URLDecoder.decode(CiteShots.class.getProtectionDomain().getCodeSource().getLocation().getPath(), java.nio.charset.StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        final File dir = new File(new File(build, "cite-shots"), folder);
        dir.mkdirs();
        return dir;
    }

    /**
     * The colour of a block, or -1 when it is not drawn (air, nothing on the map).
     */
    public static int color(final BlockState state)
    {
        if (state.isAir())
        {
            return -1;
        }
        final MapColor map = state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (map == MapColor.NONE && CiteKitColors.of(state) >= 0)
        {
            return CiteKitColors.of(state);
        }
        if (map == MapColor.NONE)
        {
            final int kit = kitColor(state);
            if (kit >= 0)
            {
                return kit;
            }
            return state.getBlock() instanceof IronBarsBlock || state.getBlock() instanceof TransparentBlock || state.getBlock() instanceof StainedGlassPaneBlock
                     ? GLASS : -1;
        }
        return map.col;
    }

    /**
     * The kit's blocks have no map colour: a stand-in by name, so they show in the pictures.
     */
    private static int kitColor(final BlockState state)
    {
        final net.minecraft.resources.ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!id.getNamespace().equals("interregne"))
        {
            return -1;
        }
        final String n = id.getPath();
        if (n.startsWith("tuile_rouge")) return 0xB0422E;
        if (n.startsWith("tuile_ardoise")) return 0x586270;
        if (n.startsWith("tuile_violette")) return 0x70468A;
        if (n.startsWith("tuile_")) return 0x7A5232;
        if (n.startsWith("crepi") || n.startsWith("colombage")) return 0xECDEBA;
        if (n.startsWith("soubassement") || n.startsWith("pave") || n.startsWith("dalle_quai") || n.startsWith("merlon") || n.startsWith("borne")) return 0x96948E;
        if (n.startsWith("auvent_raye_rouge")) return 0xB8302C;
        if (n.startsWith("auvent")) return 0x3C8048;
        if (n.startsWith("machine_a_sous")) return 0xA02A2C;
        if (n.startsWith("table_jeu")) return 0x1F6A3A;
        if (n.startsWith("roue_roulette")) return 0xC42C30;
        if (n.startsWith("lustre") || n.startsWith("gemme") || n.startsWith("girouette") || n.startsWith("enseigne") || n.startsWith("banniere")) return 0xE8B838;
        if (n.startsWith("jardiniere")) return 0xE87CAE;
        if (n.startsWith("cible_tir") || n.startsWith("pas_de_tir") || n.startsWith("tableau")) return 0xB08454;
        return 0xA89060;
    }

    public static int shade(final int rgb, final double factor)
    {
        final int r = (int) Math.max(0, Math.min(255, (rgb >> 16 & 255) * factor));
        final int g = (int) Math.max(0, Math.min(255, (rgb >> 8 & 255) * factor));
        final int b = (int) Math.max(0, Math.min(255, (rgb & 255) * factor));
        return r << 16 | g << 8 | b;
    }

    /**
     * Top, four sides and isometric views of the canvas: &lt;name&gt;-dessus.png, -sud.png, -nord.png, -est.png, -ouest.png,
     * -iso.png.
     */
    public static void all(final MemoryCanvas canvas, final File dir, final String name)
    {
        final int[] b = canvas.bounds();
        if (b == null)
        {
            return;
        }
        write(top(canvas, b, 8), new File(dir, name + "-dessus.png"));
        write(side(canvas, b, 0, 12), new File(dir, name + "-sud.png"));
        write(side(canvas, b, 1, 12), new File(dir, name + "-nord.png"));
        write(side(canvas, b, 2, 12), new File(dir, name + "-est.png"));
        write(side(canvas, b, 3, 12), new File(dir, name + "-ouest.png"));
        write(iso(canvas, b, 10), new File(dir, name + "-iso.png"));
    }

    public static void write(final BufferedImage img, final File file)
    {
        try
        {
            ImageIO.write(img, "png", file);
        }
        catch (final IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Seen from above, north up, shaded by height with light from the north-west.
     */
    public static BufferedImage top(final MemoryCanvas c, final int[] b, final int scale)
    {
        final int w = b[3] - b[0] + 1;
        final int d = b[5] - b[2] + 1;
        final int[][] height = new int[w][d];
        final int[][] rgb = new int[w][d];
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                height[x][z] = Integer.MIN_VALUE;
                for (int y = b[4]; y >= b[1]; y--)
                {
                    final int col = color(c.get(b[0] + x, y, b[2] + z));
                    if (col >= 0)
                    {
                        height[x][z] = y;
                        rgb[x][z] = col;
                        break;
                    }
                }
            }
        }
        final BufferedImage img = new BufferedImage(w * scale, d * scale, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                int col = 0xE8E4D8;
                if (height[x][z] != Integer.MIN_VALUE)
                {
                    final int up = x > 0 && z > 0 && height[x - 1][z - 1] != Integer.MIN_VALUE ? height[x - 1][z - 1] : height[x][z];
                    final double f = 0.75 + 0.25 * (height[x][z] - b[1]) / Math.max(1.0, b[4] - b[1]) + (height[x][z] > up ? 0.12 : height[x][z] < up ? -0.12 : 0);
                    col = shade(rgb[x][z], f);
                }
                fill(img, x * scale, z * scale, scale, scale, col);
                if (scale >= 6)
                {
                    // A faint grid so single blocks can be counted
                    fill(img, x * scale, z * scale, scale, 1, shade(col, 0.92));
                    fill(img, x * scale, z * scale, 1, scale, shade(col, 0.92));
                }
            }
        }
        return img;
    }

    /**
     * Seen from a side (0 south, 1 north, 2 east, 3 west), the nearest blocks brighter.
     */
    public static BufferedImage side(final MemoryCanvas c, final int[] b, final int view, final int scale)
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
                        col = shade(found, 1.0 - 0.35 * k / Math.max(1.0, depth));
                        break;
                    }
                }
                fill(img, u * scale, (h - 1 - y) * scale, scale, scale, col);
            }
        }
        return img;
    }

    /**
     * A small isometric view from the south-east: top faces light, south faces mid, east faces dark.
     */
    public static BufferedImage iso(final MemoryCanvas c, final int[] b, final int s)
    {
        final int w = b[3] - b[0] + 1;
        final int d = b[5] - b[2] + 1;
        final int h = b[4] - b[1] + 1;
        final int imgW = (w + d) * s + 2 * s;
        final int imgH = (w + d) * s / 2 + h * s + 2 * s;
        final BufferedImage img = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_RGB);
        fill(img, 0, 0, imgW, imgH, 0xEEF2F5);
        final int ox = d * s + s;
        final int oy = h * s + s;
        for (int sum = 0; sum <= w + d - 2; sum++)
        {
            for (int y = 0; y < h; y++)
            {
                for (int x = Math.max(0, sum - d + 1); x <= Math.min(w - 1, sum); x++)
                {
                    final int z = sum - x;
                    final BlockState state = c.get(b[0] + x, b[1] + y, b[2] + z);
                    final int col = color(state);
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
                    final int sx = ox + (x - z) * s;
                    final int sy = oy + (x + z) * s / 2 - y * s;
                    cube(img, sx, sy, s, col);
                }
            }
        }
        return img;
    }

    /**
     * One cube whose top corner is at (sx, sy - s): top rhombus, south (left) face, east (right) face.
     */
    private static void cube(final BufferedImage img, final int sx, final int sy, final int s, final int col)
    {
        final int top = shade(col, 1.08);
        final int left = shade(col, 0.82);
        final int right = shade(col, 0.62);
        for (int i = 0; i < s; i++)
        {
            // Top: a diamond s*2 wide and s tall, centred on sx, from sy - s to sy
            final int half = i < s / 2 ? i * 2 + 1 : (s - i) * 2 - 1;
            fill(img, sx - half, sy - s + i, half * 2, 1, top);
        }
        for (int i = 0; i < s; i++)
        {
            for (int k = 0; k < s; k++)
            {
                set(img, sx - s + k, sy - s / 2 + i + k / 2, left);
                set(img, sx + k, sy - k / 2 + i, right);
            }
        }
    }

    private static void set(final BufferedImage img, final int x, final int y, final int col)
    {
        if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight())
        {
            img.setRGB(x, y, col);
        }
    }

    public static void fill(final BufferedImage img, final int x0, final int y0, final int w, final int h, final int col)
    {
        for (int x = Math.max(0, x0); x < Math.min(img.getWidth(), x0 + w); x++)
        {
            for (int y = Math.max(0, y0); y < Math.min(img.getHeight(), y0 + h); y++)
            {
                img.setRGB(x, y, col);
            }
        }
    }
}
