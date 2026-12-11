package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.economy.Couronnes;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateRequirements;
import fr.kodistan.interregne.region.CrateStores;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Tuple;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the RPG_sorts_xp test world from a copy of SandboxV2, so Duncan can test the spells on weapons, the colony XP
 * and the level-up screen in ten minutes (docs/oneshot/rpg-sorts-xp-1-conception.md §5.1, walkthrough in
 * mod/docs/rpg-monde-test.md).
 * <p>
 * Next to the town hall, on free ground: the Spell Binding table, one labelled chest per weapon quality (melee weapons
 * and a spear in a second row behind), a chest of
 * 5 000 Couronnes, a chest of 200 Couronnes (the grey button), and the world spawn facing them. The town hall is left
 * one level below the top, the regional treasury holds what its upgrade and one hut's upgrade cost, and their crates
 * are filed in the warehouse (or in a chest when it is full). The upgrades must be paid in survival: a free
 * construction (creative) gives no colony XP, and binding is free in creative too.
 * <p>
 * Run by {@code mod/tools/rpg_test_world.sh}, which then checks and copies the world.
 */
public final class RpgScenario implements Scenario
{
    /** Weapons per chest, as in the qualities table of the conception (§2.2). */
    private static final Map<String, List<String>> WEAPONS = new LinkedHashMap<>();
    /** Melee weapons per chest, in a second row behind the first, in the gaps between its chests. */
    private static final Map<String, List<String>> MELEE = new LinkedHashMap<>();

    static
    {
        WEAPONS.put("Baguettes novices (1)", List.of(
          "wizards:wand_novice", "paladins:acolyte_wand", "elemental_wizards_rpg:wand_kelp",
          "elemental_wizards_rpg:wand_clay", "elemental_wizards_rpg:wand_feather"));
        WEAPONS.put("Baguettes d'école (2)", List.of(
          "wizards:wand_arcane", "wizards:wand_fire", "wizards:wand_frost", "paladins:holy_wand",
          "elemental_wizards_rpg:wand_aqua", "elemental_wizards_rpg:wand_terra", "elemental_wizards_rpg:wand_wind"));
        WEAPONS.put("Bâtons (3)", List.of(
          "wizards:staff_wizard", "wizards:staff_arcane", "wizards:staff_fire", "wizards:staff_frost",
          "paladins:holy_staff", "elemental_wizards_rpg:staff_elemental", "elemental_wizards_rpg:staff_aqua"));
        WEAPONS.put("Netherite, Cristal (4)", List.of(
          "wizards:wand_netherite_arcane", "wizards:wand_netherite_fire", "wizards:staff_netherite_frost",
          "paladins:netherite_holy_staff", "wizards:staff_crystal_arcane", "wizards:staff_ruby_fire",
          "elemental_wizards_rpg:staff_crystal_aqua"));
        // Melee weapons, slots = material rank + 1 (flint/stone/wooden 1, iron 2, diamond 3, netherite 4); the spear has no class list
        MELEE.put("Dagues (1 à 4)", List.of(
          "rogues:flint_dagger", "rogues:iron_dagger", "rogues:diamond_dagger", "rogues:netherite_dagger"));
        MELEE.put("Haches doubles (1 à 4)", List.of(
          "rogues:stone_double_axe", "rogues:iron_double_axe", "rogues:diamond_double_axe", "rogues:netherite_double_axe"));
        MELEE.put("Masses, marteaux (1 à 4)", List.of(
          "paladins:wooden_great_hammer", "paladins:iron_mace", "paladins:diamond_mace", "paladins:netherite_great_hammer"));
        MELEE.put("Lance (sans liste)", List.of("archers:iron_spear"));
    }

    private static final String TABLE_ID = "spell_engine:spell_binding";
    private static final long RICH = 5_000;
    private static final long POOR = 200;
    /** Free box around the setup: 11 wide (x), from 3 blocks behind the chests to 5 in front of the table. */
    private static final int HALF_WIDTH = 5;
    private static final int BACK = 4;
    private static final int FRONT = 5;

    private final List<String> fails = new ArrayList<>();
    private final List<BlockPos> chests = new ArrayList<>();
    private BlockPos table;
    private BlockPos spawn;
    private BlockPos townHallPos;
    private BlockPos hutPos;
    private int townHallLevel;
    private int hutLevel;
    private long needed;

