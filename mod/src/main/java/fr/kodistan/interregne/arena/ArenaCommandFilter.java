package fr.kodistan.interregne.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Which command blocks of an arena structure survive the import (mod/docs/mode-pvp.md, 3.3). The arenas came with
 * command blocks that set the time, the game rules or the weather: on our server those touch every dimension, colonies
 * included. Only what we can prove stays inside the arena is kept: a teleport within the arena, an effect other than
 * glowing, blocks or entities placed in the arena box, sounds, particles, messages, the trap timers (scoreboard on fake
 * players, damage, killing dropped items), always on players near the block. Everything else is removed.
 */
public final class ArenaCommandFilter
{
    private static final Set<String> FORBIDDEN_BLOCKS = Set.of("command_block", "chain_command_block", "repeating_command_block",
      "structure_block", "jigsaw");

    /**
     * @param kept     whether the command block keeps its command
     * @param reason   why, for the import report
     * @param teleport whether the kept command teleports players (a portal entry, which a pedestal must keep away from)
     * @param triggers the volumes where players set the command off, in world coordinates
     */
    public record Verdict(boolean kept, String reason, boolean teleport, List<AABB> triggers)
    {
        static Verdict removed(final String reason)
        {
            return new Verdict(false, reason, false, List.of());
        }
    }

    private ArenaCommandFilter()
    {
    }

    /**
     * @param command the command of a command block
     * @param at      where the command block stands once placed
     * @param box     the arena box: whatever the command places or moves must stay inside
     */
    public static Verdict judge(final String command, final BlockPos at, final BoundingBox box)
    {
        String text = command == null ? "" : command.strip();
        if (text.startsWith("/"))
        {
            text = text.substring(1);
        }
        if (text.isEmpty())
        {
            return Verdict.removed("vide");
        }
        try
        {
            return new Judge(tokens(text), Vec3.atCenterOf(at), box).run();
        }
        catch (final IllegalArgumentException e)
        {
            return Verdict.removed(e.getMessage());
        }
    }

    private static final class Judge
    {
        private final List<String> tokens;
        private final BoundingBox box;
        private final List<AABB> triggers = new ArrayList<>();
        private Vec3 base;
        private int i;

        Judge(final List<String> tokens, final Vec3 base, final BoundingBox box)
        {
            this.tokens = tokens;
            this.base = base;
            this.box = box;
        }

        Verdict run()
        {
            if (peek().equals("execute"))
            {
                next();
                executeChain();
            }
            return inner();
        }

        private void executeChain()
        {
            while (true)
            {
                final String sub = next();
                switch (sub)
                {
                    case "run" ->
                    {
                        return;
                    }
                    case "positioned" ->
                    {
                        if (peek().equals("as"))
                        {
                            next();
                            localSelector(next());
                        }
                        else
                        {
                            base = coordinates();
                        }
                    }
                    case "align" ->
                    {
                        final String axes = next();
                        base = new Vec3(axes.contains("x") ? Math.floor(base.x) : base.x, axes.contains("y") ? Math.floor(base.y) : base.y,
                          axes.contains("z") ? Math.floor(base.z) : base.z);
                    }
                    // "at" a player near the block: the position stays roughly the block's, which is all the box check needs
                    case "as", "at" -> localSelector(next());
                    case "anchored" -> next();
                    case "facing" ->
                    {
                        if (peek().equals("entity"))
                        {
                            next();
                            next();
                            next();
                        }
                        else
                        {
                            coordinates();
                        }
                    }
                    case "rotated" ->
                    {
                        if (peek().equals("as"))
                        {
                            next();
                            next();
                        }
                        else
                        {
                            next();
                            next();
                        }
                    }
                    case "if", "unless" -> condition();
                    default -> throw new IllegalArgumentException("execute " + sub + " non autorisé");
                }
            }
        }

        private void condition()
        {
            final String kind = next();
            switch (kind)
            {
                case "block" ->
                {
                    coordinates();
                    next();
                }
                case "score" ->
                {
                    next();
                    next();
                    if (next().equals("matches"))
                    {
                        next();
                    }
                    else
                    {
                        next();
                        next();
                    }
                }
                case "entity" -> localSelector(next());
                default -> throw new IllegalArgumentException("execute if " + kind + " non autorisé");
            }
        }

