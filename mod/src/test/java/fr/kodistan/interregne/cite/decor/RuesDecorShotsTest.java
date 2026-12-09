package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.CiteShots;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Pictures of the streets and decor, to look at: the whole layers of the "rues" and "decor" work sites merged over the
 * terrain, then cropped to a few regions (the fountain square, the market crescent, the boulevard, each decorative
 * corner) in a top view and an isometric one. build/cite-shots/rues-decor/.
 */
class RuesDecorShotsTest
{
    private static final CitePlan PLAN = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);

    @Test
    void regions()
    {
        final MemoryCanvas all = new MemoryCanvas();
        final CiteRegistry registry = CiteRegistry.get();
        for (final String layer : CiteRegistry.LAYERS)
        {
            for (final Job job : registry.jobs(PLAN, layer))
            {
                if (layer.equals(CiteRegistry.BATIMENTS))
                {
                    continue;
                }
                job.build(PLAN, TERRAIN).forEach((x, y, z, st) -> all.set(x, y, z, proxy(st)));
            }
        }
        final File dir = CiteShots.folder("rues-decor");
        region(all, dir, "fontaine", -36, -40, 36, 34, 12);
        region(all, dir, "croissant", -100, -50, 100, 22, 7);
        region(all, dir, "croissant-est", 20, -50, 100, 22, 14);
        region(all, dir, "boulevard", -30, 12, 30, 150, 6);
        region(all, dir, "canal-sud", -14, 28, 14, 80, 14);
        region(all, dir, "marche-ouest", -100, -40, -40, 20, 14);
        for (final Element e : PLAN.elements)
        {
            if (e.kind().equals("parcelle") && e.data().has("structure") && e.data().has("coin"))
            {
                final double[] b = e.shape().bounds();
                region(all, dir, e.id(), (int) b[0] - 4, (int) b[1] - 4, (int) b[2] + 4, (int) b[3] + 4, 18);
            }
        }
    }

    /**
     * Kit blocks have no map colour, so the pictures show a vanilla block of a similar tint in their place.
     */
    private static BlockState proxy(final BlockState state)
    {
        final String ns = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace();
        if (!ns.equals("interregne"))
        {
            final String n = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().replace("potted_", "");
            final Block f = n.equals("poppy") || n.equals("red_tulip") || n.equals("rose_bush") ? Blocks.RED_WOOL : n.equals("pink_tulip") || n.equals("peony") ? Blocks.PINK_WOOL
              : n.equals("orange_tulip") ? Blocks.ORANGE_WOOL : n.equals("allium") || n.equals("lilac") ? Blocks.PURPLE_WOOL : n.equals("cornflower") || n.equals("blue_orchid") ? Blocks.BLUE_WOOL
              : n.equals("dandelion") ? Blocks.YELLOW_WOOL : n.equals("azure_bluet") || n.equals("oxeye_daisy") || n.equals("lily_of_the_valley") ? Blocks.WHITE_WOOL
              : n.equals("flowering_azalea") ? Blocks.PINK_WOOL : n.equals("lily_pad") ? Blocks.LIME_WOOL : null;
            return f == null ? state : f.defaultBlockState();
        }
        final String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        final Block b = id.startsWith("pave_cite_a") ? Blocks.COBBLESTONE : id.startsWith("pave_cite_b") ? Blocks.ANDESITE : id.startsWith("pave_place") ? Blocks.SMOOTH_STONE
          : id.startsWith("dalle_quai") ? Blocks.CALCITE : id.startsWith("tuile_rouge") ? Blocks.BRICKS : id.startsWith("tuile_ardoise") ? Blocks.DEEPSLATE_TILES
          : id.startsWith("tuile_violette") ? Blocks.PURPUR_BLOCK : id.startsWith("banc") ? Blocks.SPRUCE_PLANKS : id.startsWith("lanterne") ? Blocks.GLOWSTONE
          : id.startsWith("borne") || id.startsWith("fontaine") ? Blocks.STONE_BRICKS : id.startsWith("etal") || id.startsWith("tonneau") ? Blocks.BARREL
          : id.equals("auvent_raye_rouge") ? Blocks.RED_WOOL : id.equals("auvent_raye_bleu") ? Blocks.BLUE_WOOL : id.startsWith("auvent") ? Blocks.GREEN_WOOL
          : id.contains("pommes") ? Blocks.RED_TERRACOTTA : id.contains("poissons") ? Blocks.LIGHT_BLUE_TERRACOTTA : id.contains("tissus") ? Blocks.MAGENTA_TERRACOTTA
          : id.startsWith("caisse") ? Blocks.GREEN_TERRACOTTA : id.startsWith("gemme") ? Blocks.AMETHYST_BLOCK : id.startsWith("jardiniere") ? Blocks.FLOWERING_AZALEA_LEAVES
          : id.startsWith("crepi") || id.startsWith("colombage") ? Blocks.WHITE_TERRACOTTA : id.startsWith("banniere") ? Blocks.RED_WOOL : id.startsWith("pot_geant") ? Blocks.ORANGE_TERRACOTTA
          : Blocks.STONE;
        return b.defaultBlockState();
    }

    private static void region(final MemoryCanvas all, final File dir, final String name, final int x0, final int z0, final int x1, final int z1, final int scale)
    {
        final int w = x1 - x0 + 1;
        final int d = z1 - z0 + 1;
        final int[][] top = new int[w][d];
        final int[][] rgb = new int[w][d];
        final int[][] cy = new int[w][d];
        for (int i = 0; i < w; i++)
        {
            for (int k = 0; k < d; k++)
            {
                final int x = x0 + i;
                final int z = z0 + k;
                top[i][k] = TERRAIN.ground(x, z);
                cy[i][k] = Integer.MIN_VALUE;
                rgb[i][k] = switch (TERRAIN.surface(x, z))
                {
                    case FOREST -> 0x3E7A33;
                    case ROCK -> 0x8F8F8A;
                    case FIELD -> 0xB89A4A;
                    default -> 0x7FB238;
                };
            }
        }
        all.forEach((x, y, z, s) -> {
            if (x < x0 || x > x1 || z < z0 || z > z1)
            {
                return;
            }
            final int col = CiteShots.color(s);
            final int i = x - x0;
            final int k = z - z0;
            if (col >= 0 && y >= cy[i][k] && y >= top[i][k] - 1)
            {
                cy[i][k] = y;
                top[i][k] = Math.max(top[i][k], y);
                rgb[i][k] = col;
            }
        });
        final BufferedImage img = new BufferedImage(w * scale, d * scale, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < w; i++)
        {
            for (int k = 0; k < d; k++)
            {
                final int nw = i > 0 && k > 0 ? top[i - 1][k - 1] : top[i][k];
                final double f = 0.9 + Math.max(-0.25, Math.min(0.25, (top[i][k] - nw) * 0.08)) + (top[i][k] - 78) * 0.006;
                CiteShots.fill(img, i * scale, k * scale, scale, scale, CiteShots.shade(rgb[i][k], f));
            }
        }
        CiteShots.write(img, new File(dir, name + "-dessus.png"));
        // Isometric view: the ground as a thin block layer under what was built
        final MemoryCanvas crop = new MemoryCanvas();
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                final int g = TERRAIN.ground(x, z);
                crop.set(x, g, z, Blocks.GRASS_BLOCK.defaultBlockState());
                crop.set(x, g - 1, z, Blocks.DIRT.defaultBlockState());
            }
        }
        all.forEach((x, y, z, s) -> {
            if (x >= x0 && x <= x1 && z >= z0 && z <= z1)
            {
                crop.set(x, y, z, s);
            }
        });
        final int[] b = crop.bounds();
        CiteShots.write(CiteShots.iso(crop, b, Math.max(3, Math.min(24, 1100 / (w + d)))), new File(dir, name + "-iso.png"));
    }
}