    @Override
    public List<String> setup(final IColony colony, final ServerLevel level)
    {
        final List<String> out = new ArrayList<>();
        final MinecraftServer server = level.getServer();
        for (final String command : List.of(
          "gamerule doDaylightCycle false",
          "time set 6000",
          "gamerule doWeatherCycle false",
          "weather clear",
          "difficulty peaceful",
          "gamerule doMobSpawning false",
          "gamerule doPatrolSpawning false",
          "gamerule doTraderSpawning false",
          "gamerule doInsomnia false",
          "gamerule spawnRadius 0"))
        {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
            out.add(command);
        }

        final var owner = colony.getPermissions().getOwnerName();
        out.add("colonie " + colony.getName() + ", propriétaire " + owner);

        final IBuilding townHall = colony.getBuildingManager().getTownHall();
        if (townHall == null)
        {
            fails.add("hôtel de ville introuvable dans la colonie");
            return out;
        }
        townHallPos = townHall.getPosition();
        townHallLevel = townHall.getBuildingLevel();
        if (townHallLevel >= BuildCosts.MAX_LEVEL)
        {
            townHall.setBuildingLevel(BuildCosts.MAX_LEVEL - 1);
            out.add("hôtel de ville ramené du niveau " + townHallLevel + " au niveau " + (BuildCosts.MAX_LEVEL - 1));
            townHallLevel = BuildCosts.MAX_LEVEL - 1;
        }
        out.add("hôtel de ville niveau " + townHallLevel + " en " + townHallPos.toShortString());

        final IBuilding hut = upgradableHut(colony, townHallLevel);
        long cost = BuildCosts.forLevel("townhall", townHallLevel + 1);
        final Map<Crate, Integer> crates = new EnumMap<>(CrateRequirements.forLevel(townHallLevel + 1));
        if (hut == null)
        {
            fails.add("aucune hutte améliorable (niveau ≤ " + townHallLevel + ", sous son niveau max)");
        }
        else
        {
            hutPos = hut.getPosition();
            hutLevel = hut.getBuildingLevel();
            final String id = hut.getBuildingType().getRegistryName().getPath();
            cost += BuildCosts.forLevel(id, hutLevel + 1);
            CrateRequirements.forLevel(hutLevel + 1).forEach((crate, n) -> crates.merge(crate, n, Integer::sum));
            out.add("hutte améliorable : " + id + " niveau " + hutLevel + " en " + hutPos.toShortString()
              + (hutLevel < townHallLevel ? " (tout de suite)" : " (après l'hôtel de ville)"));
        }

        final RegionalTreasury treasury = RegionalTreasury.get(server);
        needed = cost;
        final long balance = treasury.balance(colony);
        if (balance < cost)
        {
            treasury.credit(colony, cost - balance);
        }
        out.add("trésor régional : " + Wallet.format(treasury.balance(colony)) + " (il faut " + Wallet.format(cost)
          + " pour les deux améliorations)");

        final Map<Crate, Integer> leftover = new EnumMap<>(Crate.class);
        crates.forEach((crate, n) -> {
            final int stored = CrateStores.storeInWarehouse(colony, crate, n);
            if (stored < n)
            {
                leftover.put(crate, n - stored);
            }
        });
        out.add("caisses : " + CrateRequirements.describe(crates)
          + (leftover.isEmpty() ? ", rangées dans l'entrepôt" : ", dont " + CrateRequirements.describe(leftover) + " dans le coffre « Caisses »"));

        final BlockPos origin = freeSpot(level, colony, townHallPos);
        if (origin == null)
        {
            fails.add("aucun terrain libre de " + (2 * HALF_WIDTH + 1) + " blocs près de l'hôtel de ville");
            return out;
        }
        final Block tableBlock = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(TABLE_ID)).orElse(null);
        if (tableBlock == null)
        {
            fails.add("bloc " + TABLE_ID + " absent : Spell Engine n'est pas chargé");
            return out;
        }
        table = origin;
        level.setBlockAndUpdate(table, tableBlock.defaultBlockState());