        private Verdict inner()
        {
            final String name = next();
            return switch (name)
            {
                case "tp", "teleport" -> teleport();
                case "effect" ->
                {
                    if (!next().equals("give"))
                    {
                        throw new IllegalArgumentException("effect : seul « effect give » est gardé");
                    }
                    localSelector(next());
                    final String effect = next();
                    if (effect.equals("glowing") || effect.equals("minecraft:glowing"))
                    {
                        throw new IllegalArgumentException("surbrillance (glowing) retirée");
                    }
                    yield kept("effet " + effect);
                }
                case "setblock" ->
                {
                    inBox(coordinates(), "setblock");
                    allowedBlock(next());
                    yield kept("setblock dans l'arène");
                }
                case "fill" ->
                {
                    inBox(coordinates(), "fill");
                    inBox(coordinates(), "fill");
                    allowedBlock(next());
                    yield kept("fill dans l'arène");
                }
                case "summon" ->
                {
                    final String entity = next();
                    if (entity.contains("command"))
                    {
                        throw new IllegalArgumentException("summon d'une entité à commande");
                    }
                    final Vec3 where = hasNext() && !peek().startsWith("{") ? coordinates() : base;
                    inBox(where, "summon");
                    if (hasNext() && peek().contains("Command"))
                    {
                        throw new IllegalArgumentException("summon avec une commande dans ses données");
                    }
                    yield kept("summon " + entity + " dans l'arène");
                }
                case "playsound" ->
                {
                    next();
                    next();
                    localSelector(next());
                    yield kept("son");
                }
                case "particle" ->
                {
                    // particle <name> [x y z [dx dy dz speed count [force|normal [viewers]]]]
                    if (tokens.size() - i > 10)
                    {
                        localSelector(tokens.get(i + 10));
                    }
                    yield kept("particules");
                }
                case "title", "tellraw" ->
                {
                    localSelector(next());
                    yield kept(name);
                }
                case "scoreboard" -> scoreboard();
                case "damage" ->
                {
                    localSelector(next());
                    yield kept("dégâts");
                }
                case "kill" ->
                {
                    final String selector = next();
                    final Map<String, String> args = localSelector(selector);
                    final String type = args.getOrDefault("type", "");
                    if (!type.equals("item") && !type.equals("minecraft:item"))
                    {
                        throw new IllegalArgumentException("kill sans type=item");
                    }
                    yield kept("objets au sol retirés");
                }
                default -> throw new IllegalArgumentException("commande non autorisée : " + name);
            };
        }

        private Verdict teleport()
        {
            if (peek().startsWith("@"))
            {
                localSelector(next());
                if (peek().startsWith("@"))
                {
                    throw new IllegalArgumentException("tp vers une entité");
                }
            }
            inBox(coordinates(), "tp");
            return new Verdict(true, "tp dans l'arène", true, List.copyOf(triggers));
        }

        private Verdict scoreboard()
        {
            final String group = next();
            final String action = next();
            if (group.equals("objectives") && action.equals("add"))
            {
                next();
                if (!next().equals("dummy"))
                {
                    throw new IllegalArgumentException("scoreboard : seul un objectif dummy est gardé");
                }
                return kept("minuterie (objectif)");
            }
            if (group.equals("players") && Set.of("set", "add", "remove", "reset").contains(action) && next().startsWith("#"))
            {
                return kept("minuterie (score)");
            }
            throw new IllegalArgumentException("scoreboard " + group + " " + action + " non autorisé");
        }

        private Verdict kept(final String reason)
        {
            return new Verdict(true, reason, false, List.copyOf(triggers));
        }

        private void allowedBlock(final String block)
        {
            if (block.contains("{"))
            {
                throw new IllegalArgumentException("bloc avec des données");
            }
            final int bracket = block.indexOf('[');
            final String id = bracket < 0 ? block : block.substring(0, bracket);
            final String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
            if (FORBIDDEN_BLOCKS.contains(path))
            {
                throw new IllegalArgumentException("pose d'un bloc " + path);
            }
        }

        private void inBox(final Vec3 at, final String what)
        {
            if (!box.isInside(BlockPos.containing(at)))
            {
                throw new IllegalArgumentException(what + " hors de la boîte de l'arène");
            }
        }

