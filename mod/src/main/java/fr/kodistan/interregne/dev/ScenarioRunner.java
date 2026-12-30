package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.production.Huts;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.walls.Walls;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Supplier;

/**
 * Dev-only gameplay checks, so production and economy can be verified without anyone playing.
 * <p>
 * Drop {@code scenario/request.properties} in the game directory, then open a world holding a colony (a copy: the
 * scenario changes it):
 * <pre>
 * scenario=restaurant   (see SCENARIOS)
 * ticks=24000           (optional: how long the game runs, 24000 = one Minecraft day)
 * every=2400            (optional: ticks between two lines of measures)
 * </pre>
 * The game is sprinted (run as fast as the machine allows), then {@code scenario/done.txt} holds the setup, the
 * measures over time and the PASS / FAIL lines.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ScenarioRunner
{
    /** The one scenario that follows the tutorial: every other one runs on colonies taken out of it. */
    private static final String TUTORIEL = "tutoriel";

    private static final Map<String, Supplier<Scenario>> SCENARIOS = Map.ofEntries(
      Map.entry("restaurant", () -> new RestaurantScenario(false)),
      Map.entry("restaurant-healthy", () -> new RestaurantScenario(true)),
      Map.entry("intendance", IntendanceScenario::new),
      Map.entry("apiary", ApiaryScenario::new),
      Map.entry("production", ProductionScenario::new),
      Map.entry("war", WarScenario::new),
      Map.entry("war-archers", () -> new WarScenario(2, 4)),
      Map.entry("wall-spawn", WallSpawnScenario::new),
      Map.entry("mur-route", WallRoadScenario::new),
      Map.entry("tourelles", TourelleScenario::new),
      Map.entry("garnison-crash", GarnisonCrashScenario::new),
      Map.entry("deplacement-coupure", DeplacementCoupureScenario::new),
      Map.entry("deplacement-mesure", DeplacementCoupureScenario.Mesure::new),
      Map.entry("deplacement-multi", DeplacementMultiScenario::new),
      Map.entry("guerre-correctifs", GuerreCorrectifsScenario::new),
      Map.entry("cite", CiteScenario::new),
      Map.entry("citemap", CiteMapScenario::new),
      Map.entry("graines", GrainesScenario::new),
      Map.entry("monde-pregen", MondePregen::new),
      Map.entry("cite-monde-vegetation", CiteMondeVegetation::new),
      Map.entry("ferme-champ", FarmFieldScenario::new),
      Map.entry("fermes-galerie", FarmGalleryScenario::new),
      Map.entry("tuto-monde", TutoMonde::new),
      Map.entry("terrain-accidente", TerrainAccidente::new),
      Map.entry("terrain-avant", TerrainAvant::new),
      Map.entry("ville-essai", VilleEssai::new),
      Map.entry("terrain-j1", TerrainJ1::new),
      Map.entry("territoire-mesure", TerritoireMesure::new),
      Map.entry("rivale-sites", RivaleSites::new),
      Map.entry("reseau", ReseauScenario::new),
      Map.entry("routes-villes", RouteVilles::new),
      Map.entry("rpg", RpgScenario::new));

    /**
     * The town hall level a scenario's orders need, raised before its setup: the test worlds' town halls are often at
     * level 1, and the server would refuse the order itself (the wall of {@code mur-route} needs the walls' level).
     * {@code hdv=N} in the request asks for another level.
     */
    private static final Map<String, Integer> TOWN_HALL_AT_LEAST = Map.of("mur-route", BuildingUnlocks.WALLS_LEVEL);

    /**
     * A scenario that runs on any world, a fresh one included: no colony is looked for (the colony passed to it is
     * null), and it may end before {@code ticks=}, which then only caps it.
     */
    public interface WithoutColony extends Scenario
    {
        default boolean needsColony()
        {
            return false;
        }

        /**
         * @return true once the scenario reached its end, so the verdict can be written.
         */
        boolean finished(ServerLevel level, long tick);
    }

    /** Colonies load their buildings a little after the world: wait this long before touching them. */
    private static final int WARMUP_TICKS = 200;

    private enum Phase
    {
        IDLE, WARMUP, RUN
    }

    private static Phase phase = Phase.IDLE;
    private static long ticks;
    private static String name;
    private static Scenario scenario;
    private static IColony colony;
    private static int duration;
    private static int every;
    private static long started;
    /** {@code stop=true}: the server shuts down once the report is written, so a headless run ends on its own. */
    private static boolean stopAfter;
    private static final List<String> report = new ArrayList<>();
    private static Properties requestKeys = new Properties();
    /** The wall refusal last sent before the run, to tell whether the scenario got one of its own. */
    private static String refusBefore = "";

    private ScenarioRunner()
    {
    }

    /**
     * @return the keys of the request being started, for a scenario that takes its own arguments (read when it is built).
     */
    static Properties request()
    {
        return requestKeys;
    }

    /** Vrai pendant un scénario (mise en route comprise) : un décor de test ne doit pas bouger tout seul (terrain.TerritoireLisse). */
    public static boolean actif()
    {
        return phase != Phase.IDLE;
    }

    private static Path dir(final MinecraftServer server)
    {
        return server.getServerDirectory().resolve("scenario");
    }

    @SubscribeEvent
    public static void onTick(final ServerTickEvent.Post event)
    {
        if (FMLEnvironment.production)
        {
            return;
        }
        final MinecraftServer server = event.getServer();
        ticks++;
        try
        {
            switch (phase)
            {
                case IDLE ->
                {
                    if (ticks % 20 == 0 && Files.exists(dir(server).resolve("request.properties")))
                    {
                        start(server);
                    }
                }
                case WARMUP -> warmup(server);
                case RUN -> run(server);
            }
        }
        catch (final Exception e)
        {
            InterregneMod.LOGGER.error("Scenario failed", e);
            report.add("ERROR " + e);
            finish(server);
        }
    }

    private static void start(final MinecraftServer server) throws IOException
    {
        final Path request = dir(server).resolve("request.properties");
        final Properties props = new Properties();
        try (var reader = Files.newBufferedReader(request, StandardCharsets.UTF_8))
        {
            props.load(reader);
        }
        Files.delete(request);
        Files.deleteIfExists(dir(server).resolve("done.txt"));
        report.clear();
        name = props.getProperty("scenario", "restaurant").trim();
        duration = Integer.parseInt(props.getProperty("ticks", "24000").trim());
        every = Integer.parseInt(props.getProperty("every", "2400").trim());
        stopAfter = Boolean.parseBoolean(props.getProperty("stop", "false").trim());
        requestKeys = props;
        final Supplier<Scenario> factory = SCENARIOS.get(name);
        if (factory == null)
        {
            report.add("ERROR unknown scenario " + name + ", known: " + SCENARIOS.keySet());
            finish(server);
            return;
        }
        scenario = factory.get();
        ticks = 0;
        phase = Phase.WARMUP;
    }

    private static void warmup(final MinecraftServer server)
    {
        if (ticks < WARMUP_TICKS)
        {
            return;
        }
        colony = null;
        if (!TUTORIEL.equals(name))
        {
            // Otherwise a colony of a test world would get the tutorial's faster sites and rewards, and the measures would drift
            for (final IColony existing : IColonyManager.getInstance().getAllColonies())
            {
                Tutorial.exempt(existing);
            }
        }
        final ServerLevel level;
        if (scenario instanceof WithoutColony free && !free.needsColony())
        {
            level = server.overworld();
            report.add("Scenario " + name + " without colony, " + duration + " ticks at most");
        }
        else
        {
            for (final IColony candidate : Huts.colonies())
            {
                colony = candidate;
                break;
            }
            if (colony == null || !(colony.getWorld() instanceof ServerLevel colonyLevel))
            {
                report.add("ERROR no loaded colony in this world");
                finish(server);
                return;
            }
            level = colonyLevel;
            report.add("Scenario " + name + " on colony " + colony.getName() + ", " + duration + " ticks (" + duration / 24000.0 + " day)");
        }
        report.add("-- setup");
        raiseTownHall();
        refusBefore = Walls.dernierRefus();
        report.addAll(scenario.setup(colony, level));
        report.add("-- measures (tick: ...)");
        report.add("0: " + scenario.snapshot(colony, level));
        server.tickRateManager().requestGameToSprint(duration + 20);
        started = System.currentTimeMillis();
        ticks = 0;
        phase = Phase.RUN;
    }

    private static void run(final MinecraftServer server)
    {
        final ServerLevel level = colony != null ? (ServerLevel) colony.getWorld() : server.overworld();
        scenario.tick(colony, level, ticks);
        final boolean ended = ticks >= duration || scenario instanceof WithoutColony free && free.finished(level, ticks);
        if (ticks % every == 0 || ended)
        {
            report.add(ticks + ": " + scenario.snapshot(colony, level));
        }
        if (!ended)
        {
            return;
        }
        server.tickRateManager().stopSprinting();
        report.add("-- verdict (ran in " + (System.currentTimeMillis() - started) / 1000 + " s real time)");
        report.addAll(scenario.verdict(colony, level));
        // The refusal goes to the scenario's stand-in player, whom nobody reads: written here, a FAIL says why
        final String refus = Walls.dernierRefus();
        if (!refus.equals(refusBefore))
        {
            report.add("wall order refused by the server: " + refus);
            InterregneMod.LOGGER.warn("Scenario {}: wall order refused by the server: {}", name, refus);
        }
        finish(server);
    }

    private static void raiseTownHall()
    {
        final String asked = requestKeys.getProperty("hdv");
        final Integer wanted = asked != null ? Integer.valueOf(asked.trim()) : TOWN_HALL_AT_LEAST.get(name);
        if (wanted == null || colony == null)
        {
            return;
        }
        final var townHall = colony.getBuildingManager().getTownHall();
        if (townHall == null)
        {
            report.add("no town hall to raise to level " + wanted);
            return;
        }
        final int was = townHall.getBuildingLevel();
        if (was < wanted)
        {
            townHall.setBuildingLevel(wanted);
            report.add("town hall raised from level " + was + " to " + wanted + " (the scenario's orders need it)");
        }
    }

    private static void finish(final MinecraftServer server)
    {
        phase = Phase.IDLE;
        if (server.tickRateManager().isSprinting())
        {
            server.tickRateManager().stopSprinting();
        }
        try
        {
            Files.createDirectories(dir(server));
            Files.write(dir(server).resolve("done.txt"), report, StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("Scenario could not write its report", e);
        }
        InterregneMod.LOGGER.info("Scenario done: {}", report.isEmpty() ? "" : report.getLast());
        if (stopAfter && server.isDedicatedServer())
        {
            stopAfter = false;
            server.halt(false);
        }
    }
}
