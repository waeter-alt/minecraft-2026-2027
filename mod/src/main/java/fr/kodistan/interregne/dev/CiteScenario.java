package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.cite.CiteGenerator;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds the imperial city in a fresh world (the Cite_test test world): the whole generation, asynchronous so the
 * server keeps ticking, then the rules of a test world (noon, no weather, no monsters, spawn in front of the south gate).
 * <p>
 * Run by {@code mod/tools/cite_test_world.sh}, which writes the server.properties of a new flat world whose surface is
 * at Y -40, then {@code runServer}: the river level passed to the generator is -42, so the ground outside the city meets
 * the world's own ground. On any other ground the fade would pour a wall of water at the edge of the zone, so the
 * scenario refuses to generate there.
 */
public final class CiteScenario implements ScenarioRunner.WithoutColony
{
    private static final int X = 3000;
    private static final int RIVER_Y = -42;
    private static final int Z = 0;
    /** In front of the south gate, on the axis (cite-b1-conception.md, risk R9). */
    private static final int SPAWN_Z = 138;
    /** Top block of the flat world written by tools/cite_test_world.sh. */
    private static final int WORLD_GROUND_Y = -40;
    /** Well outside the generated zone (1081 blocks wide around X), where the world's own ground is untouched. */
    private static final int OUTSIDE_X = X + 1000;

    private final List<String> messages = new ArrayList<>();
    private boolean launched;

    @Override
    public List<String> setup(final IColony colony, final ServerLevel level)
    {
        final List<String> lines = new ArrayList<>();
        final MinecraftServer server = level.getServer();
        for (final String command : List.of(
          "gamerule doDaylightCycle false",
          "time set 6000",
          "gamerule doWeatherCycle false",
          "weather clear",
          "gamerule doMobSpawning false",
          "gamerule doPatrolSpawning false",
          "gamerule doTraderSpawning false",
          "gamerule doInsomnia false",
          "gamerule spawnRadius 0",
          "difficulty peaceful"))
        {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
            lines.add(command);
        }
        level.getChunk(OUTSIDE_X >> 4, Z >> 4);
        final int ground = level.getHeight(Heightmap.Types.WORLD_SURFACE, OUTSIDE_X, Z) - 1;
        if (ground != WORLD_GROUND_Y)
        {
            lines.add(check("sol du monde en Y " + WORLD_GROUND_Y + " (trouvé : Y " + ground
              + ") : monde plat de mod/tools/cite_test_world.sh requis, génération refusée", false));
            return lines;
        }
        final String generate = "interregne cite generer tout " + X + " " + RIVER_Y + " " + Z;
        server.getCommands().performPrefixedCommand(source(server, level), generate);
        launched = generatorRunning();
        lines.add(generate + (launched ? " (lancée, asynchrone)" : " (NON lancée)"));
        return lines;
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return !generatorRunning();
    }

    @Override
    public String snapshot(final IColony colony, final ServerLevel level)
    {
        return (generatorRunning() ? "génération en cours" : "génération finie") + ", " + messages.size() + " messages";
    }

    @Override
    public List<String> verdict(final IColony colony, final ServerLevel level)
    {
        final List<String> lines = new ArrayList<>();
        lines.add("-- messages du générateur");
        messages.forEach(m -> lines.add("  " + m));
        final boolean failed = messages.stream().anyMatch(m -> m.contains("échoué"));
        final boolean done = messages.stream().anyMatch(m -> m.contains("terminée"));
        lines.add(check("génération lancée", launched));
        lines.add(check("génération terminée sans échec", done && !failed && !generatorRunning()));

        level.getChunk(X >> 4, SPAWN_Z >> 4);
        final int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, X, SPAWN_Z);
        final BlockPos spawn = new BlockPos(X, ground, SPAWN_Z);
        level.setDefaultSpawnPos(spawn, 180.0F);
        lines.add(check("point d'apparition devant la porte sud " + spawn.toShortString(), level.getSharedSpawnPos().equals(spawn)));

        final int fountainTop = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, X, Z);
        lines.add(check("la place est construite (sommet en " + X + " " + Z + " : Y " + fountainTop + ")", fountainTop > RIVER_Y));

        lines.add(check("midi fixe, ni météo ni monstres",
          !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT)
          && !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE)
          && !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING)));
        lines.add(check("commandes activées dans level.dat (monde de test visité en créatif)", allowCommands(level.getServer())));
        level.getServer().saveEverything(false, true, true);
        return lines;
    }

    /** Collects what the generator says (its end, or its failure), which the default console source would only log. */
    /**
     * Un serveur dédié crée le monde avec allowCommands=false, et PrimaryLevelData n'a pas de setter : sans cette
     * réécriture, le monde publié refuse les commandes en solo (docs : feedback « visit world creative + commands »).
     */
    private static boolean allowCommands(final MinecraftServer server)
    {
        try
        {
            final java.lang.reflect.Field field = net.minecraft.world.level.storage.PrimaryLevelData.class.getDeclaredField("settings");
            field.setAccessible(true);
            final net.minecraft.world.level.storage.PrimaryLevelData data = (net.minecraft.world.level.storage.PrimaryLevelData) server.getWorldData();
            final net.minecraft.world.level.LevelSettings old = (net.minecraft.world.level.LevelSettings) field.get(data);
            if (!old.allowCommands())
            {
                field.set(data, new net.minecraft.world.level.LevelSettings(old.levelName(), old.gameType(), old.hardcore(), old.difficulty(),
                  true, old.gameRules(), old.getDataConfiguration(), old.getLifecycle()));
            }
            return data.isAllowCommands();
        }
        catch (final ReflectiveOperationException | ClassCastException e)
        {
            return false;
        }
    }

    private CommandSourceStack source(final MinecraftServer server, final ServerLevel level)
    {
        final CommandSource collector = new CommandSource()
        {
            @Override
            public void sendSystemMessage(final Component component)
            {
                messages.add(component.getString());
            }

            @Override
            public boolean acceptsSuccess()
            {
                return true;
            }

            @Override
            public boolean acceptsFailure()
            {
                return true;
            }

            @Override
            public boolean shouldInformAdmins()
            {
                return false;
            }
        };
        return server.createCommandSourceStack().withSource(collector).withLevel(level).withPermission(4);
    }

    /** CiteGenerator keeps its running job private; reading it here avoids widening its API for a dev tool. */
    private static boolean generatorRunning()
    {
        try
        {
            final Field job = CiteGenerator.class.getDeclaredField("job");
            job.setAccessible(true);
            return job.get(null) != null;
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("CiteGenerator.job introuvable", e);
        }
    }

    private static String check(final String what, final boolean pass)
    {
        return (pass ? "PASS " : "FAIL ") + what;
    }
}