        /**
         * A selector that can only reach players near the command block: @s, or bounded by distance or a volume. A bare
         * {@code @p} or {@code @a} reaches every player of the server, in every dimension.
         */
        private Map<String, String> localSelector(final String selector)
        {
            if (selector.equals("@s"))
            {
                return Map.of();
            }
            if (!selector.startsWith("@"))
            {
                throw new IllegalArgumentException("cible nommée " + selector);
            }
            final Map<String, String> args = selectorArguments(selector);
            final String distance = args.get("distance");
            final boolean volume = args.containsKey("dx") || args.containsKey("dy") || args.containsKey("dz");
            final double reach = distance == null ? -1 : upperBound(distance);
            if (!volume && reach < 0)
            {
                throw new IllegalArgumentException("cible sans limite de distance : " + selector);
            }
            if (volume)
            {
                final double dx = number(args.getOrDefault("dx", "0"));
                final double dy = number(args.getOrDefault("dy", "0"));
                final double dz = number(args.getOrDefault("dz", "0"));
                triggers.add(new AABB(base.x + Math.min(0, dx), base.y + Math.min(0, dy), base.z + Math.min(0, dz),
                  base.x + Math.max(0, dx) + 1, base.y + Math.max(0, dy) + 1, base.z + Math.max(0, dz) + 1));
            }
            else
            {
                triggers.add(new AABB(base.x - reach, base.y - reach, base.z - reach, base.x + reach, base.y + reach, base.z + reach));
            }
            return args;
        }

        private Vec3 coordinates()
        {
            return new Vec3(coordinate(next(), base.x), coordinate(next(), base.y), coordinate(next(), base.z));
        }

        private boolean hasNext()
        {
            return i < tokens.size();
        }

        private String peek()
        {
            return hasNext() ? tokens.get(i) : "";
        }

        private String next()
        {
            if (!hasNext())
            {
                throw new IllegalArgumentException("commande incomplète");
            }
            return tokens.get(i++);
        }
    }

    private static double coordinate(final String token, final double base)
    {
        if (token.startsWith("^"))
        {
            throw new IllegalArgumentException("coordonnées locales (^) non gérées");
        }
        if (token.startsWith("~"))
        {
            return token.length() == 1 ? base : base + number(token.substring(1));
        }
        return number(token);
    }

    private static double number(final String token)
    {
        try
        {
            return Double.parseDouble(token);
        }
        catch (final NumberFormatException e)
        {
            throw new IllegalArgumentException("nombre attendu : " + token);
        }
    }

    /** distance=..N, distance=M..N or distance=N: the largest distance reached, or -1 if unbounded. */
    private static double upperBound(final String range)
    {
        final int dots = range.indexOf("..");
        if (dots < 0)
        {
            return number(range);
        }
        final String max = range.substring(dots + 2);
        return max.isEmpty() ? -1 : number(max);
    }

    static Map<String, String> selectorArguments(final String selector)
    {
        final Map<String, String> args = new HashMap<>();
        final int open = selector.indexOf('[');
        if (open < 0 || !selector.endsWith("]"))
        {
            return args;
        }
        for (final String part : split(selector.substring(open + 1, selector.length() - 1), ','))
        {
            final int eq = part.indexOf('=');
            if (eq > 0)
            {
                args.put(part.substring(0, eq).strip().toLowerCase(Locale.ROOT), part.substring(eq + 1).strip());
            }
        }
        return args;
    }

    /** Splits on spaces, keeping [..], {..} and quoted text whole. */
    static List<String> tokens(final String text)
    {
        return split(text, ' ');
    }

    private static List<String> split(final String text, final char separator)
    {
        final List<String> out = new ArrayList<>();
        final StringBuilder current = new StringBuilder();
        int depth = 0;
        char quote = 0;
        for (int k = 0; k < text.length(); k++)
        {
            final char c = text.charAt(k);
            if (quote != 0)
            {
                current.append(c);
                if (c == '\\' && k + 1 < text.length())
                {
                    current.append(text.charAt(++k));
                }
                else if (c == quote)
                {
                    quote = 0;
                }
                continue;
            }
            if (c == '"' || c == '\'')
            {
                quote = c;
            }
            else if (c == '[' || c == '{' || c == '(')
            {
                depth++;
            }
            else if (c == ']' || c == '}' || c == ')')
            {
                depth--;
            }
            if (c == separator && depth == 0)
            {
                if (!current.isEmpty())
                {
                    out.add(current.toString());
                    current.setLength(0);
                }
                continue;
            }
            current.append(c);
        }
        if (!current.isEmpty())
        {
            out.add(current.toString());
        }
        return out;
    }
}
