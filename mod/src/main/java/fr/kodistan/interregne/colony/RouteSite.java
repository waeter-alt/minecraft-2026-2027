package fr.kodistan.interregne.colony;

import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteGarde;
import fr.kodistan.interregne.routes.RouteBuilder;
import fr.kodistan.interregne.routes.RouteWork;
import fr.kodistan.interregne.routes.RouteMemoire;
import fr.kodistan.interregne.routes.RouteStep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A trade route rising along its planned line, like the other sites: same show as {@link WallSite} (blocks flying
 * in, dust, sounds, a boss bar), reusing {@link FlyingBlocks} and {@link SiteEffects}. It is built from both ends
 * toward the middle, one cell of the centre line after another, and each cell's blocks are only worked out when its
 * turn comes ({@link RouteBuilder#slice}): the site holds the chunks around its two fronts and nothing else, however
 * long the route.
 * <p>
 * A path traced by hand uses the same laying without the show ({@link #poser}): half a second, no works.
 */
public final class RouteSite implements Site
{
    /** Keeps the chunks around a front loaded; renewed as the front moves, gone by itself a little after. */
    private static final TicketType<ChunkPos> TICKET = TicketType.create("interregne_route_site", Comparator.comparingLong(ChunkPos::toLong), 20 * 15);
    private static final int TICKET_RADIUS = 2;
    private static final int FLIGHT_TICKS = 8;
    private static final int FLY_EVERY = 5;
    private static final int MAX_FLYING = 40;
    /** {@link #poser}: not one tick, a path of 320 cells through a wood would freeze the integrated server, and the image with it. */
    private static final int POSE_TICKS = 10;
    /** {@link #poser}: a tick stops there and leaves the rest to the next ones (a dense wood, a slow server)... */
    private static final long POSE_NANOS = 20_000_000;
    /** ... but the whole path is down within the second, whatever it costs. */
    private static final int POSE_LAST_TICK = 18;
    /** {@link #poser}: puffs of dust along the whole path at the end, at most. */
    private static final int MAX_PUFFS = 40;

    private final ServerLevel level;
    private final RouteWork builder;
    private final RouteMemoire memoire;
    private final int cells;
    private final int durationTicks;
    /** Laid at once ({@link #poser}): no bar, no flying block, no works sound. */
    private final boolean discret;
    private final Component title;
    private final ServerBossEvent bossBar;
    private final AABB area;
    private final Runnable onDone;
    private final RandomSource random;
    private final List<FlyingBlocks.Flight> flights = new ArrayList<>();

    private int low;
    private int high;
    private boolean fromLow = true;
    private int built;
    private int age;
    private int solid;
    private int placed;
    /** Set before onDone runs: a callback that throws makes the manager call finishNow, which must not run it again. */
    private boolean finished;
    /** The longest tick of a {@link #poser}, for the log. */
    private long slowest;
    @Nullable
    private RouteStep last;

    private RouteSite(final ServerLevel level, final RouteWork builder, final int durationTicks, final boolean discret, final Component title, final Runnable onDone)
    {
        this.level = level;
        this.builder = builder;
        this.memoire = RouteMemoire.get(level.getServer());
        this.cells = builder.cells();
        this.high = cells - 1;
        this.durationTicks = durationTicks;
        this.discret = discret;
        this.title = title;
        this.onDone = onDone;
        this.random = level.getRandom();
        this.bossBar = new ServerBossEvent(title, BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
        this.bossBar.setProgress(0);
        AABB box = null;
        for (int i = 0; i < cells; i++)
        {
            final AABB one = new AABB(builder.cell(i));
            box = box == null ? one : box.minmax(one);
        }
        this.area = box == null ? new AABB(BlockPos.ZERO) : box;
    }

    /**
     * Starts the site; onDone runs once every block of the route is in place.
     */
    public static void launch(final ServerLevel level, final RouteWork builder, final int seconds, final Component title, final Runnable onDone)
    {
        ConstructionManager.start(new RouteSite(level, builder, Math.max(20, seconds * 20), false, title, onDone));
    }

    /**
     * Lays the whole line in half a second, without works: one sound and dust along it at the end. Unlike
     * {@link #launch}, onDone always runs, exactly once: laid, failed or abandoned, so what it frees never stays taken.
     */
    public static void poser(final ServerLevel level, final RouteWork builder, final Runnable onDone)
    {
        ConstructionManager.start(new RouteSite(level, builder, POSE_TICKS, true, Component.empty(), onDone));
    }

    @Override
    public void start()
    {
        if (discret)
        {
            return;
        }
        for (final int end : new int[] {0, cells - 1})
        {
            final BlockPos pos = builder.cell(end).above();
            level.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.7F, 0.9F);
            level.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.0F, 1.1F);
        }
        updateBossBar(true);
    }

    @Override
    public boolean tick()
    {
        age++;
        final int target = age >= durationTicks ? cells : (int) Math.ceil((double) cells * age / durationTicks);
        final long from = System.nanoTime();
        while (built < Math.min(target, cells))
        {
            buildNext(!discret);
            if (discret && age < POSE_LAST_TICK && System.nanoTime() - from > POSE_NANOS)
            {
                break;
            }
        }
        if (discret)
        {
            slowest = Math.max(slowest, System.nanoTime() - from);
            if (built < cells)
            {
                return false;
            }
            finish();
            return true;
        }
        if (age % 100 == 0)
        {
            hold(Math.min(low, cells - 1));
            hold(Math.max(high, 0));
        }
        effects();
        if (age % 5 == 0)
        {
            updateBossBar(age % 20 == 0);
        }
        FlyingBlocks.tickFlights(level, flights, age, false, FLIGHT_TICKS);
        if (built >= cells && flights.isEmpty())
        {
            finish();
            return true;
        }
        return false;
    }

    @Override
    public void finishNow()
    {
        if (finished)
        {
            return;
        }
        boolean whole = false;
        try
        {
            while (built < cells)
            {
                buildNext(false);
            }
            whole = true;
        }
        finally
        {
            if (!whole && discret)
            {
                // The manager drops a site whose finishing fails too
                finished = true;
                onDone.run();
            }
        }
        FlyingBlocks.tickFlights(level, flights, age, true, FLIGHT_TICKS);
        finish();
    }

    /** Stops here: no further block, and onDone never runs, but for {@link #poser}. */
    void abandon()
    {
        if (discret && !finished)
        {
            finished = true;
            onDone.run();
            return;
        }
        finished = true;
        FlyingBlocks.tickFlights(level, flights, age, true, FLIGHT_TICKS);
        bossBar.removeAllPlayers();
    }

    @Override
    public BlockPos anchor()
    {
        return BlockPos.containing(area.getCenter());
    }

    @Override
    public float progress()
    {
        return Math.min(1F, (float) age / durationTicks);
    }

    @Override
    public boolean sien(final BlockPos pos)
    {
        return memoire.connait(pos);
    }

    @Nullable
    @Override
    public IBuilding building()
    {
        return null;
    }

    @Override
    public int targetLevel()
    {
        return 1;
    }

    /**
     * Lays the next cell: the two fronts take turns, each one cell further in from its end.
     */
    private void buildNext(final boolean animate)
    {
        final int cell = fromLow ? low++ : high--;
        fromLow = !fromLow;
        built++;
        hold(cell);
        for (final RouteStep step : builder.slice(cell))
        {
            place(step, animate);
        }
    }

    private void hold(final int cell)
    {
        final ChunkPos chunk = new ChunkPos(builder.cell(cell));
        level.getChunkSource().addRegionTicket(TICKET, chunk, TICKET_RADIUS, chunk);
    }

    private void place(final RouteStep step, final boolean animate)
    {
        final BlockPos pos = step.pos();
        placed++;
        if (CiteGarde.protege(level, pos))
        {
            // Last net: the planner already keeps every road off the imperial city's lands (RouteCite)
            return;
        }
        final BlockState avant = level.getBlockState(pos);
        if (step.state().isAir())
        {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            memoire.noter(pos.asLong(), avant, level.getBlockState(pos), builder.memoire());
            return;
        }
        BlockState state = Block.updateFromNeighbourShapes(step.state(), level, pos);
        if (state.isAir())
        {
            state = step.state();
        }
        // Grass covered over turns to earth
        final BlockState dessous = level.getBlockState(pos.below());
        level.setBlock(pos, state, Block.UPDATE_ALL);
        memoire.noter(pos.asLong(), avant, level.getBlockState(pos), builder.memoire());
        if (dessous.is(BlockTags.DIRT))
        {
            memoire.noter(pos.below().asLong(), dessous, level.getBlockState(pos.below()), builder.memoire());
        }
        last = step;
        solid++;
        liftPlayersAt(pos);
        if (!animate)
        {
            return;
        }
        if (solid % 3 == 0)
        {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0);
        }
        if (solid % FLY_EVERY == 0 && flights.size() < MAX_FLYING && state.isCollisionShapeFullBlock(level, pos) && !(state.getBlock() instanceof FallingBlock))
        {
            flights.add(FlyingBlocks.launch(level, pos, state, age, 6, random));
        }
    }

    /**
     * A player standing where a route block just went (a tunnel lining closing in, a bridge deck rising under them)
     * is lifted onto it rather than buried or dunked.
     */
    private void liftPlayersAt(final BlockPos pos)
    {
        final AABB block = new AABB(pos);
        for (final ServerPlayer player : level.players())
        {
            if (player.getBoundingBox().intersects(block))
            {
                player.teleportTo(player.getX(), pos.getY() + 1, player.getZ());
            }
        }
    }

    private void effects()
    {
        if (last == null)
        {
            return;
        }
        final BlockPos pos = last.pos();
        if (age % 3 == 0)
        {
            level.playSound(null, pos, last.state().getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.7F, 0.8F + random.nextFloat() * 0.4F);
        }
        if (age % 4 == 0)
        {
            level.sendParticles(ParticleTypes.POOF, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 3, 0.4, 0.2, 0.4, 0.02);
        }
        if (age % 10 == 0)
        {
            level.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 12, 0.6, 0.6, 0.6, 0.4);
        }
    }

    private void updateBossBar(final boolean refreshViewers)
    {
        bossBar.setProgress(Math.min(1.0F, (float) age / durationTicks));
        if (age % 20 == 0 || age <= 1)
        {
            bossBar.setName(SiteEffects.withCountdown(title, durationTicks - age));
        }
        if (refreshViewers)
        {
            SiteEffects.showToNearby(bossBar, level, area);
        }
    }

    private void finish()
    {
        if (finished)
        {
            return;
        }
        finished = true;
        if (discret)
        {
            InterregneMod.LOGGER.info("Path laid: {} cells, {} blocks, {} ticks, slowest {} ms", cells, placed, age, slowest / 1_000_000);
            onDone.run();
            poseEffects();
            return;
        }
        bossBar.setProgress(1);
        bossBar.removeAllPlayers();
        InterregneMod.LOGGER.info("Route done: {} cells, {} blocks, {} ticks for {} planned", cells, placed, age, durationTicks);
        if (last != null)
        {
            final BlockPos pos = last.pos();
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 60, 1.5, 1.0, 1.5, 0.4);
            level.playSound(null, pos, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        onDone.run();
    }

    /**
     * The end of a {@link #poser}: one sound in the middle, loud enough for the view from above, and dust along the line,
     * sent whatever the distance since the view may be far from the player's body.
     */
    private void poseEffects()
    {
        final SoundType sound = last == null ? SoundType.GRAVEL : last.state().getSoundType();
        level.playSound(null, builder.cell(cells / 2), sound.getPlaceSound(), SoundSource.BLOCKS, 4.0F, 0.8F);
        final int every = Math.max(1, (cells + MAX_PUFFS - 1) / MAX_PUFFS);
        for (int i = 0; i < cells; i += every)
        {
            final BlockPos pos = builder.cell(i);
            for (final ServerPlayer player : level.players())
            {
                level.sendParticles(player, ParticleTypes.POOF, true, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 4, 0.9, 0.2, 0.9, 0.02);
            }
        }
    }
}
