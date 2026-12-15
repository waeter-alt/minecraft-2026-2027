package fr.kodistan.interregne.dev.gametest;

import com.google.common.reflect.TypeToken;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.workerbuildings.ITownHall;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.eventbus.events.colony.buildings.BuildingConstructionModEvent;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.core.colony.workorders.AbstractWorkOrder;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.BuildingRelaisCommercial;
import fr.kodistan.interregne.rpg.RpgCompat;
import fr.kodistan.interregne.rpg.xp.ChantiersGratuits;
import fr.kodistan.interregne.rpg.xp.XpColonie;
import fr.kodistan.interregne.rpg.xp.XpPuffish;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.puffish.skillsmod.api.Category;
import net.puffish.skillsmod.api.Experience;
import net.puffish.skillsmod.api.SkillsAPI;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Each colony XP source on the real Pufferfish's Skills (docs/rpg-xp.md): run with {@code ./gradlew runGameTestServer},
 * whose mods folder holds Puffish and Skill Tree. Colonies are stand-ins with real ranks; buildings go through the real
 * MineColonies construction event, so the subscription of XpColonieEvents is proven too. Roads and sieges are called at
 * their entry points, as in InfluenceSourcesTests: no real 10-minute siege. The presence sampling is the pure
 * {@code XpColonie.present}, covered by JUnit.
 * <p>
 * The recipients are fake players, which are not in the player list the XP code reads: each test puts them there only
 * for the synchronous call, inside one tick, so nothing else on the server ever sees them.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class XpColonieTests
{
    private static final Rank OWNER = new Rank(IPermissions.OWNER_RANK_ID, "Owner", false, true);
    private static final Rank OFFICER = new Rank(IPermissions.OFFICER_RANK_ID, "Officer", false, true);
    private static final Rank NEUTRAL = new Rank(IPermissions.NEUTRAL_RANK_ID, "Neutral", false, true);
    private static final Rank HOSTILE = new Rank(IPermissions.HOSTILE_RANK_ID, "Hostile", false, true);

    /**
     * Their own batch: in defaultBatch these seven small rooms reshuffled its grid, and PalaisTests.theMoundGrowsWithTheTreasury
     * then found a neighbouring test's stray block in its crown column from the first tick. They place no block themselves.
     */
    private static final String LOT = "xpColonie";

    private XpColonieTests()
    {
    }

    // ---- stand-ins --------------------------------------------------------------------------------------------------

    /** Any MineColonies interface, every call answered with nothing (a nested interface answered by another stand-in). */
    @SuppressWarnings("unchecked")
    private static <T> T stub(final Class<T> type)
    {
        return (T) Proxy.newProxyInstance(XpColonieTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> defaut(proxy, method, args));
    }

    private static Object defaut(final Object proxy, final Method method, final Object[] args)
    {
        final Class<?> returned = method.getReturnType();
        return switch (method.getName())
        {
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> "stand-in " + method.getDeclaringClass().getSimpleName();
            default -> returned == boolean.class ? false
              : returned == int.class ? 0 : returned == long.class ? 0L : returned == double.class ? 0.0 : returned == float.class ? 0f
              : returned == List.class ? List.of()
              // A real building's constructor sets up its request data store through these
              : returned == IToken.class ? StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN)
              : args != null && args.length > 1 && args[args.length - 1] instanceof TypeToken<?> token && token.getRawType().isInterface()
                ? stub(token.getRawType())
              : returned.isInterface() && returned.getName().startsWith("com.minecolonies") ? stub(returned) : null;
        };
    }

    /** A colony whose players hold the given ranks; anyone else is neutral, as in MineColonies. */
    private static IColony colonie(final GameTestHelper helper, final int id, final Map<UUID, Rank> rangs)
    {
        final IPermissions permissions = (IPermissions) Proxy.newProxyInstance(XpColonieTests.class.getClassLoader(), new Class<?>[] {IPermissions.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "getRank" -> args[0] instanceof UUID uuid ? rangs.getOrDefault(uuid, NEUTRAL) : defaut(proxy, method, args);
              case "getRankHostile" -> HOSTILE;
              case "getRankNeutral" -> NEUTRAL;
              case "getRankOwner" -> OWNER;
              case "getRankOfficer" -> OFFICER;
              default -> defaut(proxy, method, args);
          });
        return (IColony) Proxy.newProxyInstance(XpColonieTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> id;
            case "getDimension" -> Level.OVERWORLD;
            case "getWorld" -> helper.getLevel();
            case "getName", "toString" -> "colonie-test-xp-" + id;
            case "getPermissions" -> permissions;
            case "hashCode" -> id;
            case "equals" -> proxy == args[0];
            default -> defaut(proxy, method, args);
        });
    }

    /** A building of {@code colonie} (a town hall if asked), only what the construction event and its handler read. */
    private static IBuilding batiment(final IColony colonie, final BlockPos pos, final boolean hotelDeVille)
    {
        final Class<?> type = hotelDeVille ? ITownHall.class : IBuilding.class;
        return (IBuilding) Proxy.newProxyInstance(XpColonieTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> switch (method.getName())
        {
            case "getColony" -> colonie;
            case "getPosition", "getID" -> pos;
            default -> defaut(proxy, method, args);
        });
    }

    /** A finished job as InstantBuilder hands it to the event: its type, position and level reached. */
    private static WorkOrderBuilding ordre(final WorkOrderType type, final BlockPos pos, final int niveau) throws ReflectiveOperationException
    {
        final WorkOrderBuilding ordre = new WorkOrderBuilding();
        champ("workOrderType").set(ordre, type);
        champ("location").set(ordre, pos);
        champ("targetLevel").set(ordre, niveau);
        champ("currentLevel").set(ordre, Math.max(0, niveau - 1));
        return ordre;
    }

    private static Field champ(final String nom) throws NoSuchFieldException
    {
        final Field field = AbstractWorkOrder.class.getDeclaredField(nom);
        field.setAccessible(true);
        return field;
    }

    /** What InstantBuilder does at the end of a job: the real MineColonies event on its real bus. */
    private static void chantierTermine(final IBuilding batiment, final WorkOrderType type, final BlockPos pos, final int niveau) throws ReflectiveOperationException
    {
        IMinecoloniesAPI.getInstance().getEventBus().post(new BuildingConstructionModEvent(batiment, ordre(type, pos, niveau)));
    }

    // ---- players and their XP ---------------------------------------------------------------------------------------

    /** Both Skill Tree categories with their experience, or a failed test if Puffish or Skill Tree is missing. */
    private static List<Experience> experiences(final GameTestHelper helper)
    {
        if (!RpgCompat.puffishSkills())
        {
            helper.fail("Pufferfish's Skills absent du dossier run/gametest/mods (lignes gametest de env/mods.txt, puis syncEnv)");
            return List.of();
        }
        final List<Experience> experiences = new ArrayList<>();
        for (final ResourceLocation id : XpPuffish.CATEGORIES)
        {
            final var categorie = SkillsAPI.getCategory(id);
            if (categorie.isEmpty() || categorie.get().getExperience().isEmpty())
            {
                helper.fail("catégorie " + id + " introuvable ou sans expérience : Skill Tree RPG pas chargé ?");
                return List.of();
            }
            experiences.add(categorie.get().getExperience().get());
        }
        return experiences;
    }

    /** A fake player with both trees unlocked (a locked tree is skipped on purpose by XpPuffish). */
    private static ServerPlayer joueur(final GameTestHelper helper, final String nom)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), nom));
        for (final ResourceLocation id : XpPuffish.CATEGORIES)
        {
            SkillsAPI.getCategory(id).ifPresent(c -> c.unlock(player));
        }
        return player;
    }

    /** XP gained in each tree since {@code avant}. */
    private record Suivi(List<Experience> experiences, Map<ServerPlayer, int[]> avant)
    {
        static Suivi de(final List<Experience> experiences, final ServerPlayer... joueurs)
        {
            final Map<ServerPlayer, int[]> avant = new HashMap<>();
            for (final ServerPlayer joueur : joueurs)
            {
                avant.put(joueur, totaux(experiences, joueur));
            }
            return new Suivi(experiences, avant);
        }

        private static int[] totaux(final List<Experience> experiences, final ServerPlayer joueur)
        {
            final int[] totaux = new int[experiences.size()];
            for (int i = 0; i < totaux.length; i++)
            {
                totaux[i] = experiences.get(i).getTotal(joueur);
            }
            return totaux;
        }

        /** Fails unless {@code joueur} gained exactly {@code attendu} in every tree. */
        boolean verifier(final GameTestHelper helper, final ServerPlayer joueur, final int attendu, final String quoi)
        {
            final int[] apres = totaux(experiences, joueur);
            final int[] debut = avant.get(joueur);
            for (int i = 0; i < apres.length; i++)
            {
                if (apres[i] - debut[i] != attendu)
                {
                    helper.fail(quoi + " : " + XpPuffish.CATEGORIES.get(i) + " +" + (apres[i] - debut[i]) + ", attendu +" + attendu);
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * Runs {@code action} with {@code joueurs} in the server's player list, as if connected, and takes them out right
     * after, even on failure. Synchronous: no tick passes while they are listed.
     */
    private static void connectes(final MinecraftServer server, final List<ServerPlayer> joueurs, final Action action) throws Exception
    {
        final PlayerList liste = server.getPlayerList();
        // getPlayers() is read-only under NeoForge: the backing fields are filled directly
        final Field champListe = PlayerList.class.getDeclaredField("players");
        final Field champUuid = PlayerList.class.getDeclaredField("playersByUUID");
        champListe.setAccessible(true);
        champUuid.setAccessible(true);
        @SuppressWarnings("unchecked") final List<ServerPlayer> joueursListe = (List<ServerPlayer>) champListe.get(liste);
        @SuppressWarnings("unchecked") final Map<UUID, ServerPlayer> parUuid = (Map<UUID, ServerPlayer>) champUuid.get(liste);
        try
        {
            for (final ServerPlayer joueur : joueurs)
            {
                joueursListe.add(joueur);
                parUuid.put(joueur.getUUID(), joueur);
            }
            action.run();
        }
        finally
        {
            for (final ServerPlayer joueur : joueurs)
            {
                joueursListe.remove(joueur);
                parUuid.remove(joueur.getUUID(), joueur);
            }
        }
    }

    @FunctionalInterface
    private interface Action
    {
        void run() throws Exception;
    }

    private static void check(final GameTestHelper helper, final boolean ok, final String what)
    {
        if (!ok)
        {
            helper.fail(what);
        }
    }

    // ---- the sources ------------------------------------------------------------------------------------------------

    /** Town hall reaching level 2: +500 in both trees for a member, nothing for an outsider nor for a listed hostile. */
    @GameTest(template = "empty", batch = LOT)
    public static void hotelDeVilleNiveau2(final GameTestHelper helper) throws Exception
    {
        final List<Experience> experiences = experiences(helper);
        if (experiences.isEmpty())
        {
            return;
        }
        final ServerPlayer membre = joueur(helper, "xp-membre");
        final ServerPlayer etranger = joueur(helper, "xp-etranger");
        final ServerPlayer hostile = joueur(helper, "xp-hostile");
        final IColony colonie = colonie(helper, 9601, Map.of(membre.getUUID(), OWNER, hostile.getUUID(), HOSTILE));
        final BlockPos pos = new BlockPos(9601, 64, 0);
        final Suivi suivi = Suivi.de(experiences, membre, etranger, hostile);

        connectes(helper.getLevel().getServer(), List.of(membre, etranger, hostile),
          () -> chantierTermine(batiment(colonie, pos, true), WorkOrderType.UPGRADE, pos, 2));

        final int attendu = Config.XP_COLONIE_HDV_PAR_NIVEAU.get() * 2;
        check(helper, attendu == 500, "montant par défaut : hôtel de ville niveau 2 = 500, config donne " + attendu);
        if (suivi.verifier(helper, membre, attendu, "membre, hôtel de ville niveau 2")
          && suivi.verifier(helper, etranger, 0, "non-membre")
          && suivi.verifier(helper, hostile, 0, "joueur inscrit hostile"))
        {
            helper.succeed();
        }
    }

    /** A hut reaching level 3: +90 for an officer. */
    @GameTest(template = "empty", batch = LOT)
    public static void hutteNiveau3(final GameTestHelper helper) throws Exception
    {
        final List<Experience> experiences = experiences(helper);
        if (experiences.isEmpty())
        {
            return;
        }
        final ServerPlayer officier = joueur(helper, "xp-officier");
        final IColony colonie = colonie(helper, 9602, Map.of(officier.getUUID(), OFFICER));
        final BlockPos pos = new BlockPos(9602, 64, 0);
        final Suivi suivi = Suivi.de(experiences, officier);

        connectes(helper.getLevel().getServer(), List.of(officier), () -> chantierTermine(batiment(colonie, pos, false), WorkOrderType.UPGRADE, pos, 3));

        final int attendu = Config.XP_COLONIE_BATIMENT_PAR_NIVEAU.get() * 3;
        check(helper, attendu == 90, "montant par défaut : hutte niveau 3 = 90, config donne " + attendu);
        if (suivi.verifier(helper, officier, attendu, "hutte niveau 3"))
        {
            helper.succeed();
        }
    }

    /** The same hut raised for free (creative, or no player): marked by InstantBuilder, it gives nothing, and the mark is spent. */
    @GameTest(template = "empty", batch = LOT)
    public static void hutteGratuiteRienNeRapporte(final GameTestHelper helper) throws Exception
    {
        final List<Experience> experiences = experiences(helper);
        if (experiences.isEmpty())
        {
            return;
        }
        final ServerPlayer membre = joueur(helper, "xp-gratuit");
        final IColony colonie = colonie(helper, 9603, Map.of(membre.getUUID(), OWNER));
        final BlockPos pos = new BlockPos(9603, 64, 0);
        final Suivi suivi = Suivi.de(experiences, membre);

        ChantiersGratuits.marquer(colonie, pos);
        connectes(helper.getLevel().getServer(), List.of(membre), () -> chantierTermine(batiment(colonie, pos, false), WorkOrderType.BUILD, pos, 3));

        if (!suivi.verifier(helper, membre, 0, "hutte niveau 3 gratuite"))
        {
            return;
        }
        check(helper, !ChantiersGratuits.consommer(colonie, pos), "la marque du chantier gratuit doit être consommée par l'événement");
        helper.succeed();
    }

    /** A repair is not a construction: nothing. */
    @GameTest(template = "empty", batch = LOT)
    public static void reparationRienNeRapporte(final GameTestHelper helper) throws Exception
    {
        final List<Experience> experiences = experiences(helper);
        if (experiences.isEmpty())
        {
            return;
        }
        final ServerPlayer membre = joueur(helper, "xp-reparation");
        final IColony colonie = colonie(helper, 9604, Map.of(membre.getUUID(), OWNER));
        final BlockPos pos = new BlockPos(9604, 64, 0);
        final Suivi suivi = Suivi.de(experiences, membre);

        connectes(helper.getLevel().getServer(), List.of(membre), () -> chantierTermine(batiment(colonie, pos, false), WorkOrderType.REPAIR, pos, 3));

        if (suivi.verifier(helper, membre, 0, "réparation"))
        {
            helper.succeed();
        }
    }

    /** An alliance road finished: +200 to the members of each colony, once for a player in both, nothing for an outsider. */
    @GameTest(template = "empty", batch = LOT)
    public static void routeAllianceLesDeuxColonies(final GameTestHelper helper) throws Exception
    {
        final List<Experience> experiences = experiences(helper);
        if (experiences.isEmpty())
        {
            return;
        }
        final ServerPlayer membreA = joueur(helper, "xp-route-a");
        final ServerPlayer membreB = joueur(helper, "xp-route-b");
        final ServerPlayer lesDeux = joueur(helper, "xp-route-ab");
        final ServerPlayer etranger = joueur(helper, "xp-route-x");
        final IColony a = colonie(helper, 9605, Map.of(membreA.getUUID(), OWNER, lesDeux.getUUID(), OFFICER));
        final IColony b = colonie(helper, 9606, Map.of(membreB.getUUID(), OWNER, lesDeux.getUUID(), OFFICER));
        final Suivi suivi = Suivi.de(experiences, membreA, membreB, lesDeux, etranger);
        final int[] gagnants = {-1};

        // The very call AllianceRoad makes when the road is done
        connectes(helper.getLevel().getServer(), List.of(membreA, membreB, lesDeux, etranger),
          () -> gagnants[0] = XpColonie.gagner(helper.getLevel().getServer(), XpColonie.Source.ROUTE, 0, a, b));

        final int attendu = Config.XP_COLONIE_ROUTE.get();
        check(helper, attendu == 200, "montant par défaut : route = 200, config donne " + attendu);
        check(helper, gagnants[0] == 3, "3 joueurs récompensés, pas " + gagnants[0]);
        if (suivi.verifier(helper, membreA, attendu, "membre de A")
          && suivi.verifier(helper, membreB, attendu, "membre de B")
          && suivi.verifier(helper, lesDeux, attendu, "membre des deux, compté une fois")
          && suivi.verifier(helper, etranger, 0, "non-membre"))
        {
            helper.succeed();
        }
    }

    /** A Relais commercial built: exactly +200 (the relais amount instead of the building one, never 230); its level 2 is a building again. */
    @GameTest(template = "empty", batch = LOT)
    public static void relaisNiveau1DeuxCentsExactement(final GameTestHelper helper) throws Exception
    {
        final List<Experience> experiences = experiences(helper);
        if (experiences.isEmpty())
        {
            return;
        }
        final ServerPlayer membre = joueur(helper, "xp-relais");
        final IColony colonie = colonie(helper, 9607, Map.of(membre.getUUID(), OWNER));
        final BlockPos pos = new BlockPos(9607, 64, 0);
        final IBuilding relais = new BuildingRelaisCommercial(colonie, pos);
        final MinecraftServer server = helper.getLevel().getServer();
        final Suivi niveau1 = Suivi.de(experiences, membre);

        connectes(server, List.of(membre), () -> chantierTermine(relais, WorkOrderType.BUILD, pos, 1));

        final int attendu = Config.XP_COLONIE_RELAIS.get();
        check(helper, attendu == 200, "montant par défaut : relais = 200, config donne " + attendu);
        if (!niveau1.verifier(helper, membre, attendu, "relais niveau 1"))
        {
            return;
        }
        final Suivi niveau2 = Suivi.de(experiences, membre);
        connectes(server, List.of(membre), () -> chantierTermine(relais, WorkOrderType.UPGRADE, pos, 2));
        if (niveau2.verifier(helper, membre, Config.XP_COLONIE_BATIMENT_PAR_NIVEAU.get() * 2, "relais niveau 2, règle bâtiment"))
        {
            helper.succeed();
        }
    }

    /** A siege won: +400 to the winning side's presents; a connected player of the losing side gets nothing. */
    @GameTest(template = "empty", batch = LOT)
    public static void siegeGagneSeulsLesVainqueurs(final GameTestHelper helper) throws Exception
    {
        final List<Experience> experiences = experiences(helper);
        if (experiences.isEmpty())
        {
            return;
        }
        final ServerPlayer vainqueur1 = joueur(helper, "xp-siege-v1");
        final ServerPlayer vainqueur2 = joueur(helper, "xp-siege-v2");
        final ServerPlayer perdant = joueur(helper, "xp-siege-p");
        final Suivi suivi = Suivi.de(experiences, vainqueur1, vainqueur2, perdant);
        final int[] gagnants = {-1};

        // What WarAssaults hands over at a victory point: the winning side's sampled presents only
        connectes(helper.getLevel().getServer(), List.of(vainqueur1, vainqueur2, perdant),
          () -> gagnants[0] = XpColonie.siegeGagne(helper.getLevel().getServer(), Set.of(vainqueur1.getUUID(), vainqueur2.getUUID())));

        final int attendu = Config.XP_COLONIE_SIEGE.get();
        check(helper, attendu == 400, "montant par défaut : siège = 400, config donne " + attendu);
        check(helper, gagnants[0] == 2, "2 vainqueurs récompensés, pas " + gagnants[0]);
        if (suivi.verifier(helper, vainqueur1, attendu, "vainqueur 1")
          && suivi.verifier(helper, vainqueur2, attendu, "vainqueur 2")
          && suivi.verifier(helper, perdant, 0, "perdant connecté"))
        {
            helper.succeed();
        }
    }
}
