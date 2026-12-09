package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * A toll post on the river bank (plan item 32, SW and SE): a timbered toll keeper's hut with a counter window, a barrier
 * across the way with a striped arm, crates and barrels waiting to be taxed, a bench, flower beds, a hen or two and a
 * cat. Drawn facing south in its own frame, the front on the road.
 */
public final class Peage implements CiteStructure
{
    private static final BlockState AIR  = Blocks.AIR.defaultBlockState();
    private static final Mat        BANC = Mat.kit("banc", Blocks.OAK_STAIRS);

    private static final Mat CAISSE_POMMES  = Mat.kit("caisse_marchandises_pommes", Blocks.BARREL);
    private static final Mat CAISSE_TISSUS  = Mat.kit("caisse_marchandises_tissus", Blocks.BARREL);
    private static final Mat CAISSE_LEGUMES = Mat.kit("caisse_marchandises_legumes", Blocks.BARREL);
    private static final Mat TONNEAU        = Mat.kit("tonneau_couche", Blocks.BARREL);
    private static final Mat ENSEIGNE       = Mat.kit("enseigne_piece", Blocks.LANTERN);

    @Override
    public boolean needsDoor()
    {
        return true;
    }

    @Override
    public int clearHeight()
    {
        return 14;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("peage", 15, 12, 5));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final int w = site.width();
        final int d = site.depth();
        final int g = site.ground(w / 2, d / 2);
        final long seed = site.seed();
        final Palette p = Palettes.COLOMBAGES;
        final int cx = w / 2;
        final int front = d - 1;

