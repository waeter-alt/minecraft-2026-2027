package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.AdminTeleports;
import fr.kodistan.interregne.politics.Empire;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickContainerAccess;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Luca's dungeons on the city's server, each in a dimension of its own (interregne:donjon_1, donjon_2) at the very
 * coordinates of his world. His datapack is in the mod (data/atelier, written by mod/tools/donjons_datapack.py): every
 * command already runs in its dungeon's dimension; this class decides when it runs.
 * <ul>
 *   <li>Only in a world with the city: its load functions at each start, then the pose, once, all of it before the
 *       first player comes in (some seconds of loading; over ticks, it froze the game for as long). Its last step, a few
 *       seconds later, leaves the version it laid in {@code #donjon_N interregne_donjons}: a pose cut by a stop starts again at
 *       the next one, and a dungeon that has changed in the mod is laid over the old one.</li>
 *   <li>Its tick functions only while a player is in it, its whole zone loaded: they take a fight for won as soon as they see
 *       no monster of it ({@link #tick}).</li>
 *   <li>The first one in after the last one left finds it reset (Luca's {@code _reset}): each group gets a fresh run. Its
 *       zone has unloaded by then: the group waits a moment in its portal's line while it loads ({@link #prepare}).</li>
 *   <li>A death does not lead out (Luca, 2026-12-25): back at the point the dungeon gave, else at its entrance. It is the same
 *       run: nothing is reset, even when the whole group is dead at once.</li>
 *   <li>A portal at the entrance, behind where one arrives, leads back in front of the hall's portal one came through;
 *       the respawn point the dungeon gave (its checkpoints) is given back as it was before going in.</li>
 * </ul>
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class DonjonInstances
{
    public static final String OBJECTIVE = "interregne_donjons";
    /** In the player's persisted data: where to come back to, and the respawn point to give back. */
    public static final String RETURN = "interregne_donjon_retour";
    /** After coming back, the hall's portal does not take the player again for this long (5 s), like the arena's. */
    public static final int RETURN_GRACE = 100;
    public static final String JUST_BACK = "Tu reviens du donjon : attends un instant avant d'y retourner.";

    /**
     * @param gate  the bottom west (or north) block of the way-back portal's surface, 3 wide and 3 high;
     * @param axis  the way the surface runs;
     * @param from  a corner of the whole dungeon, the zone Luca's pose loads (its forceload), {@code to} the opposite one.
     */
    public record Instance(String id, ResourceKey<Level> dimension, PortalConfig.Destination arrival, BlockPos gate, Direction.Axis axis,
      ColumnPos from, ColumnPos to)
    {
        public ResourceLocation tag(final String what)
        {
            return ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, id + "_" + what);
        }

        public String holder()
        {
            return "#" + id;
        }

        @Nullable
        public PortalDefs.Def def()
        {
            return PortalDefs.byId(id);
        }
    }

    private static ResourceKey<Level> dim(final String id)
    {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, id));
    }

    // The arrival is Luca's spawn point in his world, facing the entrance (north); the way back stands right behind it
    private static final List<Instance> ALL = List.of(
      new Instance("donjon_1", dim("donjon_1"), new PortalConfig.Destination(dim("donjon_1").location(), 0.5, 30, 6.5, 180f), new BlockPos(-1, 30, 10),
        Direction.Axis.X, new ColumnPos(-74, -86), new ColumnPos(261, 121)),
      new Instance("donjon_2", dim("donjon_2"), new PortalConfig.Destination(dim("donjon_2").location(), -0.5, 47, 3.5, 180f), new BlockPos(-2, 47, 7),
        Direction.Axis.X, new ColumnPos(-120, -238), new ColumnPos(119, 1)));

    /** Holds a dungeon's zone loaded, its blocks and its entities, nothing ticking in it; a little longer than needed, for the walk in. */
    private static final TicketType<ChunkPos> TICKET = TicketType.create("interregne_donjon", Comparator.comparingLong(ChunkPos::toLong), 100);
    /**
     * Past both with nothing more loaded, the dungeon goes on with what is: a chunk that cannot be read never says it is, and the
     * dungeon would stay shut. Time alone would not do: a single tick may freeze, and a slow server serves the city's chunks first.
     */
    private static final long LONGEST_STALL_MS = 30_000;
    private static final int LONGEST_STALL_TICKS = 600;

    /** How a zone loads: a slow server takes its time (68 s at 6 ticks a second), but always moves on. */
    public static final class Loading
    {
        private boolean asked;
        private int missing = -1;
        private long moved;
        private int stillTicks;

        /**
         * To call every tick, from the one that asks for the zone.
         *
         * @param blocks   how many of its chunks miss their blocks.
         * @param entities how many miss their entities: on a slow server none may come in for a long while, as the blocks do.
         * @return whether to wait no longer: nothing is missing, or nothing has come in for so long that the rest will not.
         */
        public boolean over(final int blocks, final int entities, final long now)
        {
            if (!asked)
            {
                // A chunk on its way out still says its entities are loaded, and hides them
                asked = true;
                return false;
            }
            if (blocks + entities != missing)
            {
                missing = blocks + entities;
                moved = now;
                stillTicks = 0;
            }
            return missing == 0 || stillTicks++ >= LONGEST_STALL_TICKS && now - moved >= LONGEST_STALL_MS;
        }
    }

    /** The whole zone of a dungeon, loaded and kept so for as long as it is held. */
    private static final class Zone
    {
        private final long since = Util.getMillis();
        private final Loading loading = new Loading();
        /** Whether all of it is loaded, or never will be. */
        private boolean ready;

        /**
         * To call every tick.
         *
         * @return whether the dungeon can go on with it.
         */
        boolean hold(final ServerLevel level, final Instance instance)
        {
            if (ready && level.getServer().getTickCount() % 20 != 0)
            {
                return true;
            }
            final List<ChunkPos> chunks = ChunkPos.rangeClosed(instance.from().toChunkPos(), instance.to().toChunkPos()).toList();
            chunks.forEach(chunk -> level.getChunkSource().addRegionTicket(TICKET, chunk, 0, chunk));
            if (ready)
            {
                return true;
            }
            final int blocks = (int) chunks.stream().filter(chunk -> level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null).count();
            final int entities = (int) chunks.stream().filter(chunk -> !level.areEntitiesLoaded(chunk.toLong())).count();
            final long now = Util.getMillis();
            ready = loading.over(blocks, entities, now);
            if (ready && blocks + entities == 0)
            {
                InterregneMod.LOGGER.info("Donjons : {} chargé en {} ms", instance.id(), now - since);
            }
            else if (ready)
            {
                InterregneMod.LOGGER.warn("Donjons : {} pas entièrement chargé après {} ms, ouvert tel quel", instance.id(), now - since);
            }
            return ready;
        }
    }

    /** The dungeons being reset for the group waiting in their portal's line. */
    private static final Map<Instance, Zone> PREPARATIONS = new HashMap<>();
    /** The dungeons somebody is in, dead or not. */
    private static final Map<Instance, Zone> OCCUPIED = new HashMap<>();

    /** What the dungeons' flat dimensions are generated with (data/interregne/dimension/donjon_N.json): the lowest ground is at {@link #GROUND}. */
    private static final Set<Block> GENERATED = Set.of(Blocks.BEDROCK, Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK);
    private static final int GROUND = 29;
    private static final int FLUIDS_PER_TICK = 3000;
    private static final int BLOCKS_PER_TICK = 100;

    private static boolean started;

    private DonjonInstances()
    {
    }

    public static List<Instance> all()
    {
        return ALL;
    }

    @Nullable
    public static Instance byDimension(final ResourceKey<Level> dimension)
    {
        for (final Instance instance : ALL)
        {
            if (instance.dimension().equals(dimension))
            {
                return instance;
            }
        }
        return null;
    }

    @Nullable
    public static Instance byDimension(final ResourceLocation dimension)
    {
        return byDimension(ResourceKey.create(Registries.DIMENSION, dimension));
    }

    public static boolean isDungeon(final Level level)
    {
        return byDimension(level.dimension()) != null;
    }

    // --- the scoreboard: posed, used since the last reset -------------------------------------------------------

    private static Objective objective(final MinecraftServer server)
    {
        final Scoreboard board = server.getScoreboard();
        final Objective existing = board.getObjective(OBJECTIVE);
        return existing != null ? existing
                 : board.addObjective(OBJECTIVE, ObjectiveCriteria.DUMMY, Component.literal(OBJECTIVE), ObjectiveCriteria.RenderType.INTEGER, true, null);
    }

    private static int score(final MinecraftServer server, final String holder)
    {
        final var info = server.getScoreboard().getPlayerScoreInfo(ScoreHolder.forNameOnly(holder), objective(server));
        return info == null ? 0 : info.value();
    }

    private static void setScore(final MinecraftServer server, final String holder, final int value)
    {
        server.getScoreboard().getOrCreatePlayerScore(ScoreHolder.forNameOnly(holder), objective(server)).set(value);
    }

    /** Whether the dungeon's pose has run to its end in this world, and is the one this mod brings: the old rooms do not go with the new rules. */
    public static boolean posed(final MinecraftServer server, final Instance instance)
    {
        return score(server, instance.holder()) == version(server, instance);
    }

    /** What the dungeon's load functions give, a number that changes with its rooms. Never 0, no pose: the tests may not have run them. */
    private static int version(final MinecraftServer server, final Instance instance)
    {
        return Math.max(1, score(server, instance.holder() + "_version"));
    }

    /** Marks the dungeon posed without posing it (tests). */
    public static void markPosed(final MinecraftServer server, final Instance instance, final boolean posed)
    {
        setScore(server, instance.holder(), posed ? version(server, instance) : 0);
        setScore(server, instance.holder() + "_utilise", 0);
    }

    // --- running Luca's functions ------------------------------------------------------------------------------

    private static void run(final MinecraftServer server, final Instance instance, final String what)
    {
        final ServerLevel level = server.getLevel(instance.dimension());
        if (level == null)
        {
            return;
        }
        final CommandSourceStack source = server.createCommandSourceStack().withLevel(level).withSuppressedOutput();
        for (final var function : server.getFunctions().getTag(instance.tag(what)))
        {
            server.getFunctions().execute(function, source);
        }
    }

    /**
     * Whether the loaded ground of the dungeon is still as generated. If not, a pose was cut, or laid another version: its terrain
     * has to be laid again before the templates. Read from the sections' palettes, block by block would cost as much as laying it.
     */
    private static boolean untouched(final ServerLevel level)
    {
        for (final long packed : level.getForcedChunks())
        {
            final LevelChunk chunk = level.getChunk(ChunkPos.getX(packed), ChunkPos.getZ(packed));
            for (int i = 0; i < chunk.getSectionsCount(); i++)
            {
                final boolean underground = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i), 15) < GROUND;
                if (chunk.getSection(i).maybeHas(state -> state.isAir() ? underground : !GENERATED.contains(state.getBlock())))
                {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * What the templates woke up (240,000 blocks of water in the Station, and its Create pipes) all ran in the first
     * ticks, which froze them: spread over the ticks before the pose's last step (_pose_fin, 120 ticks).
     */
    private static void spreadTicks(final ServerLevel level)
    {
        int fluids = 0;
        int blocks = 0;
        for (final long packed : level.getForcedChunks())
        {
            final LevelChunk chunk = level.getChunk(ChunkPos.getX(packed), ChunkPos.getZ(packed));
            fluids = spread(chunk.getFluidTicks(), fluids, FLUIDS_PER_TICK, 0);
            blocks = spread(chunk.getBlockTicks(), blocks, BLOCKS_PER_TICK, 0);
        }
    }

    /**
     * Spreads the ticks a chunk has scheduled, in the order they would have run.
     *
     * @param before how many were spread before these, in the other chunks.
     * @param from   the game time the late ones start again from.
     * @return how many are spread now, these included.
     */
    public static <T> int spread(final TickContainerAccess<T> container, final int before, final int perTick, final long from)
    {
        int count = before;
        if (container instanceof final LevelChunkTicks<T> ticks)
        {
            final List<ScheduledTick<T>> pending = ticks.getAll().sorted(ScheduledTick.DRAIN_ORDER).toList();
            ticks.removeIf(tick -> true);
            for (final ScheduledTick<T> tick : pending)
            {
                ticks.schedule(new ScheduledTick<>(tick.type(), tick.pos(), Math.max(tick.triggerTick(), from) + count++ / perTick, tick.priority(), tick.subTickOrder()));
            }
        }
        return count;
    }

    private static boolean hasCity(final MinecraftServer server)
    {
        final var zone = Empire.get(server).cityZone();
        return zone != null && !zone.walls().isEmpty();
    }

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        final MinecraftServer server = event.getServer();
        started = hasCity(server);
        if (!started)
        {
            return;
        }
        for (final Instance instance : ALL)
        {
            if (server.getLevel(instance.dimension()) == null)
            {
                InterregneMod.LOGGER.warn("Donjons : la dimension {} manque, {} reste fermé", instance.dimension().location(), instance.id());
                continue;
            }
            run(server, instance, "charger");
            if (!posed(server, instance))
            {
                final long start = System.nanoTime();
                run(server, instance, "chunks");
                final boolean resumed = !untouched(server.getLevel(instance.dimension()));
                if (resumed)
                {
                    run(server, instance, "terrain");
                }
                run(server, instance, "pose");
                spreadTicks(server.getLevel(instance.dimension()));
                InterregneMod.LOGGER.info("Donjons : {} posé en {} ms, une seule fois par version{}", instance.id(), (System.nanoTime() - start) / 1_000_000,
                  resumed ? " (terrain refait : une pose coupée ou une autre version)" : "");
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final net.neoforged.neoforge.event.server.ServerStoppedEvent event)
    {
        started = false;
        PREPARATIONS.clear();
        OCCUPIED.clear();
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        prepare(server);
        if (!started)
        {
            return;
        }
        for (final Instance instance : ALL)
        {
            final ServerLevel level = server.getLevel(instance.dimension());
            if (level == null || !posed(server, instance))
            {
                continue;
            }
            if (server.getTickCount() % 20 == 0)
            {
                placeGate(level, instance);
            }
            tick(server, instance);
        }
    }

    /**
     * One tick of the dungeon's rules, while a player is in it. A fight whose monsters are not loaded would be won: the whole zone
     * stays loaded as long as somebody is in, however far or dead, and whoever comes back to an empty dungeon waits for it.
     *
     * @return whether the rules ran.
     */
    public static boolean tick(final MinecraftServer server, final Instance instance)
    {
        final ServerLevel level = server.getLevel(instance.dimension());
        if (empty(level))
        {
            OCCUPIED.remove(instance);
            return false;
        }
        if (!OCCUPIED.computeIfAbsent(instance, i -> new Zone()).hold(level, instance) || level.players().isEmpty())
        {
            return false;
        }
        run(server, instance, "tick");
        return true;
    }

    // --- a fresh dungeon for each group ------------------------------------------------------------------------

    /**
     * Whether nobody is in the dungeon. The level's own list loses a dead player after a second, while they still look at their
     * respawn screen: a whole group dead at once would leave it empty.
     */
    private static boolean empty(final ServerLevel level)
    {
        return level.getServer().getPlayerList().getPlayers().stream().noneMatch(player -> player.level() == level);
    }

    /**
     * Whether a player can go in now. The first one in after the last one left asks for the reset by this very question, and
     * waits in line until it is done ({@link #preparing}).
     */
    public static boolean ready(final MinecraftServer server, final Instance instance)
    {
        final ServerLevel level = server.getLevel(instance.dimension());
        if (level == null || !empty(level) || score(server, instance.holder() + "_utilise") == 0)
        {
            return true;
        }
        PREPARATIONS.computeIfAbsent(instance, i -> new Zone());
        return false;
    }

    /** Whether the dungeon is being reset for its next group. */
    public static boolean preparing(final Instance instance)
    {
        return PREPARATIONS.containsKey(instance);
    }

    /**
     * A command does nothing to an unloaded block, and a kill misses the entities, which load after the blocks: the whole zone
     * first, over as many ticks as it takes, then the reset and the group's walk in.
     */
    private static void prepare(final MinecraftServer server)
    {
        for (final Instance instance : List.copyOf(PREPARATIONS.keySet()))
        {
            final ServerLevel level = server.getLevel(instance.dimension());
            if (!empty(level))
            {
                // Somebody is back in it (a reconnection, an admin's teleport): their run goes on, and the line joins them
                PREPARATIONS.remove(instance);
                continue;
            }
            final Zone zone = PREPARATIONS.get(instance);
            if (!zone.hold(level, instance))
            {
                continue;
            }
            final long start = Util.getMillis();
            run(server, instance, "reset");
            // Where nothing ticks, a killed monster stays up until somebody is there to see it fall
            level.getEntities(EntityTypeTest.forClass(LivingEntity.class), LivingEntity::isDeadOrDying).forEach(Entity::discard);
            InterregneMod.LOGGER.info("Donjons : {} remis à zéro pour un nouveau groupe en {} ms", instance.id(), Util.getMillis() - start);
            PREPARATIONS.remove(instance);
            // The rules of the group going in need not wait for it again
            OCCUPIED.put(instance, zone);
            // The line goes in within the same tick. Should it be empty by now, the dungeon still counts as used: whoever comes in
            // without a portal (a reconnection, a /tp) would play in it, and the next group would find it so
            setScore(server, instance.holder() + "_utilise", 0);
            PortalService.release(server);
            setScore(server, instance.holder() + "_utilise", 1);
        }
    }

    // --- the way back -------------------------------------------------------------------------------------------

    /**
     * Puts the way-back portal at the entrance when it is missing: a frame of the hall's dungeon gates around a surface
     * that carries the dungeon's own portal index (a portal block in a dungeon's dimension leads back, whatever its index).
     */
    public static void placeGate(final ServerLevel level, final Instance instance)
    {
        final PortalDefs.Def def = instance.def();
        if (def == null || !level.isLoaded(instance.gate()) || level.getBlockState(instance.gate()).getBlock() instanceof PortalBlock)
        {
            return;
        }
        final Direction along = instance.axis() == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        final BlockState post = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        for (int a = -1; a <= 3; a++)
        {
            for (int h = -1; h <= 3; h++)
            {
                final BlockPos at = instance.gate().relative(along, a).above(h);
                final boolean inside = a >= 0 && a <= 2 && h >= 0 && h <= 2;
                final BlockState state;
                if (inside)
                {
                    state = EgliseMats.portal(def.index(), instance.axis());
                }
                else if (h == 3)
                {
                    state = a == 1 ? EgliseMats.RUNIQUE.get() : Blocks.CRYING_OBSIDIAN.defaultBlockState();
                }
                else
                {
                    state = h == -1 ? Blocks.POLISHED_BLACKSTONE.defaultBlockState() : post;
                }
                level.setBlock(at, state, 3);
            }
        }
        InterregneMod.LOGGER.info("Donjons : portail du retour posé dans {} en {}", instance.id(), instance.gate());
    }

    /**
     * On the way in, once the dungeon is {@link #ready}: where to come back to ({@code departure}, as
     * {@code ArenaStash.position} writes it) and the respawn point to give back.
     */
    public static void enter(final ServerPlayer player, final Instance instance, @Nullable final CompoundTag departure)
    {
        setScore(player.server, instance.holder() + "_utilise", 1);
        final CompoundTag data = persisted(player);
        if (byDimension(player.level().dimension()) != null && data.contains(RETURN, Tag.TAG_COMPOUND))
        {
            // From one dungeon to another (an admin): the way back stays the first one
            return;
        }
        final CompoundTag back = new CompoundTag();
        back.putString("Donjon", instance.id());
        if (departure != null)
        {
            back.put("Depart", departure);
        }
        if (player.getRespawnPosition() != null)
        {
            final CompoundTag respawn = new CompoundTag();
            respawn.putString("Dimension", player.getRespawnDimension().location().toString());
            respawn.putLong("Pos", player.getRespawnPosition().asLong());
            respawn.putFloat("Angle", player.getRespawnAngle());
            respawn.putBoolean("Force", player.isRespawnForced());
            back.put("Reapparition", respawn);
        }
        data.put(RETURN, back);
    }

    /**
     * Back from a dungeon: in front of the hall's portal, else at the city's arrival. The respawn point is given back by
     * {@link #onChangedDimension}, whichever way the player leaves.
     */
    public static PortalService.Result back(final ServerPlayer player)
    {
        final CompoundTag back = persisted(player).getCompound(RETURN);
        final boolean ok = back.contains("Depart", Tag.TAG_COMPOUND) && fr.kodistan.interregne.arena.ArenaStash.teleport(player, back.getCompound("Depart"))
                           || AdminTeleports.toCite(player) == null;
        if (!ok)
        {
            return new PortalService.Result("Le portail n'a pas pu te ramener : préviens un intendant.", false);
        }
        persisted(player).putLong(RETURN + "_t", player.serverLevel().getGameTime());
        return new PortalService.Result("Tu reviens à la salle des portails.", true);
    }

    /** Ticks since the player came back from a dungeon, a large number when never. */
    public static long ticksSinceReturn(final ServerPlayer player)
    {
        final CompoundTag data = persisted(player);
        return data.contains(RETURN + "_t") ? player.serverLevel().getGameTime() - data.getLong(RETURN + "_t") : Long.MAX_VALUE;
    }

    private static CompoundTag persisted(final Player player)
    {
        final CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND))
        {
            root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    /**
     * Out of the dungeons, by the way back, an admin or a /tp: the respawn point is the one from before, if the dungeon had
     * moved it into itself.
     */
    public static void giveBackRespawn(final ServerPlayer player)
    {
        if (byDimension(player.level().dimension()) != null)
        {
            return;
        }
        final CompoundTag data = persisted(player);
        if (!data.contains(RETURN, Tag.TAG_COMPOUND))
        {
            return;
        }
        final CompoundTag back = data.getCompound(RETURN);
        data.remove(RETURN);
        if (byDimension(player.getRespawnDimension()) == null)
        {
            return;
        }
        if (back.contains("Reapparition", Tag.TAG_COMPOUND))
        {
            final CompoundTag r = back.getCompound("Reapparition");
            final ResourceLocation dimension = ResourceLocation.tryParse(r.getString("Dimension"));
            if (dimension != null)
            {
                player.setRespawnPosition(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(r.getLong("Pos")), r.getFloat("Angle"),
                  r.getBoolean("Force"), false);
                return;
            }
        }
        player.setRespawnPosition(Level.OVERWORLD, null, 0f, false, false);
    }

    @SubscribeEvent
    public static void onChangedDimension(final PlayerEvent.PlayerChangedDimensionEvent event)
    {
        if (event.getEntity() instanceof final ServerPlayer player)
        {
            giveBackRespawn(player);
            if (byDimension(event.getTo()) != null)
            {
                player.displayClientMessage(Component.literal("Le portail derrière toi te ramène à la salle des portails."), true);
            }
        }
    }

    /**
     * A death in a dungeon that gave no point (the Station never does), or whose point is blocked: back at its entrance, as in
     * Luca's own worlds, where it is the world's spawn. In the city, the run of a player alone would be over, and the dungeon
     * reset for their return.
     */
    @SubscribeEvent
    public static void onRespawnPosition(final PlayerRespawnPositionEvent event)
    {
        if (!(event.getEntity() instanceof final ServerPlayer player))
        {
            return;
        }
        final Instance instance = byDimension(player.level().dimension());
        if (instance == null || event.getDimensionTransition().newLevel() == player.level())
        {
            return;
        }
        final PortalConfig.Destination entrance = instance.arrival();
        event.setDimensionTransition(new DimensionTransition(player.serverLevel(), new Vec3(entrance.x(), entrance.y(), entrance.z()), Vec3.ZERO,
          entrance.yaw(), 0f, DimensionTransition.DO_NOTHING));
        // The game forgets a blocked point: on the way out, giveBackRespawn would no longer know that the dungeon had moved it
        event.setCopyOriginalSpawnPosition(true);
    }

    @SubscribeEvent
    public static void onRespawn(final PlayerEvent.PlayerRespawnEvent event)
    {
        if (event.getEntity() instanceof final ServerPlayer player)
        {
            giveBackRespawn(player);
        }
    }
}
