package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Sky view of a world as it is saved: for each column of a box, the top block's {@link MapColor}, shaded by height like
 * a vanilla map, one pixel per block, written to {@code scenario/cite-map.png}.
 * <p>
 * Run by {@code mod/tools/cite_map.sh} on a throwaway copy of the world, with the same box for every world so two maps
 * compare pixel for pixel. A capture from the sky is veiled by fog (cite-b1 report §4); this reads the blocks instead.
 * <p>
 * Request keys (offsets from the centre, box inclusive): {@code cx=3000 cz=0 x0=-520 x1=560 z0=-440 z1=470
 * chunks=24}. The box holds about 3 900 chunks: they are read {@code chunks} at a time per tick, row of chunks after row
 * of chunks, never all in one tick, so neither the watchdog nor the memory (runServer has no -Xmx) are strained. Each
 * chunk is loaded by {@code getChunk}, whose temporary ticket expires on the next tick: nothing holds it afterwards and
 * the server unloads it as usual.
 */
public final class CiteMapScenario implements ScenarioRunner.WithoutColony
{
    private static final String OUT = "cite-map.png";
    /** Vanilla map brightness steps (MapColor.Brightness LOW, NORMAL, HIGH). */
    private static final int LOW = 180;
    private static final int NORMAL = 220;
    private static final int HIGH = 255;
    private static final int MAX_WATER_DEPTH = 16;

    private final int minX;
    private final int minZ;
    private final int width;
    private final int height;
    private final int perTick;
    private final String box;

    private int chunkMinX;
    private int chunkMinZ;
    private int chunksWide;
    private int chunkTotal;
    private int chunkDone;

    private int[] colour;
    private int[] top;
    /** Water depth under the surface, -1 when the top is not water. */
    private byte[] water;

    private String written;
    private String error;

    public CiteMapScenario()
    {
        final Properties request = ScenarioRunner.request();
        final int cx = number(request, "cx", 3000);
        final int cz = number(request, "cz", 0);
        final int x0 = number(request, "x0", -520);
        final int x1 = number(request, "x1", 560);
        final int z0 = number(request, "z0", -440);
        final int z1 = number(request, "z1", 470);
        if (x1 < x0 || z1 < z0)
        {
            throw new IllegalStateException("citemap : boîte vide (x0=" + x0 + " x1=" + x1 + " z0=" + z0 + " z1=" + z1 + ")");
        }
        minX = cx + x0;
        minZ = cz + z0;
        width = x1 - x0 + 1;
        height = z1 - z0 + 1;
        perTick = Math.max(1, number(request, "chunks", 24));
        box = "x " + x0 + ".." + x1 + ", z " + z0 + ".." + z1 + " autour de (" + cx + ", " + cz + ")";
    }

    private static int number(final Properties request, final String key, final int fallback)
    {
        final String value = request.getProperty(key);
        return value == null ? fallback : Integer.parseInt(value.trim());
    }

    @Override
    public List<String> setup(final IColony colony, final ServerLevel level)
    {
        chunkMinX = minX >> 4;
        chunkMinZ = minZ >> 4;
        chunksWide = ((minX + width - 1) >> 4) - chunkMinX + 1;
        final int chunksHigh = ((minZ + height - 1) >> 4) - chunkMinZ + 1;
        chunkTotal = chunksWide * chunksHigh;
        colour = new int[width * height];
        top = new int[width * height];
        water = new byte[width * height];
        return List.of("boîte " + box + " : " + width + " x " + height + " px, " + chunkTotal + " chunks, " + perTick + " par tick");
    }

    @Override
    public void tick(final IColony colony, final ServerLevel level, final long tick)
    {
        if (written != null || error != null)
        {
            return;
        }
        final int end = Math.min(chunkTotal, chunkDone + perTick);
        for (; chunkDone < end; chunkDone++)
        {
            read(level, chunkMinX + chunkDone % chunksWide, chunkMinZ + chunkDone / chunksWide);
        }
        if (chunkDone == chunkTotal)
        {
            write(level);
        }
    }

