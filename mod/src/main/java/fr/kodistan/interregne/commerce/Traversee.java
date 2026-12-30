package fr.kodistan.interregne.commerce;

import com.minecolonies.api.blocks.decorative.AbstractBlockGate;
import fr.kodistan.interregne.walls.Terrain;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

/**
 * The way a caravan walks across a town, from the front of its Relais to where the road starts: no block is laid, it only
 * reads the ground. A search in small steps, so that it never holds the server ({@link Traversees} gives it its time), over
 * loaded chunks only: it loads none.
 *
 * A cell is the ground block walked on, as in a road's path. The caravan is three wide and three high; it climbs or goes
 * down one block at a time, so that the way back is the same way.
 */
public final class Traversee
{
    private static final int LIMITE = 40_000;
    /** How far outside the box holding both ends it may look. */
    private static final int MARGE = 48;
    /** Above what plain grass costs, so that it heads for the road first: a way a little longer than the best, for far fewer cells read. */
    private static final double POIDS = 2;

    private static final double HORS_CHEMIN = 0.5;
    private static final double SERRE = 4;
    private static final double CHEZ_QUELQU_UN = 4;
    private static final double CULTURE = 8;

    private static final int[][] PAS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private record Noeud(long cell, double cout, double total)
    {
    }

    private final ServerLevel level;
    private final List<BoundingBox> batiments;
    private final List<BlockPos> departs;
    private final BlockPos bout;
    private final BoundingBox zone;
    private int essai = -1;
    private int vus;
    private boolean incomplet;
    private boolean fini;
    @Nullable
    private long[] chemin;

    private final PriorityQueue<Noeud> file = new PriorityQueue<>((a, b) -> Double.compare(a.total, b.total));
    private final Long2DoubleOpenHashMap couts = new Long2DoubleOpenHashMap();
    private final Long2LongOpenHashMap avant = new Long2LongOpenHashMap();
    private final LongOpenHashSet clos = new LongOpenHashSet();
    /** Kept for one step only: a chunk may be unloaded between two ticks. */
    private final Long2ObjectOpenHashMap<LevelChunk> chunks = new Long2ObjectOpenHashMap<>();
    private final Long2ByteOpenHashMap libres = new Long2ByteOpenHashMap();

    /**
     * @param batiments the buildings: crossed in the open only if there is no other way, never under their roofs
     * @param departs   where it may start, the best first
     * @param bout      the road's first cell
     */
    public Traversee(final ServerLevel level, final List<BoundingBox> batiments, final List<BlockPos> departs, final BlockPos bout)
    {
        this.level = level;
        this.batiments = batiments;
        this.departs = departs;
        this.bout = bout;
        couts.defaultReturnValue(Double.MAX_VALUE);
        libres.defaultReturnValue((byte) -1);
        final BlockPos premier = departs.isEmpty() ? bout : departs.getFirst();
        zone = new BoundingBox(Math.min(premier.getX(), bout.getX()) - MARGE, level.getMinBuildHeight(), Math.min(premier.getZ(), bout.getZ()) - MARGE,
          Math.max(premier.getX(), bout.getX()) + MARGE, level.getMaxBuildHeight(), Math.max(premier.getZ(), bout.getZ()) + MARGE);
    }

    public boolean fini()
    {
        return fini;
    }

    /** The way found, from the Relais to the cell before the road's first one; null when there is none. */
    @Nullable
    public long[] chemin()
    {
        return chemin;
    }

    /** It met a chunk that is not loaded: finding nothing then proves nothing. */
    public boolean incomplet()
    {
        return incomplet;
    }

    public int vus()
    {
        return vus;
    }

    /** Searches for this long at most, give or take one cell. */
    public void avancer(final long nanos)
    {
        final long debut = System.nanoTime();
        chunks.clear();
        while (!fini)
        {
            if (!file.isEmpty())
            {
                explorer();
            }
            else if (++essai < departs.size())
            {
                partir(departs.get(essai));
            }
            else
            {
                fini = true;
            }
            if (vus >= LIMITE)
            {
                fini = true;
            }
            if (System.nanoTime() - debut >= nanos)
            {
                break;
            }
        }
        chunks.clear();
        if (fini)
        {
            file.clear();
            couts.clear();
            avant.clear();
            clos.clear();
            libres.clear();
        }
    }

