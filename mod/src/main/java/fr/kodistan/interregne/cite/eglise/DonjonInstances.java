package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.AdminTeleports;
import fr.kodistan.interregne.politics.Empire;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Luca's dungeons on the city's server, each in a dimension of its own (interregne:donjon_1, donjon_2) at the very
 * coordinates of his world. His datapack is in the mod (data/atelier, written by mod/tools/donjons_datapack.py): every
 * command already runs in its dungeon's dimension; this class decides when it runs.
 * <ul>
 *   <li>Only in a world with the city: its load functions at each start, then the pose, once, until its last step marks
 *       {@code #donjon_N interregne_donjons}; a pose cut by a stop starts again at the next one.</li>
 *   <li>Its tick functions only while a player is in it.</li>
 *   <li>The first one in after the last one left finds it reset (Luca's {@code _reset}): each group gets a fresh run. Its
 *       zone has unloaded by then: the group waits a moment in its portal's line while it loads ({@link #prepare}).</li>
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
    /** Past this, the reset runs on what is loaded: a chunk that cannot be read never says it is, and the dungeon would stay shut. */
    private static final long LONGEST_LOADING_MS = 30_000;

    /** A dungeon being reset for the group waiting in its portal's line. */
    private static final class Preparation
    {
        private final long since = Util.getMillis();
        /** Whether its zone has been held for a whole tick. */
        private boolean held;
    }

    private static final Map<Instance, Preparation> PREPARATIONS = new HashMap<>();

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

    /** Whether the dungeon's pose has run to its end in this world. */
    public static boolean posed(final MinecraftServer server, final Instance instance)
    {
        return score(server, instance.holder()) >= 1;
    }

    /** Marks the dungeon posed without posing it (tests). */
    public static void markPosed(final MinecraftServer server, final Instance instance, final boolean posed)
    {
        setScore(server, instance.holder(), posed ? 1 : 0);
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
                InterregneMod.LOGGER.info("Donjons : pose de {} dans {} (une à deux minutes, une seule fois)", instance.id(), instance.dimension().location());
                run(server, instance, "pose");
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final net.neoforged.neoforge.event.server.ServerStoppedEvent event)
    {
        started = false;
        PREPARATIONS.clear();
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
            if (!level.players().isEmpty())
            {
                run(server, instance, "tick");
            }
        }
    }

    // --- a fresh dungeon for each group ------------------------------------------------------------------------

    /**
     * Whether a player can go in now. The first one in after the last one left asks for the reset by this very question, and
     * waits in line until it is done ({@link #preparing}).
     */
    public static boolean ready(final MinecraftServer server, final Instance instance)
    {
        final ServerLevel level = server.getLevel(instance.dimension());
        if (level == null || !level.players().isEmpty() || score(server, instance.holder() + "_utilise") == 0)
        {
            return true;
        }
        PREPARATIONS.computeIfAbsent(instance, i -> new Preparation());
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
            final Preparation preparation = PREPARATIONS.get(instance);
            final ServerLevel level = server.getLevel(instance.dimension());
            if (!level.players().isEmpty())
            {
                // Somebody is back in it (a reconnection, an admin's teleport): their run goes on, and the line joins them
                PREPARATIONS.remove(instance);
                continue;
            }
            final List<ChunkPos> zone = ChunkPos.rangeClosed(instance.from().toChunkPos(), instance.to().toChunkPos()).toList();
            zone.forEach(chunk -> level.getChunkSource().addRegionTicket(TICKET, chunk, 0, chunk));
            // Not in the tick that asks for the zone: a chunk on its way out still says its entities are loaded, and hides them
            final boolean loaded = preparation.held
                                     && zone.stream().allMatch(c -> level.getChunkSource().getChunkNow(c.x, c.z) != null && level.areEntitiesLoaded(c.toLong()));
            preparation.held = true;
            final long loading = Util.getMillis() - preparation.since;
            if (!loaded && loading < LONGEST_LOADING_MS)
            {
                continue;
            }
            if (!loaded)
            {
                InterregneMod.LOGGER.warn("Donjons : {} pas entièrement chargé après {} ms, remis à zéro tel quel", instance.id(), loading);
            }
            final long start = Util.getMillis();
            run(server, instance, "reset");
            // Where nothing ticks, a killed monster stays up until somebody is there to see it fall
            level.getEntities(EntityTypeTest.forClass(LivingEntity.class), LivingEntity::isDeadOrDying).forEach(Entity::discard);
            InterregneMod.LOGGER.info("Donjons : {} remis à zéro pour un nouveau groupe (zone chargée en {} ms, remise à zéro en {} ms)", instance.id(), loading,
              Util.getMillis() - start);
            PREPARATIONS.remove(instance);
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
     * Out of the dungeons, by the way back, an admin, a /tp or a death: the respawn point is the one from before, if the
     * dungeon had moved it into itself.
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

    @SubscribeEvent
    public static void onRespawn(final PlayerEvent.PlayerRespawnEvent event)
    {
        if (event.getEntity() instanceof final ServerPlayer player)
        {
            giveBackRespawn(player);
        }
    }
}
