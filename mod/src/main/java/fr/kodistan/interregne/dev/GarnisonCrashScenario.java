package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.garrison.Garrison;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Soldiers sent to war and a server that crashes ({@code scenario=garnison-crash}, on {@code runServer}, run again and
 * again by {@code tools/garnison_crash.sh} until {@code done.txt} appears). Each run checks what the previous one left,
 * then plays the next step and kills the JVM the hard way ({@link Runtime#halt}: no {@code ServerStoppingEvent}, no last
 * save), as a crash or a {@code taskkill /F} does. Each step starts from {@link #GUARDS} légionnaires, saved, then:
 * <ol>
 *   <li>{@code depart-sauve}: they leave for a war, the world is saved, crash: they must be back after the restart;</li>
 *   <li>{@code depart-sans-sauve}: they leave, crash before any save: the save still has them, none more appear;</li>
 *   <li>{@code retour-sauve}: they leave, saved, come back home, saved again, crash: no one doubled;</li>
 *   <li>{@code retour-sans-sauve}: they leave, saved, come back, crash before the save: back once, not twice;</li>
 *   <li>{@code mort-sauve}: they leave, saved, one falls in the assault, the others come back, saved, crash: one fewer.</li>
 * </ol>
 * {@code etapes=} picks the steps (all by default).
 */
public class GarnisonCrashScenario implements Scenario
{
    static final int GUARDS = 3;
    private static final int LEVEL = 3;
    private static final String STATE = "garnison-crash.state";
    private static final List<String> ALL = List.of("depart-sauve", "depart-sans-sauve", "retour-sauve", "retour-sans-sauve", "mort-sauve");

    private final List<String> verdicts = new ArrayList<>();

    @Override
    public List<String> setup(final IColony colony, final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        final Path dir = server.getServerDirectory().resolve("scenario");
        final Path state = dir.resolve(STATE);
        final Properties props = new Properties();
        final List<String> lines = new ArrayList<>();
        try
        {
            if (Files.exists(state))
            {
                try (var reader = Files.newBufferedReader(state, StandardCharsets.UTF_8))
                {
                    props.load(reader);
                }
            }
            final List<String> steps = props.containsKey("etapes") ? List.of(props.getProperty("etapes").split(","))
              : List.of(ScenarioRunner.request().getProperty("etapes", String.join(",", ALL)).split(","));
            int next = Integer.parseInt(props.getProperty("next", "0"));
            for (int i = 0; props.containsKey("verdict." + i); i++)
            {
                verdicts.add(props.getProperty("verdict." + i));
            }
            if (props.containsKey("expected"))
            {
                // What the previous run left: the restart happened between these two runs
                final int expected = Integer.parseInt(props.getProperty("expected"));
                final int roster = Garrison.available(server, colony, Garrison.LEGIONNAIRE);
                final int towers = Garrison.count(colony, Garrison.LEGIONNAIRE);
                final String step = steps.get(next - 1);
                final String line = (roster == expected && towers == expected ? "PASS " : "FAIL ") + step + " : " + roster
                  + " légionnaire(s) dans la garnison, " + towers + " dans les tours, attendu " + expected;
                verdicts.add(line);
                props.setProperty("verdict." + (verdicts.size() - 1), line);
                props.remove("expected");
            }
            if (next >= steps.size())
            {
                Files.deleteIfExists(state);
                lines.add("all steps done");
                return lines;
            }
            final String step = steps.get(next).trim();
            final int expected = play(server, colony, step, lines);
            props.setProperty("etapes", String.join(",", steps));
            props.setProperty("next", Integer.toString(next + 1));
            props.setProperty("expected", Integer.toString(expected));
            Files.createDirectories(dir);
            try (var writer = Files.newBufferedWriter(state, StandardCharsets.UTF_8))
            {
                props.store(writer, null);
            }
            // The next run picks the scenario up again
            Files.writeString(dir.resolve("request.properties"), "scenario=garnison-crash\nticks=20\nevery=20\nstop=true\n", StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            throw new IllegalStateException("scenario state: " + e);
        }
        InterregneMod.LOGGER.info("[garnison-crash] {} : crash simulé (halt)", lines);
        Runtime.getRuntime().halt(3);
        return lines;
    }

    /**
     * Plays one step up to the crash.
     *
     * @return the légionnaires the garrison must hold after the restart
     */
    private static int play(final MinecraftServer server, final IColony colony, final String step, final List<String> lines)
    {
        prepare(server, colony);
        topUp(server, colony);
        save(server);
        lines.add(step + " : " + Garrison.available(server, colony, Garrison.LEGIONNAIRE) + " légionnaire(s) au départ");
        final List<Integer> left = Garrison.depart(server, colony, Garrison.LEGIONNAIRE, GUARDS);
        switch (step)
        {
            case "depart-sauve" -> save(server);
            case "depart-sans-sauve" ->
            {
            }
            case "retour-sauve", "retour-sans-sauve" ->
            {
                save(server);
                for (final int troopLevel : left)
                {
                    Garrison.welcomeBack(server, colony, Garrison.LEGIONNAIRE, troopLevel);
                }
                if (step.equals("retour-sauve"))
                {
                    save(server);
                }
            }
            case "mort-sauve" ->
            {
                save(server);
                Garrison.fallen(server, colony, Garrison.LEGIONNAIRE, left.get(0));
                for (int i = 1; i < left.size(); i++)
                {
                    Garrison.welcomeBack(server, colony, Garrison.LEGIONNAIRE, left.get(i));
                }
                save(server);
                return GUARDS - 1;
            }
            default -> throw new IllegalStateException("unknown step " + step);
        }
        return GUARDS;
    }

    /** A combat academy to give the troops their level, a barracks to house them. */
    private static void prepare(final MinecraftServer server, final IColony colony)
    {
        if (Garrison.troopLevel(colony, Garrison.LEGIONNAIRE) < LEVEL)
        {
            command(server, "garnison poser " + colony.getID() + " academie " + LEVEL);
        }
        if (Garrison.cap(colony) < GUARDS)
        {
            command(server, "garnison poser " + colony.getID() + " caserne 5");
        }
        if (Garrison.cap(colony) < GUARDS)
        {
            throw new IllegalStateException("only " + Garrison.cap(colony) + " places in the garrison");
        }
    }

    private static void topUp(final MinecraftServer server, final IColony colony)
    {
        for (int i = Garrison.available(server, colony, Garrison.LEGIONNAIRE); i < GUARDS; i++)
        {
            if (!Garrison.welcomeBack(server, colony, Garrison.LEGIONNAIRE, LEVEL))
            {
                throw new IllegalStateException("no room for a légionnaire");
            }
        }
    }

    private static void command(final MinecraftServer server, final String command)
    {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    /** What an autosave does: every level, its chunks and its saved data, written to disk now. */
    private static void save(final MinecraftServer server)
    {
        server.saveEverything(true, true, true);
    }

    @Override
    public String snapshot(final IColony colony, final ServerLevel level)
    {
        return "légionnaires " + Garrison.available(level.getServer(), colony, Garrison.LEGIONNAIRE);
    }

    @Override
    public List<String> verdict(final IColony colony, final ServerLevel level)
    {
        return verdicts;
    }
}