        // Six chests two blocks apart fill the 11 columns: x = -5 to +5
        int x = -HALF_WIDTH;
        for (final Map.Entry<String, List<String>> entry : WEAPONS.entrySet())
        {
            chest(level, origin.offset(x, 0, -2), entry.getKey(), weapons(entry.getValue()));
            x += 2;
        }
        // Second row two blocks further back, on the even columns: each sign shows through a gap of the first row
        int mx = -HALF_WIDTH + 1;
        for (final Map.Entry<String, List<String>> entry : MELEE.entrySet())
        {
            chest(level, origin.offset(mx, 0, -4), entry.getKey(), weapons(entry.getValue()));
            mx += 2;
        }
        chest(level, origin.offset(x, 0, -2), "5 000 couronnes", coins(new long[] {4, 8, 15, 50}));
        x += 2;
        chest(level, origin.offset(x, 0, -2), "200 couronnes", coins(new long[] {0, 1, 8, 20}));
        if (!leftover.isEmpty())
        {
            final List<ItemStack> crateStacks = new ArrayList<>();
            leftover.forEach((crate, n) -> crateStacks.add(crate.stack(n)));
            chest(level, origin.offset(-HALF_WIDTH, 0, 2), "Caisses", crateStacks);
        }

        // done.txt stays on the server side: the two buildings to upgrade are written on signs beside the table, read in game
        sign(level, origin.offset(-2, 0, 0), new String[] {"Hôtel de ville", "niv " + townHallLevel + " → " + (townHallLevel + 1),
          townHallPos.getX() + " " + townHallPos.getY() + " " + townHallPos.getZ(), ""});
        if (hutPos != null)
        {
            sign(level, origin.offset(2, 0, 0), new String[] {hutLevel < townHallLevel ? "Hutte à monter" : "Hutte, après HdV",
              hut.getBuildingType().getRegistryName().getPath(), "niv " + hutLevel + " → " + (hutLevel + 1),
              hutPos.getX() + " " + hutPos.getY() + " " + hutPos.getZ()});
        }

