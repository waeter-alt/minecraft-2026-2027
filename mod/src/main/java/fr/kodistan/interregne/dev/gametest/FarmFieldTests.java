package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintUtil;
import com.ldtteam.structurize.operations.PlaceStructureOperation;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.placement.structure.CreativeStructureHandler;
import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.core.blocks.MinecoloniesCropBlock;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.catalogue.StylePacks;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.colony.InstantBuilder;
import fr.kodistan.interregne.production.FarmFields;
import fr.kodistan.interregne.production.Farms;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The farm's field drawn into its own plan (chantier fermes-champ, conception §7 E2). The GameTest server has no colony: the
 * plans are placed by Structurize with a creative handler, the way {@code BlueprintGroundTests} does, then the hut data is
 * synced as {@link InstantBuilder} does after every placement and the field planted by {@link FarmFields#plant}, the call the
 * game makes after a construction. Farms are wide, so each test builds high above its box and clears everything afterwards.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class FarmFieldTests
{
    private static final String RESOURCES = "/interregne_fermes/";
    private static final UUID SURVIVAL_ID = UUID.fromString("6c1f3a52-0f2e-4b8e-9d55-2f0a1e7b3c01");
    private static final UUID CREATIVE_ID = UUID.fromString("6c1f3a52-0f2e-4b8e-9d55-2f0a1e7b3c02");
    /** What is cleared around a hut once a test is over: the widest rewritten farm reaches 34 blocks from its hut. */
    private static final int CLEAR_XZ = 36;
    private static final int CLEAR_DOWN = 12;
    private static final int CLEAR_UP = 24;
    /** Blocks between two spots of a test that places many farms: their cleared boxes never meet. */
    private static final int SPOT = 2 * CLEAR_XZ + 8;

    private FarmFieldTests()
    {
    }

    // --- 1. Every farm served is ours ---

    /**
     * For every farm merge_farms.py rewrote (index.txt), at its 5 levels: Structurize reads our plan in place of the jar's (a
     * farmer hut at the anchor, no scarecrow, as many tagged field cells as fields.json says), sends our bytes to clients, and
     * the building stands at the same height from the hut as in MineColonies' plan (R10: the box grown down one layer under the
     * field moved its corner, not the hut).
     */
    @GameTest(template = "empty", batch = "farmField", timeoutTicks = 400)
    public static void servedFarmsHaveAField(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        StructurePacks.waitUntilFinishedLoading();
        final JsonObject fields = fields();
        final Map<String, StructurePackMeta> packs = packsByFolder();
        final List<String> variants = index();
        final List<String> problems = new ArrayList<>();
        final List<String> seen = new ArrayList<>();
        if (variants.size() != 22)
        {
            problems.add("index.txt lists " + variants.size() + " farms, 22 expected (styles of StylePacks.EXCLUDED keep the jar farm)");
        }
        for (final String variant : variants)
        {
            final String folder = variant.substring(0, variant.indexOf('/'));
            final String inPack = variant.substring(variant.indexOf('/') + 1);
            final StructurePackMeta pack = packs.get(folder);
            if (pack == null)
            {
                problems.add(variant + ": no loaded pack for the folder " + folder);
                continue;
            }
            final JsonObject entry = fields.getAsJsonObject(variant);
            if (entry == null)
            {
                problems.add(variant + ": not in fields.json");
                continue;
            }
            for (int n = 1; n <= 5; n++)
            {
                final String rel = inPack + n + ".blueprint";
                final String what = pack.getName() + " " + rel;
                final Blueprint ours = StructurePacks.getBlueprint(pack.getName(), rel, true, level.registryAccess());
                if (ours == null)
                {
                    problems.add(what + " does not load");
                    continue;
                }
                if (ours.getBlockState(ours.getPrimaryBlockOffset()).getBlock() != ModBlocks.blockHutFarmer)
                {
                    problems.add(what + ": the anchor is " + ours.getBlockState(ours.getPrimaryBlockOffset()) + ", not the farmer's hut");
                }
                if (BuildingUnlocks.hasScarecrow(ours))
                {
                    problems.add(what + ": a scarecrow is left");
                }
                final int tagged = countTag(hutData(ours), FarmFields.TAG);
                final int expected = entry.getAsJsonObject("levels").getAsJsonArray(String.valueOf(n)).size();
                if (tagged == 0 || tagged != expected)
                {
                    problems.add(what + ": " + tagged + " cells tagged " + FarmFields.TAG + ", fields.json says " + expected);
                }
                final byte[] sent = StructurePacks.getBlueprintData(pack.getName(), rel);
                final byte[] file = resource(RESOURCES + variant + n + ".blueprint");
                if (file == null || sent == null || !java.util.Arrays.equals(file, sent))
                {
                    problems.add(what + ": the bytes sent to clients are not our file");
                }
                if (n == 1)
                {
                    final String aligned = sameHeightAsTheJar(level, pack, rel, ours);
                    if (aligned.startsWith("!"))
                    {
                        problems.add(what + ": " + aligned.substring(1));
                    }
                    seen.add(variant + " " + aligned);
                }
            }
        }
        for (final String needed : List.of("medievaloak/agriculture/horticulture/farmer", "caledonia/agriculture/horticulture/alfarmer",
          "caledonia/agriculture/horticulture/farmer", "ancientathens/agriculture/horticulture/farm",
          "colonial/agriculture/horticulture/farm", "sandstone/agriculture/horticulture/farm", "shire/agriculture/horticulture/farm"))
        {
            if (!variants.contains(needed))
            {
                problems.add(needed + " is not served");
            }
        }
        InterregneMod.LOGGER.info("[farmField] fermes servies, bâtiment aligné sur la hutte : {}", seen);
        if (!problems.isEmpty())
        {
            helper.fail(problems.size() + " problem(s): " + String.join(" | ", problems));
            return;
        }
        helper.succeed();
    }

    /**
     * The jar's plan and ours, compared from their huts: the share of the jar's real blocks (not air, not substitution, not the
     * scarecrow) found at the same place in ours. The hut is the anchor, so with the box grown down a layer only the corner may
     * move; a building shifted by a layer would match far better one block up or down.
     *
     * @return the share as text, or the problem prefixed with "!".
     */
    private static String sameHeightAsTheJar(final ServerLevel level, final StructurePackMeta pack, final String rel, final Blueprint ours)
    {
        final Blueprint jar = jarBlueprint(level, pack, rel);
        if (jar == null)
        {
            return "!the jar's plan cannot be read";
        }
        final double[] share = new double[3];
        for (int dy = -1; dy <= 1; dy++)
        {
            share[dy + 1] = match(jar, ours, dy);
        }
        final String text = String.format(java.util.Locale.ROOT, "%.3f (un bloc plus bas %.3f, plus haut %.3f)", share[1], share[0], share[2]);
        if (share[1] < 0.9 || share[1] <= share[0] || share[1] <= share[2])
        {
            return "!the building does not stand where the jar's does from the hut: " + text;
        }
        return text;
    }

    private static double match(final Blueprint jar, final Blueprint ours, final int dy)
    {
        final BlockPos shift = ours.getPrimaryBlockOffset().subtract(jar.getPrimaryBlockOffset()).above(dy);
        int real = 0;
        int same = 0;
        for (int x = 0; x < jar.getSizeX(); x++)
        {
            for (int y = 0; y < jar.getSizeY(); y++)
            {
                for (int z = 0; z < jar.getSizeZ(); z++)
                {
                    final BlockState state = jar.getBlockState(new BlockPos(x, y, z));
                    if (state == null || !real(state))
                    {
                        continue;
                    }
                    real++;
                    final BlockPos at = new BlockPos(x, y, z).offset(shift);
                    if (at.getX() >= 0 && at.getY() >= 0 && at.getZ() >= 0 && at.getX() < ours.getSizeX() && at.getY() < ours.getSizeY()
                          && at.getZ() < ours.getSizeZ())
                    {
                        final BlockState there = ours.getBlockState(at);
                        same += there != null && there.getBlock() == state.getBlock() ? 1 : 0;
                    }
                }
            }
        }
        return real == 0 ? 0 : (double) same / real;
    }

    private static boolean real(final BlockState state)
    {
        final Block block = state.getBlock();
        return !state.isAir() && block != com.ldtteam.structurize.blocks.ModBlocks.blockSubstitution.get()
                 && block != com.ldtteam.structurize.blocks.ModBlocks.blockSolidSubstitution.get()
                 && block != com.ldtteam.structurize.blocks.ModBlocks.blockFluidSubstitution.get() && block != ModBlocks.blockScarecrow;
    }

    // --- 2. Planted, and following the crop ---

    /**
     * Medieval Oak's farm turned a quarter: its tagged cells, read back from the hut as the game reads them, are the plan's
     * farmland. Wheat at level 1, rice at level 2 (on MineColonies' flooded farmland, no wheat left, a bigger field), maize at
     * level 3, each ripe; then random ticks forced for a game minute and a half, a few dozen times what the game gives, leave
     * every soil and plant as it was. Nordic Spruce, whose box grew a layer down, is placed too: its building stands where the
     * jar's would from the same hut (R10).
     */
    @GameTest(template = "empty", batch = "farmField", timeoutTicks = 2600)
    public static void fieldIsPlantedAndFollowsTheCrop(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        StructurePacks.waitUntilFinishedLoading();
        final JsonObject fields = fields();
        final BlockPos hut = helper.absolutePos(new BlockPos(1, 40, 1));
        final BlockPos nordicHut = helper.absolutePos(new BlockPos(1, 80, 1));
        final String variant = "medievaloak/agriculture/horticulture/farmer";
        final JsonObject entry = fields.getAsJsonObject(variant);
        final int yg = entry.get("yg").getAsInt();

        final List<String> problems = new ArrayList<>();
        final java.util.concurrent.atomic.AtomicReference<Set<BlockPos>> field = new java.util.concurrent.atomic.AtomicReference<>(Set.of());
        try
        {
            int before = 0;
            final Farms.Crop[] crops = {Farms.Crop.BLE, Farms.Crop.RIZ, Farms.Crop.MAIS};
            for (int n = 1; n <= 3 && problems.isEmpty(); n++)
            {
                final Blueprint blueprint = place(level, "Medieval Oak", "agriculture/horticulture/farmer" + n + ".blueprint", hut, RotationMirror.R90);
                if (blueprint == null)
                {
                    problems.add("farmer" + n + " does not load");
                    break;
                }
                if (level.getBlockState(hut).getBlock() != ModBlocks.blockHutFarmer)
                {
                    problems.add("farmer" + n + " turned: the farmer's hut is not at the anchor, " + level.getBlockState(hut) + " is");
                    break;
                }
                final Set<BlockPos> cells = FarmFields.cells(level, hut);
                final int expected = entry.getAsJsonObject("levels").getAsJsonArray(String.valueOf(n)).size();
                if (cells.size() != expected || cells.size() <= before)
                {
                    problems.add("farmer" + n + ": " + cells.size() + " cells read from the hut, " + expected + " in fields.json, " + before + " at the level below");
                    break;
                }
                before = cells.size();
                // Before planting: the tags were turned with the hut, so each lands on the plan's own farmland, at the ground's height
                for (final BlockPos cell : cells)
                {
                    final BlockState soil = level.getBlockState(cell);
                    if (cell.getY() != hut.getY() + yg || !(soil.is(Blocks.FARMLAND) || soil.getBlock() instanceof com.minecolonies.core.blocks.MinecoloniesFarmland)
                          || !level.getBlockState(cell.above()).isAir() && !isCrop(level.getBlockState(cell.above())))
                    {
                        problems.add("farmer" + n + " turned: the tag at " + cell.subtract(hut).toShortString() + " from the hut is on " + soil
                                       + " under " + level.getBlockState(cell.above()) + " (ground expected " + yg + ")");
                        break;
                    }
                }
                if (!problems.isEmpty())
                {
                    break;
                }
                FarmFields.plant(level, hut, crops[n - 1]);
                field.set(cells);
                final String planted = checkPlanted(level, cells, crops[n - 1]);
                if (planted != null)
                {
                    problems.add("farmer" + n + " " + crops[n - 1].id() + ": " + planted);
                }
                final int left = countAround(level, hut, Blocks.WHEAT);
                if (n > 1 && left > 0)
                {
                    problems.add("farmer" + n + ": " + left + " wheat left after the change of crop");
                }
            }

            if (problems.isEmpty())
            {
                final String nordic = nordicStandsLikeTheJar(level, nordicHut);
                if (nordic != null)
                {
                    problems.add(nordic);
                }
            }
        }
        catch (final RuntimeException e)
        {
            problems.add(e.toString());
        }
        if (!problems.isEmpty())
        {
            clear(level, hut);
            clear(level, nordicHut);
            helper.fail(String.join(" | ", problems));
            return;
        }

        // Random ticks on every soil and plant, one round every 100 ticks for 1800 ticks: the field is wetted every 600
        final Set<BlockPos> cells = field.get();
        final int[] rounds = {0};
        helper.onEachTick(() -> {
            if (helper.getTick() % 100 == 0 && rounds[0] < 18)
            {
                rounds[0]++;
                for (final BlockPos cell : cells)
                {
                    level.getBlockState(cell).randomTick(level, cell, level.getRandom());
                    level.getBlockState(cell.above()).randomTick(level, cell.above(), level.getRandom());
                }
            }
        });
        helper.runAfterDelay(1900, () -> {
            final String after = checkPlanted(level, cells, Farms.Crop.MAIS);
            clear(level, hut);
            clear(level, nordicHut);
            if (rounds[0] < 18)
            {
                helper.fail("only " + rounds[0] + " rounds of random ticks ran");
            }
            else if (after != null)
            {
                helper.fail("after " + rounds[0] + " rounds of random ticks: " + after);
            }
            else
            {
                helper.succeed();
            }
        });
    }

    /**
     * @return what is wrong with the field, or null when every cell carries this crop ripe on the soil it needs.
     */
    private static String checkPlanted(final ServerLevel level, final Set<BlockPos> cells, final Farms.Crop crop)
    {
        final Block plant = switch (crop)
        {
            case BLE -> Blocks.WHEAT;
            case RIZ -> ModBlocks.blockRice;
            case MAIS -> ModBlocks.blockCorn;
            default -> throw new IllegalArgumentException(crop.id());
        };
        final Block soil = crop == Farms.Crop.BLE ? Blocks.FARMLAND : ((MinecoloniesCropBlock) plant).getPreferredFarmland();
        if (crop == Farms.Crop.RIZ && soil != ModBlocks.floodedFarmland)
        {
            return "rice prefers " + soil + ", not the flooded farmland";
        }
        int wrong = 0;
        String first = null;
        for (final BlockPos cell : cells)
        {
            final BlockState under = level.getBlockState(cell);
            final BlockState top = level.getBlockState(cell.above());
            final boolean ripe = top.getBlock() == plant
                                   && (plant instanceof CropBlock vanilla ? vanilla.isMaxAge(top) : ((MinecoloniesCropBlock) plant).isMaxAge(top));
            if (under.getBlock() != soil || !ripe)
            {
                wrong++;
                if (first == null)
                {
                    first = cell.toShortString() + " carries " + top + " on " + under;
                }
            }
        }
        return wrong == 0 ? null : wrong + " of " + cells.size() + " cells wrong, e.g. " + first + " (" + plant + " ripe on " + soil + " expected)";
    }

    /**
     * Nordic Spruce's farm, box grown a layer down under its field, placed from its hut: every real block of the jar's plan is
     * where the jar's plan would put it from the same hut.
     *
     * @return the problem, or null.
     */
    private static String nordicStandsLikeTheJar(final ServerLevel level, final BlockPos hut)
    {
        final String rel = "agriculture/horticulture/farmer1.blueprint";
        final StructurePackMeta pack = StructurePacks.getStructurePack("Nordic Spruce");
        final Blueprint jar = pack == null ? null : jarBlueprint(level, pack, rel);
        if (jar == null)
        {
            return "Nordic Spruce: the jar's farmer1 cannot be read";
        }
        final Blueprint ours = place(level, "Nordic Spruce", rel, hut, RotationMirror.NONE);
        if (ours == null)
        {
            return "Nordic Spruce: farmer1 does not load";
        }
        if (ours.getSizeY() <= jar.getSizeY())
        {
            return "Nordic Spruce: the box did not grow down (" + ours.getSizeY() + " layers, the jar's " + jar.getSizeY() + "): not the R10 case";
        }
        if (level.getBlockState(hut).getBlock() != ModBlocks.blockHutFarmer)
        {
            return "Nordic Spruce: the farmer's hut is not at the anchor, " + level.getBlockState(hut) + " is";
        }
        final BlockPos corner = hut.subtract(jar.getPrimaryBlockOffset());
        int real = 0;
        int same = 0;
        for (int x = 0; x < jar.getSizeX(); x++)
        {
            for (int y = 0; y < jar.getSizeY(); y++)
            {
                for (int z = 0; z < jar.getSizeZ(); z++)
                {
                    final BlockState state = jar.getBlockState(new BlockPos(x, y, z));
                    if (state != null && real(state))
                    {
                        real++;
                        same += level.getBlockState(corner.offset(x, y, z)).getBlock() == state.getBlock() ? 1 : 0;
                    }
                }
            }
        }
        if (real == 0 || same < real * 0.9)
        {
            return "Nordic Spruce placed: " + same + " of the jar's " + real + " blocks where the jar's plan puts them from the hut (R10)";
        }
        InterregneMod.LOGGER.info("[farmField] Nordic Spruce farmer1 posé : {} des {} blocs du jar à leur place depuis la hutte", same, real);
        return null;
    }

    // --- 3. Kept from trampling and breaking ---

    /**
     * Without any colony: a zombie and a survival player landing on the field leave soil and plant, a survival player cannot
     * break either, for wheat on vanilla farmland and for maize on MineColonies' farmland. The same falls on loose farmland do
     * turn it to dirt, so the trampling is really tried. A stone put on a cell stays breakable, and a creative player breaks the
     * field.
     */
    @GameTest(template = "empty", batch = "farmField", timeoutTicks = 200)
    public static void fieldResistsTramplingAndBreaking(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        StructurePacks.waitUntilFinishedLoading();
        final BlockPos hut = helper.absolutePos(new BlockPos(1, 120, 1));
        final List<String> problems = new ArrayList<>();
        try
        {
            if (place(level, "Medieval Oak", "agriculture/horticulture/farmer1.blueprint", hut, RotationMirror.NONE) == null)
            {
                helper.fail("Medieval Oak farmer1 does not load");
                return;
            }
            final List<BlockPos> cells = new ArrayList<>(FarmFields.cells(level, hut));
            if (cells.size() < 4)
            {
                helper.fail("only " + cells.size() + " field cells read from the hut");
                return;
            }
            cells.sort(java.util.Comparator.comparingLong(BlockPos::asLong));
            final ServerPlayer survival = player(level, SURVIVAL_ID, "champ-survie", GameType.SURVIVAL, hut);
            final ServerPlayer creative = player(level, CREATIVE_ID, "champ-creatif", GameType.CREATIVE, hut);
            final Entity zombie = EntityType.ZOMBIE.create(level);
            final BlockPos loose = hut.above(30);

            for (final Farms.Crop crop : new Farms.Crop[] {Farms.Crop.BLE, Farms.Crop.MAIS})
            {
                FarmFields.plant(level, hut, crop);
                final BlockPos cell = cells.get(0);
                final BlockState soil = level.getBlockState(cell);
                final BlockState plant = level.getBlockState(cell.above());

                // The control: the same soil, loose, high above the farm, trampled by the same falls
                for (final Entity faller : new Entity[] {zombie, survival})
                {
                    level.setBlock(loose, soil, Block.UPDATE_CLIENTS);
                    soil.getBlock().fallOn(level, soil, loose, faller, 3.0F);
                    if (!level.getBlockState(loose).is(Blocks.DIRT))
                    {
                        problems.add(crop.id() + ": a " + faller.getType().getDescriptionId() + " falling on loose " + soil.getBlock()
                                       + " left " + level.getBlockState(loose) + ", not dirt: the trampling is not tried");
                    }
                    soil.getBlock().fallOn(level, soil, cell, faller, 3.0F);
                    if (level.getBlockState(cell) != soil || level.getBlockState(cell.above()) != plant)
                    {
                        problems.add(crop.id() + ": a " + faller.getType().getDescriptionId() + " trampled the field, " + level.getBlockState(cell)
                                       + " under " + level.getBlockState(cell.above()));
                    }
                }
                level.setBlock(loose, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);

                survival.gameMode.destroyBlock(cell.above());
                survival.gameMode.destroyBlock(cell);
                if (level.getBlockState(cell) != soil || level.getBlockState(cell.above()) != plant)
                {
                    problems.add(crop.id() + ": a survival player broke the field, " + level.getBlockState(cell) + " under " + level.getBlockState(cell.above()));
                }
            }

            // Anything else put on a cell is the player's own
            final BlockPos stoneOn = cells.get(1);
            level.setBlock(stoneOn.above(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            survival.gameMode.destroyBlock(stoneOn.above());
            if (!level.getBlockState(stoneOn.above()).isAir())
            {
                problems.add("a stone put on the field could not be broken in survival: " + level.getBlockState(stoneOn.above()));
            }

            final BlockPos broken = cells.get(2);
            creative.gameMode.destroyBlock(broken.above());
            creative.gameMode.destroyBlock(broken);
            if (!level.getBlockState(broken.above()).isAir() || !level.getBlockState(broken).isAir())
            {
                problems.add("a creative player could not break the field: " + level.getBlockState(broken) + " under " + level.getBlockState(broken.above()));
            }
        }
        catch (final RuntimeException e)
        {
            problems.add(e.toString());
        }
        finally
        {
            clear(level, hut);
        }
        if (!problems.isEmpty())
        {
            helper.fail(String.join(" | ", problems));
            return;
        }
        helper.succeed();
    }

    // --- 4. No scarecrow field anywhere ---

    /**
     * A plan holding a scarecrow is a farm field, refused whatever the town hall level and even outside any colony (build wand,
     * creative building); a Plantation field is still a field and is not refused. Both kinds read from MineColonies' real plans.
     */
    @GameTest(template = "empty", batch = "farmField", timeoutTicks = 200)
    public static void noScarecrowPlans(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        StructurePacks.waitUntilFinishedLoading();
        final List<String> problems = new ArrayList<>();

        if (BuildingUnlocks.kindOfPlan("agriculture/fields/farm", "dirt", true) != BuildingUnlocks.PlanKind.FARM_FIELD)
        {
            problems.add("a plan with a scarecrow is not a FARM_FIELD");
        }
        for (final int townHall : new int[] {0, 1, 5})
        {
            if (!BuildingUnlocks.FARM_FIELD_REFUSAL.equals(BuildingUnlocks.planRefusal(BuildingUnlocks.PlanKind.FARM_FIELD, townHall)))
            {
                problems.add("planRefusal lets a farm field through at town hall level " + townHall);
            }
        }
        if (BuildingUnlocks.kindOfPlan("agriculture/fields/plantation", "blockhutplantationfield", false) != BuildingUnlocks.PlanKind.FIELD)
        {
            problems.add("a Plantation field is no longer a FIELD");
        }
        for (final int townHall : new int[] {1, 5})
        {
            if (BuildingUnlocks.planRefusal(BuildingUnlocks.PlanKind.FIELD, townHall) != null)
            {
                problems.add("planRefusal refuses a Plantation field at town hall level " + townHall);
            }
        }
        if (!BuildingUnlocks.FARM_FIELD_REFUSAL.equals(BuildingUnlocks.refusal(null, Blocks.DIRT, "agriculture/fields/farm/field.blueprint", true)))
        {
            problems.add("refusal(null, …, scarecrow) lets a farm field through outside any colony");
        }

        // The real plans of a style that has both
        final StructurePackMeta athens = packsByFolder().get("ancientathens");
        if (athens == null)
        {
            problems.add("the Ancient Athens pack is not loaded");
        }
        else
        {
            final String farmPath = "agriculture/fields/farm/field.blueprint";
            final String kelpPath = "agriculture/fields/plantation/kelp.blueprint";
            final Blueprint farm = StructurePacks.getBlueprint(athens.getName(), farmPath, true, level.registryAccess());
            final Blueprint kelp = StructurePacks.getBlueprint(athens.getName(), kelpPath, true, level.registryAccess());
            if (farm == null || kelp == null)
            {
                problems.add("Ancient Athens' field plans do not load");
            }
            else
            {
                if (!BuildingUnlocks.hasScarecrow(farm))
                {
                    problems.add(farmPath + ": no scarecrow found in its palette");
                }
                if (BuildingUnlocks.hasScarecrow(kelp))
                {
                    problems.add(kelpPath + ": a scarecrow found in a Plantation field");
                }
                final Block farmAnchor = farm.getBlockState(farm.getPrimaryBlockOffset()).getBlock();
                final Block kelpAnchor = kelp.getBlockState(kelp.getPrimaryBlockOffset()).getBlock();
                if (BuildingUnlocks.refusal(null, farmAnchor, farmPath, BuildingUnlocks.hasScarecrow(farm)) == null)
                {
                    problems.add(farmPath + " (anchored on " + farmAnchor + ") is not refused outside a colony");
                }
                if (BuildingUnlocks.refusal(null, kelpAnchor, kelpPath, BuildingUnlocks.hasScarecrow(kelp)) != null)
                {
                    problems.add(kelpPath + " is refused outside a colony");
                }
                final String anchorId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(kelpAnchor).getPath();
                if (BuildingUnlocks.kindOfPlan("agriculture/fields/plantation", anchorId, false) != BuildingUnlocks.PlanKind.FIELD)
                {
                    problems.add(kelpPath + " (anchored on " + anchorId + ") is not read as a Plantation field");
                }
            }
        }
        if (!problems.isEmpty())
        {
            helper.fail(String.join(" | ", problems));
            return;
        }
        helper.succeed();
    }

    // --- 5. The farm can be placed in every style the catalogue offers ---

    /**
     * Every pack the catalogue offers, and every plan of it anchored on the farmer's hut, whatever its file name: at each of
     * its levels the plan the server reads must pass {@link BuildingUnlocks#refusal} (a scarecrow left in it refuses it) and
     * carry field cells. Each variant is then placed at level 1 and the field planted. Found missing once: the farms MineColonies
     * names {@code farmN} instead of {@code farmerN}.
     * <p>
     * Each farm gets a spot of its own: the whole test runs in one tick, and the light engine has not caught up with a farm
     * just cleared, so wheat planted in its place reads the old shade and pops off (seen once on a busy server).
     */
    @GameTest(template = "empty", batch = "farmStyles", timeoutTicks = 400)
    public static void everyOfferedStyleCanPlaceItsFarm(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        StructurePacks.waitUntilFinishedLoading();
        final List<String> problems = new ArrayList<>();
        int spots = 0;
        int styles = 0;
        int plans = 0;
        int placed = 0;
        for (final StructurePackMeta pack : StructurePacks.getPackMetas())
        {
            if (!pack.getPath().toString().replace('\\', '/').contains("blueprints/minecolonies") || !StylePacks.isOffered(pack, false))
            {
                continue;
            }
            styles++;
            final List<String> farms = farmPlans(pack);
            if (farms.isEmpty())
            {
                problems.add(pack.getName() + ": no farm plan found");
            }
            for (final String rel : farms)
            {
                plans++;
                final String what = pack.getName() + " " + rel;
                final Blueprint blueprint = StructurePacks.getBlueprint(pack.getName(), rel, true, level.registryAccess());
                if (blueprint == null)
                {
                    problems.add(what + " does not load");
                    continue;
                }
                final Block anchor = blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).getBlock();
                final String refusal = BuildingUnlocks.refusal(null, anchor, rel, BuildingUnlocks.hasScarecrow(blueprint));
                if (refusal != null)
                {
                    problems.add(what + " is refused: " + refusal);
                    continue;
                }
                if (countTag(hutData(blueprint), FarmFields.TAG) == 0)
                {
                    problems.add(what + ": no field cell");
                    continue;
                }
                if (!rel.endsWith("1.blueprint"))
                {
                    continue;
                }
                final BlockPos hut = helper.absolutePos(new BlockPos(1 + SPOT * spots++, 160, 1));
                try
                {
                    place(level, pack.getName(), rel, hut, RotationMirror.NONE);
                    final Set<BlockPos> cells = FarmFields.cells(level, hut);
                    if (level.getBlockState(hut).getBlock() != ModBlocks.blockHutFarmer || cells.size() != countTag(hutData(blueprint), FarmFields.TAG))
                    {
                        problems.add(what + " placed: " + level.getBlockState(hut).getBlock() + " at the hut, " + cells.size() + " field cells");
                    }
                    else
                    {
                        FarmFields.plant(level, hut, Farms.Crop.BLE);
                        final String planted = checkPlanted(level, cells, Farms.Crop.BLE);
                        if (planted != null)
                        {
                            problems.add(what + " placed: " + planted);
                        }
                        placed++;
                    }
                }
                finally
                {
                    clear(level, hut);
                }
            }
        }
        InterregneMod.LOGGER.info("[farmStyles] {} styles proposés, {} plans de ferme vérifiés, {} fermes posées", styles, plans, placed);
        // 23 packs of MineColonies, 6 left out by StylePacks.EXCLUDED
        if (styles != 17)
        {
            problems.add(styles + " MineColonies styles offered, 17 expected");
        }
        if (!problems.isEmpty())
        {
            helper.fail(problems.size() + " problem(s): " + String.join(" | ", problems.subList(0, Math.min(10, problems.size()))));
            return;
        }
        helper.succeed();
    }

    /** The plans of a pack anchored on the farmer's hut, read from the pack's own files (the jar's, not ours). */
    private static List<String> farmPlans(final StructurePackMeta pack)
    {
        try (var files = Files.walk(pack.getPath()))
        {
            return files.filter(f -> f.toString().endsWith(".blueprint")).filter(FarmFieldTests::hasFarmerHut)
              .map(f -> pack.getPath().relativize(f).toString().replace('\\', '/')).sorted().toList();
        }
        catch (final IOException e)
        {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static boolean hasFarmerHut(final java.nio.file.Path file)
    {
        try
        {
            final CompoundTag nbt = NbtIo.readCompressed(new ByteArrayInputStream(Files.readAllBytes(file)), NbtAccounter.unlimitedHeap());
            final ListTag palette = nbt.getList("palette", Tag.TAG_COMPOUND);
            for (int i = 0; i < palette.size(); i++)
            {
                if ("minecolonies:blockhutfarmer".equals(palette.getCompound(i).getString("Name")))
                {
                    return true;
                }
            }
            return false;
        }
        catch (final IOException e)
        {
            throw new java.io.UncheckedIOException(e);
        }
    }

    // --- Tools ---

    /**
     * Place a plan from its pack at this hut, then sync its data into the placed hut as the game does after every placement.
     * The handler turns the blueprint itself, so the data synced is the turned one, as in {@code InstantBuilder.complete}.
     */
    private static Blueprint place(final ServerLevel level, final String pack, final String rel, final BlockPos hut, final RotationMirror rotation)
    {
        final Blueprint blueprint = StructurePacks.getBlueprint(pack, rel, true, level.registryAccess());
        if (blueprint == null)
        {
            return null;
        }
        final PlaceStructureOperation operation = new PlaceStructureOperation(
          new StructurePlacer(new CreativeStructureHandler(level, hut, blueprint, rotation, true)), null);
        int calls = 0;
        while (!operation.apply(level) && ++calls < 1_000_000)
        {
            // a few blocks per call
        }
        InstantBuilder.syncBlueprintData(level, hut, blueprint);
        return blueprint;
    }

    /** Everything around a hut back to air, and its field forgotten, so no later test finds them. */
    private static void clear(final ServerLevel level, final BlockPos hut)
    {
        FarmFields.forget(level, hut);
        final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = -CLEAR_XZ; x <= CLEAR_XZ; x++)
        {
            for (int z = -CLEAR_XZ; z <= CLEAR_XZ; z++)
            {
                for (int y = -CLEAR_DOWN; y <= CLEAR_UP; y++)
                {
                    at.setWithOffset(hut, x, y, z);
                    if (!level.getBlockState(at).isAir())
                    {
                        // No shape update: the crops popped as items, some in chunks whose entities were not loaded yet, missed below
                        // and found on the ground by whichever test came next (the walls')
                        level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
            }
        }
        // Items dropped by what was cleared (doors, plants)
        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
          new net.minecraft.world.phys.AABB(hut).inflate(CLEAR_XZ + 2, CLEAR_UP + 2, CLEAR_XZ + 2)).forEach(Entity::discard);
    }

    private static int countAround(final ServerLevel level, final BlockPos hut, final Block block)
    {
        int count = 0;
        final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = -CLEAR_XZ; x <= CLEAR_XZ; x++)
        {
            for (int z = -CLEAR_XZ; z <= CLEAR_XZ; z++)
            {
                for (int y = -CLEAR_DOWN; y <= CLEAR_UP; y++)
                {
                    at.setWithOffset(hut, x, y, z);
                    count += level.getBlockState(at).getBlock() == block ? 1 : 0;
                }
            }
        }
        return count;
    }

    private static boolean isCrop(final BlockState state)
    {
        return state.getBlock() instanceof CropBlock || state.getBlock() instanceof MinecoloniesCropBlock;
    }

    private static ServerPlayer player(final ServerLevel level, final UUID id, final String name, final GameType mode, final BlockPos near)
    {
        final ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(id, name));
        player.moveTo(near.getX() + 0.5, near.getY() + 1, near.getZ() + 0.5);
        player.setGameMode(mode);
        return player;
    }

    /** The hut's block entity data in a blueprint, where the position tags live. */
    private static CompoundTag hutData(final Blueprint blueprint)
    {
        final BlockPos hut = blueprint.getPrimaryBlockOffset();
        final CompoundTag[][][] tiles = blueprint.getTileEntities();
        final CompoundTag data = tiles == null ? null : tiles[hut.getY()][hut.getZ()][hut.getX()];
        return data == null ? new CompoundTag() : data;
    }

    /** How many string values in this tree equal this text: one per position carrying the tag. */
    private static int countTag(final Tag tag, final String text)
    {
        if (tag instanceof StringTag string)
        {
            return string.getAsString().equals(text) ? 1 : 0;
        }
        int count = 0;
        if (tag instanceof CompoundTag compound)
        {
            for (final String key : compound.getAllKeys())
            {
                count += countTag(compound.get(key), text);
            }
        }
        else if (tag instanceof ListTag list)
        {
            for (final Tag element : list)
            {
                count += countTag(element, text);
            }
        }
        return count;
    }

    /**
     * MineColonies' own plan, read straight from its pack: {@code Files.readAllBytes} outside {@link StructurePacks}, which our
     * mixin redirects to the rewritten farm.
     */
    private static Blueprint jarBlueprint(final ServerLevel level, final StructurePackMeta pack, final String rel)
    {
        try
        {
            final byte[] bytes = Files.readAllBytes(pack.getPath().resolve(rel));
            final CompoundTag nbt = NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtAccounter.unlimitedHeap());
            return BlueprintUtil.readBlueprintFromNBT(nbt, level.registryAccess());
        }
        catch (final IOException | RuntimeException e)
        {
            InterregneMod.LOGGER.warn("[farmField] plan du jar illisible : {} {}", pack.getName(), rel, e);
            return null;
        }
    }

    /** Loaded packs by their folder name ({@code medievaloak}, {@code caledonia}…), MineColonies' own first. */
    private static Map<String, StructurePackMeta> packsByFolder()
    {
        final Map<String, StructurePackMeta> packs = new HashMap<>();
        for (final StructurePackMeta meta : StructurePacks.getPackMetas())
        {
            final var name = meta.getPath().getFileName();
            if (name == null)
            {
                continue;
            }
            final String folder = name.toString().replace("/", "");
            final boolean minecolonies = meta.getPath().toString().replace('\\', '/').contains("blueprints/minecolonies");
            if (minecolonies || !packs.containsKey(folder))
            {
                packs.put(folder, meta);
            }
        }
        return packs;
    }

    private static List<String> index()
    {
        final byte[] bytes = resource(RESOURCES + "index.txt");
        return bytes == null ? List.of()
          : new String(bytes, StandardCharsets.UTF_8).lines().map(String::strip).filter(l -> !l.isEmpty()).toList();
    }

    private static JsonObject fields()
    {
        try (InputStream in = FarmFieldTests.class.getResourceAsStream(RESOURCES + "fields.json"))
        {
            if (in == null)
            {
                return new JsonObject();
            }
            final JsonElement root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            return root.isJsonObject() ? root.getAsJsonObject() : new JsonObject();
        }
        catch (final IOException e)
        {
            return new JsonObject();
        }
    }

    private static byte[] resource(final String path)
    {
        try (InputStream in = FarmFieldTests.class.getResourceAsStream(path))
        {
            return in == null ? null : in.readAllBytes();
        }
        catch (final IOException e)
        {
            return null;
        }
    }
}
