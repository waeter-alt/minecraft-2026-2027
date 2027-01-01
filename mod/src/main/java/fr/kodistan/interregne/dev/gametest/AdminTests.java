package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Admin;
import fr.kodistan.interregne.admin.AdminAction;
import fr.kodistan.interregne.admin.AdminActions;
import fr.kodistan.interregne.admin.AdminData;
import fr.kodistan.interregne.admin.AdminJournal;
import fr.kodistan.interregne.admin.AdminSnapshots;
import fr.kodistan.interregne.admin.AdminTime;
import fr.kodistan.interregne.admin.Pause;
import fr.kodistan.interregne.admin.net.AdminActionPayload;
import fr.kodistan.interregne.admin.net.AdminChantiersPayload;
import fr.kodistan.interregne.admin.net.AdminJournalPayload;
import fr.kodistan.interregne.admin.net.AdminRequestPayload;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaIncognito;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.entity.ArenaMannequin;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import fr.kodistan.interregne.cite.eglise.PortalQueues;
import fr.kodistan.interregne.cite.eglise.PortalService;
import fr.kodistan.interregne.cite.jeux.ArcheryGame;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.colony.WallSite;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Politics;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import fr.kodistan.interregne.walls.WallBlocks;
import fr.kodistan.interregne.war.AssaultRespawn;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * /admin on the server (mod/docs/admin.md): every action refused to a player who is not an operator with nothing
 * changed, every action going through for an operator with its effect, and the risky ones on their own (a site finished
 * once, a war ended in the middle of an assault, the pause holding the deadlines, the test player). Each test has its
 * own batch: the pause, the arena and the wars are global.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class AdminTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();

    private AdminTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up

    private static ServerPlayer player(final GameTestHelper helper, final String name, final BlockPos rel)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), name + NEXT.incrementAndGet()));
        final BlockPos at = helper.absolutePos(rel);
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    private static ServerPlayer op(final GameTestHelper helper, final BlockPos rel)
    {
        final ServerPlayer op = player(helper, "admin_op", rel);
        // PlayerList.op gives the server's operator level, which is 0 on the GameTest server
        op.server.getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(op.getGameProfile(), 4, false));
        op.server.getPlayerList().sendPlayerPermissionLevel(op);
        Admin.resetRate(op.getUUID());
        if (!Admin.isAdmin(op))
        {
            throw new GameTestAssertException("le joueur n'est pas devenu opérateur");
        }
        return op;
    }

    private static void quit(final ServerPlayer player)
    {
        player.server.getPlayerList().deop(player.getGameProfile());
        AdminData.get(player.server).removeTesteur(player.getUUID());
        ArenaSessionTests.leave(player);
    }

    /** A real town (town hall only), owned by {@code owner}, its hut at {@code rel} of the test. */
    static IColony town(final GameTestHelper helper, final ServerPlayer owner, final String name, final BlockPos rel)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos hall = helper.absolutePos(rel);
        level.setBlock(hall.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        final BlockState state = ModBlocks.blockHutTownHall.defaultBlockState();
        level.setBlock(hall, state, Block.UPDATE_ALL);
        ModBlocks.blockHutTownHall.setPlacedBy(level, hall, state, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(hall) instanceof AbstractTileEntityColonyBuilding hut))
        {
            throw new GameTestAssertException("pas d'entité de hutte d'hôtel de ville");
        }
        hut.setStructurePack(StructurePacks.getStructurePack("Minecolonies Original"));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        final IColony colony = IColonyManager.getInstance().createColony(level, hall, owner, name, "Minecolonies Original");
        if (colony == null)
        {
            throw new GameTestAssertException("la ville " + name + " n'a pas pu être fondée");
        }
        colony.getBuildingManager().addNewBuilding(hut, level);
        IMinecoloniesAPI.getInstance().getEventBus().post(new ColonyCreatedModEvent(colony));
        return colony;
    }

    private static void drop(final GameTestHelper helper, final IColony... towns)
    {
        for (final IColony town : towns)
        {
            if (town != null)
            {
                Wars.get(helper.getLevel().getServer()).removeColony(town.getID());
                IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, helper.getLevel());
            }
        }
    }

    private static AdminActionPayload act(final AdminAction action, final String cible, final String arg, final long n)
    {
        return AdminActionPayload.of(action, cible, arg, n);
    }

    private static AdminActions.Result run(final ServerPlayer op, final AdminActionPayload payload)
    {
        Admin.resetRate(op.getUUID());
        return AdminActions.handle(op, payload);
    }

    private static void floor(final GameTestHelper helper, final BlockPos from, final BlockPos to)
    {
        for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(from), helper.absolutePos(to)))
        {
            helper.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static boolean near(final ServerPlayer player, final double x, final double z, final double within)
    {
        final double dx = player.getX() - x;
        final double dz = player.getZ() - z;
        return dx * dx + dz * dz <= within * within;
    }

    private static Map<String, PortalConfig.Entry> dungeons(@Nullable final PortalConfig.Destination one, @Nullable final PortalConfig.Destination two)
    {
        return Map.of("donjon_1", new PortalConfig.Entry("Donjon 1", one), "donjon_2", new PortalConfig.Entry("Donjon 2", two));
    }

    private static PortalDefs.Def def(final String id)
    {
        return PortalDefs.all().stream().filter(d -> d.id().equals(id)).findFirst().orElseThrow();
    }

    /** What a refused action must leave as it was. */
    private record Snap(long influence, long treasury, List<Wars.War> wars, Map<Integer, Long> shields, Set<UUID> intendants, boolean paused,
                        ArenaRotation.Forcing forcing, GameType mode, BlockPos pos, ResourceKey<Level> dim, int entities, int journal,
                        boolean testeur, @Nullable AdminData.Arrivee arrivee, long dayTime, boolean tithe, long titheDue, int queue, int sites,
                        boolean horsTuto, Set<String> payes)
    {
        static Snap of(final ServerPlayer player, final IColony town)
        {
            final MinecraftServer server = player.server;
            final TutorialData.Colony tuto = TutorialData.get(server).colonyIfPresent(RegionalTreasury.keyOf(town));
            return new Snap(Influence.get(server, town.getID()), RegionalTreasury.get(server).balance(town), Wars.get(server).all(),
              Wars.get(server).shields(), Set.copyOf(Empire.get(server).intendants()), Pause.active(), ArenaState.get(server).forcing(),
              player.gameMode.getGameModeForPlayer(), player.blockPosition(), player.level().dimension(),
              player.serverLevel().getEntities((net.minecraft.world.entity.Entity) null, player.getBoundingBox().inflate(32), e -> true).size(),
              AdminJournal.get(server).size(), AdminData.get(server).isTesteur(player.getUUID()), AdminData.get(server).citeArrivee(),
              server.overworld().getDayTime(), Empire.get(server).titheActive(), Empire.get(server).titheDueAt(),
              PortalService.QUEUES.size(PortalQueues.key(def("donjon_1"))), ConstructionManager.sitesOf(town).size(),
              tuto != null && tuto.horsTuto(), tuto == null ? Set.of() : Set.copyOf(tuto.payes()));
        }
    }

    /** A valid payload for each action, the same for the refusal test and nothing more. */
    private static AdminActionPayload validFor(final AdminAction action, final IColony town, final IColony other, final UUID someone)
    {
        final String id = Integer.toString(town.getID());
        return switch (action)
        {
            case TP_ARENE, ARENE_OUVRIR -> act(action, "portes", "", 0);
            case TP_DONJON, DONJON_VIDER_FILE, DONJON_RAMENER -> act(action, "donjon_1", "", 0);
            case TP_JOUEUR -> act(action, someone.toString(), "", 0);
            case DON_CAISSES -> act(action, id, "bois", 1);
            case ARENE_EVENEMENT -> act(action, "frenesie", "ACTIVE", 0);
            case GUERRE_FIN, GUERRE_DECLARER, GUERRE_OUVRIR, ASSAUT_LANCER, ASSAUT_FINIR, ALLIANCE_POSER, ALLIANCE_ROMPRE ->
              act(action, id, Integer.toString(other.getID()), 0);
            case JOUEUR_FAIRE_VENIR, JOUEUR_KIT, JOUEUR_RETIRER, JOUEUR_ATTENTE -> act(action, someone.toString(), "", 0);
            case JOUEUR_AJOUTER -> act(action, id, someone.toString(), 0);
            case ANNONCE -> act(action, "Titre", "Texte", 0);
            case MODE -> act(action, "", "", 1);
            case MANNEQUIN -> act(action, "", "", 1);
            default -> act(action, action.needsTown() ? id : "", "", Math.max(action.min(), Math.min(action.max(), 60)));
        };
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Refusals

    @GameTest(template = "empty", batch = "admin_refus", timeoutTicks = 200)
    public static void everyActionIsRefusedToAPlayerWhoIsNotAnOperator(final GameTestHelper helper)
    {
        final ServerPlayer owner = player(helper, "admin_maire", new BlockPos(1, 2, 1));
        final ServerPlayer passant = player(helper, "admin_passant", new BlockPos(3, 2, 1));
        IColony town = null;
        IColony other = null;
        try
        {
            town = town(helper, owner, "Refus A", new BlockPos(2, 1, 6));
            other = town(helper, passant, "Refus B", new BlockPos(30, 1, 6));
            Wars.get(helper.getLevel().getServer()).declare(town.getID(), other.getID(), helper.getLevel().getGameTime());
            helper.assertFalse(passant.hasPermissions(2), "le joueur de test ne doit pas être opérateur");
            int refused = 0;
            for (final AdminAction action : AdminAction.values())
            {
                final AdminActionPayload payload = validFor(action, town, other, owner.getUUID());
                final Snap before = Snap.of(passant, town);
                final AdminActions.Result result = AdminActions.handle(passant, payload);
                AdminActions.onPayload(passant, payload);
                final Snap after = Snap.of(passant, town);
                helper.assertFalse(result.ok(), action + " acceptée pour un non-opérateur");
                helper.assertTrue(Admin.REFUS.equals(result.message()), action + " : mauvais refus « " + result.message() + " »");
                helper.assertTrue(before.equals(after), action + " a changé quelque chose :\n" + before + "\n" + after);
                refused++;
            }
            helper.assertTrue(refused == AdminAction.values().length, "toutes les actions n'ont pas été essayées");
            for (byte page = 0; page <= AdminRequestPayload.SERVEUR; page++)
            {
                helper.assertTrue(AdminSnapshots.build(passant, new AdminRequestPayload(page, Integer.toString(town.getID()), 0, (byte) 0)) == null,
                  "la page " + page + " est lue par un non-opérateur");
            }
            helper.succeed();
        }
        finally
        {
            drop(helper, town, other);
            quit(owner);
            quit(passant);
        }
    }

    @GameTest(template = "empty", batch = "admin_refus", timeoutTicks = 200)
    public static void theAdminCommandIsRefusedToAPlayerWhoIsNotAnOperator(final GameTestHelper helper)
    {
        final ServerPlayer passant = player(helper, "admin_commande", new BlockPos(1, 2, 1));
        try
        {
            final var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
            final var admin = dispatcher.getRoot().getChild("admin");
            helper.assertTrue(admin != null, "/admin n'est pas enregistrée");
            helper.assertFalse(admin.canUse(passant.createCommandSourceStack()), "/admin ouverte à un non-opérateur");
            try
            {
                dispatcher.execute("admin", passant.createCommandSourceStack());
                helper.fail("/admin exécutée par un non-opérateur");
            }
            catch (final com.mojang.brigadier.exceptions.CommandSyntaxException refusee)
            {
                helper.succeed();
            }
        }
        finally
        {
            quit(passant);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Every action for an operator

    @GameTest(template = "empty", batch = "admin_ops", timeoutTicks = 200)
    public static void everyActionGoesThroughForAnOperator(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        floor(helper, new BlockPos(0, 1, 0), new BlockPos(6, 1, 8));
        final ServerPlayer op = op(helper, new BlockPos(1, 2, 1));
        final ServerPlayer other = player(helper, "admin_autre", new BlockPos(5, 2, 1));
        final Set<AdminAction> done = EnumSet.noneOf(AdminAction.class);
        IColony town = null;
        IColony enemy = null;
        try
        {
            town = town(helper, op, "Ops A", new BlockPos(2, 2, 12));
            enemy = town(helper, other, "Ops B", new BlockPos(40, 2, 12));
            final String id = Integer.toString(town.getID());
            final String enemyId = Integer.toString(enemy.getID());
            Politics.setIntendant(op, true);

            // Mode
            expect(helper, run(op, act(AdminAction.MODE, "", "", 1)), AdminAction.MODE, done);
            helper.assertTrue(op.isCreative(), "pas passé en créatif");
            expect(helper, run(op, act(AdminAction.MODE, "", "", 0)), AdminAction.MODE, done);
            helper.assertTrue(op.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "pas revenu en survie");

            // Arrival of the city, then the teleports
            final BlockPos arrival = op.blockPosition();
            expect(helper, run(op, act(AdminAction.ARRIVEE_CITE, "", "", 0)), AdminAction.ARRIVEE_CITE, done);
            helper.assertTrue(arrival.equals(AdminData.get(server).citeArrivee().pos()), "arrivée de la cité non enregistrée");
            op.teleportTo(helper.getLevel(), op.getX() + 20, op.getY(), op.getZ(), 0, 0);
            expect(helper, run(op, act(AdminAction.TP_CITE, "", "", 0)), AdminAction.TP_CITE, done);
            helper.assertTrue(near(op, arrival.getX() + 0.5, arrival.getZ() + 0.5, 1), "TP cité ailleurs : " + op.blockPosition());
            expect(helper, run(op, act(AdminAction.TP_VILLE, id, "", 0)), AdminAction.TP_VILLE, done);
            helper.assertTrue(near(op, town.getCenter().getX() + 0.5, town.getCenter().getZ() + 0.5, 1), "TP ville ailleurs : " + op.blockPosition());
            expect(helper, run(op, act(AdminAction.TP_JOUEUR, other.getUUID().toString(), "", 0)), AdminAction.TP_JOUEUR, done);
            helper.assertTrue(near(op, other.getX(), other.getZ(), 1), "TP joueur ailleurs");
            final BlockPos dungeon = helper.absolutePos(new BlockPos(4, 2, 4));
            final ArenaDefinition portes = Arenas.get("portes");
            final ServerLevel arenaLevel = portes == null ? null : ArenaImporter.level(server, portes);
            helper.assertTrue(arenaLevel != null, "dimension de l'arène « portes » absente");
            PortalConfig.put(dungeons(new PortalConfig.Destination(ResourceLocation.parse("minecraft:overworld"), dungeon.getX() + 0.5, dungeon.getY(),
              dungeon.getZ() + 0.5, 0), new PortalConfig.Destination(arenaLevel.dimension().location(), 0.5, 100, 0.5, 0)));
            expect(helper, run(op, act(AdminAction.TP_DONJON, "donjon_1", "", 0)), AdminAction.TP_DONJON, done);
            helper.assertTrue(near(op, dungeon.getX() + 0.5, dungeon.getZ() + 0.5, 1), "TP donjon ailleurs");
            ArenaState.get(server).markPlaced("portes", portes.version(), 1);
            expect(helper, run(op, act(AdminAction.TP_ARENE, "portes", "", 0)), AdminAction.TP_ARENE, done);
            helper.assertTrue(ArenaDimensions.isArena(op.level()) && op.isCreative() && ArenaIncognito.is(op), "TP arène : pas dans l'arène, en créatif et invisible");
            expect(helper, run(op, act(AdminAction.ARENE_SORTIR, "", "", 0)), AdminAction.ARENE_SORTIR, done);
            helper.assertTrue(op.level() == helper.getLevel() && !ArenaIncognito.is(op), "pas sorti de l'arène");
            helper.assertTrue(run(op, act(AdminAction.TP_ARENE, "portes", "", 0)).ok(), "seconde visite refusée");
            expect(helper, run(op, act(AdminAction.TP_CITE, "", "", 0)), AdminAction.TP_CITE, done);
            helper.assertTrue(op.level() == helper.getLevel(), "pas revenu de l'arène");
            run(op, act(AdminAction.MODE, "", "", 0));

            // Dungeons
            PortalService.QUEUES.join(PortalQueues.key(def("donjon_1")), UUID.randomUUID(), helper.getLevel().getGameTime());
            expect(helper, run(op, act(AdminAction.DONJON_VIDER_FILE, "donjon_1", "", 0)), AdminAction.DONJON_VIDER_FILE, done);
            helper.assertTrue(PortalService.QUEUES.size(PortalQueues.key(def("donjon_1"))) == 0, "file non vidée");
            expect(helper, run(op, act(AdminAction.DONJON_RAMENER, "donjon_2", "", 0)), AdminAction.DONJON_RAMENER, done);
            final AdminActions.Result shared = run(op, act(AdminAction.DONJON_RAMENER, "donjon_1", "", 0));
            helper.assertFalse(shared.ok(), "« ramener » doit être refusé pour un donjon sans dimension à lui");

            // Time
            final long day = server.overworld().getDayTime();
            expect(helper, run(op, act(AdminAction.JOUR_SUIVANT, "", "", 0)), AdminAction.JOUR_SUIVANT, done);
            helper.assertTrue(server.overworld().getDayTime() == AdminTime.nextMorning(day), "pas au matin suivant");
            Empire.get(server).endTithe();
            expect(helper, run(op, act(AdminAction.DIME, "", "", 0)), AdminAction.DIME, done);
            helper.assertTrue(Empire.get(server).titheActive(), "dîme non lancée");
            final long influenceBefore = Influence.get(server, town.getID());
            Influence.add(server, town.getID(), 100, "test");
            expect(helper, run(op, act(AdminAction.DIME, "", "", 0)), AdminAction.DIME, done);
            helper.assertTrue(Influence.get(server, town.getID()) == influenceBefore + 100 - Config.TITHE_PENALTY.get(),
              "dîme réglée sans pénalité pour la ville en défaut");
            helper.assertTrue(Empire.get(server).titheActive() && Empire.get(server).titheDueAt() > System.currentTimeMillis(), "dîme suivante non lancée");
            Empire.get(server).endTithe();

            // A site, finished
            final AtomicInteger built = new AtomicInteger();
            final BlockPos wall = helper.absolutePos(new BlockPos(5, 2, 7));
            WallSite.launch(helper.getLevel(), List.of(new WallBlocks.Step(wall, Blocks.STONE_BRICKS.defaultBlockState(), 0),
              new WallBlocks.Step(wall.above(), Blocks.STONE_BRICKS.defaultBlockState(), 1)), 60, 1, null, town.getCenter(), null, built::incrementAndGet);
            final AdminChantiersPayload sites = AdminSnapshots.chantiers(town);
            helper.assertTrue(sites.chantiers().size() == 1 && sites.chantiers().getFirst().genre() == AdminChantiersPayload.MURAILLE,
              "la muraille n'est pas listée : " + sites);
            expect(helper, run(op, act(AdminAction.FINIR_CHANTIER, id, "", sites.chantiers().getFirst().pos())), AdminAction.FINIR_CHANTIER, done);
            helper.assertTrue(built.get() == 1 && helper.getLevel().getBlockState(wall.above()).is(Blocks.STONE_BRICKS), "muraille pas finie");
            helper.assertTrue(ConstructionManager.sitesOf(town).isEmpty(), "le chantier fini est resté dans la liste");

            // Gifts
            final RegionalTreasury treasury = RegionalTreasury.get(server);
            final long gold = treasury.balance(town);
            expect(helper, run(op, act(AdminAction.DON_COURONNES, id, "", 5)), AdminAction.DON_COURONNES, done);
            helper.assertTrue(treasury.balance(town) == gold + 5, "5 couronnes non versées");
            run(op, act(AdminAction.DON_COURONNES, id, "", 1_000_000));
            helper.assertTrue(treasury.balance(town) == Math.min(treasury.capacity(town), gold + 5 + 1_000_000), "trésor au-delà de sa capacité : "
                                                                                                                + treasury.balance(town) + " / " + treasury.capacity(town));
            helper.assertFalse(run(op, act(AdminAction.DON_COURONNES, id, "", 0)).ok(), "un don de 0 doit être refusé");
            final long influence = Influence.get(server, town.getID());
            expect(helper, run(op, act(AdminAction.DON_INFLUENCE, id, "", 7)), AdminAction.DON_INFLUENCE, done);
            helper.assertTrue(Influence.get(server, town.getID()) == influence + 7, "Influence non donnée");
            helper.assertFalse(run(op, act(AdminAction.DON_INFLUENCE, id, "", 10_001)).ok(), "Influence au-delà de la borne acceptée");
            final AdminActions.Result crates = run(op, act(AdminAction.DON_CAISSES, id, "bois", 3));
            helper.assertTrue(!crates.ok() && crates.message().contains("entrepôt"), "caisses sans entrepôt : " + crates.message());
            done.add(AdminAction.DON_CAISSES);
            helper.assertFalse(run(op, act(AdminAction.DON_CAISSES, id, "marbre", 3)).ok(), "caisse inconnue acceptée");

            // Player places
            final fr.kodistan.interregne.politics.membres.MembresData membres = fr.kodistan.interregne.politics.membres.MembresData.get(server);
            final int places = membres.places(town.getID());
            expect(helper, run(op, act(AdminAction.PLACES, id, "", 1)), AdminAction.PLACES, done);
            helper.assertTrue(membres.places(town.getID()) == places + 1, "place de joueur non ajoutée");
            expect(helper, run(op, act(AdminAction.PLACES, id, "", -1)), AdminAction.PLACES, done);
            helper.assertTrue(membres.places(town.getID()) == places, "place de joueur non retirée");

            // Tutorial
            final TutorialData data = TutorialData.get(server);
            final TutorialData.Colony entry = Tutorial.entry(server, town);
            data.act(entry, "recolte");
            data.pay(entry, "objectif_paye");
            expect(helper, run(op, act(AdminAction.TUTO_REJOUER, id, "", 0)), AdminAction.TUTO_REJOUER, done);
            final TutorialData.Colony replayed = Tutorial.entry(server, town);
            helper.assertTrue(replayed.actions().isEmpty() && replayed.payes().contains("objectif_paye") && !replayed.fini(),
              "rejouer : actions " + replayed.actions() + ", payés " + replayed.payes());
            expect(helper, run(op, act(AdminAction.TUTO_PASSER, id, "", 0)), AdminAction.TUTO_PASSER, done);
            helper.assertTrue(Tutorial.entry(server, town).horsTuto() && Tutorial.entry(server, town).fini(), "tuto pas passé");

            // Dummy, in front of the admin
            op.teleportTo(helper.getLevel(), helper.absolutePos(new BlockPos(3, 2, 1)).getX() + 0.5, helper.absolutePos(new BlockPos(3, 2, 1)).getY(),
              helper.absolutePos(new BlockPos(3, 2, 1)).getZ() + 0.5, 0, 0);
            final AABB around = op.getBoundingBox().inflate(6);
            final int dummies = helper.getLevel().getEntitiesOfClass(ArenaMannequin.class, around).size();
            expect(helper, run(op, act(AdminAction.MANNEQUIN, "", "", 0)), AdminAction.MANNEQUIN, done);
            final List<ArenaMannequin> spawned = helper.getLevel().getEntitiesOfClass(ArenaMannequin.class, around);
            helper.assertTrue(spawned.size() == dummies + 1, "pas de mannequin devant l'admin");
            spawned.forEach(ArenaMannequin::discard);

            // Arena
            expect(helper, run(op, act(AdminAction.ARENE_OUVRIR, "portes", "", 0)), AdminAction.ARENE_OUVRIR, done);
            helper.assertTrue("portes".equals(ArenaRuntime.open()), "les Portes ne sont pas ouvertes");
            final List<String> events = ArenaEvents.eventIds();
            helper.assertFalse(events.isEmpty(), "aucun événement dans l'arène ouverte");
            expect(helper, run(op, act(AdminAction.ARENE_EVENEMENT, events.getFirst(), "ACTIVE", 0)), AdminAction.ARENE_EVENEMENT, done);
            helper.assertTrue(ArenaEvents.active(events.getFirst()), "événement pas actif");
            helper.assertFalse(run(op, act(AdminAction.ARENE_EVENEMENT, "inexistant", "ACTIVE", 0)).ok(), "événement inconnu accepté");
            expect(helper, run(op, act(AdminAction.ARENE_FERMER, "", "", 0)), AdminAction.ARENE_FERMER, done);
            helper.assertTrue(ArenaRuntime.open() == null && ArenaState.get(server).forcing().mode() == ArenaRotation.Mode.CLOSED, "arène pas fermée");
            expect(helper, run(op, act(AdminAction.ARENE_AUTO, "", "", 0)), AdminAction.ARENE_AUTO, done);
            helper.assertTrue(ArenaState.get(server).forcing().mode() == ArenaRotation.Mode.AUTO, "pas revenu au calendrier");

            // Wars and shields
            final Wars wars = Wars.get(server);
            final long now = server.overworld().getGameTime();
            GuerreEssai.ouvrir(server, town, enemy);
            final long townInfluence = Influence.get(server, town.getID());
            final long enemyInfluence = Influence.get(server, enemy.getID());
            expect(helper, run(op, act(AdminAction.GUERRE_FIN, id, enemyId, 0)), AdminAction.GUERRE_FIN, done);
            helper.assertFalse(wars.between(town.getID(), enemy.getID()), "guerre pas finie");
            helper.assertTrue(Influence.get(server, town.getID()) == townInfluence && Influence.get(server, enemy.getID()) == enemyInfluence,
              "Influence versée sans vainqueur");
            helper.assertTrue(wars.shieldLeft(enemy.getID(), now) == 0, "bouclier posé sans vainqueur");
            GuerreEssai.ouvrir(server, town, enemy);
            expect(helper, run(op, act(AdminAction.GUERRE_FIN, id, enemyId, 1)), AdminAction.GUERRE_FIN, done);
            helper.assertTrue(Influence.get(server, town.getID()) == townInfluence + Config.WAR_VICTORY_INFLUENCE.get(), "le vainqueur n'a pas son Influence");
            helper.assertTrue(wars.shieldLeft(enemy.getID(), now) > 0, "le perdant n'a pas son bouclier");
            helper.assertFalse(run(op, act(AdminAction.GUERRE_FIN, id, enemyId, 0)).ok(), "fin d'une guerre inexistante acceptée");
            wars.unshield(enemy.getID());
            final int journal = AdminJournal.get(server).size();
            expect(helper, run(op, act(AdminAction.BOUCLIER_POSER, enemyId, "", 600)), AdminAction.BOUCLIER_POSER, done);
            helper.assertTrue(wars.shieldLeft(enemy.getID(), server.overworld().getGameTime()) == 600 * 20L, "bouclier de 10 min absent");
            helper.assertTrue(AdminJournal.get(server).size() > journal, "bouclier non écrit au journal");
            expect(helper, run(op, act(AdminAction.BOUCLIER_RETIRER, enemyId, "", 0)), AdminAction.BOUCLIER_RETIRER, done);
            helper.assertTrue(wars.shieldLeft(enemy.getID(), server.overworld().getGameTime()) == 0, "bouclier pas retiré");
            helper.assertFalse(run(op, act(AdminAction.BOUCLIER_RETIRER, enemyId, "", 0)).ok(), "retrait d'un bouclier absent accepté");

            v1Tools(helper, op, town, enemy, done);

            // Server
            expect(helper, run(op, act(AdminAction.ANNONCE, "Fête ce soir", "Sur la place", 0)), AdminAction.ANNONCE, done);
            helper.assertFalse(run(op, act(AdminAction.ANNONCE, "§a\n", "x", 0)).ok(), "annonce sans titre acceptée");
            expect(helper, run(op, act(AdminAction.PAUSE, "", "", 0)), AdminAction.PAUSE, done);
            helper.assertTrue(Pause.active(), "pas en pause");
            helper.assertFalse(run(op, act(AdminAction.PAUSE, "", "", 0)).ok(), "deux pauses de suite acceptées");
            helper.assertFalse(run(op, act(AdminAction.JOUR_SUIVANT, "", "", 0)).ok(), "jour suivant accepté en pause");
            expect(helper, run(op, act(AdminAction.REPRISE, "", "", 0)), AdminAction.REPRISE, done);
            helper.assertFalse(Pause.active(), "toujours en pause");
            helper.assertFalse(run(op, act(AdminAction.REPRISE, "", "", 0)).ok(), "deux reprises de suite acceptées");
            expect(helper, run(op, act(AdminAction.JOUEUR_TEST, "", "", 0)), AdminAction.JOUEUR_TEST, done);
            helper.assertTrue(!Empire.get(server).isIntendant(op.getUUID()) && AdminData.get(server).mayFoundAgain(op.getUUID()),
              "joueur de test : encore Intendant ou sans passage");
            expect(helper, run(op, act(AdminAction.REDEVENIR_INTENDANT, "", "", 0)), AdminAction.REDEVENIR_INTENDANT, done);
            helper.assertTrue(Empire.get(server).isIntendant(op.getUUID()) && !AdminData.get(server).isTesteur(op.getUUID()), "pas redevenu Intendant");

            // The stands and « Public assis », then the tablet put away
            final BlockPos stair = helper.absolutePos(new BlockPos(3, 2, 3));
            helper.getLevel().setBlock(stair, Blocks.OAK_STAIRS.defaultBlockState(), Block.UPDATE_ALL);
            op.teleportTo(helper.getLevel(), stair.getX() - 0.5, stair.getY(), stair.getZ() - 0.5, 0, 0);
            expect(helper, run(op, act(AdminAction.ESTRADE_COIN, "", "", 0)), AdminAction.ESTRADE_COIN, done);
            op.teleportTo(helper.getLevel(), stair.getX() + 1.5, stair.getY(), stair.getZ() + 1.5, 0, 0);
            expect(helper, run(op, act(AdminAction.ESTRADE_COIN, "", "", 1)), AdminAction.ESTRADE_COIN, done);
            helper.assertTrue(fr.kodistan.interregne.admin.tablette.Estrade.get(server).seatCount() == 1, "l'escalier n'est pas compté comme siège");
            expect(helper, run(op, act(AdminAction.PUBLIC_ASSIS, "", "", 0)), AdminAction.PUBLIC_ASSIS, done);
            helper.assertFalse(fr.kodistan.interregne.admin.tablette.PublicAssis.isSeated(op), "l'opérateur a été assis avec le public");
            expect(helper, run(op, act(AdminAction.PUBLIC_LIBERER, "", "", 0)), AdminAction.PUBLIC_LIBERER, done);
            helper.assertFalse(fr.kodistan.interregne.admin.tablette.PublicAssis.active(), "public toujours assis");
            fr.kodistan.interregne.admin.tablette.Tablette.give(op);
            expect(helper, run(op, act(AdminAction.RANGER_TABLETTE, "", "", 0)), AdminAction.RANGER_TABLETTE, done);
            helper.assertFalse(fr.kodistan.interregne.admin.tablette.Tablette.carries(op), "tablette pas rangée");

            final Set<AdminAction> missing = EnumSet.allOf(AdminAction.class);
            missing.removeAll(done);
            // Seen running for real in anAssaultFromTheTabletStartsAndEnds
            missing.removeAll(EnumSet.of(AdminAction.ASSAUT_LANCER, AdminAction.ASSAUT_FINIR));
            helper.assertTrue(missing.isEmpty(), "actions jamais essayées pour l'opérateur : " + missing);
            helper.succeed();
        }
        finally
        {
            fr.kodistan.interregne.admin.tablette.PublicAssis.release(server);
            PortalConfig.put(Map.of());
            PortalService.QUEUES.clear();
            if (Pause.active())
            {
                Pause.resume(server, "test");
            }
            ArenaState.get(server).setForcing(ArenaRotation.Forcing.AUTO);
            ArenaRuntime.apply(server);
            Politics.setIntendant(op, false);
            drop(helper, town, enemy);
            quit(op);
            quit(other);
        }
    }

    /**
     * The tablet's tools for the V1 test game: an attack with the garrison then its arrival, alliance signed and
     * broken, Influence taken back, the town hall's level, the server's speed, and the actions on one player.
     */
    private static void v1Tools(final GameTestHelper helper, final ServerPlayer op, final IColony town, final IColony enemy, final Set<AdminAction> done)
    {
        final MinecraftServer server = op.server;
        final String id = Integer.toString(town.getID());
        final String enemyId = Integer.toString(enemy.getID());
        final Wars wars = Wars.get(server);
        wars.unshield(town.getID());
        wars.unshield(enemy.getID());

        // War: with the whole garrison, then its troops brought there
        helper.assertFalse(run(op, act(AdminAction.GUERRE_DECLARER, id, enemyId, 0)).ok(), "attaque acceptée sans un soldat");
        helper.assertFalse(wars.between(town.getID(), enemy.getID()), "guerre ouverte malgré le refus");
        GuerreEssai.garnison(helper.getLevel(), town, 2, 1);
        wars.shield(enemy.getID(), server.overworld().getGameTime() + 1000);
        final long avant = Influence.get(server, town.getID());
        expect(helper, run(op, act(AdminAction.GUERRE_DECLARER, id, enemyId, 0)), AdminAction.GUERRE_DECLARER, done);
        final Wars.War war = wars.war(town.getID(), enemy.getID());
        helper.assertTrue(war != null && war.etat() == Wars.Etat.MARCHE && war.influence() == 0 && Influence.get(server, town.getID()) == avant, "attaque de l'Intendance : " + war);
        helper.assertTrue(WarMarches.effectif(town.getID(), enemy.getID()) == 3, WarMarches.effectif(town.getID(), enemy.getID()) + " soldats en marche, toute la garnison attendue");
        helper.assertFalse(run(op, act(AdminAction.GUERRE_DECLARER, id, enemyId, 0)).ok(), "seconde guerre entre les mêmes villes acceptée");
        expect(helper, run(op, act(AdminAction.GUERRE_OUVRIR, id, enemyId, 0)), AdminAction.GUERRE_OUVRIR, done);
        helper.assertTrue(wars.war(town.getID(), enemy.getID()).arrivee() <= server.overworld().getGameTime(), "les troupes n'arrivent pas tout de suite");
        helper.assertFalse(run(op, act(AdminAction.ALLIANCE_POSER, id, enemyId, 0)).ok(), "alliance acceptée en pleine guerre");
        Diplomacy.forceEnd(server, town, enemy, Diplomacy.Issue.SANS_VAINQUEUR);
        helper.assertTrue(!WarMarches.marching(town.getID(), enemy.getID()) && fr.kodistan.interregne.garrison.Garrison.count(town, fr.kodistan.interregne.garrison.Garrison.LEGIONNAIRE) == 2,
          "guerre annulée, la garnison n'est pas rentrée");
        helper.assertTrue(Influence.get(server, town.getID()) == avant, "une attaque gratuite annulée rend de l'Influence");
        helper.assertFalse(run(op, act(AdminAction.GUERRE_OUVRIR, id, enemyId, 0)).ok(), "arrivée acceptée sans guerre");
        wars.unshield(enemy.getID());

        // Alliance: signed with its Influence, then broken
        final fr.kodistan.interregne.politics.Alliances alliances = fr.kodistan.interregne.politics.Alliances.get(server);
        final long influence = Influence.get(server, town.getID());
        expect(helper, run(op, act(AdminAction.ALLIANCE_POSER, id, enemyId, 0)), AdminAction.ALLIANCE_POSER, done);
        helper.assertTrue(alliances.areAllied(town.getID(), enemy.getID()), "alliance non posée");
        helper.assertTrue(Influence.get(server, town.getID()) == influence + Config.INFLUENCE_ALLIANCE_SIGNED.get(),
          "Influence de la signature absente : " + influence + " → " + Influence.get(server, town.getID()));
        helper.assertFalse(run(op, act(AdminAction.ALLIANCE_POSER, id, enemyId, 0)).ok(), "alliance posée deux fois");
        expect(helper, run(op, act(AdminAction.ALLIANCE_ROMPRE, id, enemyId, 0)), AdminAction.ALLIANCE_ROMPRE, done);
        helper.assertFalse(alliances.areAllied(town.getID(), enemy.getID()), "alliance non rompue");
        helper.assertFalse(run(op, act(AdminAction.ALLIANCE_ROMPRE, id, enemyId, 0)).ok(), "rupture d'une alliance absente acceptée");

        // Influence taken back, never below zero
        Influence.add(server, town.getID(), 30, "test");
        final long before = Influence.get(server, town.getID());
        expect(helper, run(op, act(AdminAction.RETRAIT_INFLUENCE, id, "", 10)), AdminAction.RETRAIT_INFLUENCE, done);
        helper.assertTrue(Influence.get(server, town.getID()) == before - 10, "Influence non retirée");
        expect(helper, run(op, act(AdminAction.RETRAIT_INFLUENCE, id, "", 10_000)), AdminAction.RETRAIT_INFLUENCE, done);
        helper.assertTrue(Influence.get(server, town.getID()) == 0, "Influence sous zéro ou restante : " + Influence.get(server, town.getID()));
        helper.assertFalse(run(op, act(AdminAction.RETRAIT_INFLUENCE, id, "", 1)).ok(), "retrait accepté à zéro");

        // Town hall's level
        final com.minecolonies.api.colony.buildings.IBuilding hall = town.getBuildingManager().getTownHall();
        expect(helper, run(op, act(AdminAction.NIVEAU_HDV, id, "", 3)), AdminAction.NIVEAU_HDV, done);
        helper.assertTrue(hall.getBuildingLevel() == 3, "hôtel de ville pas au niveau 3 : " + hall.getBuildingLevel());
        expect(helper, run(op, act(AdminAction.NIVEAU_HDV, id, "", 1)), AdminAction.NIVEAU_HDV, done);
        helper.assertTrue(hall.getBuildingLevel() == 1, "hôtel de ville pas redescendu au niveau 1");
        helper.assertFalse(run(op, act(AdminAction.NIVEAU_HDV, id, "", 1)).ok(), "même niveau accepté");
        helper.assertFalse(run(op, act(AdminAction.NIVEAU_HDV, id, "", 6)).ok(), "niveau 6 accepté");

        // Speed
        expect(helper, run(op, act(AdminAction.VITESSE, "", "", 5)), AdminAction.VITESSE, done);
        helper.assertTrue(server.tickRateManager().tickrate() == 100F, "le serveur ne tourne pas ×5 : " + server.tickRateManager().tickrate());
        expect(helper, run(op, act(AdminAction.VITESSE, "", "", 1)), AdminAction.VITESSE, done);
        helper.assertTrue(server.tickRateManager().tickrate() == 20F, "vitesse normale pas revenue");

        // One player: brought over, his kit, into the town and out, his wait lifted
        final ServerPlayer recrue = player(helper, "admin_recrue", new BlockPos(6, 2, 6));
        try
        {
            final String who = recrue.getUUID().toString();
            expect(helper, run(op, act(AdminAction.JOUEUR_FAIRE_VENIR, who, "", 0)), AdminAction.JOUEUR_FAIRE_VENIR, done);
            helper.assertTrue(near(recrue, op.getX(), op.getZ(), 1), "le joueur n'est pas venu");
            helper.assertFalse(run(op, act(AdminAction.JOUEUR_FAIRE_VENIR, op.getUUID().toString(), "", 0)).ok(), "se faire venir soi-même accepté");
            recrue.getInventory().clearContent();
            expect(helper, run(op, act(AdminAction.JOUEUR_KIT, who, "", 0)), AdminAction.JOUEUR_KIT, done);
            helper.assertTrue(recrue.getInventory().countItem(Items.STONE_PICKAXE) == 1 && recrue.getInventory().countItem(Items.BREAD) == 24,
              "équipement de départ absent");
            expect(helper, run(op, act(AdminAction.JOUEUR_AJOUTER, id, who, 0)), AdminAction.JOUEUR_AJOUTER, done);
            helper.assertTrue(Membership.isMember(town, recrue.getUUID()), "le joueur n'a pas rejoint la ville");
            helper.assertFalse(run(op, act(AdminAction.JOUEUR_AJOUTER, enemyId, who, 0)).ok(), "membre de deux villes accepté");
            expect(helper, run(op, act(AdminAction.JOUEUR_RETIRER, who, "", 0)), AdminAction.JOUEUR_RETIRER, done);
            helper.assertFalse(Membership.isMember(town, recrue.getUUID()), "le joueur est resté dans la ville");
            helper.assertTrue(Membership.isMember(town, op.getUUID()), "le propriétaire a quitté la ville avec lui");
            helper.assertFalse(run(op, act(AdminAction.JOUEUR_RETIRER, op.getUUID().toString(), "", 0)).ok(), "dernier membre retiré : ville abandonnée");
            final fr.kodistan.interregne.politics.membres.MembresData membres = fr.kodistan.interregne.politics.membres.MembresData.get(server);
            membres.attendre(recrue.getUUID(), fr.kodistan.interregne.politics.membres.Membres.now() + fr.kodistan.interregne.politics.membres.Regles.ATTENTE);
            expect(helper, run(op, act(AdminAction.JOUEUR_ATTENTE, who, "", 0)), AdminAction.JOUEUR_ATTENTE, done);
            helper.assertTrue(membres.attenteFin(recrue.getUUID()) <= fr.kodistan.interregne.politics.membres.Membres.now(), "attente non levée");
            helper.assertFalse(run(op, act(AdminAction.JOUEUR_ATTENTE, who, "", 0)).ok(), "attente levée deux fois");
        }
        finally
        {
            quit(recrue);
        }
    }

    /** From the tablet: a war, its battle once the ground is ready, then its chrono run out: repelled, the attacker loses the war. */
    @GameTest(template = "empty", batch = "admin_assaut", timeoutTicks = 1600)
    public static void anAssaultFromTheTabletStartsAndEnds(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        floor(helper, new BlockPos(-20, 1, -20), new BlockPos(60, 1, 60));
        final ServerPlayer op = op(helper, new BlockPos(1, 2, 1));
        final ServerPlayer defender = player(helper, "admin_defense", new BlockPos(3, 2, 1));
        final IColony a = town(helper, op, "Tablette A", new BlockPos(2, 2, 2));
        final IColony d = town(helper, defender, "Tablette D", new BlockPos(40, 2, 40));
        final String ida = Integer.toString(a.getID());
        final String idd = Integer.toString(d.getID());
        final Runnable clean = () -> {
            if (Wars.get(server).declaredBy(a.getID(), d.getID()))
            {
                Diplomacy.forceEnd(server, a, d, Diplomacy.Issue.SANS_VAINQUEUR);
            }
            drop(helper, a, d);
            quit(op);
            quit(defender);
        };
        try
        {
            helper.assertFalse(run(op, act(AdminAction.ASSAUT_FINIR, ida, idd, 0)).ok(), "fin d'un assaut absent acceptée");
            expect(helper, run(op, act(AdminAction.ASSAUT_LANCER, ida, idd, 0)), AdminAction.ASSAUT_LANCER, EnumSet.noneOf(AdminAction.class));
            helper.assertTrue(Wars.get(server).declaredBy(a.getID(), d.getID()), "la guerre n'est pas ouverte");
            helper.assertFalse(WarAssaults.assaulting(a.getID(), d.getID()), "le départ des troupes a été cherché en entier dans le clic");
            helper.assertFalse(run(op, act(AdminAction.ASSAUT_LANCER, ida, idd, 0)).ok(), "second assaut simultané accepté");
        }
        catch (final RuntimeException e)
        {
            clean.run();
            throw e;
        }
        final long[] fin = {0};
        helper.onEachTick(() -> {
            if (fin[0] != 0 || !WarAssaults.assaulting(a.getID(), d.getID()) && helper.getTick() < 1500)
            {
                if (fin[0] == 0)
                {
                    // The ground loads in real time, and here the minute it is given can go by in one second
                    java.util.concurrent.locks.LockSupport.parkNanos(5_000_000);
                }
                return;
            }
            try
            {
                helper.assertTrue(WarAssaults.assaulting(a.getID(), d.getID()), "la bataille n'a jamais commencé");
                helper.assertTrue(Wars.get(server).war(a.getID(), d.getID()).etat() == Wars.Etat.BATAILLE, "la guerre n'est pas en bataille");
                fin[0] = helper.getTick() + 60;
                expect(helper, run(op, act(AdminAction.ASSAUT_FINIR, ida, idd, 0)), AdminAction.ASSAUT_FINIR, EnumSet.noneOf(AdminAction.class));
            }
            catch (final RuntimeException e)
            {
                fin[0] = -1;
                clean.run();
                throw e;
            }
        });
        helper.onEachTick(() -> {
            if (fin[0] <= 0 || helper.getTick() < fin[0])
            {
                return;
            }
            fin[0] = -1;
            try
            {
                helper.assertFalse(WarAssaults.assaulting(a.getID(), d.getID()), "l'assaut tourne encore après la fin du chrono");
                helper.assertFalse(Wars.get(server).declaredBy(a.getID(), d.getID()), "assaut repoussé : la guerre de l'attaquant dure encore");
                helper.succeed();
            }
            finally
            {
                clean.run();
            }
        });
    }

    private static void expect(final GameTestHelper helper, final AdminActions.Result result, final AdminAction action, final Set<AdminAction> done)
    {
        helper.assertTrue(result.ok(), action + " refusée à l'opérateur : " + result.message());
        done.add(action);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Targeted

    /** A site finished by the admin leaves the list: its end never runs a second time, on any later tick. */
    @GameTest(template = "empty", batch = "admin_chantier", timeoutTicks = 200)
    public static void aFinishedSiteEndsExactlyOnce(final GameTestHelper helper)
    {
        final ServerPlayer owner = player(helper, "admin_chantier", new BlockPos(1, 2, 1));
        final IColony town = town(helper, owner, "Chantier", new BlockPos(2, 2, 8));
        final AtomicInteger built = new AtomicInteger();
        final BlockPos wall = helper.absolutePos(new BlockPos(4, 2, 3));
        WallSite.launch(helper.getLevel(), List.of(new WallBlocks.Step(wall, Blocks.STONE_BRICKS.defaultBlockState(), 0)), 2, 1, null, town.getCenter(),
          null, built::incrementAndGet);
        final long anchor = ConstructionManager.sitesOf(town).getFirst().anchor().asLong();
        helper.assertTrue(ConstructionManager.finishNow(town, BlockPos.of(anchor)), "chantier introuvable");
        helper.assertFalse(ConstructionManager.finishNow(town, BlockPos.of(anchor)), "un chantier fini se finit deux fois");
        helper.runAfterDelay(80, () -> {
            try
            {
                helper.assertTrue(built.get() == 1, "la fin du chantier a tourné " + built.get() + " fois");
                helper.succeed();
            }
            finally
            {
                drop(helper, town);
                quit(owner);
            }
        });
    }

    /**
     * A war ended by the Intendance in the middle of an assault: troops called back, no assault left, no Influence
     * without a winner, the assault respawns forgotten; and no site may be finished in the defender while it runs.
     */
    @GameTest(template = "empty", batch = "admin_guerre", timeoutTicks = 300)
    public static void aWarEndedMidAssaultLeavesNothingRunning(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        floor(helper, new BlockPos(-20, 1, -20), new BlockPos(60, 1, 60));
        final ServerPlayer op = op(helper, new BlockPos(1, 2, 1));
        final ServerPlayer defender = player(helper, "admin_defense", new BlockPos(3, 2, 1));
        final IColony a = town(helper, op, "Assaillante", new BlockPos(2, 2, 2));
        final IColony d = town(helper, defender, "Assiégée", new BlockPos(40, 2, 40));
        final Wars wars = Wars.get(server);
        GuerreEssai.ouvrir(server, a, d);
        final String refusal = WarAssaults.launch(helper.getLevel(), a, d, null, 2);
        if (refusal != null)
        {
            drop(helper, a, d);
            quit(op);
            quit(defender);
            helper.fail("l'assaut d'essai ne part pas : " + refusal);
            return;
        }
        final long influenceA = Influence.get(server, a.getID());
        final long influenceD = Influence.get(server, d.getID());
        helper.runAfterDelay(20, () -> {
            try
            {
                helper.assertTrue(WarAssaults.assaulting(a.getID(), d.getID()), "l'assaut ne tourne pas");
                final AdminActions.Result site = run(op, act(AdminAction.FINIR_CHANTIER, Integer.toString(d.getID()), "", 0));
                helper.assertTrue(!site.ok() && site.message().contains("assaut"), "chantier fini en plein assaut : " + site.message());
                final AdminActions.Result end = run(op, act(AdminAction.GUERRE_FIN, Integer.toString(a.getID()), Integer.toString(d.getID()), 0));
                helper.assertTrue(end.ok(), "fin forcée refusée : " + end.message());
                helper.assertTrue(WarAssaults.running().isEmpty(), "un assaut tourne encore");
                helper.assertFalse(wars.between(a.getID(), d.getID()), "la guerre tient encore");
                helper.assertTrue(Influence.get(server, a.getID()) == influenceA && Influence.get(server, d.getID()) == influenceD,
                  "Influence versée sans vainqueur");
                helper.assertFalse(AssaultRespawn.pending(op.getUUID()) || AssaultRespawn.pending(defender.getUUID()), "un retour d'assaut reste dû");
            }
            catch (final RuntimeException e)
            {
                drop(helper, a, d);
                quit(op);
                quit(defender);
                throw e;
            }
        });
        helper.runAfterDelay(60, () -> {
            try
            {
                helper.assertTrue(helper.getLevel().getEntitiesOfClass(fr.kodistan.interregne.war.AssaultTroop.class,
                  new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(200)).isEmpty(), "des troupes restent sur le terrain");
                helper.succeed();
            }
            finally
            {
                drop(helper, a, d);
                quit(op);
                quit(defender);
            }
        });
    }

    /**
     * The pause: what is left of each deadline holds for 200 ticks, a site does not move, nothing starts that would need
     * time (war, march, assault, game), a war is called off and its Influence given back, and the state survives a save.
     */
    @GameTest(template = "empty", batch = "admin_pause", timeoutTicks = 500)
    public static void thePauseHoldsEveryDeadline(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        floor(helper, new BlockPos(-20, 1, -20), new BlockPos(60, 1, 60));
        final ServerPlayer op = op(helper, new BlockPos(1, 2, 1));
        final ServerPlayer defender = player(helper, "admin_pause_d", new BlockPos(3, 2, 1));
        final IColony a = town(helper, op, "Pause A", new BlockPos(2, 2, 2));
        final IColony d = town(helper, defender, "Pause B", new BlockPos(40, 2, 40));
        final Wars wars = Wars.get(server);
        final Empire empire = Empire.get(server);
        final long t0 = server.overworld().getGameTime();
        GuerreEssai.ouvrir(server, a, d);
        final String launched = WarAssaults.launch(helper.getLevel(), a, d, null, 1);
        wars.ouvrir(d.getID(), a.getID(), t0, t0 + 2000, 17, 0);
        final long payee = Influence.get(server, d.getID());
        wars.shield(9701, t0 + 10_000);
        empire.startTithe(System.currentTimeMillis() + 3_600_000L);
        final AtomicInteger built = new AtomicInteger();
        WallSite.launch(helper.getLevel(), List.of(new WallBlocks.Step(helper.absolutePos(new BlockPos(6, 2, 6)), Blocks.STONE_BRICKS.defaultBlockState(), 0)),
          3, 1, null, a.getCenter(), null, built::incrementAndGet);
        final long[] before = {wars.shieldLeft(9701, t0), empire.titheDueAt() - System.currentTimeMillis()};
        helper.assertTrue(launched == null, "l'assaut d'essai ne part pas : " + launched);
        helper.assertTrue(Pause.campaigns()[0] == 1, "l'assaut n'est pas compté");
        final AdminActions.Result paused = run(op, act(AdminAction.PAUSE, "", "", 0));
        helper.assertTrue(paused.ok(), "pause refusée : " + paused.message());
        helper.assertTrue(WarAssaults.running().isEmpty(), "l'assaut n'a pas été rappelé par la pause");
        helper.assertTrue(wars.all().isEmpty(), "une guerre tient encore pendant la pause : " + wars.all());
        helper.assertTrue(Influence.get(server, d.getID()) == payee + 17, "l'Influence payée n'est pas rendue par la pause");
        helper.assertTrue(Pause.reload(Pause.get(server)).pausedField(), "l'état de pause ne survit pas à une sauvegarde");
        // Refusals of what would need time
        helper.assertTrue(Pause.REFUS.equals(WarAssaults.launch(helper.getLevel(), a, d, null, 1)), "assaut lancé en pause");
        helper.assertTrue(Pause.REFUS.equals(GuerreEssai.attaquer(op, a, d, 1, 0)), "attaque lancée en pause");
        helper.assertTrue(Pause.REFUS.equals(ArcheryGame.start(op, null).notice()), "partie de tir lancée en pause");
        helper.assertFalse(run(op, act(AdminAction.GUERRE_DECLARER, Integer.toString(a.getID()), Integer.toString(d.getID()), 0)).ok(), "attaque de l'Intendance en pause");
        helper.runAfterDelay(200, () -> {
            try
            {
                final long now = server.overworld().getGameTime();
                final long[] after = {wars.shieldLeft(9701, now), empire.titheDueAt() - System.currentTimeMillis()};
                // Slid once a second: at most a second's drift, never more
                helper.assertTrue(Math.abs(after[0] - before[0]) <= 20, "bouclier entamé : " + before[0] + " -> " + after[0]);
                helper.assertTrue(Math.abs(after[1] - before[1]) <= 1500, "dîme entamée : " + before[1] + " -> " + after[1]);
                helper.assertTrue(built.get() == 0 && ConstructionManager.sitesOf(a).size() == 1, "un chantier a avancé pendant la pause");
                final AdminActions.Result resumed = run(op, act(AdminAction.REPRISE, "", "", 0));
                helper.assertTrue(resumed.ok(), "reprise refusée");
                final long r = server.overworld().getGameTime();
                helper.assertTrue(Math.abs(wars.shieldLeft(9701, r) - before[0]) <= 20, "le bouclier a sauté à la reprise");
            }
            catch (final RuntimeException e)
            {
                cleanPause(helper, op, defender, a, d);
                throw e;
            }
        });
        helper.runAfterDelay(300, () -> {
            try
            {
                helper.assertTrue(built.get() == 1, "le chantier ne reprend pas après la pause");
                helper.succeed();
            }
            finally
            {
                cleanPause(helper, op, defender, a, d);
            }
        });
    }

    private static void cleanPause(final GameTestHelper helper, final ServerPlayer op, final ServerPlayer other, final IColony a, final IColony d)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        if (Pause.active())
        {
            Pause.resume(server, "test");
        }
        Empire.get(server).endTithe();
        final Wars wars = Wars.get(server);
        wars.unshield(9701);
        drop(helper, a, d);
        quit(op);
        quit(other);
    }

    /** The test player: out of the Intendants, a second town founded with the pass becomes his, then back. */
    @GameTest(template = "empty", batch = "admin_testeur", timeoutTicks = 200)
    public static void theTestPlayerFoundsASecondTownAndComesBack(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ServerPlayer op = op(helper, new BlockPos(1, 2, 1));
        IColony first = null;
        IColony second = null;
        try
        {
            first = town(helper, op, "Première", new BlockPos(2, 2, 4));
            Politics.setIntendant(op, true);
            helper.assertTrue(run(op, act(AdminAction.JOUEUR_TEST, "", "", 0)).ok(), "mode joueur de test refusé");
            helper.assertFalse(Empire.get(server).isIntendant(op.getUUID()), "encore Intendant");
            helper.assertTrue(first.getPermissions().getOwner().equals(op.getUUID()), "la première ville a changé de propriétaire");
            helper.assertTrue(AdminData.get(server).mayFoundAgain(op.getUUID()), "pas de passage de fondation");
            helper.assertTrue(op.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "pas en survie");
            helper.assertFalse(run(op, act(AdminAction.JOUEUR_TEST, "", "", 0)).ok(), "deux fois joueur de test");
            second = town(helper, op, "Seconde", new BlockPos(40, 2, 4));
            helper.assertFalse(AdminData.get(server).mayFoundAgain(op.getUUID()), "le passage n'est pas consommé");
            helper.assertTrue(AdminData.get(server).referenceOf(op.getUUID()) == second.getID(), "la seconde ville n'est pas sa référence");
            final IColony now = Membership.colonyOf(server, op.getUUID());
            helper.assertTrue(now != null && now.getID() == second.getID(), "Membership donne encore la première ville");
            final IColony tuto = Tutorial.referenceColony(op);
            helper.assertTrue(tuto != null && tuto.getID() == second.getID(), "le tuto suit encore la première ville");
            helper.assertTrue(run(op, act(AdminAction.REDEVENIR_INTENDANT, "", "", 0)).ok(), "retour refusé");
            helper.assertTrue(Empire.get(server).isIntendant(op.getUUID()), "pas redevenu Intendant");
            final IColony back = Membership.colonyOf(server, op.getUUID());
            helper.assertTrue(back != null && back.getID() == first.getID(), "la première ville n'est pas revenue");
            helper.assertTrue(Tutorial.referenceColony(op) != null && Tutorial.referenceColony(op).getID() == first.getID(), "le tuto n'est pas revenu à la première ville");
            helper.succeed();
        }
        finally
        {
            Politics.setIntendant(op, false);
            drop(helper, first, second);
            quit(op);
        }
    }

    /** The journal writes an Influence gain, a war declared and a death between two players. */
    @GameTest(template = "empty", batch = "admin_journal", timeoutTicks = 200)
    public static void theJournalWritesInfluenceWarsAndDeaths(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ServerPlayer killer = player(helper, "admin_tueur", new BlockPos(1, 2, 1));
        final ServerPlayer victim = player(helper, "admin_victime", new BlockPos(2, 2, 1));
        try
        {
            final AdminJournal journal = AdminJournal.get(server);
            int size = journal.size();
            Influence.add(server, 9801, 5, "essai du journal");
            helper.assertTrue(journal.size() == size + 1 && journal.page(0, AdminJournalPayload.FILTRE_INFLUENCE).entries().getFirst().texte().contains("+5"),
              "gain d'Influence non écrit");
            size = journal.size();
            Wars.get(server).declare(9801, 9802, server.overworld().getGameTime());
            helper.assertTrue(journal.size() == size + 1 && journal.ring().all().getFirst().type() == AdminJournalPayload.GUERRE_DECLAREE,
              "déclaration non écrite");
            Wars.get(server).end(9801, 9802);
        }
        catch (final RuntimeException e)
        {
            ArenaSessionTests.leave(killer);
            ArenaSessionTests.leave(victim);
            throw e;
        }
        // A player who just joined takes no hit from another for three seconds
        helper.runAfterDelay(70, () -> {
            try
            {
                victim.hurt(victim.damageSources().playerAttack(killer), 1000F);
                helper.assertTrue(victim.isDeadOrDying(), "la victime n'est pas morte");
                helper.assertTrue(AdminJournal.get(server).ring().all().stream().anyMatch(e -> e.type() == AdminJournalPayload.MORT_JCJ
                                                                                              && e.texte().contains(killer.getGameProfile().getName())),
                  "mort JcJ non écrite");
                helper.succeed();
            }
            finally
            {
                ArenaSessionTests.leave(killer);
                ArenaSessionTests.leave(victim);
            }
        });
    }

    /**
     * The arena: an arena that cannot open is refused with a reason; closing with a player inside sends him home with
     * his inventory; the admin's mode and teleports are refused while he plays; the arena teleport takes him in
     * unseen and in creative, and the arena leaves him there.
     */
    @GameTest(template = "empty", batch = "admin_arene", timeoutTicks = 200)
    public static void arenaActionsKeepPlayersSafe(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ServerPlayer op = op(helper, new BlockPos(1, 2, 1));
        final ServerPlayer player = player(helper, "admin_joueur", new BlockPos(3, 2, 1));
        try
        {
            final AdminActions.Result unknown = run(op, act(AdminAction.ARENE_OUVRIR, "nulle_part", "", 0));
            helper.assertTrue(!unknown.ok() && unknown.message().contains("inconnue"), "arène inconnue acceptée");
            for (final ArenaDefinition arena : Arenas.all())
            {
                if (!ArenaRuntime.openable(server, arena.id()))
                {
                    final AdminActions.Result closed = run(op, act(AdminAction.ARENE_OUVRIR, arena.id(), "", 0));
                    helper.assertTrue(!closed.ok() && closed.message().contains("ne peut pas ouvrir"), arena.id() + " non ouvrable acceptée");
                }
            }
            ArenaSessionTests.open(helper);
            player.getInventory().setItem(5, new ItemStack(Items.DIAMOND, 3));
            ArenaSessionTests.enter(helper, player);
            op.getInventory().setItem(6, new ItemStack(Items.EMERALD, 2));
            ArenaSessionTests.enter(helper, op);
            helper.assertTrue(!run(op, act(AdminAction.MODE, "", "", 1)).ok(), "changement de mode accepté en partie");
            helper.assertTrue(!run(op, act(AdminAction.TP_CITE, "", "", 0)).ok(), "téléportation acceptée en partie");
            ArenaSessions.exit(op, true);
            final AdminActions.Result close = run(op, act(AdminAction.ARENE_FERMER, "", "", 0));
            helper.assertTrue(close.ok() && close.message().contains("1 joueur"), "fermeture : " + close.message());
            helper.assertFalse(ArenaSessions.inGame(player), "le joueur est resté en partie");
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 3, "inventaire du joueur non rendu");
            helper.assertTrue(op.getInventory().countItem(Items.EMERALD) == 2, "inventaire de l'admin non rendu");
            ArenaSessionTests.open(helper);
            helper.assertTrue(run(op, act(AdminAction.TP_ARENE, "portes", "", 0)).ok(), "TP arène refusé");
            helper.runAfterDelay(40, () -> {
                try
                {
                    helper.assertTrue(ArenaDimensions.isArena(op.level()) && op.isCreative() && ArenaIncognito.is(op), "l'admin invisible a été renvoyé de l'arène");
                    helper.succeed();
                }
                finally
                {
                    ArenaSessions.exit(op, true);
                    ArenaState.get(server).setForcing(ArenaRotation.Forcing.AUTO);
                    ArenaRuntime.apply(server);
                    quit(op);
                    quit(player);
                }
            });
        }
        catch (final RuntimeException e)
        {
            ArenaState.get(server).setForcing(ArenaRotation.Forcing.AUTO);
            ArenaRuntime.apply(server);
            quit(op);
            quit(player);
            throw e;
        }
    }
}
