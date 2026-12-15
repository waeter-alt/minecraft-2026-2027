package fr.kodistan.interregne.dev.gametest;

import com.google.common.reflect.TypeToken;
import com.ldtteam.structurize.api.RotationMirror;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.colony.managers.interfaces.IRegisteredStructureManager;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.api.eventbus.events.colony.ColonyDeletedModEvent;
import com.minecolonies.api.eventbus.events.colony.buildings.BuildingConstructionModEvent;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.mine.BuildingMineCouronnes;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.network.TutorialActionPayload;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.tutorial.FirstOpen;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import fr.kodistan.interregne.tutorial.TutorialRewards;
import fr.kodistan.interregne.tutorial.TutorialSpeed;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The tutorial's course on the server (conception tutoriel-1b, 2.5): one test per step of the 21, each validated by its real
 * entry point, and the false actions that must not validate it. A step with a visit waits for it once its objective is
 * reached (no window opens by itself), and refuses it before.
 * <ul>
 *     <li>a construction: a real {@link BuildingConstructionModEvent} posted on MineColonies' bus, with a real building made
 *     by the right {@link BuildingEntry} of MineColonies' registry (the town hall, whose constructor needs a real colony, is
 *     a stand-in of its real type), as {@code InstantBuilder.complete} does;</li>
 *     <li>a visit or the end: {@link Tutorial#handle}, what the packet handler calls once the colony is known;</li>
 *     <li>the Récolte, the Filons and the recruiting: the hooks {@link Tutorial#onRecolte}, {@link Tutorial#onFilons} and
 *     {@link Tutorial#onRecrutement} (a purchase {@link Garrison#buy} refuses validates nothing);</li>
 *     <li>the founding: {@link Tutorial#holdsFoundingWindow}, the decision {@code CreateColonyMessageMixin} asks.</li>
 * </ul>
 * The GameTest server has no colony: each test's colony is a stand-in whose building manager holds the buildings the test
 * puts there, and every other call answers with nothing. The saved data are the real ones, under colony ids of our own
 * (96xx), and players are fake players with a random UUID. Resolving a real player's colony is the {@code tutoriel}
 * scenario's job.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class TutorielTests
{
    private TutorielTests()
    {
    }

    // --- Stand-ins ---

    /**
     * A test colony: its stand-in, and the buildings its manager answers with.
     */
    private record Col(IColony colony, Map<BlockPos, IBuilding> buildings)
    {
    }

    private static Col colony(final GameTestHelper helper, final int id)
    {
        return colony(helper, id, new BlockPos(id, 64, id));
    }

    /**
     * A colony in the overworld with this id and this center (its creation mark), and an empty building manager.
     */
    private static Col colony(final GameTestHelper helper, final int id, final BlockPos center)
    {
        final Map<BlockPos, IBuilding> buildings = new LinkedHashMap<>();
        final IRegisteredStructureManager manager = (IRegisteredStructureManager) Proxy.newProxyInstance(TutorielTests.class.getClassLoader(),
          new Class<?>[] {IRegisteredStructureManager.class}, (proxy, method, args) -> switch (method.getName())
          {
              case "getBuildings" -> buildings;
              case "getBuilding" -> {
                  final IBuilding building = buildings.get((BlockPos) args[0]);
                  yield args.length > 1 && building != null && !((Class<?>) args[1]).isInstance(building) ? null : building;
              }
              case "hasTownHall" -> buildings.values().stream().anyMatch(b -> "townhall".equals(path(b)));
              case "hashCode" -> System.identityHashCode(proxy);
              case "equals" -> proxy == args[0];
              case "toString" -> "manager-test-" + id;
              default -> nothing(method.getReturnType(), args, id);
          });
        final Level level = helper.getLevel();
        final IColony colony = (IColony) Proxy.newProxyInstance(TutorielTests.class.getClassLoader(), new Class<?>[] {IColony.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "getID" -> id;
              case "getDimension" -> Level.OVERWORLD;
              case "getCenter" -> center;
              case "getWorld" -> level;
              case "getBuildingManager" -> manager;
              case "hashCode" -> System.identityHashCode(proxy);
              case "equals" -> proxy == args[0];
              case "toString", "getName" -> "colonie-tuto-" + id;
              default -> nothing(method.getReturnType(), args, id);
          });
        return new Col(colony, buildings);
    }

    /**
     * Any MineColonies interface, every call answered with nothing.
     */
    @SuppressWarnings("unchecked")
    private static <T> T stub(final Class<T> type, final int id)
    {
        return (T) Proxy.newProxyInstance(TutorielTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> method.getReturnType() == int.class ? id : null;
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> "stub-" + type.getSimpleName();
            default -> nothing(method.getReturnType(), args, id);
        });
    }

    @Nullable
    private static Object nothing(final Class<?> returned, @Nullable final Object[] args, final int id)
    {
        if (returned == boolean.class)
        {
            return false;
        }
        if (returned == int.class)
        {
            return 0;
        }
        if (returned == long.class)
        {
            return 0L;
        }
        if (returned == double.class)
        {
            return 0.0;
        }
        if (returned == float.class)
        {
            return 0f;
        }
        if (returned == List.class || returned == Collection.class)
        {
            return List.of();
        }
        if (returned == Set.class)
        {
            return Set.of();
        }
        if (returned == Map.class)
        {
            return Map.of();
        }
        if (returned == Optional.class)
        {
            return Optional.empty();
        }
        if (returned == IToken.class)
        {
            return StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN);
        }
        if (args != null && args.length > 1 && args[args.length - 1] instanceof TypeToken<?> token && token.getRawType().isInterface())
        {
            return stub(token.getRawType(), id);
        }
        return returned.isInterface() && returned.getName().startsWith("com.minecolonies") ? stub(returned, id) : null;
    }

    /**
     * A real building of this MineColonies type (path of its registry name: "townhall", "depot_regional"…), at this level,
     * put in the colony's building manager.
     */
    private static IBuilding build(final Col col, final String type, final int level, final BlockPos pos)
    {
        BuildingEntry entry = null;
        for (final BuildingEntry candidate : IMinecoloniesAPI.getInstance().getBuildingRegistry())
        {
            if (type.equals(candidate.getRegistryName().getPath()))
            {
                entry = candidate;
                break;
            }
        }
        if (entry == null)
        {
            throw new IllegalStateException("bâtiment inconnu du registre de MineColonies : " + type);
        }
        IBuilding building;
        try
        {
            building = entry.produceBuilding(pos, col.colony());
        }
        catch (final RuntimeException e)
        {
            // The town hall's constructor casts its colony to MineColonies' Colony class (others may read more of it): a
            // stand-in building of the real type instead, which answers what the tutorial reads (type, level, colony, position)
            building = standIn(entry, pos, col.colony());
        }
        building.setRotationMirror(RotationMirror.NONE);
        if (level > 0)
        {
            building.setBuildingLevel(level);
        }
        col.buildings().put(pos, building);
        return building;
    }

    private static IBuilding standIn(final BuildingEntry entry, final BlockPos pos, final IColony colony)
    {
        final int[] level = {0};
        return (IBuilding) Proxy.newProxyInstance(TutorielTests.class.getClassLoader(), new Class<?>[] {IBuilding.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getBuildingType" -> entry;
            case "getBuildingLevel" -> level[0];
            case "setBuildingLevel" -> {
                level[0] = (int) args[0];
                yield null;
            }
            case "getColony" -> colony;
            case "getID", "getPosition" -> pos;
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> "batiment-test-" + entry.getRegistryName().getPath();
            default -> nothing(method.getReturnType(), args, colony.getID());
        });
    }

    private static String path(final IBuilding building)
    {
        return building.getBuildingType().getRegistryName().getPath();
    }

    /**
     * A work order like the builder's, through the private constructor {@code WorkOrderBuilding.create} uses (create reads
     * the blueprint path of the building's tile entity, which a stand-in building has not).
     */
    private static WorkOrderBuilding order(final WorkOrderType type, final IBuilding building, final int targetLevel)
    {
        try
        {
            final Constructor<WorkOrderBuilding> constructor = WorkOrderBuilding.class.getDeclaredConstructor(String.class, String.class, String.class,
              WorkOrderType.class, BlockPos.class, RotationMirror.class, int.class, int.class);
            constructor.setAccessible(true);
            return constructor.newInstance("test", "test", building.getBuildingType().getTranslationKey(), type, building.getID(), RotationMirror.NONE,
              Math.max(0, targetLevel - 1), targetLevel);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("ordre de travail de test impossible", e);
        }
    }

    /**
     * Post on MineColonies' bus what the builder posts once a site is done.
     */
    private static void finish(final WorkOrderType type, final IBuilding building, final int targetLevel)
    {
        IMinecoloniesAPI.getInstance().getEventBus().post(new BuildingConstructionModEvent(building, order(type, building, targetLevel)));
    }

    private static ServerPlayer player(final GameTestHelper helper, final String name)
    {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
    }

    // --- Reading the state ---

    private static MinecraftServer server(final GameTestHelper helper)
    {
        return helper.getLevel().getServer();
    }

    private static TutorialData data(final GameTestHelper helper)
    {
        return TutorialData.get(server(helper));
    }

    private static TutorialData.Colony entry(final GameTestHelper helper, final Col col)
    {
        return Tutorial.entry(server(helper), col.colony());
    }

    private static TutorialData.Player state(final GameTestHelper helper, final ServerPlayer player)
    {
        return data(helper).player(player.getUUID());
    }

    private static long balance(final GameTestHelper helper, final Col col)
    {
        return RegionalTreasury.get(server(helper)).balance(col.colony());
    }

    /**
     * The player's current step id, "(fini)" once the course is done.
     */
    private static String current(final GameTestHelper helper, final Col col, final ServerPlayer player)
    {
        final Parcours.Etape etape = Parcours.current(entry(helper, col).objectifs(), state(helper, player).visites());
        return etape == null ? "(fini)" : etape.id();
    }

    /**
     * Put the colony and the player just before this step: every earlier objective reached (and rewarded, so it never pays
     * here) and every earlier visit made.
     */
    private static void before(final GameTestHelper helper, final Col col, final ServerPlayer player, final String stepId)
    {
        final TutorialData data = data(helper);
        final TutorialData.Colony entry = entry(helper, col);
        final TutorialData.Player state = state(helper, player);
        for (final Parcours.Etape etape : Parcours.steps(Parcours.Chapitre.COLONIE))
        {
            if (etape.id().equals(stepId))
            {
                return;
            }
            if (etape.hasObjective())
            {
                data.reach(entry, etape.id());
            }
            data.reward(entry, etape.id());
            if (etape.visit())
            {
                data.visit(state, etape.id());
            }
        }
    }

    /**
     * Leave nothing behind: the colony's entry and treasury, the player's state stays (random UUID, never met again).
     */
    private static void cleanUp(final GameTestHelper helper, final Col col)
    {
        final RegionalTreasury treasury = RegionalTreasury.get(server(helper));
        treasury.spend(col.colony(), treasury.balance(col.colony()));
        data(helper).forget(RegionalTreasury.keyOf(col.colony()));
    }

    private static void check(final GameTestHelper helper, final boolean ok, final String what)
    {
        if (!ok)
        {
            helper.fail(what);
        }
    }

    private static void expect(final GameTestHelper helper, final Object expected, final Object actual, final String what)
    {
        if (!expected.equals(actual))
        {
            helper.fail(what + " : attendu " + expected + ", obtenu " + actual);
        }
    }

    // --- One test per step ---

    /**
     * The step after this one, "(fini)" after the last.
     */
    private static String next(final String stepId)
    {
        final int number = Parcours.number(stepId);
        return number < Parcours.count() ? Parcours.steps().get(number).id() : "(fini)";
    }

    /**
     * The visit packet of this step, as the client sends it when the player opened the building's window: expected accepted
     * (noted, moves the player on, pays nothing) or refused (nothing changes).
     */
    private static void visit(final GameTestHelper helper, final Col col, final ServerPlayer player, final String stepId, final boolean accepted)
    {
        final String before = current(helper, col, player);
        final long treasury = balance(helper, col);
        Tutorial.handle(player, col.colony(), TutorialActionPayload.visit(stepId));
        expect(helper, accepted, state(helper, player).visites().contains(stepId), stepId + " : visite " + (accepted ? "acceptée" : "refusée"));
        expect(helper, accepted ? next(stepId) : before, current(helper, col, player), stepId + " : étape après la visite");
        expect(helper, treasury, balance(helper, col), stepId + " : une visite ne paie rien");
    }

    /**
     * A building step: its visit is refused while the building does not exist, a repair and a demolition of the right
     * building do not validate it, its real construction does and pays its reward once; then the step waits for the visit
     * (no window opens by itself, Duncan's point 4), which moves the player on.
     */
    private static Col buildingStep(final GameTestHelper helper, final int id, final String stepId)
    {
        final Parcours.Etape etape = Parcours.byId(stepId);
        final Col col = colony(helper, id);
        final ServerPlayer player = player(helper, "tuto-" + id);
        before(helper, col, player, stepId);
        expect(helper, stepId, current(helper, col, player), "étape en cours avant la construction");
        if (etape.visit())
        {
            visit(helper, col, player, stepId, false);
        }
        // The town hall of level 2 is the same building, upgraded from 1
        final IBuilding building = build(col, etape.building(), etape.level(), new BlockPos(id, 64, id + 20));
        final long before = balance(helper, col);

        finish(WorkOrderType.REPAIR, building, etape.level());
        finish(WorkOrderType.REMOVE, building, etape.level());
        check(helper, !entry(helper, col).objectifs().contains(stepId), stepId + " : une réparation ou une démolition ne valide pas l'étape");
        expect(helper, before, balance(helper, col), stepId + " : trésor après réparation et démolition");

        finish(etape.level() > 1 ? WorkOrderType.UPGRADE : WorkOrderType.BUILD, building, etape.level());
        check(helper, entry(helper, col).objectifs().contains(stepId), stepId + " : la construction doit valider l'étape");
        final long reward = TutorialRewards.of(stepId).couronnes();
        expect(helper, before + reward, balance(helper, col), stepId + " : récompense au trésor");
        if (etape.visit())
        {
            expect(helper, stepId, current(helper, col, player), stepId + " : bâtiment fini, l'étape attend la visite du joueur");
            visit(helper, col, player, stepId, true);
        }
        else
        {
            expect(helper, next(stepId), current(helper, col, player), stepId + " : étape suivante du joueur");
        }

        finish(WorkOrderType.BUILD, building, etape.level());
        expect(helper, before + reward, balance(helper, col), stepId + " : un deuxième événement ne repaie pas");
        return col;
    }

    private static void plainBuildingStep(final GameTestHelper helper, final int id, final String stepId)
    {
        cleanUp(helper, buildingStep(helper, id, stepId));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void etape01HotelDeVille(final GameTestHelper helper)
    {
        plainBuildingStep(helper, 9601, Parcours.HOTEL_DE_VILLE);
    }

    /**
     * Founding: the decision {@code CreateColonyMessageMixin} asks before sending the town hall's window. Held during the
     * tutorial, so no window opens by itself (Duncan's point 4); sent again for a player who skipped it or a colony out of the
     * tutorial.
     */
    @GameTest(template = "empty")
    public static void fondationSansHub(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9630);
        final ServerPlayer player = player(helper, "tuto-9630");
        check(helper, Tutorial.holdsFoundingWindow(player, col.colony()), "pendant le tuto, la fondation n'ouvre pas l'hôtel de ville");
        check(helper, !Tutorial.holdsFoundingWindow(player, null), "sans colonie, rien n'est retenu");

        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.SKIP));
        check(helper, !Tutorial.holdsFoundingWindow(player, col.colony()), "tuto passé : la fenêtre de fondation s'ouvre comme avant");

        final Col exempt = colony(helper, 9631);
        final ServerPlayer other = player(helper, "tuto-9631");
        Tutorial.exempt(exempt.colony());
        check(helper, !Tutorial.holdsFoundingWindow(other, exempt.colony()), "colonie hors tuto : la fenêtre s'ouvre comme avant");
        cleanUp(helper, col);
        cleanUp(helper, exempt);
        helper.succeed();
    }

    /**
     * The hub: the visit of the current step counts and pays the colony once; a visit made again pays nothing.
     */
    @GameTest(template = "empty")
    public static void etape02Hub(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9602);
        final ServerPlayer player = player(helper, "tuto-9602");
        before(helper, col, player, Parcours.HUB);
        final long before = balance(helper, col);

        Tutorial.handle(player, col.colony(), TutorialActionPayload.visit(Parcours.HUB));

        check(helper, state(helper, player).visites().contains(Parcours.HUB), "la visite du hub doit être notée");
        expect(helper, before + TutorialRewards.of(Parcours.HUB).couronnes(), balance(helper, col), "récompense du hub");
        expect(helper, Parcours.ENTREPOT, current(helper, col, player), "étape suivante");
        Tutorial.handle(player, col.colony(), TutorialActionPayload.visit(Parcours.HUB));
        expect(helper, before + TutorialRewards.of(Parcours.HUB).couronnes(), balance(helper, col), "une 2e visite ne repaie pas");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * The hub is no longer accepted while the town hall's site runs (the exception of the 1st version is gone): refused with
     * the town hall placed at level 0, accepted once its construction is done.
     */
    @GameTest(template = "empty")
    public static void etape02HubRefusePendantLeChantier(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9632);
        final ServerPlayer player = player(helper, "tuto-9632");
        Tutorial.handle(player, col.colony(), TutorialActionPayload.visit(Parcours.HUB));
        check(helper, !state(helper, player).visites().contains(Parcours.HUB), "sans hôtel de ville, la visite du hub est refusée");

        final IBuilding townhall = build(col, "townhall", 0, new BlockPos(9632, 64, 9652));
        Tutorial.handle(player, col.colony(), TutorialActionPayload.visit(Parcours.HUB));
        check(helper, !state(helper, player).visites().contains(Parcours.HUB), "hôtel de ville en chantier : la visite du hub est refusée");
        expect(helper, Parcours.HOTEL_DE_VILLE, current(helper, col, player), "l'étape 1 attend la fin du chantier");

        townhall.setBuildingLevel(1);
        finish(WorkOrderType.BUILD, townhall, 1);
        expect(helper, Parcours.HUB, current(helper, col, player), "chantier fini : l'étape 2 attend que le joueur ouvre le hub");
        Tutorial.handle(player, col.colony(), TutorialActionPayload.visit(Parcours.HUB));
        check(helper, state(helper, player).visites().contains(Parcours.HUB), "hôtel de ville fini : la visite du hub est acceptée");
        expect(helper, Parcours.ENTREPOT, current(helper, col, player), "étape suivante");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * The warehouse, and its starting stock (Duncan's point 7): the crates and items of its reward are queued for its racks,
     * and wait as long as the colony has no rack that takes them (a stand-in building has no tile entity); nothing is lost.
     */
    @GameTest(template = "empty")
    public static void etape03Entrepot(final GameTestHelper helper)
    {
        final Col col = buildingStep(helper, 9603, Parcours.ENTREPOT);
        final TutorialData.Colony entry = entry(helper, col);
        expect(helper, TutorialRewards.DOTATION_OBJETS, entry.objetsEnAttente(), "objets de la dotation en attente des rayons");
        expect(helper, TutorialRewards.DOTATION_CAISSES, entry.caissesEnAttente(), "caisses de la dotation en attente des rayons");
        Tutorial.flushCrates(server(helper), col.colony(), entry);
        expect(helper, TutorialRewards.DOTATION_OBJETS, entry(helper, col).objetsEnAttente(), "pas de rayon : les objets attendent toujours");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * The Dépôt: its 3 crates wait while the colony has no region, then go to its reserve.
     */
    @GameTest(template = "empty")
    public static void etape04Depot(final GameTestHelper helper)
    {
        final Col col = buildingStep(helper, 9604, Parcours.DEPOT);
        final TutorialData.Colony entry = entry(helper, col);
        expect(helper, TutorialRewards.CAISSES_DEPOT, entry.caissesEnAttenteTotal(), "sans région, les caisses du Dépôt attendent");

        final RegionData regions = RegionData.get(server(helper));
        regions.setRegion(col.colony(), Crate.BOIS);
        final int stock = regions.comptoir(col.colony()).stock;
        Tutorial.flushCrates(server(helper), col.colony(), entry);
        expect(helper, stock + TutorialRewards.CAISSES_DEPOT, regions.comptoir(col.colony()).stock, "les caisses vont dans la réserve du Dépôt");
        expect(helper, 0, entry.caissesEnAttenteTotal(), "plus rien en attente");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * The Récolte: its visit is refused before the action (an action step is done by its action), the Dépôt's hook, without
     * the mini-game too (conception 2.7), validates the step and the cashier's visit.
     */
    @GameTest(template = "empty")
    public static void etape05Recolte(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9605);
        final ServerPlayer player = player(helper, "tuto-9605");
        before(helper, col, player, Parcours.RECOLTE);
        visit(helper, col, player, Parcours.RECOLTE, false);
        final long before = balance(helper, col);

        Tutorial.onRecolte(col.colony(), player, false);

        check(helper, entry(helper, col).objectifs().contains(Parcours.RECOLTE), "l'encaissement valide la Récolte");
        check(helper, state(helper, player).visites().contains(Parcours.RECOLTE), "celui qui encaisse a fait la visite");
        expect(helper, before + TutorialRewards.of(Parcours.RECOLTE).couronnes(), balance(helper, col), "récompense de la Récolte");
        expect(helper, Parcours.BANQUE, current(helper, col, player), "étape suivante");
        Tutorial.onRecolte(col.colony(), player, true);
        expect(helper, before + TutorialRewards.of(Parcours.RECOLTE).couronnes(), balance(helper, col), "une 2e Récolte ne repaie pas");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void etape06Banque(final GameTestHelper helper)
    {
        plainBuildingStep(helper, 9606, Parcours.BANQUE);
    }

    /**
     * The Mine: its 40 Couronnes of starting stock go into it.
     */
    @GameTest(template = "empty")
    public static void etape07Mine(final GameTestHelper helper)
    {
        final Col col = buildingStep(helper, 9607, Parcours.MINE);
        final BuildingMineCouronnes mine = (BuildingMineCouronnes) col.buildings().values().iterator().next();
        expect(helper, TutorialRewards.STOCK_MINE, mine.stock(), "stock de départ de la Mine");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void etape08Filons(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9608);
        final ServerPlayer player = player(helper, "tuto-9608");
        before(helper, col, player, Parcours.FILONS);
        visit(helper, col, player, Parcours.FILONS, false);
        final long before = balance(helper, col);

        Tutorial.onFilons(col.colony(), player);

        check(helper, entry(helper, col).objectifs().contains(Parcours.FILONS), "le ramassage avec les Filons valide l'étape");
        check(helper, state(helper, player).visites().contains(Parcours.FILONS), "celui qui ramasse a fait la visite");
        expect(helper, before + TutorialRewards.of(Parcours.FILONS).couronnes(), balance(helper, col), "récompense des Filons");
        expect(helper, Parcours.RESIDENCE, current(helper, col, player), "étape suivante");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * The habitations (Duncan's point 10): counted placed, site finished or not. Four placed, one of them built, do not reach
     * the step; a fifth placed reaches it at the next construction event, pays once, and the step then waits for the visit
     * of one of them.
     */
    @GameTest(template = "empty")
    public static void etape09Residence(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9609);
        final ServerPlayer player = player(helper, "tuto-9609");
        before(helper, col, player, Parcours.RESIDENCE);
        visit(helper, col, player, Parcours.RESIDENCE, false);
        final long before = balance(helper, col);

        final IBuilding first = build(col, "residence", 1, new BlockPos(9609, 64, 9629));
        for (int i = 1; i < Parcours.HABITATIONS - 1; i++)
        {
            build(col, "residence", 0, new BlockPos(9609, 64, 9629 + 20 * i));
        }
        finish(WorkOrderType.BUILD, first, 1);
        check(helper, !entry(helper, col).objectifs().contains(Parcours.RESIDENCE), "4 habitations posées ne valident pas l'étape");
        expect(helper, before, balance(helper, col), "4 habitations : rien de payé");
        visit(helper, col, player, Parcours.RESIDENCE, false);

        final IBuilding fifth = build(col, "residence", 0, new BlockPos(9609, 64, 9729));
        fifth.setBuildingLevel(1);
        finish(WorkOrderType.BUILD, fifth, 1);
        check(helper, entry(helper, col).objectifs().contains(Parcours.RESIDENCE), "5 habitations posées valident l'étape");
        expect(helper, before + TutorialRewards.of(Parcours.RESIDENCE).couronnes(), balance(helper, col), "récompense des habitations");
        expect(helper, Parcours.RESIDENCE, current(helper, col, player), "l'étape attend la visite d'une habitation");
        visit(helper, col, player, Parcours.RESIDENCE, true);
        finish(WorkOrderType.BUILD, first, 1);
        expect(helper, before + TutorialRewards.of(Parcours.RESIDENCE).couronnes(), balance(helper, col), "un deuxième événement ne repaie pas");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void etape10Restaurant(final GameTestHelper helper)
    {
        plainBuildingStep(helper, 9610, Parcours.RESTAURANT);
    }

    @GameTest(template = "empty")
    public static void etape11Ferme(final GameTestHelper helper)
    {
        plainBuildingStep(helper, 9611, Parcours.FERME);
    }

    @GameTest(template = "empty")
    public static void etape12Bucheron(final GameTestHelper helper)
    {
        plainBuildingStep(helper, 9612, Parcours.BUCHERON);
    }

    /**
     * The Poulailler: its crates of wood and stone wait, the colony having no warehouse that takes them.
     */
    @GameTest(template = "empty")
    public static void etape13Poulailler(final GameTestHelper helper)
    {
        final Col col = buildingStep(helper, 9613, Parcours.POULAILLER);
        final Map<String, Integer> waiting = entry(helper, col).caissesEnAttente();
        expect(helper, 1, waiting.getOrDefault(Crate.BOIS.id(), 0), "caisse de bois en attente sans entrepôt");
        expect(helper, 1, waiting.getOrDefault(Crate.PIERRE.id(), 0), "caisse de pierre en attente sans entrepôt");
        Tutorial.flushCrates(server(helper), col.colony(), entry(helper, col));
        expect(helper, 2, entry(helper, col).caissesEnAttenteTotal(), "toujours pas d'entrepôt : rien n'est perdu");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void etape14HotelDeVilleNiveau2(final GameTestHelper helper)
    {
        plainBuildingStep(helper, 9614, Parcours.HOTEL_DE_VILLE_2);
    }

    @GameTest(template = "empty")
    public static void etape15Taverne(final GameTestHelper helper)
    {
        plainBuildingStep(helper, 9615, Parcours.TAVERNE);
    }

    @GameTest(template = "empty")
    public static void etape16Relais(final GameTestHelper helper)
    {
        plainBuildingStep(helper, 9616, Parcours.RELAIS);
    }

    @GameTest(template = "empty")
    public static void etape17Caserne(final GameTestHelper helper)
    {
        plainBuildingStep(helper, 9617, Parcours.CASERNE);
    }

    @GameTest(template = "empty")
    public static void etape18TourDeGarde(final GameTestHelper helper)
    {
        plainBuildingStep(helper, 9618, Parcours.TOUR_DE_GARDE);
    }

    @GameTest(template = "empty")
    public static void etape19Academie(final GameTestHelper helper)
    {
        plainBuildingStep(helper, 9619, Parcours.ACADEMIE);
    }

    /**
     * The recruiting: its visit is refused before the action; a purchase the real {@link Garrison#buy} refuses (no Académie,
     * then no free place) neither validates nor costs anything; the hook a successful purchase calls validates the step and
     * the buyer's visit, pays once. A second player then only opens the Académie: his visit counts without buying.
     */
    @GameTest(template = "empty")
    public static void etape20Recrutement(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9640);
        final ServerPlayer player = player(helper, "tuto-9640");
        before(helper, col, player, Parcours.RECRUTEMENT);
        visit(helper, col, player, Parcours.RECRUTEMENT, false);
        final long before = balance(helper, col);

        final String noSchool = Garrison.buy(player, col.colony(), Garrison.LEGIONNAIRE);
        check(helper, noSchool != null, "sans Académie de combat, l'achat est refusé");
        build(col, "combatacademy", 1, new BlockPos(9640, 64, 9660));
        final String noPlace = Garrison.buy(player, col.colony(), Garrison.LEGIONNAIRE);
        check(helper, noPlace != null, "sans place dans une tour ni la caserne, l'achat est refusé");
        check(helper, !entry(helper, col).objectifs().contains(Parcours.RECRUTEMENT), "un achat refusé ne valide pas le recrutement");
        expect(helper, before, balance(helper, col), "un achat refusé ne coûte rien");

        Tutorial.onRecrutement(col.colony(), player);

        check(helper, entry(helper, col).objectifs().contains(Parcours.RECRUTEMENT), "le premier recrutement valide l'étape");
        check(helper, state(helper, player).visites().contains(Parcours.RECRUTEMENT), "celui qui recrute a fait la visite");
        expect(helper, before + TutorialRewards.of(Parcours.RECRUTEMENT).couronnes(), balance(helper, col), "récompense du recrutement");
        expect(helper, Parcours.FIN, current(helper, col, player), "étape suivante");
        Tutorial.onRecrutement(col.colony(), player);
        expect(helper, before + TutorialRewards.of(Parcours.RECRUTEMENT).couronnes(), balance(helper, col), "un 2e recrutement ne repaie pas");

        final ServerPlayer second = player(helper, "tuto-9640-b");
        before(helper, col, second, Parcours.RECRUTEMENT);
        visit(helper, col, second, Parcours.RECRUTEMENT, true);
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * The end: the message read is the last visit, pays once, and the course is done for the player.
     */
    @GameTest(template = "empty")
    public static void etape21Fin(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9641);
        final ServerPlayer player = player(helper, "tuto-9641");
        before(helper, col, player, Parcours.FIN);
        expect(helper, Parcours.FIN, current(helper, col, player), "étape en cours");
        final long before = balance(helper, col);

        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));

        check(helper, state(helper, player).finLue(), "le message de fin est noté lu");
        expect(helper, before + TutorialRewards.of(Parcours.FIN).couronnes(), balance(helper, col), "récompense de fin");
        expect(helper, "(fini)", current(helper, col, player), "parcours fini pour le joueur");
        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
        expect(helper, before + TutorialRewards.of(Parcours.FIN).couronnes(), balance(helper, col), "un 2e message lu ne repaie pas");
        cleanUp(helper, col);
        helper.succeed();
    }

    // --- False actions ---

    /**
     * At the warehouse step: another building does not validate it, nor a visit of a step that is not the current one,
     * nor a demolition or a repair of a warehouse; at the town hall's level 2 step, a town hall at level 1 does not.
     */
    @GameTest(template = "empty")
    public static void faussesActions(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9620);
        final ServerPlayer player = player(helper, "tuto-9620");
        before(helper, col, player, Parcours.ENTREPOT);
        final TutorialData.Colony entry = entry(helper, col);

        final IBuilding bank = build(col, "banque_regionale", 1, new BlockPos(9620, 64, 9640));
        finish(WorkOrderType.BUILD, bank, 1);
        check(helper, !entry.objectifs().contains(Parcours.ENTREPOT), "une Banque ne valide pas l'Entrepôt");
        check(helper, entry.objectifs().contains(Parcours.BANQUE), "la Banque construite en avance est cochée");
        expect(helper, Parcours.ENTREPOT, current(helper, col, player), "le joueur reste à l'Entrepôt");

        final IBuilding warehouse = build(col, "warehouse", 1, new BlockPos(9620, 64, 9660));
        finish(WorkOrderType.REMOVE, warehouse, 1);
        finish(WorkOrderType.REPAIR, warehouse, 1);
        check(helper, !entry.objectifs().contains(Parcours.ENTREPOT), "démolition ou réparation d'un Entrepôt");

        Tutorial.handle(player, col.colony(), TutorialActionPayload.visit(Parcours.ENTREPOT));
        check(helper, !state(helper, player).visites().contains(Parcours.ENTREPOT), "la visite de l'étape en cours est refusée avant son objectif");
        Tutorial.handle(player, col.colony(), TutorialActionPayload.visit(Parcours.FIN));
        Tutorial.handle(player, col.colony(), TutorialActionPayload.visit(Parcours.RECOLTE));
        Tutorial.handle(player, col.colony(), TutorialActionPayload.visit(Parcours.DEPOT));
        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
        final Set<String> visites = state(helper, player).visites();
        check(helper, !visites.contains(Parcours.FIN) && !visites.contains(Parcours.RECOLTE) && !visites.contains(Parcours.DEPOT),
          "une visite hors de l'étape en cours est refusée, obtenu " + visites);

        final Col col2 = colony(helper, 9621);
        final ServerPlayer player2 = player(helper, "tuto-9621");
        before(helper, col2, player2, Parcours.HOTEL_DE_VILLE_2);
        final IBuilding townhall = build(col2, "townhall", 1, new BlockPos(9621, 64, 9641));
        finish(WorkOrderType.UPGRADE, townhall, 1);
        check(helper, !entry(helper, col2).objectifs().contains(Parcours.HOTEL_DE_VILLE_2), "un hôtel de ville niveau 1 ne valide pas le niveau 2");

        cleanUp(helper, col);
        cleanUp(helper, col2);
        helper.succeed();
    }

    // --- Per colony ---

    /**
     * Progress belongs to the colony: a second member does not build again, has his own visits, and pays nothing twice.
     */
    @GameTest(template = "empty")
    public static void deuxiemeJoueur(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9622);
        final ServerPlayer first = player(helper, "tuto-9622-a");
        final ServerPlayer second = player(helper, "tuto-9622-b");

        final IBuilding townhall = build(col, "townhall", 1, new BlockPos(9622, 64, 9640));
        finish(WorkOrderType.BUILD, townhall, 1);
        Tutorial.handle(first, col.colony(), TutorialActionPayload.visit(Parcours.HUB));
        finish(WorkOrderType.BUILD, build(col, "warehouse", 1, new BlockPos(9622, 64, 9660)), 1);
        Tutorial.handle(first, col.colony(), TutorialActionPayload.visit(Parcours.ENTREPOT));
        finish(WorkOrderType.BUILD, build(col, "depot_regional", 1, new BlockPos(9622, 64, 9680)), 1);
        Tutorial.handle(first, col.colony(), TutorialActionPayload.visit(Parcours.DEPOT));
        Tutorial.onRecolte(col.colony(), first, true);
        expect(helper, Parcours.BANQUE, current(helper, col, first), "le 1er joueur est à la Banque");
        final long paid = balance(helper, col);
        expect(helper, TutorialRewards.of(Parcours.HOTEL_DE_VILLE).couronnes() + TutorialRewards.of(Parcours.HUB).couronnes()
          + TutorialRewards.of(Parcours.ENTREPOT).couronnes() + TutorialRewards.of(Parcours.DEPOT).couronnes()
          + TutorialRewards.of(Parcours.RECOLTE).couronnes(), paid, "récompenses des étapes 1 à 5");

        expect(helper, Parcours.HUB, current(helper, col, second), "le 2e joueur commence aux visites du hub, pas à la construction");
        Tutorial.handle(second, col.colony(), TutorialActionPayload.visit(Parcours.HUB));
        expect(helper, Parcours.ENTREPOT, current(helper, col, second), "puis l'Entrepôt, déjà construit : il ne lui reste que la visite");
        Tutorial.handle(second, col.colony(), TutorialActionPayload.visit(Parcours.ENTREPOT));
        Tutorial.handle(second, col.colony(), TutorialActionPayload.visit(Parcours.DEPOT));
        expect(helper, Parcours.RECOLTE, current(helper, col, second), "puis la Récolte, faite par la colonie : il ne lui reste que la visite");
        Tutorial.handle(second, col.colony(), TutorialActionPayload.visit(Parcours.RECOLTE));
        expect(helper, Parcours.BANQUE, current(helper, col, second), "le 2e joueur rejoint le 1er");
        expect(helper, paid, balance(helper, col), "les visites du 2e joueur ne repaient rien");
        cleanUp(helper, col);
        helper.succeed();
    }

    // --- Skip, resume, replay ---

    @GameTest(template = "empty")
    public static void passerReprendreRejouer(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9623);
        final ServerPlayer player = player(helper, "tuto-9623");
        before(helper, col, player, Parcours.ENTREPOT);
        Tutorial.handle(player, col.colony(), TutorialActionPayload.seen(FirstOpen.CATALOGUE));

        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.SKIP));
        check(helper, state(helper, player).passe(), "passer le tuto");
        final IBuilding warehouse = build(col, "warehouse", 1, new BlockPos(9623, 64, 9640));
        final long before = balance(helper, col);
        finish(WorkOrderType.BUILD, warehouse, 1);
        check(helper, entry(helper, col).objectifs().contains(Parcours.ENTREPOT), "tuto passé : la colonie progresse quand même");
        expect(helper, before + TutorialRewards.of(Parcours.ENTREPOT).couronnes(), balance(helper, col), "tuto passé : la récompense suit la colonie");

        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.RESUME));
        check(helper, !state(helper, player).passe(), "reprendre le tuto");

        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.SKIP));
        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.REPLAY));
        final TutorialData.Player state = state(helper, player);
        check(helper, !state.passe(), "rejouer remet le tuto en route");
        check(helper, state.visites().isEmpty(), "rejouer efface les visites, obtenu " + state.visites());
        check(helper, state.vus().isEmpty(), "rejouer efface les tutos de première ouverture vus");
        check(helper, entry(helper, col).objectifs().containsAll(Set.of(Parcours.HOTEL_DE_VILLE, Parcours.ENTREPOT)), "rejouer garde les constructions");
        expect(helper, Parcours.HUB, current(helper, col, player), "rejouer reprend à la première visite");
        cleanUp(helper, col);
        helper.succeed();
    }

    // --- Speed ---

    /**
     * ×4 for the first warehouse at level 1 (8 s instead of 30), not for a second one, not for a repair, not once the course
     * is done, not for a colony out of the tutorial.
     */
    @GameTest(template = "empty")
    public static void acceleration(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9624);
        build(col, "townhall", 1, new BlockPos(9624, 64, 9640));
        final IBuilding warehouse = build(col, "warehouse", 0, new BlockPos(9624, 64, 9660));
        expect(helper, 8, TutorialSpeed.seconds(col.colony(), order(WorkOrderType.BUILD, warehouse, 1), 30), "premier Entrepôt niveau 1");
        expect(helper, 30, TutorialSpeed.seconds(col.colony(), order(WorkOrderType.REPAIR, warehouse, 1), 30), "réparation");
        final IBuilding townhall = col.buildings().get(new BlockPos(9624, 64, 9640));
        expect(helper, 13, TutorialSpeed.seconds(col.colony(), order(WorkOrderType.UPGRADE, townhall, 2), 52), "hôtel de ville niveau 2");

        final IBuilding caserne = build(col, "barracks", 0, new BlockPos(9624, 64, 9700));
        expect(helper, 8, TutorialSpeed.seconds(col.colony(), order(WorkOrderType.BUILD, caserne, 1), 30), "Caserne niveau 1, bâtiment ajouté au parcours");

        build(col, "warehouse", 1, new BlockPos(9624, 64, 9680));
        expect(helper, 30, TutorialSpeed.seconds(col.colony(), order(WorkOrderType.BUILD, warehouse, 1), 30), "deuxième Entrepôt");

        final Col done = colony(helper, 9625);
        final IBuilding doneWarehouse = build(done, "warehouse", 0, new BlockPos(9625, 64, 9640));
        data(helper).setFini(entry(helper, done), true);
        expect(helper, 30, TutorialSpeed.seconds(done.colony(), order(WorkOrderType.BUILD, doneWarehouse, 1), 30), "parcours fini");

        final Col exempt = colony(helper, 9626);
        final IBuilding exemptWarehouse = build(exempt, "warehouse", 0, new BlockPos(9626, 64, 9640));
        Tutorial.exempt(exempt.colony());
        expect(helper, 30, TutorialSpeed.seconds(exempt.colony(), order(WorkOrderType.BUILD, exemptWarehouse, 1), 30), "colonie hors tuto");

        cleanUp(helper, col);
        cleanUp(helper, done);
        cleanUp(helper, exempt);
        helper.succeed();
    }

    // --- Rewards ---

    /**
     * Buildings standing before the tutorial met the colony are reached without reward; the next one pays, once.
     */
    @GameTest(template = "empty")
    public static void recompenses(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9627);
        final IBuilding townhall = build(col, "townhall", 1, new BlockPos(9627, 64, 9640));
        build(col, "warehouse", 1, new BlockPos(9627, 64, 9660));
        final IBuilding depot = build(col, "depot_regional", 1, new BlockPos(9627, 64, 9680));
        final long before = balance(helper, col);

        finish(WorkOrderType.BUILD, depot, 1);
        final TutorialData.Colony entry = entry(helper, col);
        check(helper, entry.objectifs().containsAll(Set.of(Parcours.HOTEL_DE_VILLE, Parcours.ENTREPOT, Parcours.DEPOT)), "objectifs relus : " + entry.objectifs());
        expect(helper, before + TutorialRewards.of(Parcours.DEPOT).couronnes(), balance(helper, col), "seul le Dépôt, construit pendant le tuto, paie");

        finish(WorkOrderType.BUILD, townhall, 1);
        finish(WorkOrderType.BUILD, depot, 1);
        expect(helper, before + TutorialRewards.of(Parcours.DEPOT).couronnes(), balance(helper, col), "un événement qui revient ne repaie pas");
        cleanUp(helper, col);
        helper.succeed();
    }

    // --- First-open tutorials ---

    /**
     * A first-open tutorial seen is saved with the world: it never shows again, even after a restart. An unknown id is not
     * saved.
     */
    @GameTest(template = "empty")
    public static void premiereOuverture(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper, "tuto-premiere");
        Tutorial.handle(player, null, TutorialActionPayload.seen(FirstOpen.ARBRE));
        Tutorial.handle(player, null, TutorialActionPayload.seen("inconnu"));
        final TutorialData.Player state = state(helper, player);
        check(helper, state.vus().contains(FirstOpen.ARBRE), "l'arbre est vu");
        check(helper, !state.vus().contains("inconnu"), "un id inconnu n'est pas gardé");
        check(helper, !data(helper).see(state, FirstOpen.ARBRE), "une 2e ouverture ne change rien");

        final CompoundTag saved = data(helper).save(new CompoundTag(), helper.getLevel().registryAccess());
        final TutorialData reloaded = TutorialData.load(saved, helper.getLevel().registryAccess());
        final TutorialData.Player again = reloaded.playerIfPresent(player.getUUID());
        check(helper, again != null && again.vus().contains(FirstOpen.ARBRE), "vu, relu après une sauvegarde");
        helper.succeed();
    }

    // --- Colony created, deleted ---

    /**
     * An entry left under a colony id is reset when MineColonies creates a colony under that id, and forgotten when it
     * deletes it; a colony under the same id with another center never inherits it either.
     */
    @GameTest(template = "empty")
    public static void colonieCreeeEtSupprimee(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9628);
        final String key = RegionalTreasury.keyOf(col.colony());
        finish(WorkOrderType.BUILD, build(col, "townhall", 1, new BlockPos(9628, 64, 9640)), 1);
        check(helper, entry(helper, col).objectifs().contains(Parcours.HOTEL_DE_VILLE), "mise en place");

        IMinecoloniesAPI.getInstance().getEventBus().post(new ColonyCreatedModEvent(col.colony()));
        final TutorialData.Colony reset = data(helper).colonyIfPresent(key);
        check(helper, reset != null && reset.objectifs().isEmpty() && reset.recompensees().isEmpty(), "ColonyCreatedModEvent remet l'entrée à zéro");

        IMinecoloniesAPI.getInstance().getEventBus().post(new ColonyDeletedModEvent(col.colony()));
        check(helper, data(helper).colonyIfPresent(key) == null, "ColonyDeletedModEvent efface l'entrée");

        final TutorialData.Colony old = entry(helper, col);
        data(helper).reach(old, Parcours.ENTREPOT);
        final Col reused = colony(helper, 9628, new BlockPos(1, 64, 1));
        check(helper, !entry(helper, reused).objectifs().contains(Parcours.ENTREPOT), "un autre centre sous le même numéro n'hérite de rien");
        cleanUp(helper, col);
        helper.succeed();
    }

    // --- Out of the tutorial ---

    /**
     * A colony made by a test tool: no objective, no reward, even for a visit.
     */
    @GameTest(template = "empty")
    public static void colonieHorsTuto(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9629);
        final ServerPlayer player = player(helper, "tuto-9629");
        Tutorial.exempt(col.colony());
        final long before = balance(helper, col);

        final IBuilding townhall = build(col, "townhall", 1, new BlockPos(9629, 64, 9640));
        finish(WorkOrderType.BUILD, townhall, 1);
        Tutorial.handle(player, col.colony(), TutorialActionPayload.visit(Parcours.HUB));
        Tutorial.onRecolte(col.colony(), player, true);
        Tutorial.onFilons(col.colony(), player);
        Tutorial.onRecrutement(col.colony(), player);

        final TutorialData.Colony entry = entry(helper, col);
        check(helper, entry.horsTuto(), "la colonie reste hors tuto");
        check(helper, entry.objectifs().isEmpty(), "aucun objectif coché, obtenu " + entry.objectifs());
        expect(helper, before, balance(helper, col), "aucune récompense");
        check(helper, entry.caissesEnAttente().isEmpty(), "aucune caisse");
        cleanUp(helper, col);
        helper.succeed();
    }
}
