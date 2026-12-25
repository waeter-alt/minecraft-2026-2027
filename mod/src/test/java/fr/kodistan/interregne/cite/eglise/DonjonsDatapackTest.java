package fr.kodistan.interregne.cite.eglise;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Luca's dungeons as mod/tools/donjons_datapack.py puts them in the mod: every command of a dungeon runs in its own
 * dimension, no selector sees the city's players, no game rule touches the whole server, and the last step of each pose
 * marks it done for {@link DonjonInstances}.
 */
class DonjonsDatapackTest
{
    private static final Pattern SELECTOR = Pattern.compile("@[aeprn](?![a-zA-Z0-9_])(\\[)?");

    @Test
    void chaqueCommandeResteDansSonDonjon() throws IOException
    {
        final Path functions = modDir().resolve("src/main/resources/data/atelier/function");
        final List<String> wrong = new ArrayList<>();
        int checked = 0;
        try (Stream<Path> files = Files.list(functions))
        {
            for (final Path file : files.toList())
            {
                final String name = file.getFileName().toString();
                final String dimension = name.startsWith("suspendu_") ? "interregne:donjon_1" : name.startsWith("station_") ? "interregne:donjon_2" : null;
                if (dimension == null)
                {
                    wrong.add(name + " : fonction d'aucun donjon");
                    continue;
                }
                for (final String raw : Files.readAllLines(file))
                {
                    final String line = raw.strip();
                    if (line.isEmpty() || line.startsWith("#"))
                    {
                        continue;
                    }
                    checked++;
                    final String body = line.startsWith("$") ? line.substring(1) : line;
                    if (!body.startsWith("execute in " + dimension + " run "))
                    {
                        wrong.add(name + " : hors de " + dimension + " : " + line);
                    }
                    if (body.contains("gamerule "))
                    {
                        wrong.add(name + " : règle de jeu pour tout le serveur : " + line);
                    }
                    final Matcher m = SELECTOR.matcher(body);
                    while (m.find())
                    {
                        if (m.group(1) == null || !bounded(body, m.end()))
                        {
                            wrong.add(name + " : sélecteur qui voit les autres dimensions : " + line);
                            break;
                        }
                    }
                }
            }
        }
        assertTrue(checked > 10000, "trop peu de commandes lues : " + checked);
        assertTrue(wrong.isEmpty(), wrong.size() + " lignes, dont : " + wrong.subList(0, Math.min(5, wrong.size())));
    }

    @Test
    void chaquePoseSeTermineParSaMarque() throws IOException
    {
        final Path functions = modDir().resolve("src/main/resources/data/atelier/function");
        for (final DonjonInstances.Instance instance : List.of(
          new DonjonInstances.Instance("donjon_1", null, null, null, null), new DonjonInstances.Instance("donjon_2", null, null, null, null)))
        {
            final String mark = "scoreboard players set " + instance.holder() + " " + DonjonInstances.OBJECTIVE + " 1";
            final long count;
            try (Stream<Path> files = Files.list(functions))
            {
                count = files.filter(f -> {
                    try
                    {
                        return Files.readString(f).contains(mark);
                    }
                    catch (final IOException e)
                    {
                        throw new IllegalStateException(e);
                    }
                }).count();
            }
            assertEquals(1, count, instance.id() + " : la fin de sa pose doit être marquée une fois");
            assertTrue(Files.isRegularFile(modDir().resolve("src/main/resources/data/interregne/tags/function/" + instance.id() + "_tick.json")));
            assertTrue(Files.isRegularFile(modDir().resolve("src/main/resources/data/interregne/dimension/" + instance.id() + ".json")));
        }
    }

    /** The pose runs at once before the first player comes in: a step that schedules another one would freeze the game later. */
    @Test
    void laPoseSeJoueDUneTraite() throws IOException
    {
        final Path data = modDir().resolve("src/main/resources/data");
        for (final String id : List.of("donjon_1", "donjon_2"))
        {
            final List<String> templates = new ArrayList<>();
            final List<String> schedules = new ArrayList<>();
            String cleared = "";
            for (final String list : List.of("chunks", "terrain", "pose"))
            {
                final Matcher m = Pattern.compile("\"atelier:(\\w+)\"").matcher(Files.readString(data.resolve("interregne/tags/function/" + id + "_" + list + ".json")));
                while (m.find())
                {
                    final String text = Files.readString(data.resolve("atelier/function/" + m.group(1) + ".mcfunction"));
                    assertEquals(list.equals("chunks"), text.contains(" forceload add "), m.group(1) + " : les chunks se chargent dans la liste « chunks »");
                    cleared += list.equals("chunks") ? text : "";
                    text.lines().filter(l -> l.contains(" place template ")).forEach(l -> templates.add(list));
                    text.lines().filter(l -> l.contains(" schedule function ")).forEach(schedules::add);
                }
            }
            assertTrue(!templates.isEmpty() && templates.stream().allMatch("pose"::equals), id + " : les gabarits sont dans la liste « pose » : " + templates);
            assertTrue(schedules.size() == 1 && schedules.get(0).contains("_pose_fin "), id + " : seule la fin se programme : " + schedules);
            // A step left in level.dat by a pose cut before this one would fill the dungeon with stone afterwards
            final String prefix = id.equals("donjon_1") ? "suspendu_pose" : "station_pose";
            try (Stream<Path> files = Files.list(data.resolve("atelier/function")))
            {
                for (final String step : files.map(f -> f.getFileName().toString().replace(".mcfunction", "")).filter(f -> f.startsWith(prefix)).toList())
                {
                    assertTrue(cleared.lines().anyMatch(l -> l.endsWith("run schedule clear atelier:" + step)), step + " n'est pas annulée au début de la pose");
                }
            }
        }
    }

    /** Whether the selector whose '[' ends at {@code from} names a distance or a box (then it only sees its own dimension). */
    private static boolean bounded(final String line, final int from)
    {
        int depth = 1;
        int i = from;
        while (i < line.length() && depth > 0)
        {
            final char c = line.charAt(i);
            if (c == '[' || c == '{')
            {
                depth++;
            }
            else if (c == ']' || c == '}')
            {
                depth--;
            }
            i++;
        }
        final String args = line.substring(from, Math.max(from, i - 1));
        return args.matches("(?s)(.*[,\\[])?\\s*(distance|x|y|z|dx|dy|dz)\\s*=.*") || args.startsWith("distance=") || args.matches("(?s)^(distance|x|y|z|dx|dy|dz)=.*");
    }

    private static Path modDir()
    {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent())
        {
            if (Files.isDirectory(dir.resolve("src/main/resources/data/atelier/function")) && Files.isRegularFile(dir.resolve("tools/donjons_datapack.py")))
            {
                return dir;
            }
            if (Files.isDirectory(dir.resolve("mod/src/main/resources/data/atelier/function")))
            {
                return dir.resolve("mod");
            }
        }
        throw new IllegalStateException("dossier mod/ introuvable depuis " + Path.of("").toAbsolutePath());
    }
}
