package fr.kodistan.interregne.cite.eglise;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Luca's dungeons as mod/tools/donjons_datapack.py puts them in the mod: every command of a dungeon runs in its own
 * dimension, no selector sees the city's players, no game rule touches the whole server, the last step of each pose marks it
 * done for {@link DonjonInstances}, and the zone this one loads before a reset holds all the reset touches.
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

    /**
     * The last step of a pose leaves in the world the version it laid, the load functions give the one the mod brings: the same number,
     * or {@link DonjonInstances#posed} would never be true. Not 1, what every pose left before the versions: it would pass for this one.
     */
    @Test
    void chaquePoseSeTermineParSaVersion() throws IOException
    {
        for (final DonjonInstances.Instance instance : DonjonInstances.all())
        {
            final List<String> laid = scores(functions(instance), instance.holder());
            assertEquals(1, laid.size(), instance.id() + " : la fin de sa pose doit laisser sa version une fois : " + laid);
            assertEquals(laid, scores(commands(instance, "charger"), instance.holder() + "_version"), instance.id() + " : la version posée n'est pas celle du chargement");
            assertTrue(Integer.parseInt(laid.get(0)) > 1, instance.id() + " : version " + laid);
            assertTrue(Files.isRegularFile(modDir().resolve("src/main/resources/data/interregne/tags/function/" + instance.id() + "_tick.json")));
            assertTrue(Files.isRegularFile(modDir().resolve("src/main/resources/data/interregne/dimension/" + instance.id() + ".json")));
        }
    }

    /**
     * A pose over another version starts as in a new world. Its scores forgotten: the Suspendu's green room, laid by the tick once and
     * for all, would not come back. Its entities gone, when the pose ends (they are not loaded before): a door would stand twice.
     */
    @Test
    void laPoseRepartCommeDansUnMondeNeuf() throws IOException
    {
        for (final DonjonInstances.Instance instance : DonjonInstances.all())
        {
            final List<String> start = commands(instance, "chunks");
            final int forgotten = indexOf(start, "scoreboard players reset * " + prefix(instance));
            assertTrue(forgotten >= 0, instance.id() + " : la pose garde les scores de celle d'avant");
            for (final String loaded : tagged(instance, "charger"))
            {
                assertTrue(indexOf(start, "function atelier:" + loaded) > forgotten, instance.id() + " : " + loaded + " n'est pas rejouée après l'oubli des scores");
            }
            final List<String> end = Files.readAllLines(modDir().resolve("src/main/resources/data/atelier/function/" + prefix(instance) + "_pose_fin.mcfunction"));
            final int emptied = indexOf(end, "kill @e[distance=0..,type=!player,type=!item]");
            assertTrue(emptied >= 0 && emptied < indexOf(end, "function atelier:" + prefix(instance) + "_reset"),
              instance.id() + " : les entités de la version d'avant restent : " + end);
        }
    }

    /**
     * Each door of the Suspendu opens with a key that a chest gives, and takes that one. In 1.0.2, rebuilt from sources of two ages, no
     * chest gave the green door's key, and nobody could see its room.
     */
    @Test
    void chaquePorteACleSOuvreAvecUneCleDonnee() throws IOException
    {
        final DonjonInstances.Instance suspendu = DonjonInstances.all().get(0);
        final Pattern door = Pattern.compile("items entity @s weapon\\.mainhand (.+?) run function atelier:(suspendu_ouvrir_p\\d)");
        final List<String> all = functions(suspendu);
        int doors = 0;
        for (final String line : commands(suspendu, "tick"))
        {
            final Matcher m = door.matcher(line);
            if (m.find())
            {
                doors++;
                final String key = m.group(1);
                assertEquals(1, all.stream().filter(l -> l.contains("Items:[{Slot:13b,id:\"" + key + "\"")).count(), m.group(2) + " : aucun coffre, ou plusieurs, pour " + key);
                assertTrue(indexOf(all, "clear @s " + key + " 1") >= 0, m.group(2) + " : la porte ne prend pas " + key);
            }
        }
        assertEquals(4, doors, "portes à clé");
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

    /**
     * Before a reset, {@link DonjonInstances} loads the dungeon's zone: the one the pose loads, and no block the reset touches
     * is out of it, where its commands would do nothing.
     */
    @Test
    void laZoneCouvreLaPoseEtLaRemiseAZero() throws IOException
    {
        for (final DonjonInstances.Instance instance : DonjonInstances.all())
        {
            final List<ChunkPos> loaded = new ArrayList<>();
            for (final String line : commands(instance, "chunks"))
            {
                final Matcher m = Pattern.compile(" run forceload add (-?\\d+) (-?\\d+) (-?\\d+) (-?\\d+)").matcher(line);
                if (m.find())
                {
                    loaded.addAll(ChunkPos.rangeClosed(new ChunkPos(Integer.parseInt(m.group(1)) >> 4, Integer.parseInt(m.group(2)) >> 4),
                      new ChunkPos(Integer.parseInt(m.group(3)) >> 4, Integer.parseInt(m.group(4)) >> 4)).toList());
                }
            }
            final Set<ChunkPos> zone = ChunkPos.rangeClosed(instance.from().toChunkPos(), instance.to().toChunkPos()).collect(Collectors.toSet());
            assertEquals(new HashSet<>(loaded), zone, instance.id() + " : la zone n'est pas celle que la pose charge");

            int touched = 0;
            final List<String> outside = new ArrayList<>();
            for (final String line : commands(instance, "reset"))
            {
                final Matcher command = Pattern.compile("\\b(?:setblock|fill|clone|summon \\S+|place template \\S+|(?:get|merge|modify) block)((?: -?\\d+(?:\\.\\d+)?)+)").matcher(line);
                while (command.find())
                {
                    final String[] at = command.group(1).strip().split(" ");
                    for (int i = 0; i + 2 < at.length; i += 3)
                    {
                        touched++;
                        if (!zone.contains(new ChunkPos((int) Math.floor(Double.parseDouble(at[i])) >> 4, (int) Math.floor(Double.parseDouble(at[i + 2])) >> 4)))
                        {
                            outside.add(line);
                        }
                    }
                }
            }
            assertTrue(touched > 100, instance.id() + " : trop peu de commandes de la remise à zéro reconnues : " + touched);
            assertTrue(outside.isEmpty(), instance.id() + " : " + outside.size() + " commandes hors de la zone, dont : " + outside.subList(0, Math.min(5, outside.size())));
        }
    }

    private static String prefix(final DonjonInstances.Instance instance)
    {
        return instance.id().equals("donjon_1") ? "suspendu" : "station";
    }

    /** The values these commands give to a holder of {@link DonjonInstances#OBJECTIVE}. */
    private static List<String> scores(final List<String> commands, final String holder)
    {
        final Pattern set = Pattern.compile(" run scoreboard players set " + Pattern.quote(holder) + " " + DonjonInstances.OBJECTIVE + " (\\d+)$");
        return commands.stream().map(set::matcher).filter(Matcher::find).map(m -> m.group(1)).toList();
    }

    private static int indexOf(final List<String> commands, final String command)
    {
        for (int i = 0; i < commands.size(); i++)
        {
            if (commands.get(i).endsWith(" run " + command))
            {
                return i;
            }
        }
        return -1;
    }

    /** Every command of a dungeon. */
    private static List<String> functions(final DonjonInstances.Instance instance) throws IOException
    {
        final List<String> commands = new ArrayList<>();
        try (Stream<Path> files = Files.list(modDir().resolve("src/main/resources/data/atelier/function")))
        {
            for (final Path file : files.filter(f -> f.getFileName().toString().startsWith(prefix(instance) + "_")).toList())
            {
                Files.readAllLines(file).stream().map(String::strip).filter(l -> !l.isEmpty() && !l.startsWith("#")).forEach(commands::add);
            }
        }
        return commands;
    }

    /** The functions of a dungeon's function tag. */
    private static List<String> tagged(final DonjonInstances.Instance instance, final String what) throws IOException
    {
        final Matcher m = Pattern.compile("atelier:(\\w+)").matcher(
          Files.readString(modDir().resolve("src/main/resources/data/interregne/tags/function/" + instance.id() + "_" + what + ".json")));
        final List<String> functions = new ArrayList<>();
        while (m.find())
        {
            functions.add(m.group(1));
        }
        return functions;
    }

    /** The commands of a dungeon's function tag, with those of the functions they call at once. */
    private static List<String> commands(final DonjonInstances.Instance instance, final String what) throws IOException
    {
        final Pattern call = Pattern.compile("(?<!schedule )function atelier:(\\w+)");
        final List<String> commands = new ArrayList<>();
        final List<String> functions = tagged(instance, what);
        for (int i = 0; i < functions.size(); i++)
        {
            for (final String raw : Files.readAllLines(modDir().resolve("src/main/resources/data/atelier/function/" + functions.get(i) + ".mcfunction")))
            {
                final String line = raw.strip();
                if (line.isEmpty() || line.startsWith("#"))
                {
                    continue;
                }
                commands.add(line);
                final Matcher m = call.matcher(line);
                while (m.find())
                {
                    if (!functions.contains(m.group(1)))
                    {
                        functions.add(m.group(1));
                    }
                }
            }
        }
        return commands;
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
