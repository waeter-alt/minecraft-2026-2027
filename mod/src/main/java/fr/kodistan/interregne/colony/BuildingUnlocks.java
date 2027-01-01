package fr.kodistan.interregne.colony;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What the town hall's level unlocks: the single table (building to level, building to catalogue category) that the build
 * catalogue reads to show and grey its cards, and that the server reads to refuse a placement the catalogue would have
 * greyed. A building is never hidden for being locked: the catalogue shows it greyed with its level, to make the player
 * want to raise the town hall.
 * <p>
 * Same family of rule as {@link TownHallCap}, which caps a hut's own level at the town hall's: a building unlocked at level N
 * can be placed (at its level 1) once the town hall is at N, so no entry may ask for more than {@link #MAX_LEVEL}.
 */
public final class BuildingUnlocks
{
    /**
     * The highest level of a town hall.
     */
    public static final int MAX_LEVEL = 5;

    /**
     * Roads, bridges, walls (pieces) and canals, the catalogue's Aménagements: from the start, so a town lays its paths as
     * its first houses rise.
     */
    public static final int GROUNDS_LEVEL = 1;
    public static final int DECORATION_LEVEL = 2;
    /**
     * Tracing the colony's wall, from the catalogue or from the town hall.
     */
    public static final int WALLS_LEVEL = 2;
    /**
     * The kingdom map, by its key and at the town hall.
     */
    public static final int MAPS_LEVEL = 2;

    /**
     * The catalogue categories that hold huts, in the catalogue's order; Murailles, Aménagements and Décoration hold no hut.
     */
    public enum Group
    {
        FUNDAMENTALS, FOOD, WOOD_STONE, MINES, SERVICES, ARMY, KNOWLEDGE
    }

    /**
     * What a blueprint without a hut is: a Plantation field (follows the Plantation it serves, never locked), a farm field with its
     * scarecrow (gone: each farm now has its own field, so always refused), or something the town hall unlocks.
     */
    public enum PlanKind
    {
        FIELD, FARM_FIELD, GROUNDS, DECORATION
    }

    public static final String FARM_FIELD_REFUSAL =
      "Chaque ferme a déjà son propre champ, qui grandit avec elle.";

    /** The habitation, whose card also shows among « Habitants et services » in the catalogue. */
    public static final String HABITATION = "residence";

    /** Huts gone from the game, never in the catalogue nor placed, in creative neither: the University, with research. */
    public static final Set<String> RETIRES = Set.of("university");
    public static final String RETIRE_REFUSAL = "Ce bâtiment ne se construit pas.";

    /**
     * One hut: where it sits in the catalogue and the town hall level that unlocks it (0: always, the town hall itself).
     * {@code counted} is false for what the "x / 50" counters leave out.
     */
    public record Rule(String id, Group group, int level, boolean counted)
    {
    }

    private static final List<Rule> RULES = new ArrayList<>();
    private static final Map<String, Rule> BY_ID = new HashMap<>();
    private static final Map<String, Integer> RANKS = new HashMap<>();

    static
    {
        // The order of each category is the order of its cards. Duncan's table of 2026-12-01 (50 buildings), grouped by production chain.
        add(Group.FUNDAMENTALS, 0, false, "townhall");
        add(Group.FUNDAMENTALS, 1, true, "warehouse", "depot_regional", "banque_regionale");
        // Not in Duncan's table of 2026-12-01: the Mine à couronnes (2026-12-02), from the start, beside the bank it fills
        add(Group.FUNDAMENTALS, 1, true, "mine_couronnes");
        add(Group.FUNDAMENTALS, 1, true, HABITATION, "cook");
        // Not in Duncan's table of 2026-12-01: the Écurie (2026-12-21), from the start, one per town
        add(Group.FUNDAMENTALS, 1, true, "ecurie");
        add(Group.FUNDAMENTALS, 2, true, "relais_commercial");

        add(Group.FOOD, 1, true, "chickenherder", "farmer");
        add(Group.FOOD, 2, true, "cowboy", "shepherd", "swineherder", "rabbithutch", "fisherman", "baker");
        add(Group.FOOD, 3, true, "plantation", "beekeeper", "kitchen", "composter");
        add(Group.FOOD, 4, true, "florist");

        add(Group.WOOD_STONE, 1, true, "lumberjack");
        add(Group.WOOD_STONE, 2, true, "simplequarry", "sawmill", "stonemason");
        add(Group.WOOD_STONE, 3, true, "crusher", "stonesmeltery", "glassblower");
        add(Group.WOOD_STONE, 4, true, "mediumquarry", "sifter", "concretemixer");

        add(Group.MINES, 2, true, "miner");
        add(Group.MINES, 3, true, "blacksmith", "smeltery");
        add(Group.MINES, 4, true, "mechanic");
        add(Group.MINES, 5, true, "netherworker");

        add(Group.SERVICES, 2, true, "tavern", "hospital", "postbox", "stash");
        add(Group.SERVICES, 3, true, "graveyard");
        add(Group.SERVICES, 4, true, "mysticalsite", "dyer");

        add(Group.ARMY, 2, true, "barracks", "combatacademy", "guardtower");
        // Not in Duncan's table: a barracks' tower, placed by the barracks itself, unlocked with it and left out of the counters
        add(Group.ARMY, 2, false, "barrackstower");
        add(Group.ARMY, 3, true, "archery", "fletcher");

        add(Group.KNOWLEDGE, 3, true, "school", "library");
        add(Group.KNOWLEDGE, 4, true, "enchanter");
        add(Group.KNOWLEDGE, 5, true, "alchemist");
    }

    private BuildingUnlocks()
    {
    }

    private static void add(final Group group, final int level, final boolean counted, final String... ids)
    {
        for (final String id : ids)
        {
            final Rule rule = new Rule(id, group, level, counted);
            RANKS.put(id, RULES.size());
            RULES.add(rule);
            BY_ID.put(id, rule);
        }
    }

    // --- The table ---

    /**
     * Every hut of the table, in catalogue order.
     */
    public static List<Rule> rules()
    {
        return List.copyOf(RULES);
    }

    /**
     * Whether the table knows this hut. One it does not know is shown under Citoyens et services, unlocked from level 1, and
     * logged by the catalogue.
     */
    public static boolean known(final String buildingId)
    {
        return BY_ID.containsKey(buildingId);
    }

    /**
     * The town hall level that unlocks this hut.
     */
    public static int levelOf(final String buildingId)
    {
        final Rule rule = BY_ID.get(buildingId);
        return rule == null ? 1 : rule.level();
    }

    public static Group groupOf(final String buildingId)
    {
        final Rule rule = BY_ID.get(buildingId);
        return rule == null ? Group.SERVICES : rule.group();
    }

    /**
     * Where a hut sits among all, to order its category.
     */
    public static int rank(final String buildingId)
    {
        return RANKS.getOrDefault(buildingId, RANKS.size());
    }

    /**
     * How many huts the counters count.
     */
    public static int total()
    {
        return (int) RULES.stream().filter(Rule::counted).count();
    }

    public static int total(final Group group)
    {
        return (int) RULES.stream().filter(rule -> rule.counted() && rule.group() == group).count();
    }

    /**
     * How many counted huts a town hall of this level has unlocked.
     */
    public static int unlocked(final int townHallLevel)
    {
        return (int) RULES.stream().filter(rule -> rule.counted() && rule.level() <= townHallLevel).count();
    }

    public static int unlocked(final Group group, final int townHallLevel)
    {
        return (int) RULES.stream().filter(rule -> rule.counted() && rule.group() == group && rule.level() <= townHallLevel).count();
    }

    // --- What a blueprint is ---

    /**
     * What a blueprint without a hut is, from the folder it lives in, the block it is anchored on (both lowercase) and whether it
     * holds a scarecrow ({@link #hasScarecrow}).
     */
    public static PlanKind kindOfPlan(final String folder, final String anchorId, final boolean scarecrow)
    {
        if (scarecrow || anchorId.contains("scarecrow"))
        {
            return PlanKind.FARM_FIELD;
        }
        if (anchorId.contains("plantationfield") || folder.contains("field"))
        {
            return PlanKind.FIELD;
        }
        for (final String grounds : List.of("infrastructure", "road", "mineshaft", "rail", "wall", "bridge", "canal"))
        {
            if (folder.contains(grounds))
            {
                return PlanKind.GROUNDS;
            }
        }
        return PlanKind.DECORATION;
    }

    public static int levelOf(final PlanKind kind)
    {
        return switch (kind)
        {
            case FIELD, FARM_FIELD -> 1;
            case GROUNDS -> GROUNDS_LEVEL;
            case DECORATION -> DECORATION_LEVEL;
        };
    }

    // --- Refusals ---

    /**
     * Why a town hall of this level cannot have this hut placed, or null when it can.
     */
    @Nullable
    public static String hutRefusal(final String buildingId, final int townHallLevel)
    {
        if (RETIRES.contains(buildingId))
        {
            return RETIRE_REFUSAL;
        }
        final int needed = levelOf(buildingId);
        return townHallLevel >= needed ? null : "Ce bâtiment se débloque au niveau " + needed + " de l'hôtel de ville (il est au niveau " + townHallLevel + ").";
    }

    @Nullable
    public static String planRefusal(final PlanKind kind, final int townHallLevel)
    {
        if (kind == PlanKind.FARM_FIELD)
        {
            return FARM_FIELD_REFUSAL;
        }
        final int needed = levelOf(kind);
        return townHallLevel >= needed ? null
          : "Les aménagements et les décorations se débloquent au niveau " + needed + " de l'hôtel de ville (il est au niveau " + townHallLevel + ").";
    }

    @Nullable
    public static String wallRefusal(final int townHallLevel)
    {
        return townHallLevel >= WALLS_LEVEL ? null
          : "Les murailles se débloquent au niveau " + WALLS_LEVEL + " de l'hôtel de ville (il est au niveau " + townHallLevel + ").";
    }

    // --- Server side ---

    /** Whether this block is the hut of a building gone from the game ({@link #RETIRES}). */
    public static boolean retire(final Block block)
    {
        return block instanceof AbstractBlockHut<?> hut && hut.getBuildingEntry() != null && RETIRES.contains(hut.getBuildingEntry().getRegistryName().getPath());
    }

    public static int townHallLevel(@Nullable final IColony colony)
    {
        if (colony == null)
        {
            return 0;
        }
        final var townHall = colony.getBuildingManager().getTownHall();
        return townHall == null ? 0 : townHall.getBuildingLevel();
    }

    /**
     * Why this blueprint cannot be placed in the colony, or null when it can. A plan holding a scarecrow is refused everywhere,
     * hut or not, and so is a building gone from the game; outside any colony nothing else is refused here: what may be founded
     * there is not the table's business.
     *
     * @param anchor    the block the blueprint is anchored on (its hut, for a building)
     * @param path      the blueprint's path inside its pack, folder and file name
     * @param scarecrow whether the blueprint holds a scarecrow ({@link #hasScarecrow})
     */
    @Nullable
    public static String refusal(@Nullable final IColony colony, final Block anchor, final String path, final boolean scarecrow)
    {
        // Before the colony test: the build wand and creative building work outside any colony too
        if (scarecrow)
        {
            return FARM_FIELD_REFUSAL;
        }
        if (retire(anchor))
        {
            return RETIRE_REFUSAL;
        }
        if (colony == null)
        {
            return null;
        }
        final int level = townHallLevel(colony);
        if (anchor instanceof AbstractBlockHut<?> hut)
        {
            return hutRefusal(hut.getBuildingEntry().getRegistryName().getPath(), level);
        }
        final String lower = path.replace('\\', '/').toLowerCase(Locale.ROOT);
        final String folder = lower.contains("/") ? lower.substring(0, lower.lastIndexOf('/')) : "";
        final String anchorId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(anchor).getPath();
        return planRefusal(kindOfPlan(folder, anchorId, false), level);
    }

    /**
     * Whether a scarecrow is in the blueprint's palette: a farm field of MineColonies, or a farm of its jar we did not rewrite.
     */
    public static boolean hasScarecrow(final Blueprint blueprint)
    {
        final BlockState[] palette = blueprint.getPalette();
        if (palette == null)
        {
            return false;
        }
        for (final BlockState state : palette)
        {
            if (state != null && state.getBlock() == ModBlocks.blockScarecrow)
            {
                return true;
            }
        }
        return false;
    }
}