        // Ground: paved yard in front of the hut, flowers elsewhere
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                final int gy = site.ground(x, z);
                if (z >= d - 6 || Math.abs(x - cx) <= 4 && z >= 1)
                {
                    c.set(x, gy, z, Math.floorMod(x + z, 5) == 0 ? Pierre.course() : Palettes.PAVE.get());
                }
                else if (Brush.noise(seed, x, 0, z) < 0.55)
                {
                    c.set(x + 0, gy + 1, z, Brush.flower(seed, x, gy + 1, z));
                }
            }
        }

        // The hut: stone base, timbered walls, croup roof
        final int x0 = cx - 3;
        final int x1 = cx + 3;
        final int zb = 1;
        final int zf = 6;
        final int yb = g + 1;
        for (int x = x0; x <= x1; x++)
        {
            for (int z = zb; z <= zf; z++)
            {
                c.set(x, g, z, Palettes.PLANCHER.get());
            }
        }
        Brush.stoneWall(c, x0, zf, x1, zf, yb, yb, p, seed);
        Brush.stoneWall(c, x0, zb, x1, zb, yb, yb, p, seed);
        Brush.stoneWall(c, x0, zb, x0, zf, yb, yb, p, seed);
        Brush.stoneWall(c, x1, zb, x1, zf, yb, yb, p, seed);
        Brush.timberWall(c, x0, zf, x1, zf, yb + 1, yb + 3, Timber.CROIX, p);
        Brush.timberWall(c, x0, zb, x1, zb, yb + 1, yb + 3, Timber.CROIX, p);
        Brush.timberWall(c, x0, zb, x0, zf, yb + 1, yb + 3, Timber.CHEVRONS, p);
        Brush.timberWall(c, x1, zb, x1, zf, yb + 1, yb + 3, Timber.CHEVRONS, p);
        for (int x = x0 + 1; x < x1; x++)
        {
            for (int z = zb + 1; z < zf; z++)
            {
                for (int y = yb; y <= yb + 3; y++)
                {
                    c.set(x, y, z, AIR);
                }
            }
        }
        Brush.door(c, cx, yb, zf, Direction.SOUTH, p.door(), false);
        // The counter window beside the door, with a flower box, and a window on each side
        Brush.window(c, cx + 2, yb + 1, zf, 1, 1, Direction.SOUTH, p, true, true);
        Brush.window(c, cx - 2, yb + 1, zf, 1, 1, Direction.SOUTH, p, true, false);
        Brush.window(c, x0, yb + 1, 3, 1, 1, Direction.WEST, p, true, false);
        Brush.window(c, x1, yb + 1, 3, 1, 1, Direction.EAST, p, true, false);
        Brush.wallLantern(c, cx - 1, yb + 2, zf, Direction.SOUTH, p);
        // The toll sign over the door
        c.setIfAir(cx, yb + 3, zf + 1, ENSEIGNE.facing(Direction.SOUTH));
        // Inside: a table (lectern with the ledger) and a stool, a lantern
        c.set(cx + 1, yb, zb + 1, Blocks.LECTERN.defaultBlockState());
        c.set(cx - 1, yb, zb + 1, Blocks.BARREL.defaultBlockState());
        c.set(cx - 1, yb + 1, zb + 1, Blocks.LANTERN.defaultBlockState());
        Brush.roof(c, x0, zb, x1, zf, yb + 4, RoofKind.PIGNON_X, 1, 1, Palettes.TUILE_ROUGE, p.plaster());
        // The weathervane on the ridge
        int top = yb + 14;
        while (top > yb + 4 && c.isAir((x0 + x1) / 2, top, (zb + zf) / 2))
        {
            top--;
        }
        c.setIfAir((x0 + x1) / 2, top + 1, (zb + zf) / 2, Pierre.GIROUETTE.get());

        // The barrier: two stone posts with a lantern, an arm of red and white from each, a gate between
        final int zbar = d - 3;
        for (final int side : new int[] {1, w - 2})
        {
            final int dir = side < cx ? 1 : -1;
            for (int y = 1; y <= 3; y++)
            {
                c.set(side, site.ground(side, zbar) + y, zbar, Blocks.STONE_BRICKS.defaultBlockState());
            }
            c.set(side, site.ground(side, zbar) + 4, zbar, Blocks.LANTERN.defaultBlockState());
            final int len = Math.max(1, Math.abs(cx - side) - 3);
            for (int i = 1; i <= len; i++)
            {
                c.set(side + dir * i, site.ground(side, zbar) + 2, zbar, i % 2 == 0 ? Blocks.WHITE_TERRACOTTA.defaultBlockState() : Blocks.RED_TERRACOTTA.defaultBlockState());
            }
            // A counterweight on the far end, a bell on the post
            c.set(side - dir, site.ground(side, zbar) + 1, zbar, Blocks.BARREL.defaultBlockState());
            c.set(side + dir * (len + 1), site.ground(side, zbar) + 1, zbar, Blocks.DARK_OAK_FENCE.defaultBlockState());
        }

        // Goods waiting for the tax
        final int gl = site.ground(1, 8);
        c.set(1, gl + 1, 8, CAISSE_POMMES.get());
        c.set(2, gl + 1, 8, CAISSE_TISSUS.get());
        c.set(1, gl + 2, 8, CAISSE_LEGUMES.get());
        c.set(1, gl + 1, 9, Blocks.BARREL.defaultBlockState());
        c.set(w - 2, site.ground(w - 2, 8) + 1, 8, TONNEAU.facing(Direction.WEST));
        c.set(w - 2, site.ground(w - 2, 8) + 1, 9, Blocks.HAY_BLOCK.defaultBlockState());
        c.set(w - 3, site.ground(w - 3, 9) + 1, 9, Blocks.HAY_BLOCK.defaultBlockState());
        c.set(w - 2, site.ground(w - 2, 8) + 2, 8, Brush.pottedFlower(seed, w - 2, 0, 8));
        site.animal(1, gl + 3, 8, "minecraft:cat", "chat");
        site.animal(w - 3, site.ground(w - 3, 10) + 1, 10, "minecraft:chicken", "poule-0");
        site.animal(w - 4, site.ground(w - 4, 10) + 1, 9, "minecraft:chicken", "poule-1");

        // A bench against the side wall, a hedge along the back, a well-kept bed
        c.set(x1 + 1, yb, 3, BANC.facing(Direction.WEST));
        c.set(x1 + 1, yb, 4, BANC.facing(Direction.WEST));
        for (int x = 0; x < w; x++)
        {
            if (Math.abs(x - cx) > 4 && Math.floorMod(x, 3) != 2)
            {
                final int gy = site.ground(x, 0);
                c.set(x, gy + 1, 0, Palettes.HAIE.get());
                if (Math.floorMod(x, 2) == 0)
                {
                    c.set(x, gy + 2, 0, Brush.flower(seed + 3, x, gy + 2, 0));
                }
            }
        }
    }
}
