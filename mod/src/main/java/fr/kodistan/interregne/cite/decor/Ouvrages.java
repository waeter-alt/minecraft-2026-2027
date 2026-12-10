package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The small works of the decorative corners: the lookout, the statue, the bandstand, the well, the yard with the washing
 * and the hens, the dovecote.
 */
public final class Ouvrages
{
    private Ouvrages()
    {
    }

    private static BlockState slab(final net.minecraft.world.level.block.Block b)
    {
        return b.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    }

    private static BlockState stairs(final net.minecraft.world.level.block.Block b, final Direction climbs)
    {
        return b.defaultBlockState().setValue(StairBlock.FACING, climbs);
    }

    /**
     * A round terrace on a rise: paving in rings with a compass at its centre, a balustrade open to the south, two
     * benches and a lectern for looking at the view, banners on poles, cherry trees in the corners.
     */
    public static final class Belvedere extends Coin
    {
        @Override
        protected boolean lush()
        {
            return true;
        }

        public static final String ID = "belvedere";

        @Override
        protected void draw(final Site site, final Canvas c, final int g, final int m, final long seed)
        {
            final int w = site.width();
            for (int x = 0; x < w; x++)
            {
                for (int z = 0; z < w; z++)
                {
                    final double r = dist(x, z, m);
                    if (r <= 8.5)
                    {
                        final double a = Math.atan2(z - m, x - m) / (Math.PI / 4);
                        final boolean spoke = r > 1.6 && Math.abs(a - Math.rint(a)) * (Math.PI / 4) * r < 0.5;
                        c.set(x, g, z, r >= 7.6 ? Palettes.PIERRE.get() : r < 1.6 ? s(Blocks.CHISELED_STONE_BRICKS) : spoke || (r > 4.5 && r < 5.5) ? Mats.DALLE_QUAI.get()
                          : Mats.PAVE_PLACE.get());
                        if (r >= 7.6 && !(z > m && Math.abs(x - m) <= 1))
                        {
                            c.set(x, g + 1, z, Palettes.RAMBARDE.get());
                        }
                    }
                }
            }
            c.set(m, g, m, s(Blocks.GOLD_BLOCK));
            // Stone posts and lamps on the balustrade
            for (int k = 0; k < 8; k++)
            {
                final int px = m + (int) Math.round(Math.cos(k * Math.PI / 4) * 8.0);
                final int pz = m + (int) Math.round(Math.sin(k * Math.PI / 4) * 8.0);
                if (pz > m && Math.abs(px - m) <= 2)
                {
                    continue;
                }
                c.set(px, g + 1, pz, Palettes.PIERRE.get());
                c.set(px, g + 2, pz, k % 2 == 0 ? s(Blocks.LANTERN) : Brush.pottedFlower(seed, px, g + 2, pz));
            }
            c.set(m, g + 1, m - 1, s(Blocks.LECTERN).setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.SOUTH));
            c.set(m - 4, g + 1, m - 5, Mats.BANC.facing(Direction.SOUTH));
            c.set(m + 4, g + 1, m - 5, Mats.BANC.facing(Direction.SOUTH));
            c.set(m - 2, g + 1, m - 7, Mats.BANC.facing(Direction.SOUTH));
            c.set(m + 2, g + 1, m - 7, Mats.BANC.facing(Direction.SOUTH));
            for (final int fx : new int[] {m - 6, m + 6})
            {
                c.set(fx, g, m - 3, Palettes.PIERRE_CHAINE.get());
                for (int y = g + 1; y <= g + 6; y++)
                {
                    c.set(fx, y, m - 3, Palettes.RAMBARDE.get());
                }
                c.set(fx, g + 7, m - 3, s(Blocks.RED_BANNER));
            }
            for (final int cx : new int[] {2, w - 3})
            {
                for (final int cz : new int[] {2, w - 3})
                {
                    Trees.round(c, cx, g, cz, seed + cx + cz, 3, 2.0, Mats.FEUILLES_CERISIER, s(Blocks.CHERRY_LOG));
                    for (int dx = -1; dx <= 1; dx++)
                    {
                        for (int dz = -1; dz <= 1; dz++)
                        {
                            if ((dx != 0 || dz != 0) && c.isAir(cx + dx, g + 1, cz + dz))
                            {
                                c.set(cx + dx, g + 1, cz + dz, Brush.flower(seed, cx + dx, g + 1, cz + dz));
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * A statue of the Emperor on a stepped plinth, an honour guard of parade armour at its corners, banners on the
     * plinth, flower beds in the lawn, slim trees at the corners.
     */
    public static final class Statue extends Coin
    {
        @Override
        protected boolean lush()
        {
            return true;
        }

        public static final String ID = "statue_empereur";

        @Override
        protected void draw(final Site site, final Canvas c, final int g, final int m, final long seed)
        {
            final int w = site.width();
            for (int x = 0; x < w; x++)
            {
                for (int z = 0; z < w; z++)
                {
                    final double r = dist(x, z, m);
                    if (r <= 7.6)
                    {
                        final double a = Math.atan2(z - m, x - m) / (Math.PI / 4);
                        c.set(x, g, z, r >= 6.6 ? Mats.DALLE_QUAI.get() : Math.abs(a - Math.rint(a)) * (Math.PI / 4) * r < 0.5 ? Mats.PAVE_B.get() : Mats.PAVE_PLACE.get());
                    }
                    else if (r < 9 && Brush.noise(seed, x, g, z) < 0.6)
                    {
                        c.set(x, g + 1, z, Brush.flower(seed, x, g + 1, z));
                    }
                }
            }
            // Plinth: two steps and a 3 x 3 pedestal
            for (int dx = -3; dx <= 3; dx++)
            {
                for (int dz = -3; dz <= 3; dz++)
                {
                    c.set(m + dx, g + 1, m + dz, Palettes.PIERRE.get());
                    if (Math.abs(dx) <= 2 && Math.abs(dz) <= 2)
                    {
                        c.set(m + dx, g + 2, m + dz, Palettes.PIERRE_CHAINE.get());
                    }
                    if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1)
                    {
                        for (int y = g + 3; y <= g + 5; y++)
                        {
                            c.set(m + dx, y, m + dz, y == g + 4 ? s(Blocks.CHISELED_STONE_BRICKS) : Palettes.PIERRE.get());
                        }
                    }
                }
            }
            final int y0 = g + 6;
            // The figure, in quartz, a crown of gold, its cape behind it
            for (final int leg : new int[] {m - 1, m + 1})
            {
                for (int y = y0; y <= y0 + 2; y++)
                {
                    c.set(leg, y, m, s(Blocks.QUARTZ_PILLAR));
                }
            }
            for (int dx = -1; dx <= 1; dx++)
            {
                c.set(m + dx, y0 + 3, m, s(Blocks.SMOOTH_QUARTZ));
                for (int y = y0 + 4; y <= y0 + 5; y++)
                {
                    c.set(m + dx, y, m, dx == 0 && y == y0 + 5 ? s(Blocks.CHISELED_QUARTZ_BLOCK) : s(Blocks.QUARTZ_BLOCK));
                }
                c.set(m + dx, y0 + 6, m, s(Blocks.SMOOTH_QUARTZ));
            }
            for (final int arm : new int[] {m - 2, m + 2})
            {
                c.set(arm, y0 + 6, m, s(Blocks.SMOOTH_QUARTZ));
                c.set(arm, y0 + 5, m, s(Blocks.QUARTZ_PILLAR));
                c.set(arm, y0 + 4, m, s(Blocks.QUARTZ_PILLAR));
            }
            c.set(m + 2, y0 + 3, m, s(Blocks.IRON_BARS));
            c.set(m + 2, y0 + 2, m, s(Blocks.IRON_BARS));
            c.set(m, y0 + 7, m, s(Blocks.CHISELED_QUARTZ_BLOCK));
            c.set(m, y0 + 8, m, s(Blocks.GOLD_BLOCK));
            for (int y = y0 + 3; y <= y0 + 6; y++)
            {
                c.set(m, y, m - 1, s(Blocks.WHITE_WOOL));
            }
            // Honour guard and banners
            for (final int sx : new int[] {-1, 1})
            {
                for (final int sz : new int[] {-1, 1})
                {
                    final int gx = m + 5 * sx;
                    final int gz = m + 5 * sz;
                    c.set(gx, g + 1, gz, Palettes.PIERRE.get());
                    c.set(gx, g + 2, gz, Mats.MANNEQUIN.facing(toward(gx, gz, m).getOpposite()));
                }
            }
            c.set(m, g + 3, m + 2, Mats.BANNIERE.facing(Direction.SOUTH));
            c.set(m, g + 3, m - 2, Mats.BANNIERE.facing(Direction.NORTH));
            for (final int cx : new int[] {3, w - 4})
            {
                for (final int cz : new int[] {3, w - 4})
                {
                    Trees.poplar(c, cx, g, cz, seed + cx * 7 + cz);
                }
            }
            Lampadaires.lamp(c, m - 8, g, m);
            Lampadaires.lamp(c, m + 8, g, m);
        }
    }

    /**
     * A bandstand: an octagonal platform on four flights of steps, eight posts under a conical red roof topped by a
     * weathervane, a lectern and a jukebox for the band, benches and flower beds round the ring path.
     */
    public static final class Kiosque extends Coin
    {
        @Override
        protected boolean lush()
        {
            return true;
        }

        public static final String ID = "kiosque_musique";

        @Override
        protected void draw(final Site site, final Canvas c, final int g, final int m, final long seed)
        {
            final int w = site.width();
            for (int x = 0; x < w; x++)
            {
                for (int z = 0; z < w; z++)
                {
                    final double r = dist(x, z, m);
                    if (r <= 5.4)
                    {
                        c.set(x, g, z, Palettes.PIERRE.get());
                        c.set(x, g + 1, z, r >= 4.6 ? Palettes.PIERRE_USEE.get() : Palettes.PLANCHER.get());
                    }
                    else if (r >= 7.6 && r <= 9.6)
                    {
                        c.set(x, g, z, Mats.PAVE_B.get());
                    }
                    else if (r > 5.4 && r < 7.6)
                    {
                        c.set(x, g + 1, z, r > 6.6 ? Mats.HAIE.get() : Brush.flower(seed, x, g + 1, z));
                    }
                    else if (r > 9.6)
                    {
                        flower(c, x, g, z, seed, 4);
                    }
                }
            }
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                for (int k = -1; k <= 1; k++)
                {
                    final int sx = m + d.getStepX() * 6 + (d.getAxis() == Direction.Axis.Z ? k : 0);
                    final int sz = m + d.getStepZ() * 6 + (d.getAxis() == Direction.Axis.X ? k : 0);
                    c.set(sx, g, sz, Palettes.PIERRE.get());
                    c.set(sx, g + 1, sz, stairs(Blocks.STONE_BRICK_STAIRS, d.getOpposite()));
                }
            }
            for (int k = 0; k < 8; k++)
            {
                final int px = m + (int) Math.round(Math.cos(k * Math.PI / 4 + Math.PI / 8) * 4.5);
                final int pz = m + (int) Math.round(Math.sin(k * Math.PI / 4 + Math.PI / 8) * 4.5);
                for (int y = g + 2; y <= g + 4; y++)
                {
                    c.set(px, y, pz, y == g + 2 ? Palettes.PIERRE.get() : Palettes.RAMBARDE.get());
                }
            }
            final int top = Brush.cone(c, m, m, 5.4, g + 5, 1.0, Palettes.TUILE_ROUGE);
            for (int y = g + 5; y < top; y++)
            {
                c.set(m, y, m, Palettes.TUILE_ROUGE.full().get());
            }
            c.set(m, top, m, Mats.GIROUETTE.get());
            c.set(m, g + 4, m, s(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
            c.set(m - 2, g + 2, m, s(Blocks.LECTERN).setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.EAST));
            c.set(m + 2, g + 2, m, s(Blocks.LECTERN).setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.WEST));
            c.set(m, g + 2, m - 2, s(Blocks.JUKEBOX));
            c.set(m, g + 2, m + 2, s(Blocks.NOTE_BLOCK));
            for (int k = 0; k < 8; k++)
            {
                final int bx = m + (int) Math.round(Math.cos(k * Math.PI / 4) * 8.6);
                final int bz = m + (int) Math.round(Math.sin(k * Math.PI / 4) * 8.6);
                if (k % 2 == 1)
                {
                    c.set(bx, g + 1, bz, Mats.BANC.facing(toward(bx, bz, m)));
                }
                else
                {
                    Lampadaires.lamp(c, bx, g, bz);
                }
            }
            for (final int cx : new int[] {2, w - 3})
            {
                for (final int cz : new int[] {2, w - 3})
                {
                    for (int dx = -1; dx <= 0; dx++)
                    {
                        for (int dz = -1; dz <= 0; dz++)
                        {
                            c.set(cx + dx, g + 1, cz + dz, Mats.HAIE.get());
                        }
                    }
                    c.set(cx, g + 2, cz, Mats.FEUILLES_AZALEE.get());
                }
            }
            site.animal(m + 7, g + 1, m + 2, "minecraft:cat", "chat");
        }
    }

    /**
     * A village well under a small roof, a windlass with its chain and bucket, a trough, benches and barrels on a paved
     * round, a plum tree and flower pots.
     */
    public static final class Puits extends Coin
    {
        @Override
        protected boolean lush()
        {
            return true;
        }

        public static final String ID = "puits_place";

        @Override
        protected void draw(final Site site, final Canvas c, final int g, final int m, final long seed)
        {
            final int w = site.width();
            for (int x = 0; x < w; x++)
            {
                for (int z = 0; z < w; z++)
                {
                    final double r = dist(x, z, m);
                    if (r <= 5.2)
                    {
                        c.set(x, g, z, r >= 4.3 ? Mats.DALLE_QUAI.get() : Brush.noise(seed, x, g, z) < 0.6 ? Mats.PAVE_PLACE.get() : Mats.PAVE_B.get());
                    }
                    else
                    {
                        flower(c, x, g, z, seed, 6);
                    }
                }
            }
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    if (dx == 0 && dz == 0)
                    {
                        c.set(m, g, m, s(Blocks.WATER));
                        c.set(m, g - 1, m, s(Blocks.WATER));
                        c.set(m, g - 2, m, Palettes.PIERRE.get());
                    }
                    else
                    {
                        c.set(m + dx, g + 1, m + dz, Math.abs(dx) + Math.abs(dz) == 2 ? Palettes.PIERRE.get() : Palettes.PIERRE_USEE.get());
                    }
                }
            }
            for (final int cx : new int[] {m - 1, m + 1})
            {
                for (final int cz : new int[] {m - 1, m + 1})
                {
                    c.set(cx, g + 2, cz, Palettes.RAMBARDE.get());
                    c.set(cx, g + 3, cz, Palettes.RAMBARDE.get());
                }
            }
            for (int dx = -1; dx <= 1; dx++)
            {
                c.set(m + dx, g + 3, m, s(Blocks.STRIPPED_SPRUCE_LOG).setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
            }
            c.set(m, g + 2, m, s(Blocks.CHAIN));
            c.set(m, g + 1, m, s(Blocks.CAULDRON));
            Brush.roof(c, m - 1, m - 1, m + 1, m + 1, g + 4, RoofKind.PIGNON_X, 1, 1, Palettes.TUILE_BRUNE, null);
            // Trough, benches, barrels, pots
            c.set(m + 4, g + 1, m, s(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
            c.set(m - 4, g + 1, m, s(Blocks.BARREL));
            c.set(m - 4, g + 1, m + 1, s(Blocks.BARREL));
            c.set(m - 4, g + 2, m, Brush.pottedFlower(seed, m - 4, g + 2, m));
            c.set(m, g + 1, m + 4, Mats.BANC.facing(Direction.NORTH));
            c.set(m + 2, g + 1, m - 4, Mats.BANC.facing(Direction.SOUTH));
            Trees.round(c, 2, g, 2, seed, 3, 2.0, Mats.FEUILLES_CERISIER, s(Blocks.CHERRY_LOG));
            Trees.round(c, w - 3, g, w - 3, seed + 3, 3, 2.0, Mats.FEUILLES_AZALEE, s(Blocks.OAK_LOG));
            Lampadaires.lamp(c, m + 3, g, m + 3);
        }
    }

    /**
     * A back yard: a low wall, a hen house with straw, hens and a cat, a wooden tub, two washing lines of coloured linen,
     * barrels and flower pots at the gate.
     */
    public static final class Cour extends Coin
    {
        public static final String ID = "cour_linge";

        private static final net.minecraft.world.level.block.Block[] LINEN = {Blocks.WHITE_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.PINK_WOOL, Blocks.YELLOW_WOOL, Blocks.WHITE_WOOL,
          Blocks.RED_WOOL, Blocks.LIME_WOOL};

        @Override
        protected void draw(final Site site, final Canvas c, final int g, final int m, final long seed)
        {
            final int w = site.width();
            for (int x = 0; x < w; x++)
            {
                for (int z = 0; z < w; z++)
                {
                    final boolean edge = x == 0 || z == 0 || x == w - 1 || z == w - 1;
                    final boolean gate = z == w - 1 && Math.abs(x - m) <= 1;
                    final double n = Brush.noise(seed, x, g, z);
                    c.set(x, g, z, n < 0.45 ? s(Blocks.COARSE_DIRT) : n < 0.7 ? s(Blocks.PODZOL) : s(Blocks.GRASS_BLOCK));
                    if (edge && !gate)
                    {
                        c.set(x, g + 1, z, Palettes.PIERRE_USEE.get());
                        if (z == 0 || (x + z) % 3 == 0)
                        {
                            c.set(x, g + 2, z, s(Blocks.STONE_BRICK_WALL));
                        }
                    }
                }
            }
            for (int x = m - 1; x <= m + 1; x++)
            {
                c.set(x, g, w - 2, s(Blocks.DIRT_PATH));
                c.set(x, g, w - 1, s(Blocks.DIRT_PATH));
            }
            // Hen house in the north-west corner: a 3 x 3 hut of planks, straw floor, an opening to the south, a pitched roof
            for (int x = 2; x <= 4; x++)
            {
                for (int z = 2; z <= 4; z++)
                {
                    final boolean centre = x == 3 && z == 3;
                    final boolean door = x == 3 && z == 4;
                    c.set(x, g + 1, z, centre || door ? s(Blocks.AIR) : Palettes.PLANCHER.get());
                    c.set(x, g + 2, z, centre || door ? s(Blocks.AIR) : Palettes.PLANCHER.get());
                }
            }
            c.set(3, g, 3, s(Blocks.HAY_BLOCK));
            Brush.roof(c, 2, 2, 4, 4, g + 3, RoofKind.PIGNON_X, 0, 1, Palettes.TUILE_BRUNE, null);
            // The washing: two lines between posts, linen hung under each
            for (final int lz : new int[] {m, m + 3})
            {
                for (final int px : new int[] {3, w - 4})
                {
                    for (int y = g + 1; y <= g + 4; y++)
                    {
                        c.set(px, y, lz, Palettes.RAMBARDE.get());
                    }
                }
                for (int x = 4; x <= w - 5; x++)
                {
                    c.set(x, g + 4, lz, s(Blocks.CHAIN).setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
                    if ((x - 4) % 3 != 2)
                    {
                        final net.minecraft.world.level.block.Block cloth = LINEN[Math.floorMod(x + lz, LINEN.length)];
                        c.set(x, g + 3, lz, s(cloth));
                        if ((x + lz) % 2 == 0)
                        {
                            c.set(x, g + 2, lz, s(cloth));
                        }
                    }
                }
            }
            c.set(w - 3, g + 1, 2, s(Blocks.CAULDRON));
            c.set(w - 3, g + 1, 3, s(Blocks.BARREL));
            c.set(w - 2, g + 1, 2, s(Blocks.HAY_BLOCK));
            c.set(w - 2, g + 2, 2, s(Blocks.HAY_BLOCK));
            c.set(m - 2, g + 1, w - 2, s(Blocks.BARREL));
            c.set(m + 2, g + 1, w - 2, Brush.pottedFlower(seed, m + 2, g + 1, w - 2));
            c.set(m - 2, g + 2, w - 2, Brush.pottedFlower(seed, m - 2, g + 2, w - 2));
            for (int i = 0; i < 4; i++)
            {
                site.animal(3 + i * 2, g + 1, 5 + (i % 2), "minecraft:chicken", "poule-" + i);
            }
            site.animal(w - 3, g + 1, m + 3, "minecraft:cat", "chat");
        }
    }

    /**
     * A round dovecote on a stone foot: plastered tower, rows of dark nesting holes, a conical tiled roof with a
     * weathervane, a little yard of hay and barrels where the "pigeons" (parrots) perch on posts.
     */
    public static final class Pigeonnier extends Coin
    {
        public static final String ID = "pigeonnier";

        @Override
        protected void draw(final Site site, final Canvas c, final int g, final int m, final long seed)
        {
            final int w = site.width();
            for (int x = 0; x < w; x++)
            {
                for (int z = 0; z < w; z++)
                {
                    final double r = dist(x, z, m);
                    if (r <= 6.4)
                    {
                        final double n = Brush.noise(seed, x, g, z);
                        c.set(x, g, z, r <= 3.5 ? Palettes.PIERRE.get() : n < 0.5 ? s(Blocks.COARSE_DIRT) : n < 0.8 ? Mats.PAVE_B.get() : s(Blocks.DIRT_PATH));
                    }
                    else
                    {
                        flower(c, x, g, z, seed, 6);
                    }
                }
            }
            for (int x = m - 4; x <= m + 4; x++)
            {
                for (int z = m - 4; z <= m + 4; z++)
                {
                    final double r = dist(x, z, m);
                    if (r > 3.6)
                    {
                        continue;
                    }
                    final boolean wall = r >= 2.6;
                    for (int y = g + 1; y <= g + 8; y++)
                    {
                        if (!wall)
                        {
                            continue;
                        }
                        c.set(x, y, z, y <= g + 2 ? Palettes.PIERRE.get() : y == g + 5 ? Palettes.COLOMBAGE.get() : Palettes.CREPI_BLANC.get());
                    }
                    if (wall)
                    {
                        // Nesting holes, two rows, eight round
                        final double a = Math.atan2(z - m, x - m) / (Math.PI / 4);
                        if (r >= 3.0 && Math.abs(a - Math.rint(a)) < 0.12)
                        {
                            c.set(x, g + 4, z, s(Blocks.BLACK_CONCRETE));
                            c.set(x, g + 7, z, s(Blocks.BLACK_CONCRETE));
                        }
                    }
                    else
                    {
                        c.set(x, g, z, s(Blocks.HAY_BLOCK));
                    }
                }
            }
            // The door on the south side
            c.clear(m, g + 1, m + 3, m, g + 2, m + 3);
            Brush.door(c, m, g + 1, m + 3, Direction.SOUTH, Palettes.PORTE_SOMBRE, false);
            final int top = Brush.cone(c, m, m, 3.6, g + 9, 1.3, Palettes.TUILE_ROUGE);
            for (int y = g + 9; y < top; y++)
            {
                c.set(m, y, m, Palettes.TUILE_ROUGE.full().get());
            }
            c.set(m, top, m, Mats.GIROUETTE.get());
            // Perches
            for (final int[] p : new int[][] {{m - 5, m + 2}, {m + 5, m + 1}, {m + 1, m - 5}})
            {
                c.set(p[0], g + 1, p[1], Palettes.RAMBARDE.get());
                c.set(p[0], g + 2, p[1], Palettes.RAMBARDE.get());
                site.animal(p[0], g + 3, p[1], "minecraft:parrot", "pigeon-" + p[0]);
            }
            c.set(m + 4, g + 1, m + 4, s(Blocks.HAY_BLOCK));
            c.set(m - 4, g + 1, m + 4, s(Blocks.BARREL));
            c.set(m - 3, g + 1, m + 5, Brush.pottedFlower(seed, m - 3, g + 1, m + 5));
            c.set(m + 6, g + 1, m - 2, s(Blocks.COMPOSTER));
        }
    }
}
