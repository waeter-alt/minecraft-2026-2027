package fr.kodistan.interregne.cite;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteTerrain.Surface;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.WorldCanvas;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.music.MusicSync;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * /interregne cite generer <terrain|remparts|rues|batiments|decor|pnj|tout> <x> <y> <z> [sync]
 * Builds the imperial city from plan.json, layer by layer (step 5 of mod/docs/cite-imperiale-plan-chiffre.md).
 * (x, z) is where the fountain goes; y is the river's level (Y62 in the plan), so the city can be built in any world, superflat included.
 * "terrain" is computed column by column; "remparts", "rues", "batiments" and "decor" build the structures the
 * work sites registered (mod/docs/cite-imperiale-architecture.md), each one in memory then copied into the world;
 * "pnj" brings their markers to life (vendors, animals, counters), replacing those of an earlier run instead of
 * doubling them. "tout" does every layer in that order.
 * Without "sync" it works a slice per tick so the server keeps running; "sync" builds everything at once (test captures).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class CiteGenerator
{
    private static final int MIN_X           = CiteBounds.MIN_X;
    private static final int MAX_X           = CiteBounds.MAX_X;
    private static final int MIN_Z           = CiteBounds.MIN_Z;
    private static final int MAX_Z           = CiteBounds.MAX_Z;
    private static final int COLUMNS_PER_TICK = 1500;
    private static final int BLOCKS_PER_TICK  = 40_000;
    /** Below this many blocks under the river level the world is left alone. */
    private static final int DEPTH           = 20;
    private static final int FLAGS           = WorldCanvas.FLAGS;
    private static final int FADE            = CiteBounds.FADE;

    private static final List<String> LAYERS = List.of("terrain", CiteRegistry.REMPARTS, CiteRegistry.RUES, CiteRegistry.BATIMENTS, CiteRegistry.DECOR, "pnj", "tout");

    @Nullable
    private static Job job;

    private CiteGenerator()
    {
    }

    private static final class Job
    {
        private final ServerLevel        level;
        private final CommandSourceStack source;
        private final CitePlan           plan;
        private final CiteTerrain        terrain;
        private final int                ox;
        private final int                oz;
        private final int                off;
        private final boolean            doTerrain;
        private final boolean            doPnj;
        /** Structures still to build; on "pnj" alone they are built in memory only, for their markers. */
        private final ArrayDeque<CiteRegistry.Job> structures = new ArrayDeque<>();
        private final boolean            writeStructures;
        private final WorldCanvas        world;
        private final List<Marker>       markers = new ArrayList<>();
        @Nullable
        private MemoryCanvas             building;
        private long[]                   positions = new long[0];
        private int                      cursor;
        private int                      built;
        private final int                width  = MAX_X - MIN_X + 1;
        private final int                total  = width * (MAX_Z - MIN_Z + 1);
        private final java.util.Map<Long, Integer> outsideCache = new java.util.HashMap<>();
        private int                      column;
        private int                      treeColumn;
        private int                      trees;
        private final long               started = System.currentTimeMillis();

        private Job(final ServerLevel level, final CommandSourceStack source, final String layer, final int x, final int y, final int z)
        {
            this.level = level;
            this.source = source;
            this.plan = CitePlan.load();
            this.terrain = new CiteTerrain(plan);
            this.ox = x;
            this.oz = z;
            this.off = y - plan.riverY;
            final boolean all = layer.equals("tout");
            this.doTerrain = all || layer.equals("terrain");
            this.doPnj = all || layer.equals("pnj");
            this.writeStructures = all || CiteRegistry.LAYERS.contains(layer);
            this.world = new WorldCanvas(level, x, off, z);
            final CiteRegistry registry = CiteRegistry.get();
            for (final String structureLayer : CiteRegistry.LAYERS)
            {
                if (all || structureLayer.equals(layer) || (doPnj && !structureLayer.equals(CiteRegistry.REMPARTS)))
                {
                    structures.addAll(registry.jobs(plan, structureLayer));
                }
            }
        }

        /**
         * @return true when finished.
         */
        private boolean step(final boolean all)
        {
            int left = all ? Integer.MAX_VALUE : COLUMNS_PER_TICK;
            while (doTerrain && column < total && left-- > 0)
            {
                final int x = MIN_X + column % width;
                final int z = MIN_Z + column / width;
                column++;
                terrainColumn(x, z);
            }
            if (doTerrain && column < total)
            {
                return false;
            }
            // Trees go in once all the ground is there, so none is cut by a later column
            while (doTerrain && treeColumn < total && left-- > 0)
            {
                final int x = MIN_X + treeColumn % width;
                final int z = MIN_Z + treeColumn / width;
                treeColumn++;
                tree(x, z);
            }
            if (doTerrain && treeColumn < total)
            {
                return false;
            }
            if (!structures(all ? Integer.MAX_VALUE : BLOCKS_PER_TICK))
            {
                return false;
            }
            int living = 0;
            if (doPnj)
            {
                final CiteSpawns spawns = CiteSpawns.get(level.getServer());
                for (final Marker marker : markers)
                {
                    if (spawns.apply(level, marker, world.toWorld(marker.x(), marker.y(), marker.z())) != null)
                    {
                        living++;
                    }
                }
                // The crowd walks on the clients: its ways are drawn on the world now built, then sent to whoever is inside
                fr.kodistan.interregne.cite.foule.CiteFoule.poser(level, plan, terrain, world, markers);
                fr.kodistan.interregne.cite.foule.FouleEntree.renvoyer(level.getServer());
            }
            purgeLoose();
            final long seconds = (System.currentTimeMillis() - started) / 1000;
            final int pnj = living;
            source.sendSuccess(() -> Component.literal("⚜ Cité impériale : couche terminée en " + seconds + " s (" + trees + " arbres, " + built + " structures, " + pnj
                                                        + " PNJ, animaux et comptoirs). Fontaine en " + ox + " " + (plan.riverY + 16 + off) + " " + oz + ".")
                                                        .withStyle(ChatFormatting.GOLD), true);
            return true;
        }

        /** Belt and braces: whatever still fell or popped out during the build is removed instead of lagging the server. */
        private void purgeLoose()
        {
            final net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(ox + MIN_X, level.getMinBuildHeight(), oz + MIN_Z,
              ox + MAX_X + 1, level.getMaxBuildHeight(), oz + MAX_Z + 1);
            level.getEntities((net.minecraft.world.entity.Entity) null, area,
              e -> e instanceof net.minecraft.world.entity.item.ItemEntity || e instanceof net.minecraft.world.entity.item.FallingBlockEntity)
              .forEach(net.minecraft.world.entity.Entity::discard);
        }

        /**
         * Builds the next structures in memory and copies them into the world, up to {@code budget} blocks.
         *
         * @return true once every structure is done.
         */
        private boolean structures(final int blocks)
        {
            int budget = blocks;
            while (budget > 0)
            {
                if (building == null)
                {
                    final CiteRegistry.Job next = structures.poll();
                    if (next == null)
                    {
                        return true;
                    }
                    building = next.build(plan, terrain);
                    markers.addAll(building.markers());
                    positions = writeStructures ? building.positions() : new long[0];
                    cursor = 0;
                    built++;
                    // Drawing in memory costs too: about one block written per fifty drawn
                    budget -= building.size() / 50 + 1;
                }
                while (cursor < positions.length && budget-- > 0)
                {
                    final long p = positions[cursor++];
                    world.set(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p), building.at(p));
                }
                if (cursor >= positions.length)
                {
                    building = null;
                }
            }
            return building == null && structures.isEmpty();
        }

        private void set(final int x, final int y, final int z, final BlockState state)
        {
            final BlockPos pos = new BlockPos(ox + x, y + off, oz + z);
            if (level.getBlockState(pos) != state)
            {
                level.setBlock(pos, state, FLAGS);
            }
        }

        private int edge(final int x, final int z)
        {
            return Math.min(Math.min(x - MIN_X, MAX_X - x), Math.min(z - MIN_Z, MAX_Z - z));
        }

        /** The world's untouched ground just outside the area, in plan coordinates. */
        private int outsideGround(final int x, final int z)
        {
            final int e = edge(x, z);
            final boolean sideX = e == x - MIN_X || e == MAX_X - x;
            // Averaged along the edge and cached by 8-block cell: a raw sample per column made the fade a staircase of one-column steps
            final int side = e == x - MIN_X ? 0 : e == MAX_X - x ? 1 : e == z - MIN_Z ? 2 : 3;
            final int along = Math.floorDiv(sideX ? z : x, 8);
            final long key = (long) along * 4 + side;
            return outsideCache.computeIfAbsent(key, k -> {
                int sum = 0;
                int n = 0;
                for (int d = -24; d <= 32; d += 8)
                {
                    final int a = along * 8 + 4 + d;
                    final int sx = sideX ? (side == 0 ? MIN_X - 2 : MAX_X + 2) : Math.max(MIN_X, Math.min(MAX_X, a));
                    final int sz = sideX ? Math.max(MIN_Z, Math.min(MAX_Z, a)) : (side == 2 ? MIN_Z - 2 : MAX_Z + 2);
                    sum += level.getHeight(Heightmap.Types.WORLD_SURFACE, ox + sx, oz + sz) - 1 - off;
                    n++;
                }
                return Math.round((float) sum / n);
            });
        }

        private void terrainColumn(final int x, final int z)
        {
            final int e = edge(x, z);
            final int g = e < FADE
              ? (int) Math.round(outsideGround(x, z) + (terrain.ground(x, z) - outsideGround(x, z)) * CitePlan.Geo.smooth((double) e / FADE))
              : terrain.ground(x, z);
            // The river runs on to the edge of the area: the blended bed rises until it dries out into a shore instead of being cut off
            final int water = terrain.water(x, z) >= g ? terrain.water(x, z) : Integer.MIN_VALUE;
            final Surface surface = terrain.surface(x, z);
            final int floor = plan.riverY - DEPTH;

            // A step of 2 or more towards a neighbour becomes a retaining wall inside the city
            int lowest = g;
            if (surface == Surface.CITY || surface == Surface.PLATFORM)
            {
                lowest = Math.min(Math.min(terrain.ground(x + 1, z), terrain.ground(x - 1, z)), Math.min(terrain.ground(x, z + 1), terrain.ground(x, z - 1)));
            }
            final boolean retaining = g - lowest >= 2;

            for (int y = floor; y <= g; y++)
            {
                final BlockState state;
                if (retaining && y > lowest && y < g)
                {
                    state = masonry(x, y, z);
                }
                else if (y == g)
                {
                    state = top(x, z, surface, water);
                }
                else if (y >= g - 3 && surface != Surface.ROCK)
                {
                    state = surface == Surface.RIVERBED || water != Integer.MIN_VALUE ? Blocks.SAND.defaultBlockState() : Blocks.DIRT.defaultBlockState();
                }
                else
                {
                    state = Blocks.STONE.defaultBlockState();
                }
                set(x, y, z, state);
            }

            int y = g + 1;
            if (water != Integer.MIN_VALUE)
            {
                for (; y <= water; y++)
                {
                    set(x, y, z, Blocks.WATER.defaultBlockState());
                }
            }
            else if (surface == Surface.FIELD)
            {
                final BlockState crop = crop(x, z);
                if (crop != null)
                {
                    set(x, y++, z, crop);
                }
            }
            // Clear whatever the world had above, up to its highest block
            final int worldTop = level.getHeight(Heightmap.Types.WORLD_SURFACE, ox + x, oz + z) - off;
            for (; y <= worldTop; y++)
            {
                set(x, y, z, Blocks.AIR.defaultBlockState());
            }
        }

        private BlockState top(final int x, final int z, final Surface surface, final int water)
        {
            final double r = CiteTerrain.hash(x * 7 + 3, z * 13 - 5);
            if (water != Integer.MIN_VALUE)
            {
                return r < 0.5 ? Blocks.SAND.defaultBlockState() : r < 0.8 ? Blocks.GRAVEL.defaultBlockState() : Blocks.CLAY.defaultBlockState();
            }
            return switch (surface)
            {
                case RIVERBED -> r < 0.6 ? Blocks.SAND.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
                case ROCK -> r < 0.45 ? Blocks.STONE.defaultBlockState() : r < 0.7 ? Blocks.ANDESITE.defaultBlockState()
                  : r < 0.85 ? Blocks.COBBLESTONE.defaultBlockState() : r < 0.93 ? Blocks.GRAVEL.defaultBlockState() : Blocks.TUFF.defaultBlockState();
                case FOREST -> r < 0.10 ? Blocks.PODZOL.defaultBlockState() : r < 0.16 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
                case FIELD -> field(x, z);
                default -> Blocks.GRASS_BLOCK.defaultBlockState();
            };
        }

        /** Fields in 36 x 24 parcels: farmland rows watered by a channel every 9 blocks, a path between parcels. */
        private BlockState field(final int x, final int z)
        {
            final int px = Math.floorMod(x, 36);
            final int pz = Math.floorMod(z, 24);
            if (px == 0 || pz == 0)
            {
                return Blocks.DIRT_PATH.defaultBlockState();
            }
            if (px % 9 == 4 && sealedChannel(x, z))
            {
                // A full cauldron looks like water but never flows: real source blocks uprooted ~5500 crops into item entities
                return Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3);
            }
            return Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE);
        }

        /**
         * Water at ground level pours onto a lower neighbour's crop and uproots it: a channel only exists where no side is lower.
         * Where it is dropped, the row stays plain farmland (crop() applies the same test).
         */
        private boolean sealedChannel(final int x, final int z)
        {
            if (edge(x, z) <= FADE + 1)
            {
                return false;
            }
            final int g = terrain.ground(x, z);
            return terrain.ground(x + 1, z) >= g && terrain.ground(x - 1, z) >= g && terrain.ground(x, z + 1) >= g && terrain.ground(x, z - 1) >= g;
        }

        @Nullable
        private BlockState crop(final int x, final int z)
        {
            final int px = Math.floorMod(x, 36);
            final int pz = Math.floorMod(z, 24);
            if (px == 0 || pz == 0 || (px % 9 == 4 && sealedChannel(x, z)))
            {
                return null;
            }
            final double kind = CiteTerrain.hash(Math.floorDiv(x, 36), Math.floorDiv(z, 24));
            final int age = 4 + (int) (CiteTerrain.hash(x, z) * 4);
            final Block block = kind < 0.45 ? Blocks.WHEAT : kind < 0.65 ? Blocks.CARROTS : kind < 0.85 ? Blocks.POTATOES : Blocks.BEETROOTS;
            return ((CropBlock) block).getStateForAge(block == Blocks.BEETROOTS ? Math.min(age - 4, 3) : Math.min(age, 7));
        }

        private BlockState masonry(final int x, final int y, final int z)
        {
            final double r = CiteTerrain.hash(x * 31 + y, z * 17 - y);
            return r < 0.72 ? Blocks.STONE_BRICKS.defaultBlockState() : r < 0.9 ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState()
              : Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        }

        private void tree(final int x, final int z)
        {
            if (Math.floorMod(x, 4) != 0 || Math.floorMod(z, 4) != 0)
            {
                return;
            }
            // Jitter inside the 4 x 4 cell so the trees do not stand in rows
            final int tx = x + (int) (CiteTerrain.hash(x, z + 1) * 3);
            final int tz = z + (int) (CiteTerrain.hash(x + 1, z) * 3);
            if (edge(tx, tz) < FADE)
            {
                return;
            }
            final Surface surface = terrain.surface(tx, tz);
            final double chance;
            if (surface == Surface.FOREST)
            {
                chance = 0.15 + 0.5 * terrain.forestWeight(tx, tz);
            }
            else if (surface == Surface.GRASS)
            {
                // The belt round the walls plants its own trees (decor.Ceinture), so the vanilla ones do not cut into its scenes
                if (CitePlan.Geo.distToPolyline(plan.hexagon, true, tx, tz) < fr.kodistan.interregne.cite.decor.Ceinture.REACH + 6)
                {
                    return;
                }
                chance = 0.025;
            }
            else
            {
                return;
            }
            if (CiteTerrain.hash(tx * 3, tz * 5) >= chance || terrain.water(tx, tz) != Integer.MIN_VALUE || clearOfTrees(tx, tz))
            {
                return;
            }
            final double kind = CiteTerrain.hash(tx * 11, tz * 7);
            final ResourceKey<ConfiguredFeature<?, ?>> key = surface == Surface.GRASS
              ? (kind < 0.6 ? TreeFeatures.OAK : kind < 0.85 ? TreeFeatures.FANCY_OAK : TreeFeatures.BIRCH)
              : (kind < 0.45 ? TreeFeatures.SPRUCE : kind < 0.65 ? TreeFeatures.PINE : kind < 0.85 ? TreeFeatures.OAK : TreeFeatures.BIRCH);
            final BlockPos pos = new BlockPos(ox + tx, terrain.ground(tx, tz) + 1 + off, oz + tz);
            level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolder(key).ifPresent(feature -> {
                if (feature.value().place(level, level.getChunkSource().getGenerator(), RandomSource.create(pos.asLong()), pos))
                {
                    trees++;
                }
            });
        }

        /** Roads, plots, the foot of the walls, and three blocks round the squares, bridges and forecourts stay free of trees. */
        private boolean clearOfTrees(final int x, final int z)
        {
            if (CitePlan.Geo.distToPolyline(plan.hexagon, true, x, z) < 25 || plan.clearance().reservedNear(x, z, 3))
            {
                return true;
            }
            for (final Line road : plan.roads)
            {
                if (CitePlan.Geo.distToPolyline(road.points(), false, x, z) < road.width() / 2 + 4)
                {
                    return true;
                }
            }
            for (final Element e : plan.elements)
            {
                if (e.shape().outside(x, z) < 5)
                {
                    return true;
                }
            }
            return false;
        }
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (job == null)
        {
            return;
        }
        try
        {
            if (job.step(false))
            {
                job = null;
            }
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Imperial city generation failed", e);
            job.source.sendFailure(Component.literal("La génération de la cité a échoué : voir le journal."));
            job = null;
        }
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        final RequiredArgumentBuilder<CommandSourceStack, Integer> z = Commands.argument("z", IntegerArgumentType.integer())
          .executes(c -> generate(c.getSource(), StringArgumentType.getString(c, "couche"), IntegerArgumentType.getInteger(c, "x"),
            IntegerArgumentType.getInteger(c, "y"), IntegerArgumentType.getInteger(c, "z"), false))
          .then(Commands.literal("sync")
            .executes(c -> generate(c.getSource(), StringArgumentType.getString(c, "couche"), IntegerArgumentType.getInteger(c, "x"),
              IntegerArgumentType.getInteger(c, "y"), IntegerArgumentType.getInteger(c, "z"), true)));
        event.getDispatcher().register(Commands.literal("interregne")
          .then(Commands.literal("cite").requires(source -> source.hasPermission(2))
            .then(Commands.literal("generer")
              .then(Commands.argument("couche", StringArgumentType.word())
                .suggests((c, b) -> {
                    LAYERS.forEach(b::suggest);
                    return b.buildFuture();
                })
                .then(Commands.argument("x", IntegerArgumentType.integer())
                  .then(Commands.argument("y", IntegerArgumentType.integer(-64, 300))
                    .then(z)))))
            .then(Commands.literal("annuler").executes(c -> {
                job = null;
                c.getSource().sendSuccess(() -> Component.literal("Génération de la cité arrêtée."), true);
                return 1;
            }))));
    }

    /** The plan's south gate bridge and its barbican, by id. */
    static final String BRIDGE = "pont_de_la_porte";
    static final String BARBICAN = "porte_principale_et_barbacane_pont";

    /**
     * The music's zone of a city whose fountain is in (x, z): the enclosure and its towers with the margin, the barbican,
     * and the south gate's bridge from three quarters of the way across, counted from the countryside (Duncan, 2026-12-12).
     * Not the generator's bounds, which take in the countryside and its fade.
     */
    public static CityZone musicZone(final CitePlan plan, final String dimension, final int x, final int z)
    {
        final List<CityZone.Point> walls = new ArrayList<>();
        for (final double[] p : plan.hexagon)
        {
            walls.add(new CityZone.Point(x + p[0], z + p[1]));
        }
        final List<CityZone.Circle> towers = new ArrayList<>();
        for (final CitePlan.Tower t : plan.towers)
        {
            towers.add(new CityZone.Circle(x + t.x(), z + t.z(), t.r() + CityZone.MARGIN));
        }
        final List<CityZone.Box> boxes = new ArrayList<>();
        final CitePlan.Element barbican = plan.element(BARBICAN);
        if (barbican != null)
        {
            final double[] b = barbican.shape().bounds();
            boxes.add(new CityZone.Box(x + b[0], z + b[1], x + b[2], z + b[3]));
        }
        final double[] bridge = bridgeStart(plan);
        if (bridge != null)
        {
            boxes.add(new CityZone.Box(x + bridge[0], z + bridge[1], x + bridge[2], z + bridge[3]));
        }
        return new CityZone(dimension, walls, towers, boxes, palace(plan, x, z));
    }

    /** The plan's palace platform and great stair, by id. */
    static final String PALACE_PLATFORM = "plateforme_du_palais";
    static final String GREAT_STAIR = "grand_escalier";

    /**
     * The palace for the zone detection: the platform's outline with the stair's upper half grafted on where the stair meets it
     * (the stair's top edge is on the platform's front side), so a panel or a theme starts in the middle of the stair
     * ({@link CityZone#STAIR_SHARE}). Empty when the plan has no palace.
     */
    static List<CityZone.Point> palace(final CitePlan plan, final int x, final int z)
    {
        final CitePlan.Element platform = plan.element(PALACE_PLATFORM);
        final CitePlan.Element stair = plan.element(GREAT_STAIR);
        if (platform == null || platform.shape().poly() == null)
        {
            return List.of();
        }
        final double[][] poly = platform.shape().poly();
        final List<CityZone.Point> out = new ArrayList<>();
        // The stair runs north-south below the platform's front edge: its top is the edge nearest the platform, its width x0..x1
        final double[] s = stair == null ? null : stair.shape().bounds();
        boolean grafted = s == null;
        for (int i = 0; i < poly.length; i++)
        {
            out.add(new CityZone.Point(x + poly[i][0], z + poly[i][1]));
            final double[] next = poly[(i + 1) % poly.length];
            // The edge that runs along the stair's top, from east to west
            if (!grafted && Math.abs(poly[i][1] - s[1]) < 1.5 && Math.abs(next[1] - s[1]) < 1.5 && poly[i][0] > s[2] && next[0] < s[0])
            {
                final double mid = s[1] + CityZone.STAIR_SHARE * (s[3] - s[1]);
                out.add(new CityZone.Point(x + s[2], z + s[1]));
                out.add(new CityZone.Point(x + s[2], z + mid));
                out.add(new CityZone.Point(x + s[0], z + mid));
                out.add(new CityZone.Point(x + s[0], z + s[1]));
                grafted = true;
            }
        }
        return grafted ? out : List.of();
    }

    /**
     * The part of the south gate's bridge where the theme already plays, in plan coordinates {minX, minZ, maxX, maxZ}: from
     * the walls' end of the bridge to {@link CityZone#BRIDGE_START} of its length from the countryside's end. Null without a
     * bridge in the plan.
     */
    @Nullable
    static double[] bridgeStart(final CitePlan plan)
    {
        final CitePlan.Element bridge = plan.element(BRIDGE);
        if (bridge == null)
        {
            return null;
        }
        final double[] b = bridge.shape().bounds();
        // The bridge runs north-south off the south gate: its countryside end is the one farther from the fountain
        final boolean southOut = Math.abs(b[3]) > Math.abs(b[1]);
        final double inner = (1 - CityZone.BRIDGE_START) * (b[3] - b[1]);
        return southOut ? new double[] {b[0], b[1], b[2], b[1] + inner} : new double[] {b[0], b[3] - inner, b[2], b[3]};
    }

    private static int generate(final CommandSourceStack source, final String layer, final int x, final int y, final int z, final boolean sync)
    {
        if (!LAYERS.contains(layer))
        {
            source.sendFailure(Component.literal("Couche inconnue : " + layer + " (" + String.join(", ", LAYERS) + ")."));
            return 0;
        }
        if (job != null)
        {
            source.sendFailure(Component.literal("Une génération de la cité est déjà en cours."));
            return 0;
        }
        if (CiteLock.refuses(source))
        {
            return 0;
        }
        final Job created = new Job(source.getLevel(), source, layer, x, y, z);
        // Whatever the layer, so no one has to remember a second command for the city's theme
        MusicSync.setCityZone(source.getServer(), musicZone(created.plan, source.getLevel().dimension().location().toString(), x, z));
        source.sendSuccess(() -> Component.literal("⚜ Génération de la cité impériale (" + layer + "), " + (MAX_X - MIN_X + 1) + " × " + (MAX_Z - MIN_Z + 1)
                                                    + " blocs autour de " + x + " " + z + "…").withStyle(ChatFormatting.GOLD), true);
        if (sync)
        {
            while (!created.step(true))
            {
                // step() returns between the ground and the trees passes
            }
            return 1;
        }
        job = created;
        return 1;
    }
}