        spawn = origin.offset(0, 0, 3);
        level.setDefaultSpawnPos(spawn, 180.0F);
        out.add("difficulté paisible, monstres retirés : " + sweepEnemies(level));
        out.add("table de liaison en " + table.toShortString() + ", " + chests.size() + " coffres derrière, apparition en "
          + spawn.toShortString() + " face au nord");
        return out;
    }

    @Override
    public String snapshot(final IColony colony, final ServerLevel level)
    {
        return "trésor " + Wallet.format(RegionalTreasury.get(level.getServer()).balance(colony));
    }

    @Override
    public List<String> verdict(final IColony colony, final ServerLevel level)
    {
        final List<String> out = new ArrayList<>();
        fails.forEach(f -> out.add("FAIL " + f));
        if (table == null)
        {
            return out;
        }
        out.add(check("table de liaison posée", BuiltInRegistries.BLOCK.getKey(level.getBlockState(table).getBlock()).toString().equals(TABLE_ID)));
        long coins = 0;
        int weapons = 0;
        for (final BlockPos pos : chests)
        {
            if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest)
            {
                for (int i = 0; i < chest.getContainerSize(); i++)
                {
                    final ItemStack stack = chest.getItem(i);
                    coins += Wallet.value(stack);
                    if (!stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().matches(".*(wand|staff|dagger|double_axe|mace|hammer|spear).*"))
                    {
                        weapons++;
                    }
                }
            }
        }
        final int expected = WEAPONS.values().stream().mapToInt(List::size).sum() + MELEE.values().stream().mapToInt(List::size).sum();
        out.add(check("armes dans les coffres : " + weapons + "/" + expected, weapons == expected));
        out.add(check("couronnes dans les coffres : " + coins + " (" + RICH + " + " + POOR + ")", coins == RICH + POOR));

        final IBuilding townHall = colony.getBuildingManager().getTownHall();
        out.add(check("hôtel de ville améliorable (niveau " + townHallLevel + ")",
          townHall != null && townHall.getBuildingLevel() == townHallLevel && townHallLevel < BuildCosts.MAX_LEVEL));
        final IBuilding hut = hutPos == null ? null : colony.getBuildingManager().getBuilding(hutPos);
        out.add(check("hutte améliorable (niveau " + hutLevel + ")", hut != null && hut.getBuildingLevel() == hutLevel));
        final long balance = RegionalTreasury.get(level.getServer()).balance(colony);
        out.add(check("trésor suffisant : " + Wallet.format(balance) + " ≥ " + Wallet.format(needed), balance >= needed));

        final GameRules rules = level.getGameRules();
        out.add(check("jour fixe, ni météo ni monstres", !rules.getBoolean(GameRules.RULE_DAYLIGHT)
          && !rules.getBoolean(GameRules.RULE_WEATHER_CYCLE) && !rules.getBoolean(GameRules.RULE_DOMOBSPAWNING)));
        out.add(check("difficulté paisible (" + level.getDifficulty().getKey() + ")", level.getDifficulty() == Difficulty.PEACEFUL));
        // Chunks read while searching free ground bring their saved monsters in after the setup sweep: swept again here,
        // before the world is saved. Those in chunks never loaded go on their own in peaceful, as soon as they load.
        out.add("monstres chargés depuis, retirés : " + sweepEnemies(level));
        final Map<String, Integer> left = enemies(level);
        out.add(check("aucun monstre chargé restant" + (left.isEmpty() ? "" : " : " + left), left.isEmpty()));
        out.add(check("point d'apparition devant la table " + spawn.toShortString(), level.getSharedSpawnPos().equals(spawn)));
        out.add(check("panneau de l'hôtel de ville près de la table",
          level.getBlockEntity(table.offset(-2, 0, 0)) instanceof SignBlockEntity));
        out.add(check("panneau de la hutte près de la table", hutPos == null
          || level.getBlockEntity(table.offset(2, 0, 0)) instanceof SignBlockEntity));
        out.add(check("commandes autorisées dans level.dat", level.getServer().getWorldData().isAllowCommands()));
        level.getServer().saveEverything(false, true, true);
        out.add("PASS monde RPG prêt");
        if (out.stream().anyMatch(l -> l.startsWith("FAIL")))
        {
            out.removeLast();
        }
        return out;
    }

    /**
     * Discards every loaded hostile mob. Slimes are {@link Enemy} but not {@code Monster}: the first version only swept
     * {@code Monster}, and a slime of SandboxV2 killed the player in the copied world.
     *
     * @return the count of each type removed, {@code {}} when none
     */
    private static Map<String, Integer> sweepEnemies(final ServerLevel level)
    {
        final Map<String, Integer> removed = new LinkedHashMap<>();
        final List<Entity> found = new ArrayList<>();
        level.getAllEntities().forEach(e -> {
            if (e instanceof Enemy && e.isAlive())
            {
                found.add(e);
            }
        });
        for (final Entity e : found)
        {
            removed.merge(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(), 1, Integer::sum);
            e.discard();
        }
        return removed;
    }

    private static Map<String, Integer> enemies(final ServerLevel level)
    {
        final Map<String, Integer> alive = new LinkedHashMap<>();
        for (final Entity e : level.getAllEntities())
        {
            if (e instanceof Enemy && e.isAlive())
            {
                alive.merge(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(), 1, Integer::sum);
            }
        }
        return alive;
    }

    /**
     * The hut to upgrade: the lowest one that can go one level up, now or once the town hall did (its level then
     * reaches the town hall's current one).
     */
    private static IBuilding upgradableHut(final IColony colony, final int townHall)
    {
        IBuilding best = null;
        for (final IBuilding b : colony.getBuildingManager().getBuildings().values())
        {
            if ("townhall".equals(b.getBuildingType().getRegistryName().getPath()))
            {
                continue;
            }
            final int lvl = b.getBuildingLevel();
            if (lvl >= 1 && lvl <= townHall && lvl < b.getMaxBuildingLevel() && (best == null || lvl < best.getBuildingLevel()))
            {
                best = b;
            }
        }
        return best;
    }

    /**
     * Nearest free ground to the town hall: outside every building (and 2 blocks of margin), only air above a flat,
     * solid floor. Searched in rings of 4 blocks, up to 96 away.
     */
    private static BlockPos freeSpot(final ServerLevel level, final IColony colony, final BlockPos from)
    {
        final List<AABB> taken = new ArrayList<>();
        for (final IBuilding b : colony.getBuildingManager().getBuildings().values())
        {
            final Tuple<BlockPos, BlockPos> corners = b.getCorners();
            if (corners != null)
            {
                taken.add(AABB.encapsulatingFullBlocks(corners.getA(), corners.getB()).inflate(2));
            }
        }
        for (int r = 8; r <= 96; r += 4)
        {
            for (int dx = -r; dx <= r; dx += 4)
            {
                for (int dz = -r; dz <= r; dz += 4)
                {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r)
                    {
                        continue;
                    }
                    final int x = from.getX() + dx;
                    final int z = from.getZ() + dz;
                    level.getChunk(x >> 4, z >> 4);
                    final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    final BlockPos origin = new BlockPos(x, y, z);
                    final AABB box = new AABB(x - HALF_WIDTH, y - 1, z - BACK, x + HALF_WIDTH + 1, y + 3, z + FRONT + 1);
                    if (taken.stream().noneMatch(box::intersects) && clear(level, origin))
                    {
                        return origin;
                    }
                }
            }
        }
        return null;
    }

    private static boolean clear(final ServerLevel level, final BlockPos origin)
    {
        for (int dx = -HALF_WIDTH; dx <= HALF_WIDTH; dx++)
        {
            for (int dz = -BACK; dz <= FRONT; dz++)
            {
                if (!level.getBlockState(origin.offset(dx, -1, dz)).isSolidRender(level, origin.offset(dx, -1, dz)))
                {
                    return false;
                }
                for (int dy = 0; dy < 3; dy++)
                {
                    if (!level.getBlockState(origin.offset(dx, dy, dz)).isAir())
                    {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private List<ItemStack> weapons(final List<String> ids)
    {
        final List<ItemStack> stacks = new ArrayList<>();
        for (final String id : ids)
        {
            final Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElse(null);
            if (item == null)
            {
                fails.add("arme " + id + " absente du registre");
                continue;
            }
            stacks.add(new ItemStack(item));
        }
        return stacks;
    }

    /**
     * A named chest with a sign in front of it (on the player's side), so each one says what it holds before it is opened.
     */
    private void chest(final ServerLevel level, final BlockPos pos, final String label, final List<ItemStack> stacks)
    {
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest)
        {
            chest.applyComponents(DataComponentMap.builder().set(DataComponents.CUSTOM_NAME, Component.literal(label)).build(),
              DataComponentPatch.EMPTY);
            for (int i = 0; i < stacks.size() && i < chest.getContainerSize(); i++)
            {
                chest.setItem(i, stacks.get(i));
            }
            chest.setChanged();
        }
        final String[] words = label.split(" ", 2);
        sign(level, pos.south(), words.length > 1 ? new String[] {"", words[0], words[1]} : new String[] {"", words[0]});
        chests.add(pos);
    }

    /**
     * A waxed oak sign facing south (towards the spawn), one string per line (4 at most).
     */
    private static void sign(final ServerLevel level, final BlockPos signPos, final String[] lines)
    {
        level.setBlockAndUpdate(signPos, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 0));
        if (level.getBlockEntity(signPos) instanceof SignBlockEntity sign)
        {
            SignText text = new SignText();
            for (int i = 0; i < lines.length && i < 4; i++)
            {
                text = text.setMessage(i, Component.literal(lines[i]));
            }
            sign.setText(text, true);
            sign.setWaxed(true);
            sign.setChanged();
            level.sendBlockUpdated(signPos, sign.getBlockState(), sign.getBlockState(), Block.UPDATE_ALL);
        }
    }

    /**
     * Coins by count of sacks (1 000), ingots (100), purses (10) and single Couronnes, mixed so change is visible.
     */
    private static List<ItemStack> coins(final long[] counts)
    {
        final List<ItemStack> out = new ArrayList<>();
        final List<Item> tiers = List.of(Couronnes.SAC.get(), Couronnes.LINGOT.get(), Couronnes.BOURSE.get(), Couronnes.COURONNE.get());
        for (int i = 0; i < counts.length; i++)
        {
            if (counts[i] > 0)
            {
                out.add(new ItemStack(tiers.get(i), (int) counts[i]));
            }
        }
        return out;
    }

    private static String check(final String what, final boolean pass)
    {
        return (pass ? "PASS " : "FAIL ") + what;
    }
}