    /** Starts from here, if a caravan can stand here and no search from another start has reached it. */
    private void partir(final BlockPos depart)
    {
        final int y = sol(depart.getX(), depart.getY(), depart.getZ(), 6);
        final long cell = BlockPos.asLong(depart.getX(), y, depart.getZ());
        if (y != Integer.MIN_VALUE && !clos.contains(cell))
        {
            couts.put(cell, 0);
            avant.put(cell, cell);
            file.add(new Noeud(cell, 0, reste(cell)));
        }
    }

    private int sol(final int x, final int y, final int z, final int portee)
    {
        for (int d = 0; d <= portee; d++)
        {
            if (passe(x, y + d, z))
            {
                return y + d;
            }
            if (passe(x, y - d, z))
            {
                return y - d;
            }
        }
        return Integer.MIN_VALUE;
    }

    private double reste(final long cell)
    {
        final int dx = Math.abs(BlockPos.getX(cell) - bout.getX());
        final int dz = Math.abs(BlockPos.getZ(cell) - bout.getZ());
        return (Math.max(dx, dz) + (Math.sqrt(2) - 1) * Math.min(dx, dz)) * POIDS;
    }

    private void explorer()
    {
        final Noeud noeud = file.poll();
        if (noeud == null || !clos.add(noeud.cell))
        {
            return;
        }
        vus++;
        final int x = BlockPos.getX(noeud.cell);
        final int y = BlockPos.getY(noeud.cell);
        final int z = BlockPos.getZ(noeud.cell);
        if (Math.max(Math.abs(x - bout.getX()), Math.abs(z - bout.getZ())) <= 1 && Math.abs(y - bout.getY()) <= 1)
        {
            chemin = remonter(noeud.cell);
            fini = true;
            return;
        }
        for (final int[] pas : PAS)
        {
            final int nx = x + pas[0];
            final int nz = z + pas[1];
            if (nx < zone.minX() || nx > zone.maxX() || nz < zone.minZ() || nz > zone.maxZ())
            {
                continue;
            }
            for (int ny = y + 1; ny >= y - 1; ny--)
            {
                final long voisin = BlockPos.asLong(nx, ny, nz);
                if (clos.contains(voisin) || !passe(nx, ny, nz))
                {
                    continue;
                }
                final double cout = noeud.cout + (pas[0] != 0 && pas[1] != 0 ? Math.sqrt(2) : 1) * prix(nx, ny, nz) + (ny == y ? 0 : 0.5);
                if (cout < couts.get(voisin))
                {
                    couts.put(voisin, cout);
                    avant.put(voisin, noeud.cell);
                    file.add(new Noeud(voisin, cout, cout + reste(voisin)));
                }
            }
        }
    }

    private long[] remonter(final long fin)
    {
        final List<Long> cells = new ArrayList<>();
        long cell = fin;
        while (true)
        {
            // The road's own first cell comes next: not twice
            if (BlockPos.getX(cell) != bout.getX() || BlockPos.getZ(cell) != bout.getZ())
            {
                cells.add(cell);
            }
            final long precedent = avant.get(cell);
            if (precedent == cell)
            {
                break;
            }
            cell = precedent;
        }
        Collections.reverse(cells);
        return cells.stream().mapToLong(Long::longValue).toArray();
    }

    /** At least 1: the distance left is never over-counted by it. */
    private double prix(final int x, final int y, final int z)
    {
        double prix = 1;
        final BlockState sol = etat(x, y, z);
        if (Terrain.natural(sol) && !sol.is(Blocks.DIRT_PATH) && !sol.is(net.neoforged.neoforge.common.Tags.Blocks.GRAVELS))
        {
            prix += HORS_CHEMIN;
        }
        if (sol.getBlock() instanceof FarmBlock || etat(x, y + 1, z).getBlock() instanceof CropBlock)
        {
            prix += CULTURE;
        }
        if (dans(x, z) != null)
        {
            prix += CHEZ_QUELQU_UN;
        }
        for (final int[] pas : PAS)
        {
            // The escort walks 1.6 blocks to the side, and the cart cuts the corners behind its horse
            if (!libre(x + 2 * pas[0], y + 2, z + 2 * pas[1]) || !libre(x + pas[0], y + 1, z + pas[1]))
            {
                prix += SERRE;
                break;
            }
        }
        return prix;
    }