    private void read(final ServerLevel level, final int chunkX, final int chunkZ)
    {
        final LevelChunk chunk = level.getChunk(chunkX, chunkZ);
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        final int bottom = level.getMinBuildHeight();
        for (int lx = 0; lx < 16; lx++)
        {
            final int px = (chunkX << 4) + lx - minX;
            if (px < 0 || px >= width)
            {
                continue;
            }
            for (int lz = 0; lz < 16; lz++)
            {
                final int pz = (chunkZ << 4) + lz - minZ;
                if (pz < 0 || pz >= height)
                {
                    continue;
                }
                final int x = (chunkX << 4) + lx;
                final int z = (chunkZ << 4) + lz;
                int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
                BlockState state = chunk.getBlockState(pos.set(x, y, z));
                MapColor map = state.getMapColor(level, pos);
                while (map == MapColor.NONE && y > bottom)
                {
                    y--;
                    state = chunk.getBlockState(pos.set(x, y, z));
                    map = state.getMapColor(level, pos);
                }
                int depth = -1;
                if (map == MapColor.WATER || state.getFluidState().is(FluidTags.WATER))
                {
                    map = MapColor.WATER;
                    depth = 0;
                    while (depth < MAX_WATER_DEPTH && y - depth - 1 > bottom
                      && chunk.getBlockState(pos.set(x, y - depth - 1, z)).getFluidState().is(FluidTags.WATER))
                    {
                        depth++;
                    }
                }
                final int i = pz * width + px;
                colour[i] = map.col;
                top[i] = y;
                water[i] = (byte) depth;
            }
        }
    }

    /** Shading as in MapItem: brighter where the ground rises from the block to the north, darker where it falls. */
    private void write(final ServerLevel level)
    {
        final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int pz = 0; pz < height; pz++)
        {
            for (int px = 0; px < width; px++)
            {
                final int i = pz * width + px;
                final int checker = (px + pz) & 1;
                final int brightness;
                if (water[i] >= 0)
                {
                    final double d = water[i] * 0.1 + checker * 0.2;
                    brightness = d < 0.5 ? HIGH : d > 0.9 ? LOW : NORMAL;
                }
                else
                {
                    final int north = pz > 0 ? top[i - width] : top[i];
                    final double d = (top[i] - north) * 0.8 + (checker - 0.5) * 0.4;
                    brightness = d > 0.6 ? HIGH : d < -0.6 ? LOW : NORMAL;
                }
                image.setRGB(px, pz, shade(colour[i], brightness));
            }
        }
        final Path file = level.getServer().getServerDirectory().resolve("scenario").resolve(OUT);
        try
        {
            Files.createDirectories(file.getParent());
            if (!ImageIO.write(image, "png", file.toFile()))
            {
                error = "aucun écrivain PNG disponible";
                return;
            }
            written = "scenario/" + OUT;
        }
        catch (final IOException e)
        {
            error = e.toString();
        }
        colour = null;
        top = null;
        water = null;
    }

    private static int shade(final int rgb, final int brightness)
    {
        final int r = (rgb >> 16 & 0xFF) * brightness / 255;
        final int g = (rgb >> 8 & 0xFF) * brightness / 255;
        final int b = (rgb & 0xFF) * brightness / 255;
        return r << 16 | g << 8 | b;
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return written != null || error != null;
    }

    @Override
    public String snapshot(final IColony colony, final ServerLevel level)
    {
        return "chunks " + chunkDone + "/" + chunkTotal;
    }

    @Override
    public List<String> verdict(final IColony colony, final ServerLevel level)
    {
        final List<String> lines = new ArrayList<>();
        if (written != null)
        {
            lines.add("PASS carte écrite : " + written + ", " + width + " x " + height + " px, " + chunkTotal + " chunks, " + box);
        }
        else
        {
            lines.add("FAIL carte non écrite (" + (error != null ? error : "chunks lus " + chunkDone + "/" + chunkTotal + " avant la fin des ticks") + ")");
        }
        return lines;
    }
}
