package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.DonjonInstances;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import fr.kodistan.interregne.cite.eglise.PortalService;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.StreamSupport;

/**
 * The next group finds Luca's dungeon as his reset leaves it, from the moment it arrives: the blocks, what the lockers
 * hold, no monster of the group before, no door twice. The dungeon's zone unloads once everybody has left, and a command
 * does nothing to an unloaded block: the same run with the zone kept loaded tells the reset itself from the loading
 * around it. Nothing is reset around somebody who is still in it, dead or not, and no fight is won for want of seeing its monsters.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DonjonRemiseAZeroTests
{
    // Two tests must not play in the same dungeon at the same time
    private static final String UNLOADED = "donjon_remise_a_zero";
    private static final String KEPT_LOADED = "donjon_remise_a_zero_chargee";
    private static final String INTERRUPTED = "donjon_remise_a_zero_interrompue";
    private static final String DEAD = "donjon_remise_a_zero_groupe_mort";
    private static final String FIGHTS = "donjon_remise_a_zero_combats";
    private static final String BOSS = "donjon_remise_a_zero_boss";
    private static final String FAR = "donjon_remise_a_zero_loin";

    /** The ticks of a GameTest server do not wait for each other, and chunks take their time. */
    private static final int TIMEOUT = 200_000;

    private static final TicketType<ChunkPos> KEPT = TicketType.create("interregne_essai_donjon", Comparator.comparingLong(ChunkPos::toLong));

    /** What a group leaves in place of every block of the reset. No function of the dungeons uses it. */
    private static final Block PLAYED = Blocks.LIME_WOOL;

    /** What each test leaves to put away, whatever its end. */
    private static final List<Runnable> TIDY = new ArrayList<>();

    private DonjonRemiseAZeroTests()
    {
    }

    /**
     * What Luca's own functions say, so that the test follows his datapack.
     *
     * @param from     the first chunk of the zone his pose loads, {@code to} the last one;
     * @param blocks   the blocks his reset sets (for a fill, two corners);
     * @param doors    the entities it summons again, by tag;
     * @param monsters a tag whose entities it kills;
     * @param loot     who counts its resets for the loot chests: they give again when this score goes up.
     */
    private record Script(ChunkPos from, ChunkPos to, List<BlockPos> blocks, Map<String, BlockPos> doors, String monsters, String loot)
    {
        private static final String RUN = "^execute in \\S+ run ";
        private static final String POS = "(-?\\d+) (-?\\d+) (-?\\d+)";
        private static final Pattern ZONE = Pattern.compile(RUN + "forceload add (-?\\d+) (-?\\d+) (-?\\d+) (-?\\d+)");
        private static final Pattern SET = Pattern.compile(RUN + "(?:setblock|place template \\S+) " + POS);
        private static final Pattern FILL = Pattern.compile(RUN + "fill " + POS + " " + POS);
        private static final Pattern SUMMON = Pattern.compile(RUN + "summon \\S+ (\\S+) (\\S+) (\\S+) \\{Tags:\\[\"(\\w+)\"");
        private static final Pattern KILL = Pattern.compile(RUN + "kill @e\\[distance=0\\.\\.,tag=(\\w+)]");
        private static final Pattern LOOT = Pattern.compile(RUN + "scoreboard players add (\\S+) butin 1");

        static Script read(final MinecraftServer server, final DonjonInstances.Instance instance)
        {
            int x0 = Integer.MAX_VALUE;
            int z0 = Integer.MAX_VALUE;
            int x1 = Integer.MIN_VALUE;
            int z1 = Integer.MIN_VALUE;
            for (final String line : lines(server, instance, "chunks"))
            {
                final Matcher m = ZONE.matcher(line);
                if (m.find())
                {
                    x0 = Math.min(x0, number(m, 1) >> 4);
                    z0 = Math.min(z0, number(m, 2) >> 4);
                    x1 = Math.max(x1, number(m, 3) >> 4);
                    z1 = Math.max(z1, number(m, 4) >> 4);
                }
            }
            final List<BlockPos> blocks = new ArrayList<>();
            final Map<String, BlockPos> doors = new LinkedHashMap<>();
            String monsters = null;
            String loot = null;
            for (final String line : lines(server, instance, "reset"))
            {
                final Matcher set = SET.matcher(line);
                final Matcher fill = FILL.matcher(line);
                final Matcher summon = SUMMON.matcher(line);
                final Matcher kill = KILL.matcher(line);
                final Matcher turn = LOOT.matcher(line);
                if (set.find())
                {
                    blocks.add(new BlockPos(number(set, 1), number(set, 2), number(set, 3)));
                }
                else if (fill.find())
                {
                    blocks.add(new BlockPos(number(fill, 1), number(fill, 2), number(fill, 3)));
                    blocks.add(new BlockPos(number(fill, 4), number(fill, 5), number(fill, 6)));
                }
                else if (summon.find())
                {
                    doors.put(summon.group(4), BlockPos.containing(Double.parseDouble(summon.group(1)), Double.parseDouble(summon.group(2)),
                      Double.parseDouble(summon.group(3))));
                }
                else if (monsters == null && kill.find())
                {
                    monsters = kill.group(1);
                }
                else if (turn.find())
                {
                    loot = turn.group(1);
                }
            }
            if (x0 > x1 || blocks.size() < 20 || monsters == null || loot == null)
            {
                throw new GameTestAssertException(instance.id() + " : pose ou remise à zéro pas reconnue (" + blocks.size() + " blocs, monstres " + monsters
                                                    + ", butin " + loot + ")");
            }
            return new Script(new ChunkPos(x0, z0), new ChunkPos(x1, z1), blocks, doors, monsters, loot);
        }

        private static int number(final Matcher m, final int group)
        {
            return Integer.parseInt(m.group(group));
        }

        private static List<String> lines(final MinecraftServer server, final DonjonInstances.Instance instance, final String what)
        {
            final List<String> lines = new ArrayList<>();
            for (final var function : server.getFunctions().getTag(instance.tag(what)))
            {
                try (BufferedReader reader = server.getResourceManager().openAsReader(function.id().withPath(p -> "function/" + p + ".mcfunction")))
                {
                    reader.lines().forEach(lines::add);
                }
                catch (final IOException e)
                {
                    throw new GameTestAssertException(function.id() + " illisible : " + e.getMessage());
                }
            }
            return lines;
        }
    }

    /**
     * One dungeon, from the hall of the test.
     *
     * @param stray where a monster of the first group's fight went: in the zone, in a chunk where the reset sets no block.
     */
    private record Trial(GameTestHelper helper, DonjonInstances.Instance instance, ServerLevel dungeon, Script script, BlockPos stray, BlockPos portal)
    {
        static Trial start(final GameTestHelper helper, final String id, final BlockPos stray)
        {
            final MinecraftServer server = helper.getLevel().getServer();
            final DonjonInstances.Instance instance = DonjonInstances.all().stream().filter(i -> i.id().equals(id)).findFirst().orElseThrow();
            final Trial trial = new Trial(helper, instance, server.getLevel(instance.dimension()), Script.read(server, instance), stray,
              DonjonPortailTests.hall(helper, instance.def()));
            TIDY.add(() -> {
                PortalConfig.put(Map.of());
                DonjonInstances.markPosed(server, instance, false);
                trial.keep(false);
            });
            final Map<String, PortalConfig.Entry> entries = new LinkedHashMap<>();
            DonjonInstances.all().forEach(i -> entries.put(i.id(), new PortalConfig.Entry("Donjon d'essai " + i.id(), i.arrival())));
            PortalConfig.put(entries);
            DonjonInstances.markPosed(server, instance, true);
            trial.run("charger");
            trial.keep(true);
            // Nobody in it yet: as in the city, where they run every tick, the rules forget the group of the test before
            trial.rules();
            return trial;
        }

        void check(final boolean ok, final String message)
        {
            helper.assertTrue(ok, instance.id() + " : " + message);
        }

        void run(final String what)
        {
            final MinecraftServer server = dungeon.getServer();
            final CommandSourceStack source = server.createCommandSourceStack().withLevel(dungeon).withSuppressedOutput();
            server.getFunctions().getTag(instance.tag(what)).forEach(function -> server.getFunctions().execute(function, source));
        }

        // The players

        ServerPlayer inPortal()
        {
            final ServerPlayer player = DonjonPortailTests.inPortal(helper);
            TIDY.add(() -> {
                // Another object after a death
                final ServerPlayer last = player.server.getPlayerList().getPlayer(player.getUUID());
                if (last != null)
                {
                    ArenaSessionTests.leave(last);
                }
            });
            return player;
        }

        PortalService.Result use(final ServerPlayer player)
        {
            return PortalService.use(player, instance.def(), false, player.level() == dungeon ? instance.gate() : portal);
        }

        boolean inside(final ServerPlayer player)
        {
            return player.level() == dungeon;
        }

        /** Whether anybody is in it, dead or not. */
        boolean occupied()
        {
            return dungeon.getServer().getPlayerList().getPlayers().stream().anyMatch(this::inside);
        }

        /** A group goes in, plays, leaves by the way back. */
        void firstGroup()
        {
            final ServerPlayer first = inPortal();
            final PortalService.Result in = use(first);
            check(inside(first), "le premier groupe n'entre pas tout de suite : " + in.message());
            first.hasChangedDimension();
            play();
            use(first);
            check(!inside(first), "le premier groupe ne ressort pas");
            ArenaSessionTests.leave(first);
        }

        /** What a group leaves behind it: nothing of the reset in its place, and a monster still alive. */
        void play()
        {
            script.blocks().forEach(at -> dungeon.setBlock(at, PLAYED.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            monster(script.monsters(), stray);
        }

        void monster(final String tag, final BlockPos at)
        {
            final Husk monster = EntityType.HUSK.create(dungeon);
            monster.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0f, 0f);
            monster.setNoAi(true);
            monster.setInvulnerable(true);
            monster.setPersistenceRequired();
            monster.addTag(tag);
            dungeon.addFreshEntity(monster);
        }

        /** One tick of the dungeon's own rules: the test's world has no city, they only run here. */
        boolean rules()
        {
            return DonjonInstances.tick(dungeon.getServer(), instance);
        }

        int score(final String objective, final String holder)
        {
            final Scoreboard scores = dungeon.getServer().getScoreboard();
            final ReadOnlyScoreInfo score = scores.getPlayerScoreInfo(ScoreHolder.forNameOnly(holder), scores.getObjective(objective));
            return score == null ? 0 : score.value();
        }

        void score(final String objective, final String holder, final int value)
        {
            final Scoreboard scores = dungeon.getServer().getScoreboard();
            scores.getOrCreatePlayerScore(ScoreHolder.forNameOnly(holder), scores.getObjective(objective)).set(value);
        }

        // The zone: blocks and entities loaded, nothing ticking

        List<ChunkPos> zone()
        {
            return ChunkPos.rangeClosed(script.from(), script.to()).toList();
        }

        void keep(final boolean kept)
        {
            for (final ChunkPos chunk : zone())
            {
                if (kept)
                {
                    dungeon.getChunkSource().addRegionTicket(KEPT, chunk, 0, chunk);
                }
                else
                {
                    dungeon.getChunkSource().removeRegionTicket(KEPT, chunk, 0, chunk);
                }
            }
        }

        void waitLoaded()
        {
            check(zone().stream().allMatch(c -> dungeon.getChunkSource().getChunkNow(c.x, c.z) != null && dungeon.areEntitiesLoaded(c.toLong())),
              "la zone ne se charge pas");
        }

        void waitUnloaded()
        {
            check(zone().stream().noneMatch(c -> dungeon.hasChunk(c.x, c.z) || dungeon.areEntitiesLoaded(c.toLong())), "la zone ne se décharge pas");
        }

        // What is in the dungeon

        Map<BlockPos, String> blocks()
        {
            final Map<BlockPos, String> blocks = new LinkedHashMap<>();
            script.blocks().forEach(at -> blocks.put(at, seen(at)));
            return blocks;
        }

        /** The block, and what it holds. */
        String seen(final BlockPos at)
        {
            final StringBuilder seen = new StringBuilder(dungeon.getBlockState(at).toString());
            if (dungeon.getBlockEntity(at) instanceof final Container container)
            {
                for (int slot = 0; slot < container.getContainerSize(); slot++)
                {
                    if (!container.getItem(slot).isEmpty())
                    {
                        seen.append(' ').append(slot).append('=').append(container.getItem(slot));
                    }
                }
            }
            return seen.toString();
        }

        List<String> differences(final Map<BlockPos, String> reference)
        {
            final List<BlockPos> bad = reference.keySet().stream().filter(at -> !seen(at).equals(reference.get(at))).toList();
            return bad.isEmpty() ? List.of()
                     : List.of(bad.size() + " cases sur " + reference.size() + " pas remises à l'arrivée, dont " + bad.getFirst().toShortString() + " : "
                                 + seen(bad.getFirst()) + " au lieu de " + reference.get(bad.getFirst()));
        }

        int loot()
        {
            return score("butin", script.loot());
        }

        long tagged(final String tag, final boolean alive)
        {
            return StreamSupport.stream(dungeon.getAllEntities().spliterator(), false).filter(e -> e.isAlive() == alive && e.getTags().contains(tag)).count();
        }

        List<String> entities()
        {
            final List<String> wrong = new ArrayList<>();
            if (tagged(script.monsters(), true) > 0)
            {
                wrong.add(tagged(script.monsters(), true) + " monstre(s) « " + script.monsters() + " » du groupe d'avant encore là");
            }
            for (final String door : script.doors().keySet())
            {
                if (tagged(door, true) != 1)
                {
                    wrong.add(tagged(door, true) + " entités « " + door + " » au lieu d'une");
                }
            }
            return wrong;
        }
    }

    /**
     * A first group plays and leaves by its way back, the zone unloads (or is kept loaded), and the next group takes the portal
     * of the hall.
     */
    private static void nextGroup(final GameTestHelper helper, final String id, final BlockPos stray, final boolean unloaded)
    {
        final Trial trial = Trial.start(helper, id, stray);
        final Map<BlockPos, String> reference = new LinkedHashMap<>();
        final List<String> wrong = new ArrayList<>();
        final List<ServerPlayer> next = new ArrayList<>();
        helper.startSequence()
          .thenWaitUntil(trial::waitLoaded)
          .thenExecute(() -> {
              // What the reset gives on a loaded zone
              trial.play();
              trial.run("reset");
              reference.putAll(trial.blocks());
              // Set by a condition, or changed by a later command: says nothing
              reference.values().removeIf(PLAYED.defaultBlockState().toString()::equals);
              trial.check(reference.size() >= 20, "la remise à zéro ne change que " + reference.size() + " cases");
              trial.check(trial.entities().isEmpty(), "zone chargée, " + trial.entities());

              trial.firstGroup();
              trial.keep(!unloaded);
          })
          .thenWaitUntil(() -> {
              if (unloaded)
              {
                  trial.waitUnloaded();
              }
          })
          .thenExecute(() -> {
              final ServerPlayer player = trial.inPortal();
              next.add(player);
              onArrival(player, trial.dungeon(), () -> wrong.addAll(trial.differences(reference)));
              trial.use(player);
          })
          .thenWaitUntil(() -> trial.check(trial.inside(next.getFirst()), "le groupe suivant n'arrive pas"))
          // The entities of a chunk load after its blocks: the whole zone again, to see who is still there
          .thenExecute(() -> trial.keep(true))
          .thenWaitUntil(trial::waitLoaded)
          .thenExecute(() -> {
              wrong.addAll(trial.entities());
              // Killed where nothing ticks, a monster only falls once somebody is there to see it
              if (trial.tagged(trial.script().monsters(), false) > 0)
              {
                  wrong.add("le corps d'un monstre « " + trial.script().monsters() + " » encore debout");
              }

              // Taken at once or after a wait, the way back is in front of the portal
              final ServerPlayer player = next.getFirst();
              player.hasChangedDimension();
              trial.use(player);
              final BlockPos front = helper.absolutePos(DonjonPortailTests.PORTAL.north(2));
              if (trial.inside(player) || !player.blockPosition().equals(front))
              {
                  wrong.add("pas ramené devant le portail (" + front.toShortString() + ") mais en " + player.blockPosition().toShortString() + " de "
                              + player.level().dimension().location());
              }
              trial.check(wrong.isEmpty(), String.join(" ; ", wrong));
          })
          .thenSucceed();
    }

    /**
     * A whole group dies at once, as at a boss. Their respawn screens open, they are still in the dungeon: whoever comes in joins
     * them, nothing is reset, the loot they took does not come back. It does for the next group, once they are all out: by the
     * way back, or disconnected, dead or not.
     */
    private static void deadGroup(final GameTestHelper helper, final String id, final BlockPos stray)
    {
        final Trial trial = Trial.start(helper, id, stray);
        final Map<BlockPos, String> played = new LinkedHashMap<>();
        final List<Integer> loot = new ArrayList<>();
        final List<ServerPlayer> group = new ArrayList<>();
        final List<ServerPlayer> next = new ArrayList<>();
        final List<String> wrong = new ArrayList<>();
        helper.startSequence()
          .thenWaitUntil(trial::waitLoaded)
          .thenExecute(() -> {
              for (int i = 0; i < 2; i++)
              {
                  final ServerPlayer player = trial.inPortal();
                  trial.use(player);
                  trial.check(trial.inside(player), "le groupe n'entre pas tout de suite");
                  player.hasChangedDimension();
                  group.add(player);
              }
              trial.play();
              played.putAll(trial.blocks());
              loot.add(trial.loot());
              group.forEach(player -> DonjonPortailTests.die(helper, player));
              trial.check(trial.dungeon().players().isEmpty(), "le jeu compte encore les morts dans le donjon : l'essai ne montre rien");

              final ServerPlayer late = trial.inPortal();
              trial.use(late);
              if (!trial.inside(late))
              {
                  wrong.add("celui qui entre pendant que le groupe est mort attend une remise à zéro");
              }
              next.add(late);
          })
          .thenIdle(20)
          .thenExecute(() -> {
              group.replaceAll(DonjonPortailTests::respawn);
              if (!group.stream().allMatch(trial::inside))
              {
                  wrong.add("le groupe mort réapparaît hors du donjon");
              }
              if (trial.loot() != loot.getFirst())
              {
                  wrong.add("le butin déjà pris revient");
              }
              wrong.addAll(trial.differences(played));
              trial.check(wrong.isEmpty(), String.join(" ; ", wrong));

              trial.use(next.removeFirst());
              trial.use(group.getFirst());
              DonjonPortailTests.die(helper, group.getLast());
              ArenaSessionTests.leave(group.getLast());
              next.add(trial.inPortal());
              trial.use(next.getFirst());
              trial.check(!trial.inside(next.getFirst()), "tout le groupe est parti, le suivant entre sans attendre la remise à zéro");
          })
          .thenWaitUntil(() -> trial.check(wrong.isEmpty() && trial.inside(next.getFirst()), "le groupe suivant n'arrive pas"))
          .thenExecute(() -> trial.check(trial.loot() == loot.getFirst() + 1, "le butin ne revient pas pour le groupe suivant"))
          .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The tests

    private static final BlockPos STRAY_1 = new BlockPos(216, 40, -56);
    private static final BlockPos STRAY_2 = new BlockPos(104, 40, -216);

    @GameTest(template = "empty", batch = UNLOADED, timeoutTicks = TIMEOUT)
    public static void donjon1RemisPourLeGroupeSuivant(final GameTestHelper helper)
    {
        nextGroup(helper, "donjon_1", STRAY_1, true);
    }

    @GameTest(template = "empty", batch = UNLOADED, timeoutTicks = TIMEOUT)
    public static void donjon2RemisPourLeGroupeSuivant(final GameTestHelper helper)
    {
        nextGroup(helper, "donjon_2", STRAY_2, true);
    }

    @GameTest(template = "empty", batch = KEPT_LOADED, timeoutTicks = TIMEOUT)
    public static void donjon1RemisQuandSaZoneEstResteeChargee(final GameTestHelper helper)
    {
        nextGroup(helper, "donjon_1", STRAY_1, false);
    }

    @GameTest(template = "empty", batch = KEPT_LOADED, timeoutTicks = TIMEOUT)
    public static void donjon2RemisQuandSaZoneEstResteeChargee(final GameTestHelper helper)
    {
        nextGroup(helper, "donjon_2", STRAY_2, false);
    }

    /**
     * Somebody is back in the dungeon while it gets ready for the next group (a reconnection, an admin's teleport): their run
     * goes on, nothing is reset around them, and the one who waited joins them.
     */
    @GameTest(template = "empty", batch = INTERRUPTED, timeoutTicks = TIMEOUT)
    public static void pasDeRemiseAZeroAutourDUnJoueurRevenu(final GameTestHelper helper)
    {
        final Trial trial = Trial.start(helper, "donjon_1", STRAY_1);
        final Map<BlockPos, String> played = new LinkedHashMap<>();
        final List<ServerPlayer> next = new ArrayList<>();
        helper.startSequence()
          .thenWaitUntil(trial::waitLoaded)
          .thenExecute(() -> {
              trial.firstGroup();
              played.putAll(trial.blocks());
              trial.keep(false);
          })
          .thenWaitUntil(trial::waitUnloaded)
          .thenExecute(() -> {
              final ServerPlayer waiting = trial.inPortal();
              next.add(waiting);
              trial.use(waiting);
              trial.check(!trial.inside(waiting), "entré sans attendre la remise à zéro");
              final PortalConfig.Destination arrival = trial.instance().arrival();
              trial.inPortal().teleportTo(trial.dungeon(), arrival.x(), arrival.y(), arrival.z(), arrival.yaw(), 0f);
          })
          .thenWaitUntil(() -> trial.check(trial.inside(next.getFirst()), "celui qui attendait n'arrive pas"))
          .thenExecute(() -> trial.check(trial.differences(played).isEmpty(), "remis à zéro autour d'un joueur : " + trial.differences(played)))
          .thenSucceed();
    }

    /**
     * The group its reset lets in does not wait for the zone a second time: the dungeon's rules run as soon as it is there. Once it
     * has left, the zone unloads.
     */
    @GameTest(template = "empty", batch = INTERRUPTED, timeoutTicks = TIMEOUT)
    public static void donjon2NEstChargeQueLeTempsDuGroupe(final GameTestHelper helper)
    {
        final Trial trial = Trial.start(helper, "donjon_2", STRAY_2);
        final List<ServerPlayer> next = new ArrayList<>();
        helper.startSequence()
          .thenWaitUntil(trial::waitLoaded)
          .thenExecute(() -> {
              trial.firstGroup();
              trial.keep(false);
              next.add(trial.inPortal());
              trial.use(next.getFirst());
              trial.check(!trial.inside(next.getFirst()), "entré sans attendre la remise à zéro");
          })
          .thenWaitUntil(() -> trial.check(trial.inside(next.getFirst()), "le groupe suivant n'arrive pas"))
          .thenExecute(() -> {
              trial.check(trial.rules(), "les règles du donjon attendent la zone une deuxième fois");
              next.getFirst().hasChangedDimension();
              trial.use(next.getFirst());
              trial.check(!trial.inside(next.getFirst()), "le groupe suivant ne ressort pas");
          })
          .thenWaitUntil(() -> {
              trial.rules();
              trial.waitUnloaded();
          })
          .thenSucceed();
    }

    @GameTest(template = "empty", batch = DEAD, timeoutTicks = TIMEOUT)
    public static void donjon1ResteAuGroupeMortEnsemble(final GameTestHelper helper)
    {
        deadGroup(helper, "donjon_1", STRAY_1);
    }

    @GameTest(template = "empty", batch = DEAD, timeoutTicks = TIMEOUT)
    public static void donjon2ResteAuGroupeMortEnsemble(final GameTestHelper helper)
    {
        deadGroup(helper, "donjon_2", STRAY_2);
    }

    /**
     * Luca's rules take a fight for won as soon as they see no monster of it: whoever dies in it, walks away or comes back must
     * find it as they left it.
     *
     * @param monsters one for each fight, by tag;
     * @param left     the scores of the fights when the only player goes, {@code expected} those they must find;
     * @param leave    how they go, {@code back} how they return once the zone had time to unload.
     */
    private static void fightsLeft(final GameTestHelper helper, final String id, final String objective, final Map<String, BlockPos> monsters,
      final Map<String, Integer> left, final Map<String, Integer> expected, final BiConsumer<Trial, ServerPlayer> leave,
      final BiFunction<Trial, ServerPlayer, ServerPlayer> back)
    {
        final Trial trial = Trial.start(helper, id, BlockPos.ZERO);
        final List<ServerPlayer> alone = new ArrayList<>();
        final AtomicLong gone = new AtomicLong();
        helper.startSequence()
          .thenWaitUntil(trial::waitLoaded)
          .thenExecute(() -> {
              final ServerPlayer player = trial.inPortal();
              trial.use(player);
              trial.check(trial.inside(player), "le joueur n'entre pas tout de suite");
              player.hasChangedDimension();
              alone.add(player);
              monsters.forEach(trial::monster);
              left.forEach((holder, value) -> trial.score(objective, holder, value));
              TIDY.add(() -> left.keySet().forEach(holder -> trial.score(objective, holder, 0)));
              leave.accept(trial, player);
              trial.keep(false);
              gone.set(Util.getMillis());
          })
          .thenWaitUntil(() -> {
              trial.rules();
              // Somebody still in it, even dead, may hold it loaded: ten seconds then, far more than it takes to unload
              if (!trial.occupied() || Util.getMillis() - gone.get() < 10_000)
              {
                  trial.waitUnloaded();
              }
          })
          .thenExecute(() -> {
              alone.set(0, back.apply(trial, alone.getFirst()));
              trial.check(trial.inside(alone.getFirst()), "le joueur n'est pas revenu dans le donjon");
          })
          .thenWaitUntil(() -> trial.check(trial.rules(), "les règles du donjon ne repartent pas"))
          .thenExecute(() -> {
              final List<String> wrong = new ArrayList<>();
              expected.forEach((holder, value) -> {
                  if (trial.score(objective, holder) != value)
                  {
                      wrong.add(holder + " vaut " + trial.score(objective, holder) + " au lieu de " + value);
                  }
              });
              trial.check(wrong.isEmpty(), "au retour du joueur, " + String.join(", ", wrong));
              trial.check(trial.rules(), "les règles s'arrêtent alors que le joueur est là");
          })
          .thenSucceed();
    }

    /** In the small room and against the prowler, the fights go on: there, the rules look by themselves whether the zone is loaded. The green room is already built: its first visit keeps a part of the zone loaded. */
    @GameTest(template = "empty", batch = FIGHTS, timeoutTicks = TIMEOUT)
    public static void donjon1MourirNeGagneAucunCombat(final GameTestHelper helper)
    {
        fightsLeft(helper, "donjon_1", "suspendu", Map.of("suspendu_ss1a", new BlockPos(7, 2, -3), "suspendu_ss1m", new BlockPos(-30, -26, -30)),
          Map.of("#s2", 1, "#s4", 1, "#verte2", 2), Map.of("#s2", 1, "#s4", 1),
          (trial, player) -> DonjonPortailTests.die(helper, player), (trial, player) -> DonjonPortailTests.respawn(player));
    }

    /** At the pool, the ambush goes on. At the control room, the last wave with all its monsters out: nobody is there any more, the waves start again. */
    @GameTest(template = "empty", batch = FIGHTS, timeoutTicks = TIMEOUT)
    public static void donjon2MourirNeGagneAucunCombat(final GameTestHelper helper)
    {
        fightsLeft(helper, "donjon_2", "station", Map.of("station_emb", new BlockPos(-5, 20, -60), "station_vg", new BlockPos(45, 23, -192)),
          Map.of("#emb", 1, "#vg", 3, "#vgn", 16), Map.of("#emb", 1, "#vg", 0),
          (trial, player) -> DonjonPortailTests.die(helper, player), (trial, player) -> DonjonPortailTests.respawn(player));
    }

    /** At the entrance, too far to load the pool: walked away, or back there before the game counts their death. The ambush goes on. */
    @GameTest(template = "empty", batch = FAR, timeoutTicks = TIMEOUT)
    public static void donjon2SEloignerNeGagneAucunCombat(final GameTestHelper helper)
    {
        fightsLeft(helper, "donjon_2", "station", Map.of("station_emb", new BlockPos(7, 20, -66)), Map.of("#emb", 1), Map.of("#emb", 1),
          (trial, player) -> {}, (trial, player) -> player);
    }

    /** Disconnected in the middle of the boss fight, and back in its basin. */
    @GameTest(template = "empty", batch = BOSS, timeoutTicks = TIMEOUT)
    public static void donjon2RevenirSeulNeGagnePasContreLeBoss(final GameTestHelper helper)
    {
        final BlockPos basin = new BlockPos(0, -55, -143);
        fightsLeft(helper, "donjon_2", "station", Map.of("station_boss", basin), Map.of("#boss", 1), Map.of("#boss", 1),
          (trial, player) -> ArenaSessionTests.leave(player),
          (trial, player) -> {
              final ServerPlayer back = trial.inPortal();
              // No basin in the test's world, only stone
              back.setInvulnerable(true);
              back.teleportTo(trial.dungeon(), basin.getX() + 0.5, basin.getY(), basin.getZ() + 6.5, 0f, 0f);
              return back;
          });
    }

    @AfterBatch(batch = UNLOADED)
    public static void tidyUnloaded(final ServerLevel level)
    {
        tidy();
    }

    @AfterBatch(batch = KEPT_LOADED)
    public static void tidyKeptLoaded(final ServerLevel level)
    {
        tidy();
    }

    @AfterBatch(batch = DEAD)
    public static void tidyDead(final ServerLevel level)
    {
        tidy();
    }

    @AfterBatch(batch = FIGHTS)
    public static void tidyFights(final ServerLevel level)
    {
        tidy();
    }

    @AfterBatch(batch = BOSS)
    public static void tidyBoss(final ServerLevel level)
    {
        tidy();
    }

    @AfterBatch(batch = FAR)
    public static void tidyFar(final ServerLevel level)
    {
        tidy();
    }

    @AfterBatch(batch = INTERRUPTED)
    public static void tidyInterrupted(final ServerLevel level)
    {
        tidy();
    }

    private static void tidy()
    {
        TIDY.forEach(Runnable::run);
        TIDY.clear();
    }

    private static void onArrival(final ServerPlayer player, final ServerLevel dungeon, final Runnable then)
    {
        final Consumer<PlayerEvent.PlayerChangedDimensionEvent> listener = event -> {
            if (event.getEntity() == player && event.getTo() == dungeon.dimension())
            {
                then.run();
            }
        };
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, listener);
        TIDY.add(() -> NeoForge.EVENT_BUS.unregister(listener));
    }
}