    @Nullable
    private BoundingBox dans(final int x, final int z)
    {
        for (final BoundingBox batiment : batiments)
        {
            if (x >= batiment.minX() && x <= batiment.maxX() && z >= batiment.minZ() && z <= batiment.maxZ())
            {
                return batiment;
            }
        }
        return null;
    }

    /** Whether the caravan can stand on this block. */
    private boolean passe(final int x, final int y, final int z)
    {
        final BlockState sol = etat(x, y, z);
        if (sol.isAir() || !sol.getFluidState().isEmpty() || sol.is(BlockTags.LEAVES))
        {
            return false;
        }
        final VoxelShape forme = sol.getCollisionShape(level, new BlockPos(x, y, z));
        if (forme.isEmpty() || forme.max(net.minecraft.core.Direction.Axis.Y) > 1 || !libre(x, y + 1, z) || !libre(x, y + 2, z) || !libre(x, y + 3, z))
        {
            return false;
        }
        for (final int[] pas : PAS)
        {
            if (!libre(x + pas[0], y + 2, z + pas[1]) || !libre(x + pas[0], y + 3, z + pas[1]))
            {
                return false;
            }
        }
        final BoundingBox batiment = dans(x, z);
        return batiment == null || !couvert(x, y, z);
    }

    /** Something over it, higher than what the caravan needs: a roof. */
    private boolean couvert(final int x, final int y, final int z)
    {
        final LevelChunk chunk = chunk(x, z);
        return chunk == null || chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) > y + 3;
    }

    private boolean libre(final int x, final int y, final int z)
    {
        final long cell = BlockPos.asLong(x, y, z);
        final byte connu = libres.get(cell);
        if (connu >= 0)
        {
            return connu == 1;
        }
        final BlockState state = etat(x, y, z);
        final boolean libre = state.isAir() || herseLevee(state) || state.getFluidState().isEmpty() && state.getCollisionShape(level, new BlockPos(x, y, z)).isEmpty();
        libres.put(cell, (byte) (libre ? 1 : 0));
        return libre;
    }

    /**
     * The one row a raised portcullis leaves under the arch ({@code walls/Herses}: shut, hinge on the right): it takes the third
     * block of a passage only three high, where a shut one has its hinge on the left and stops the caravan.
     */
    private static boolean herseLevee(final BlockState state)
    {
        return state.getBlock() instanceof AbstractBlockGate && (state.getValue(DoorBlock.OPEN) || state.getValue(DoorBlock.HINGE) == DoorHingeSide.RIGHT);
    }

    /** Stone where nothing is loaded: no way through, and {@link #incomplet} says why. */
    private BlockState etat(final int x, final int y, final int z)
    {
        final LevelChunk chunk = chunk(x, z);
        return chunk == null ? Blocks.BEDROCK.defaultBlockState() : chunk.getBlockState(new BlockPos(x, y, z));
    }

    @Nullable
    private LevelChunk chunk(final int x, final int z)
    {
        final long cle = ChunkPos.asLong(x >> 4, z >> 4);
        LevelChunk chunk = chunks.get(cle);
        if (chunk == null)
        {
            chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null)
            {
                incomplet = true;
                return null;
            }
            chunks.put(cle, chunk);
        }
        return chunk;
    }

    /**
     * Whether a way found earlier can still be walked: nothing was built across it since. What is not loaded counts as
     * unchanged, nobody is there to see it.
     */
    public static boolean tient(final ServerLevel level, final List<BoundingBox> batiments, final long[] chemin)
    {
        final Traversee lecteur = new Traversee(level, batiments, List.of(), BlockPos.of(chemin[0]));
        for (final long cell : chemin)
        {
            lecteur.incomplet = false;
            if (!lecteur.passe(BlockPos.getX(cell), BlockPos.getY(cell), BlockPos.getZ(cell)) && !lecteur.incomplet)
            {
                return false;
            }
        }
        return true;
    }
}
