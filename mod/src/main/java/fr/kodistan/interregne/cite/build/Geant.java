package fr.kodistan.interregne.cite.build;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.kit.GeantBlock;
import fr.kodistan.interregne.cite.kit.GeantPleinBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The giant pieces of the city (a purse, a barrel, a bow...): modelled whole in Blockbench, cut into tiles of at most
 * 3 x 3 x 3 blocks at export because a 1.21.1 model cannot leave -16..32. One {@link GeantBlock} draws each tile from
 * its anchor cell, and every other cell the piece occupies holds the invisible solid {@code geant_plein}, so the piece
 * is one solid volume for collisions, rays, walkers and the "nothing floats" check.
 * <p>
 * Sizes, anchors and tiles come from {@code data/interregne/cite_kit/geants.json} (also read by kb.js); the occupied
 * cells from {@code geants_cellules.json}, which kb.js writes at export. A piece missing from that second file is not
 * modelled yet: {@link #put} fills its box (minus its declared hollows) with concrete of its stand-in colour.
 * <p>
 * A tile whose anchor cell is empty (an arc, a ring, a star) still needs its tile block there to be drawn: that block
 * then has no collision ({@link #boite}), so the hollow stays open and the piece's solid volume is {@link #volume}.
 * <p>
 * Model frame: the piece looks north (front at z = 0, back at z = p - 1), x east, y up. Turned like a blockstate
 * {@code "y": 90 * q}, q quarter turns clockwise seen from above, north → east → south → west.
 */
public final class Geant
{
    public static final String PIECES = "/data/interregne/cite_kit/geants.json";
    public static final String CELLULES = "/data/interregne/cite_kit/geants_cellules.json";
    public static final int MAX_TUILES = 64;

    /**
     * @param taille   l, h, p in blocks
     * @param accroche the model cell that {@link #put} places at the given point
     * @param tuile    side of a tile, 1 to 3
     * @param repli    colour of the stand-in concrete ({@code minecraft:<repli>_concrete})
     * @param creux    boxes (x0, y0, z0, x1, y1, z1, bounds included) never occupied while kb.js has not given the cells
     * @param lumiere  light level of every tile block (rosace, pages of the giant book), 0 for none
     */
    public record Piece(String id, String nom, int[] taille, int[] accroche, int tuile, String repli, String son, List<int[]> creux, int lumiere)
    {
        public Piece(String id, String nom, int[] taille, int[] accroche, int tuile, String repli, String son, List<int[]> creux)
        {
            this(id, nom, taille, accroche, tuile, repli, son, creux, 0);
        }

        public int l()
        {
            return taille[0];
        }

        public int h()
        {
            return taille[1];
        }

        public int p()
        {
            return taille[2];
        }

        public int nx()
        {
            return ceil(l(), tuile);
        }

        public int ny()
        {
            return ceil(h(), tuile);
        }

        public int nz()
        {
            return ceil(p(), tuile);
        }

        public int tuiles()
        {
            return nx() * ny() * nz();
        }

        public boolean inside(final int x, final int y, final int z)
        {
            return x >= 0 && y >= 0 && z >= 0 && x < l() && y < h() && z < p();
        }

        /**
         * The model cell a tile is drawn from: its min corner + (tuile - 1) / 2 on each axis, brought back inside the
         * piece. Its model spans that cell -1..+1 (tile of 3) or 0..+1 (tile of 2), within -16..32.
         */
        public BlockPos ancre(final int part)
        {
            final int tx = part % nx();
            final int ty = (part / nx()) % ny();
            final int tz = part / (nx() * ny());
            final int a = (tuile - 1) / 2;
            return new BlockPos(Math.min(tx * tuile + a, l() - 1), Math.min(ty * tuile + a, h() - 1), Math.min(tz * tuile + a, p() - 1));
        }

        /**
         * The part of the tile holding this model cell.
         */
        public int part(final int x, final int y, final int z)
        {
            return x / tuile + nx() * (y / tuile + ny() * (z / tuile));
        }

        private static int ceil(final int a, final int b)
        {
            return (a + b - 1) / b;
        }
    }

    /**
     * Where a placed piece is: its model cells and what each one holds.
     *
     * @param tuiles part of each model cell that holds a tile block (its anchor); every other cell holds the filler
     */
    public record Pose(Piece piece, BlockPos origine, Direction out, Map<BlockPos, Integer> tuiles, Set<BlockPos> cellules)
    {
        public BlockPos monde(final BlockPos model)
        {
            return origine.offset(offset(piece, model, out));
        }
    }

    private static Map<String, Piece> pieces;
    private static Map<String, Set<BlockPos>> exportees;
    private static Map<String, Map<Integer, int[]>> formes;
    private static final int[] CUBE = {0, 0, 0, 16, 16, 16};

    private Geant()
    {
    }

    public static synchronized Collection<Piece> pieces()
    {
        return load().values();
    }

    public static Piece piece(final String id)
    {
        final Piece piece = load().get(id);
        if (piece == null)
        {
            throw new IllegalArgumentException("Unknown giant piece: " + id);
        }
        return piece;
    }

    /**
     * Whether kb.js has exported the piece (it is in geants_cellules.json): only then are its tiles placed.
     */
    public static synchronized boolean exportee(final String id)
    {
        loadCells();
        return exportees.containsKey(id);
    }

    /**
     * Model cells holding a block of the piece: the cells given by kb.js (or its box minus its hollows), plus the anchor
     * of every tile that has at least one of them, since the tile block sits there even when its anchor is empty.
     */
    public static Set<BlockPos> modelCells(final Piece piece)
    {
        final Set<BlockPos> occupied = occupied(piece);
        final Set<BlockPos> cells = new LinkedHashSet<>(occupied);
        cells.addAll(anchors(piece, occupied).keySet());
        return cells;
    }

    /**
     * Model cells the piece really fills, its solid volume: an empty anchor holds a tile block without collision.
     */
    public static Set<BlockPos> volume(final Piece piece)
    {
        return occupied(piece);
    }

    /**
     * Collision box of tile {@code part}, in pixels of its anchor cell, model frame (facing north): the box kb.js gave
     * for it, else the full cell when the anchor is occupied; null when the anchor is empty.
     */
    public static int[] boite(final Piece piece, final int part)
    {
        final int[] given;
        synchronized (Geant.class)
        {
            loadCells();
            given = formes.getOrDefault(piece.id(), Map.of()).get(part);
        }
        return boite(piece, part, occupied(piece), given);
    }

    public static int[] boite(final Piece piece, final int part, final Set<BlockPos> occupied, final int[] given)
    {
        if (given != null)
        {
            return given;
        }
        return occupied.contains(piece.ancre(part)) ? CUBE.clone() : null;
    }

    /**
     * Anchor cell → part, for every tile with at least one occupied cell.
     */
    public static Map<BlockPos, Integer> anchors(final Piece piece)
    {
        return anchors(piece, occupied(piece));
    }

    /**
     * The cells {@code id} fills when placed facing {@code out}, relative to its anchor point.
     */
    public static List<BlockPos> cells(final String id, final Direction out)
    {
        final Piece piece = piece(id);
        final List<BlockPos> cells = new ArrayList<>();
        for (final BlockPos m : modelCells(piece))
        {
            cells.add(offset(piece, m, out));
        }
        return cells;
    }

    /**
     * Places {@code id} with its declared anchor at {@code (x, y, z)}, its front toward {@code out}: tiles and filler
     * once the piece is exported, else the stand-in concrete over the same cells.
     */
    public static void put(final Canvas c, final String id, final int x, final int y, final int z, final Direction out)
    {
        put(c, id, x, y, z, out, exportee(id));
    }

    /**
     * Same, choosing tiles or stand-in: tiles are only drawn when the piece's block is registered.
     */
    public static void put(final Canvas c, final String id, final int x, final int y, final int z, final Direction out, final boolean tuiles)
    {
        final Piece piece = piece(id);
        final Block block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, id)).orElse(null);
        final Block plein = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, GeantPleinBlock.ID)).orElse(null);
        final Pose pose = pose(piece, new BlockPos(x, y, z), out);
        if (tuiles && block instanceof GeantBlock && plein instanceof GeantPleinBlock)
        {
            final BlockState tile = block.defaultBlockState().setValue(GeantBlock.FACING, out);
            for (final BlockPos m : pose.cellules())
            {
                final BlockPos w = pose.monde(m);
                final Integer part = pose.tuiles().get(m);
                c.set(w.getX(), w.getY(), w.getZ(), part != null ? tile.setValue(GeantBlock.PART, part) : plein.defaultBlockState());
            }
            return;
        }
        final BlockState stand = repli(piece);
        for (final BlockPos m : occupied(piece))
        {
            final BlockPos w = pose.monde(m);
            c.set(w.getX(), w.getY(), w.getZ(), stand);
        }
    }

    public static Pose pose(final Piece piece, final BlockPos accroche, final Direction out)
    {
        final Set<BlockPos> occupied = occupied(piece);
        final Map<BlockPos, Integer> anchors = anchors(piece, occupied);
        final Set<BlockPos> cells = new LinkedHashSet<>(occupied);
        cells.addAll(anchors.keySet());
        return new Pose(piece, accroche, out, anchors, cells);
    }

    public static BlockState repli(final Piece piece)
    {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.withDefaultNamespace(piece.repli() + "_concrete")).orElse(Blocks.WHITE_CONCRETE)
          .defaultBlockState();
    }

    /**
     * Quarter turns clockwise from north: north 0, east 1, south 2, west 3.
     */
    public static int quarterTurns(final Direction out)
    {
        return switch (out)
        {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    /**
     * Where model cell {@code m} lands relative to the anchor point, the piece facing {@code out}.
     */
    public static BlockPos offset(final Piece piece, final BlockPos m, final Direction out)
    {
        int dx = m.getX() - piece.accroche()[0];
        int dz = m.getZ() - piece.accroche()[2];
        for (int i = 0; i < quarterTurns(out); i++)
        {
            final int t = dx;
            dx = -dz;
            dz = t;
        }
        return new BlockPos(dx, m.getY() - piece.accroche()[1], dz);
    }

    /**
     * Where the piece a tile belongs to was placed: the tile at {@code pos} is part {@code part} facing {@code out}.
     */
    public static Pose poseOf(final Piece piece, final BlockPos pos, final int part, final Direction out)
    {
        return pose(piece, pos.subtract(offset(piece, piece.ancre(part), out)), out);
    }

    /**
     * The cells to empty when a player breaks the piece at {@code pos} (that cell itself excluded): those that still hold
     * this same piece, so a neighbouring piece is spared. Empty when the piece cannot be found.
     */
    public static List<BlockPos> aCasser(final BlockGetter level, final BlockPos pos, final BlockState state)
    {
        final Pose pose = find(level, pos, state);
        if (pose == null)
        {
            return List.of();
        }
        final List<BlockPos> out = new ArrayList<>();
        for (final BlockPos m : pose.cellules())
        {
            final BlockPos w = pose.monde(m);
            if (!w.equals(pos) && holds(level.getBlockState(w), pose, m))
            {
                out.add(w);
            }
        }
        return out;
    }

    /**
     * Breaks the rest of the piece, without loot (the tiles and the filler have none).
     */
    public static void casser(final Level level, final BlockPos pos, final BlockState state)
    {
        for (final BlockPos w : aCasser(level, pos, state))
        {
            level.setBlock(w, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static boolean holds(final BlockState s, final Pose pose, final BlockPos m)
    {
        final Integer part = pose.tuiles().get(m);
        if (part == null)
        {
            return s.getBlock() instanceof GeantPleinBlock;
        }
        return s.getBlock() instanceof GeantBlock g && g.piece().equals(pose.piece().id()) && s.getValue(GeantBlock.PART) == part.intValue()
          && s.getValue(GeantBlock.FACING) == pose.out();
    }

    private static Pose find(final BlockGetter level, final BlockPos pos, final BlockState state)
    {
        if (state.getBlock() instanceof GeantBlock g)
        {
            return poseOf(piece(g.piece()), pos, state.getValue(GeantBlock.PART), state.getValue(GeantBlock.FACING));
        }
        if (!(state.getBlock() instanceof GeantPleinBlock))
        {
            return null;
        }
        // A filler cell does not know its piece: walk the connected piece cells to a tile whose piece covers this cell
        final Set<BlockPos> seen = new HashSet<>();
        final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(pos);
        seen.add(pos);
        while (!queue.isEmpty() && seen.size() < 6000)
        {
            final BlockPos p = queue.poll();
            final BlockState s = p.equals(pos) ? state : level.getBlockState(p);
            if (s.getBlock() instanceof GeantBlock g)
            {
                final Pose pose = poseOf(piece(g.piece()), p, s.getValue(GeantBlock.PART), s.getValue(GeantBlock.FACING));
                for (final BlockPos m : pose.cellules())
                {
                    if (pose.monde(m).equals(pos) && !pose.tuiles().containsKey(m))
                    {
                        return pose;
                    }
                }
            }
            else if (!(s.getBlock() instanceof GeantPleinBlock))
            {
                continue;
            }
            for (final Direction d : Direction.values())
            {
                final BlockPos n = p.relative(d);
                if (seen.add(n))
                {
                    queue.add(n);
                }
            }
        }
        return null;
    }

    private static Set<BlockPos> occupied(final Piece piece)
    {
        final Set<BlockPos> given;
        synchronized (Geant.class)
        {
            loadCells();
            given = exportees.get(piece.id());
        }
        if (given != null)
        {
            return given;
        }
        final Set<BlockPos> cells = new LinkedHashSet<>();
        for (int y = 0; y < piece.h(); y++)
        {
            for (int z = 0; z < piece.p(); z++)
            {
                for (int x = 0; x < piece.l(); x++)
                {
                    if (!inHollow(piece, x, y, z))
                    {
                        cells.add(new BlockPos(x, y, z));
                    }
                }
            }
        }
        return cells;
    }

    public static boolean inHollow(final Piece piece, final int x, final int y, final int z)
    {
        for (final int[] b : piece.creux())
        {
            if (x >= b[0] && x <= b[3] && y >= b[1] && y <= b[4] && z >= b[2] && z <= b[5])
            {
                return true;
            }
        }
        return false;
    }

    private static Map<BlockPos, Integer> anchors(final Piece piece, final Set<BlockPos> occupied)
    {
        final Set<Integer> used = new HashSet<>();
        for (final BlockPos m : occupied)
        {
            used.add(piece.part(m.getX(), m.getY(), m.getZ()));
        }
        final Map<BlockPos, Integer> anchors = new LinkedHashMap<>();
        for (int part = 0; part < piece.tuiles(); part++)
        {
            if (used.contains(part))
            {
                anchors.put(piece.ancre(part), part);
            }
        }
        return anchors;
    }

    private static synchronized Map<String, Piece> load()
    {
        if (pieces != null)
        {
            return pieces;
        }
        final Map<String, Piece> map = new LinkedHashMap<>();
        final JsonObject root = read(PIECES);
        if (root == null)
        {
            throw new IllegalStateException("Missing " + PIECES);
        }
        for (final JsonElement e : root.getAsJsonArray("pieces"))
        {
            final JsonObject o = e.getAsJsonObject();
            final List<int[]> creux = new ArrayList<>();
            if (o.has("creux"))
            {
                for (final JsonElement b : o.getAsJsonArray("creux"))
                {
                    creux.add(ints(b.getAsJsonArray()));
                }
            }
            final Piece piece = new Piece(o.get("id").getAsString(), o.get("nom").getAsString(), ints(o.getAsJsonArray("taille")),
              ints(o.getAsJsonArray("accroche")), o.has("tuile") ? o.get("tuile").getAsInt() : 3, o.get("repli").getAsString(),
              o.has("son") ? o.get("son").getAsString() : "stone", Collections.unmodifiableList(creux),
              o.has("lumiere") ? o.get("lumiere").getAsInt() : 0);
            if (piece.tuiles() > MAX_TUILES)
            {
                throw new IllegalStateException(piece.id() + ": " + piece.tuiles() + " tiles, at most " + MAX_TUILES);
            }
            map.put(piece.id(), piece);
        }
        pieces = Collections.unmodifiableMap(map);
        return pieces;
    }

    private static void loadCells()
    {
        if (exportees != null)
        {
            return;
        }
        final Map<String, Set<BlockPos>> map = new HashMap<>();
        final Map<String, Map<Integer, int[]>> boites = new HashMap<>();
        final JsonObject root = read(CELLULES);
        if (root != null && root.has("pieces"))
        {
            for (final var e : root.getAsJsonObject("pieces").entrySet())
            {
                final Set<BlockPos> cells = new LinkedHashSet<>();
                for (final JsonElement c : e.getValue().getAsJsonObject().getAsJsonArray("cellules"))
                {
                    final int[] v = ints(c.getAsJsonArray());
                    cells.add(new BlockPos(v[0], v[1], v[2]));
                }
                map.put(e.getKey(), Collections.unmodifiableSet(cells));
                final JsonObject o = e.getValue().getAsJsonObject();
                if (o.has("formes"))
                {
                    final Map<Integer, int[]> parts = new HashMap<>();
                    for (final var f : o.getAsJsonObject("formes").entrySet())
                    {
                        parts.put(Integer.parseInt(f.getKey()), ints(f.getValue().getAsJsonArray()));
                    }
                    boites.put(e.getKey(), parts);
                }
            }
        }
        formes = boites;
        exportees = map;
    }

    private static int[] ints(final JsonArray a)
    {
        final int[] v = new int[a.size()];
        for (int i = 0; i < v.length; i++)
        {
            v[i] = a.get(i).getAsInt();
        }
        return v;
    }

    private static JsonObject read(final String resource)
    {
        try (InputStream in = Geant.class.getResourceAsStream(resource))
        {
            if (in == null)
            {
                return null;
            }
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        catch (final IOException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
