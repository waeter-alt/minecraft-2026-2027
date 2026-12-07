package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.blueprints.v1.BlueprintUtil;
import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildingextensions.IBuildingExtension;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.util.ColonyUtils;
import com.minecolonies.core.blocks.BlockScarecrow;
import com.minecolonies.core.blocks.MinecoloniesCropBlock;
import com.minecolonies.core.colony.buildingextensions.FarmField;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.colony.BuildContext;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.colony.FarmChoice;
import fr.kodistan.interregne.colony.InstantBuilder;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.FarmCropPayload;
import fr.kodistan.interregne.production.FarmFields;
import fr.kodistan.interregne.production.Farms;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateRequirements;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The farm's own field on a real colony ({@code scenario=ferme-champ}, about 30000 ticks, runs on {@code runServer} without a
 * player). Every construction goes the way a player's does: the order is held by {@link FarmChoice}, the crop comes back
 * as the window's answer, then {@code InstantBuilder} and its building site lay the plan.
 * <ol>
 *   <li>a Medieval Oak farm is built with wheat: its field carries ripe wheat on farmland;</li>
 *   <li>upgraded with rice: ripe rice on flooded farmland, no wheat left, more cells, the farm now produces rice;</li>
 *   <li>an upgrade with maize refused for lack of Couronnes: neither the farm's crop nor its field change;</li>
 *   <li>plants broken in creative (the field resists a survival player), then a repair: the field is planted again;</li>
 *   <li>old world: MineColonies' own farm 1 with its scarecrows and their registered fields, upgraded to our plan: no error
 *       logged;</li>
 *   <li>the first farm demolished: its cells are no longer protected.</li>
 * </ol>
 */
public class FarmFieldScenario implements Scenario
{
    public static final String PACK = "Medieval Oak";
    public static final String FOLDER = "agriculture/horticulture/";
    private static final String VARIANT = "farmer";

    /** Ticks a step may wait for its building site before it is failed. */
    private static final long STEP_TIMEOUT = 6000;
    /** Ticks the refused upgrade is watched, in case a site starts after all. */
    private static final long REFUSED_WATCH = 400;
    /** Ticks the old world's farm runs once upgraded, so the colony ticks over its leftover scarecrow fields. */
    private static final long OLD_WORLD_RUN = 1200;

    private enum Step
    {
        BUILD, UPGRADE, REFUSED, REPAIR, OLD_WORLD, OLD_WORLD_RUN, DEMOLITION, DONE
    }

    private final List<String> lines = new ArrayList<>();
    private final List<String> errors = Collections.synchronizedList(new ArrayList<>());
    private final List<String> oldWorldErrors = Collections.synchronizedList(new ArrayList<>());
    private final List<AABB> taken = new ArrayList<>();
    private AbstractAppender appender;
    private volatile boolean watchingOldWorld;

    private ServerPlayer creator;
    private ServerPlayer poor;
    private IBuilding farm;
    private IBuilding oldFarm;
    private List<BlockPos> scarecrows = List.of();
    private Step step = Step.BUILD;
    /** What the scenario is doing right now, to tell where a logged error comes from. */
    private volatile String doing = "";
    private long since;
    private boolean siteSeen;
    private int level1Cells;
    private int level2Cells;
    private long savedTreasury;

    @Override
    public List<String> setup(final IColony colony, final ServerLevel level)
    {
        final List<String> out = new ArrayList<>();
        listenToLog();
        final BlockPos c = colony.getCenter();
        // No player on a test server: keep the colony loaded and ticking
        for (int cz = (c.getZ() - 128) >> 4; cz <= (c.getZ() + 128) >> 4; cz++)
        {
            for (int cx = (c.getX() - 128) >> 4; cx <= (c.getX() + 128) >> 4; cx++)
            {
                level.setChunkForced(cx, cz, true);
            }
        }
        final var townHall = colony.getBuildingManager().getTownHall();
        if (townHall != null && townHall.getBuildingLevel() < 5)
        {
            townHall.setBuildingLevel(5);
        }
        for (final IBuilding b : colony.getBuildingManager().getBuildings().values())
        {
            final Tuple<BlockPos, BlockPos> corners = b.getCorners();
            if (corners != null)
            {
                taken.add(AABB.encapsulatingFullBlocks(corners.getA(), corners.getB()).inflate(3));
            }
        }
        creator = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ferme-createur"));
        creator.setGameMode(GameType.CREATIVE);
        poor = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ferme-fauche"));
        // Officers: otherwise MineColonies' own protection forbids them any block of the colony, and says nothing of ours
        colony.getPermissions().addPlayer(creator.getGameProfile(), colony.getPermissions().getRankOfficer());
        colony.getPermissions().addPlayer(poor.getGameProfile(), colony.getPermissions().getRankOfficer());

        farm = placeFarm(level, colony, PACK, VARIANT, creator, taken);
        out.add("ferme A posée en " + farm.getPosition().toShortString() + " (" + PACK + " " + VARIANT + ")");
        ask(creator, farm, Farms.Crop.BLE, 0);
        since = 0;
        return out;
    }

    @Override
    public void tick(final IColony colony, final ServerLevel level, final long now)
    {
        if (step == Step.DONE)
        {
            return;
        }
        if (since == 0)
        {
            since = now;
        }
        if (pendingAnswer != null && now >= answerAt)
        {
            final Runnable run = pendingAnswer;
            pendingAnswer = null;
            run.run();
        }
        final long waited = now - since;
        switch (step)
        {
            case BUILD ->
            {
                if (built(farm, 1))
                {
                    level1Cells = checkBuild(level);
                    ask(creator, farm, Farms.Crop.RIZ, now);
                    next(Step.UPGRADE, now);
                }
                else if (waited > STEP_TIMEOUT)
                {
                    fail("1. construction : ferme toujours au niveau " + farm.getBuildingLevel() + " après " + STEP_TIMEOUT + " ticks");
                }
            }
            case UPGRADE ->
            {
                if (built(farm, 2))
                {
                    checkUpgrade(level);
                    refuse(colony, level, now);
                    next(Step.REFUSED, now);
                }
                else if (waited > STEP_TIMEOUT)
                {
                    fail("2. amélioration : ferme toujours au niveau " + farm.getBuildingLevel());
                }
            }
            case REFUSED ->
            {
                if (ConstructionManager.siteLevel(farm) != null)
                {
                    siteSeen = true;
                }
                if (waited > REFUSED_WATCH)
                {
                    checkRefused(colony, level);
                    breakAndRepair(level);
                    next(Step.REPAIR, now);
                }
            }
            case REPAIR ->
            {
                if (ConstructionManager.siteLevel(farm) != null)
                {
                    siteSeen = true;
                }
                else if (siteSeen)
                {
                    lines.add(fieldCheck("4. réparation", level, FarmFields.cells(level, farm.getPosition()), ModBlocks.blockRice, ModBlocks.floodedFarmland, level2Cells));
                    startOldWorld(colony, level, now);
                    next(Step.OLD_WORLD, now);
                }
                else if (waited > STEP_TIMEOUT)
                {
                    fail("4. réparation : aucun chantier de réparation n'a démarré");
                }
            }
            case OLD_WORLD ->
            {
                if (oldFarm == null)
                {
                    next(Step.DEMOLITION, now);
                    demolish(level);
                }
                else if (built(oldFarm, 2))
                {
                    next(Step.OLD_WORLD_RUN, now);
                }
                else if (waited > STEP_TIMEOUT)
                {
                    watchingOldWorld = false;
                    lines.add("FAIL 5. vieux monde : la ferme du jar n'a pas été améliorée (niveau " + oldFarm.getBuildingLevel() + ")");
                    demolish(level);
                    next(Step.DEMOLITION, now);
                }
            }
            case OLD_WORLD_RUN ->
            {
                if (waited > OLD_WORLD_RUN)
                {
                    checkOldWorld(colony, level);
                    demolish(level);
                    next(Step.DEMOLITION, now);
                }
            }
            case DEMOLITION ->
            {
                if (ConstructionManager.siteLevel(farm) != null)
                {
                    siteSeen = true;
                }
                else if (siteSeen)
                {
                    checkDemolition(level);
                    next(Step.DONE, now);
                }
                else if (waited > STEP_TIMEOUT)
                {
                    fail("6. démolition : aucun chantier de démolition n'a démarré");
                }
            }
            default ->
            {
            }
        }
    }

    private void next(final Step to, final long now)
    {
        step = to;
        since = now;
        siteSeen = false;
    }

    private void fail(final String why)
    {
        lines.add("FAIL " + why + " : la suite n'est pas jouée");
        step = Step.DONE;
    }

    // ---- 1. construction ----

    private int checkBuild(final ServerLevel level)
    {
        final Set<BlockPos> cells = FarmFields.cells(level, farm.getPosition());
        lines.add(fieldCheck("1. construction", level, cells, Blocks.WHEAT, Blocks.FARMLAND, 0));
        lines.add(groundCheck(level, cells));
        final Farms.Crop crop = Farms.cropOf(level.getServer(), farm);
        lines.add(crop == Farms.Crop.BLE ? "PASS 1. la ferme produit du blé" : "FAIL 1. la ferme produit " + crop.id() + " au lieu du blé");
        final String next = farm.getBlueprintPath().replace("1.blueprint", "2.blueprint");
        lines.add("INFO 1. plan de la hutte après construction : pack « " + farm.getStructurePack() + " », chemin « " + farm.getBlueprintPath() + " », niveau 2 "
                    + (StructurePacks.getBlueprint(farm.getStructurePack(), next, level.registryAccess()) == null ? "introuvable" : "trouvé"));
        return cells.size();
    }

    /**
     * The field lies flush with the terrain around the farm (the ground block two steps out of each corner), neither on a
     * dirt stand nor in a pit: the farm was placed by the build tool's rule (findSpot), so this checks the plan's groundlevel.
     */
    private String groundCheck(final ServerLevel level, final Set<BlockPos> cells)
    {
        final Tuple<BlockPos, BlockPos> corners = farm.getCorners();
        if (cells.isEmpty() || corners == null)
        {
            return "FAIL 1. sol : pas de champ ou pas d'emprise";
        }
        final BlockPos a = corners.getA();
        final BlockPos b = corners.getB();
        final List<Integer> terrain = new ArrayList<>();
        for (final int[] xz : new int[][] {{a.getX() - 2, a.getZ() - 2}, {a.getX() - 2, b.getZ() + 2}, {b.getX() + 2, a.getZ() - 2}, {b.getX() + 2, b.getZ() + 2}})
        {
            terrain.add(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, xz[0], xz[1]) - 1);
        }
        final Set<Integer> fieldY = new java.util.TreeSet<>();
        cells.forEach(cell -> fieldY.add(cell.getY()));
        final boolean flush = fieldY.size() == 1 && terrain.stream().allMatch(y -> y.equals(fieldY.iterator().next()));
        return (flush ? "PASS" : "FAIL") + " 1. sol : terre du champ à y=" + fieldY + ", terrain autour de la ferme à y=" + terrain
                 + (flush ? ", au ras du sol" : " (estrade ou fosse)");
    }

    // ---- 2. upgrade with rice ----

    private void checkUpgrade(final ServerLevel level)
    {
        final Set<BlockPos> cells = FarmFields.cells(level, farm.getPosition());
        level2Cells = cells.size();
        lines.add(fieldCheck("2. amélioration au riz", level, cells, ModBlocks.blockRice, ModBlocks.floodedFarmland, level1Cells + 1));
        final int wheat = count(level, cells, Blocks.WHEAT);
        lines.add(wheat == 0 ? "PASS 2. plus un seul blé sur le champ" : "FAIL 2. " + wheat + " blé(s) restent sur le champ");
        final Farms.Crop crop = Farms.cropOf(level.getServer(), farm);
        lines.add(crop == Farms.Crop.RIZ ? "PASS 2. la ferme produit désormais du riz" : "FAIL 2. la ferme produit " + crop.id() + " au lieu du riz");
    }

    // ---- 3. upgrade refused for lack of Couronnes ----

    private void refuse(final IColony colony, final ServerLevel level, final long now)
    {
        final RegionalTreasury treasury = RegionalTreasury.get(level.getServer());
        savedTreasury = treasury.balance(colony);
        if (savedTreasury > 0)
        {
            treasury.spend(colony, savedTreasury);
        }
        poor.getInventory().clearContent();
        // The crates are there: the refusal can only come from the Couronnes
        for (final Map.Entry<Crate, Integer> need : CrateRequirements.forLevel(3).entrySet())
        {
            poor.getInventory().add(need.getKey().stack(need.getValue()));
        }
        ask(poor, farm, Farms.Crop.MAIS, now);
    }

    private void checkRefused(final IColony colony, final ServerLevel level)
    {
        if (savedTreasury > 0)
        {
            RegionalTreasury.get(level.getServer()).credit(colony, savedTreasury);
        }
        final Set<BlockPos> cells = FarmFields.cells(level, farm.getPosition());
        final Farms.Crop crop = Farms.cropOf(level.getServer(), farm);
        final int maize = count(level, cells, ModBlocks.blockCorn);
        final int rice = count(level, cells, ModBlocks.blockRice);
        final boolean unchanged = farm.getBuildingLevel() == 2 && !siteSeen && crop == Farms.Crop.RIZ && maize == 0 && rice == cells.size();
        lines.add(unchanged ? "PASS 3. amélioration refusée faute de couronnes : niveau 2, culture riz, champ " + rice + "/" + cells.size() + " riz, aucun chantier"
          : "FAIL 3. après le refus : niveau " + farm.getBuildingLevel() + ", chantier " + siteSeen + ", culture " + crop.id() + ", riz " + rice + "/" + cells.size()
            + ", maïs " + maize);
    }

    // ---- 4. broken in creative, then repaired ----

    private void breakAndRepair(final ServerLevel level)
    {
        final List<BlockPos> cells = new ArrayList<>(FarmFields.cells(level, farm.getPosition()));
        cells.sort(BlockPos::compareTo);
        if (cells.size() < 5)
        {
            lines.add("FAIL 4. le champ n'a que " + cells.size() + " case(s)");
            return;
        }
        // Protected against a survival player
        final BlockPos guarded = cells.getFirst().above();
        final boolean survivalBroke = poor.gameMode.destroyBlock(guarded) || level.getBlockState(guarded).isAir();
        // Control: the same player breaks a block of the colony outside the field
        final BlockPos control = farm.getPosition().above(30);
        level.setBlockAndUpdate(control, Blocks.DIRT.defaultBlockState());
        final boolean controlBroke = poor.gameMode.destroyBlock(control) && level.getBlockState(control).isAir();
        lines.add(!survivalBroke && controlBroke ? "PASS 4. un joueur en survie ne casse pas une plante du champ, mais casse un bloc hors du champ"
          : "FAIL 4. joueur en survie : plante du champ cassée " + survivalBroke + ", bloc témoin hors du champ cassé " + controlBroke);
        // Allowed in creative: three plants and one farmland
        int broken = 0;
        for (int i = 1; i <= 3; i++)
        {
            creator.gameMode.destroyBlock(cells.get(i).above());
            broken += level.getBlockState(cells.get(i).above()).isAir() ? 1 : 0;
        }
        creator.gameMode.destroyBlock(cells.get(4 % cells.size()).above());
        creator.gameMode.destroyBlock(cells.get(4 % cells.size()));
        final boolean landGone = !level.getBlockState(cells.get(4 % cells.size())).is(ModBlocks.floodedFarmland);
        lines.add(broken == 3 && landGone ? "PASS 4. en créatif, 3 plantes et 1 terre du champ cassées"
          : "FAIL 4. en créatif, seulement " + broken + "/3 plante(s) cassée(s), terre cassée : " + landGone);
        BuildContext.begin(creator);
        try
        {
            farm.requestRepair(BlockPos.ZERO);
        }
        finally
        {
            BuildContext.end();
        }
    }

    // ---- 5. old world: MineColonies' farm with its scarecrows, upgraded to our plan ----

    private void startOldWorld(final IColony colony, final ServerLevel level, final long now)
    {
        try
        {
            final StructurePackMeta pack = StructurePacks.getStructurePack(PACK);
            // Read straight from MineColonies' jar: StructurePacks would serve our rewritten farm
            final java.nio.file.Path file = pack.getPath().resolve(FOLDER + VARIANT + "1.blueprint");
            final byte[] bytes = Files.readAllBytes(file);
            final CompoundTag tag = NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtAccounter.unlimitedHeap());
            final Blueprint jar = BlueprintUtil.readBlueprintFromNBT(tag, level.registryAccess());
            jar.setPackName(PACK);
            jar.setFilePath(file.getParent());
            jar.setFileName(VARIANT + "1");
            final Blueprint ours = blueprint(level, PACK, VARIANT, 5);
            final BlockPos hut = findSpot(level, colony, ours, taken);
            doing = "pose du plan du jar";
            // Blocks only, the way they stand in an old world: Structurize's placer would also hand the hut the plan's data,
            // resolved against a file it did not load itself, and log a missing blueprint that the game never meets
            final BlockPos origin = hut.subtract(jar.getPrimaryBlockOffset());
            for (final var info : jar.getBlockInfoAsList())
            {
                final BlockState state = info.getState();
                if (!"structurize".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace()))
                {
                    level.setBlock(origin.offset(info.getPos()), state, Block.UPDATE_CLIENTS);
                }
            }
            final BlockState hutState = level.getBlockState(hut);
            if (!hutState.is(ModBlocks.blockHutFarmer))
            {
                lines.add("FAIL 5. vieux monde : pas de hutte de fermier en " + hut.toShortString() + " après la pose du plan du jar (" + hutState + ")");
                return;
            }
            doing = "enregistrement de la hutte du jar";
            oldFarm = register(level, colony, hut, hutState, creator, PACK, FOLDER + VARIANT + "1.blueprint");
            // What the game wrote into the hut when that farm was built: the plan's name and pack, resolved in the pack
            doing = "données du plan du jar";
            InstantBuilder.syncBlueprintData(level, hut, jar);
            oldFarm.setBuildingLevel(1);
            lines.add("INFO 5. plan de la ferme du jar : pack « " + oldFarm.getStructurePack() + " », chemin « " + oldFarm.getBlueprintPath() + " »");
            // The scarecrows were laid by the plan: register their fields the way MineColonies does when one is placed
            final List<BlockPos> found = new ArrayList<>();
            final Tuple<BlockPos, BlockPos> corners = ColonyUtils.calculateCorners(hut, level, jar, RotationMirror.NONE);
            for (final BlockPos pos : BlockPos.betweenClosed(corners.getA(), corners.getB()))
            {
                final BlockState state = level.getBlockState(pos);
                if (state.is(ModBlocks.blockScarecrow) && (!state.hasProperty(BlockScarecrow.HALF) || state.getValue(BlockScarecrow.HALF) == DoubleBlockHalf.LOWER))
                {
                    found.add(pos.immutable());
                }
            }
            scarecrows = found;
            doing = "enregistrement des épouvantails";
            for (final BlockPos pos : scarecrows)
            {
                final BlockState state = level.getBlockState(pos);
                state.getBlock().setPlacedBy(level, pos, state, creator, ItemStack.EMPTY);
                colony.getBuildingManager().getMatchingBuildingExtension(e -> e instanceof FarmField && e.getPosition().equals(pos))
                  .ifPresent(field -> field.setBuilding(hut));
            }
            final int fields = farmFields(colony).size();
            lines.add(scarecrows.isEmpty() ? "FAIL 5. le plan du jar n'a posé aucun épouvantail"
              : "INFO 5. ferme du jar posée en " + hut.toShortString() + " : " + scarecrows.size() + " épouvantail(s), " + fields + " champ(s) FarmField enregistré(s)");
            doing = "";
            watchingOldWorld = true;
            ask(creator, oldFarm, Farms.Crop.CAROTTE, now);
        }
        catch (final Exception e)
        {
            lines.add("FAIL 5. vieux monde : " + e);
            oldFarm = null;
        }
    }

    private void checkOldWorld(final IColony colony, final ServerLevel level)
    {
        watchingOldWorld = false;
        int left = 0;
        for (final BlockPos pos : scarecrows)
        {
            left += level.getBlockState(pos).is(ModBlocks.blockScarecrow) ? 1 : 0;
        }
        final Set<BlockPos> cells = FarmFields.cells(level, oldFarm.getPosition());
        lines.add(fieldCheck("5. vieux monde amélioré", level, cells, Blocks.CARROTS, Blocks.FARMLAND, 1));
        // Out of the scenario's verdict (migration of old worlds is out of scope), but worth telling
        lines.add("INFO 5. épouvantails du jar encore debout après l'amélioration : " + left + "/" + scarecrows.size()
                    + (left == 0 ? "" : " (le plan niveau 2 porte une substitution à leur place, qui garde le bloc existant)"));
        final List<IBuildingExtension> fields = farmFields(colony);
        lines.add("INFO 5. champs FarmField encore enregistrés dans la colonie après l'amélioration : " + fields.size()
                    + (fields.isEmpty() ? "" : " (" + fields.stream().map(f -> f.getPosition().toShortString()).toList() + ")"));
        synchronized (oldWorldErrors)
        {
            lines.add(oldWorldErrors.isEmpty() ? "PASS 5. aucune erreur au journal pendant l'amélioration et " + OLD_WORLD_RUN + " ticks de colonie"
              : "FAIL 5. " + oldWorldErrors.size() + " erreur(s) au journal, à traiter par la purge des FarmField dans FarmFields : " + oldWorldErrors.getFirst());
        }
    }

    private static List<IBuildingExtension> farmFields(final IColony colony)
    {
        return colony.getBuildingManager().getBuildingExtensions(e -> e instanceof FarmField);
    }

    // ---- 6. demolition ----

    private void demolish(final ServerLevel level)
    {
        lastCells = FarmFields.cells(level, farm.getPosition());
        BuildContext.begin(creator);
        try
        {
            farm.requestRemoval(creator, BlockPos.ZERO);
        }
        finally
        {
            BuildContext.end();
        }
    }

    private void checkDemolition(final ServerLevel level)
    {
        final List<BlockPos> cells = new ArrayList<>(lastCells);
        int protectedCells = 0;
        int farmland = 0;
        for (final BlockPos cell : cells)
        {
            if (FarmFields.protects(level, cell) || FarmFields.protects(level, cell.above()))
            {
                protectedCells++;
            }
            farmland += level.getBlockState(cell).isAir() ? 0 : 1;
        }
        // A plant put back on a former cell must break in survival
        boolean survivalBreaks = true;
        if (!cells.isEmpty())
        {
            final BlockPos cell = cells.getFirst();
            level.setBlockAndUpdate(cell, Blocks.FARMLAND.defaultBlockState());
            level.setBlockAndUpdate(cell.above(), ((CropBlock) Blocks.WHEAT).getStateForAge(7));
            survivalBreaks = poor.gameMode.destroyBlock(cell.above()) && level.getBlockState(cell.above()).isAir();
        }
        lines.add(protectedCells == 0 && survivalBreaks
          ? "PASS 6. démolition : aucune des " + cells.size() + " cases n'est plus protégée, une plante reposée se casse en survie"
          : "FAIL 6. démolition : " + protectedCells + " case(s) encore protégée(s), plante reposée cassable en survie : " + survivalBreaks);
        lines.add("INFO 6. après démolition, " + farmland + "/" + cells.size() + " case(s) portent encore un bloc, hutte : " + level.getBlockState(farm.getPosition()).getBlock());
    }

    /** The first farm's cells, kept before its demolition (the hut's tags are gone with it). */
    private Set<BlockPos> lastCells = Set.of();

    // ---- checks ----

    /**
     * PASS when every cell carries this plant ripe on this soil, and there are at least {@code minCells} cells.
     */
    private String fieldCheck(final String what, final ServerLevel level, final Set<BlockPos> cells, final Block plant, final Block soil, final int minCells)
    {
        if (cells.isEmpty() || cells.size() < minCells)
        {
            return "FAIL " + what + " : " + cells.size() + " case(s) de champ, au moins " + Math.max(1, minCells) + " attendue(s)";
        }
        int good = 0;
        String bad = "";
        for (final BlockPos cell : cells)
        {
            final BlockState top = level.getBlockState(cell.above());
            final BlockState land = level.getBlockState(cell);
            if (top.is(plant) && ripe(top) && land.is(soil))
            {
                good++;
            }
            else if (bad.isEmpty())
            {
                bad = " ; ex. " + cell.toShortString() + " : " + top + " sur " + land;
            }
        }
        final String name = plant.getName().getString().toLowerCase(Locale.ROOT);
        return good == cells.size() ? "PASS " + what + " : " + good + " cases, toutes en " + name + " mûr sur " + soil.getName().getString()
          : "FAIL " + what + " : " + good + "/" + cells.size() + " cases en " + name + " mûr sur " + soil.getName().getString() + bad;
    }

    private static boolean ripe(final BlockState state)
    {
        if (state.getBlock() instanceof CropBlock crop)
        {
            return crop.isMaxAge(state);
        }
        if (state.getBlock() instanceof MinecoloniesCropBlock)
        {
            final int max = MinecoloniesCropBlock.AGE.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);
            return state.getValue(MinecoloniesCropBlock.AGE) == max;
        }
        return false;
    }

    private static int count(final ServerLevel level, final Set<BlockPos> cells, final Block plant)
    {
        int n = 0;
        for (final BlockPos cell : cells)
        {
            n += level.getBlockState(cell.above()).is(plant) ? 1 : 0;
        }
        return n;
    }

    private static boolean built(final IBuilding building, final int niveau)
    {
        return building.getBuildingLevel() >= niveau && ConstructionManager.siteLevel(building) == null;
    }

    // ---- shared with /playtest hutte ferme ----

    /**
     * A served farm blueprint of this pack (our rewritten plan, with its field).
     */
    public static Blueprint blueprint(final ServerLevel level, final String pack, final String variant, final int niveau)
    {
        final Blueprint blueprint = StructurePacks.getBlueprint(pack, FOLDER + variant + niveau + ".blueprint", level.registryAccess());
        if (blueprint == null)
        {
            throw new IllegalStateException(pack + " " + FOLDER + variant + niveau + ".blueprint does not load");
        }
        return blueprint;
    }

    /**
     * Puts a bare farm hut (level 0) in a free spot of the colony, room left for its level 5 plan, registered as a building.
     */
    public static IBuilding placeFarm(final ServerLevel level, final IColony colony, final String pack, final String variant, final ServerPlayer player,
      final List<AABB> taken)
    {
        final Blueprint top = blueprint(level, pack, variant, 5);
        final BlockPos hut = findSpot(level, colony, top, taken);
        return register(level, colony, hut, top.getBlockState(top.getPrimaryBlockOffset()), player, pack, FOLDER + variant + "1.blueprint");
    }

    private static BlockPos findSpot(final ServerLevel level, final IColony colony, final Blueprint blueprint, final List<AABB> taken)
    {
        // Where a player's build tool puts the hut (BuildMode.load): the plan's groundlevel layer on the ground block
        final int anchorHeight = BlueprintTagUtils.getGroundAnchorOffset(blueprint, 1);
        final BlockPos c = colony.getCenter();
        for (int r = 16; r <= 110; r += 4)
        {
            for (int a = 0; a < 24; a++)
            {
                final double angle = a * Math.PI * 2 / 24;
                final int x = c.getX() + (int) (Math.cos(angle) * r);
                final int z = c.getZ() + (int) (Math.sin(angle) * r);
                level.getChunk(x >> 4, z >> 4);
                final int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                final BlockPos hut = new BlockPos(x, ground - 1 + anchorHeight, z);
                final Tuple<BlockPos, BlockPos> corners = ColonyUtils.calculateCorners(hut, level, blueprint, RotationMirror.NONE);
                final AABB box = AABB.encapsulatingFullBlocks(corners.getA(), corners.getB());
                if (taken.stream().anyMatch(box::intersects) || !inColony(level, colony, corners))
                {
                    continue;
                }
                taken.add(box.inflate(3));
                return hut;
            }
        }
        throw new IllegalStateException("no room in the colony for a farm");
    }

    private static boolean inColony(final ServerLevel level, final IColony colony, final Tuple<BlockPos, BlockPos> corners)
    {
        final BlockPos a = corners.getA();
        final BlockPos b = corners.getB();
        return colony.isCoordInColony(level, a) && colony.isCoordInColony(level, b) && colony.isCoordInColony(level, new BlockPos(a.getX(), a.getY(), b.getZ()))
                 && colony.isCoordInColony(level, new BlockPos(b.getX(), a.getY(), a.getZ()));
    }

    private static IBuilding register(final ServerLevel level, final IColony colony, final BlockPos hut, final BlockState state, final ServerPlayer player,
      final String pack, final String path)
    {
        if (!level.getBlockState(hut).equals(state))
        {
            level.setBlock(hut, state, Block.UPDATE_ALL);
        }
        if (level.getBlockEntity(hut) instanceof AbstractTileEntityColonyBuilding be)
        {
            be.setStructurePack(StructurePacks.getStructurePack(pack));
            be.setBlueprintPath(path);
        }
        state.getBlock().setPlacedBy(level, hut, state, player, ItemStack.EMPTY);
        final IBuilding building = colony.getBuildingManager().getBuilding(hut);
        if (building == null)
        {
            throw new IllegalStateException("farm hut put at " + hut.toShortString() + " but not registered (" + level.getBlockState(hut) + ")");
        }
        if (level.getBlockEntity(hut) instanceof AbstractTileEntityColonyBuilding be)
        {
            be.setStructurePack(StructurePacks.getStructurePack(pack));
            be.setBlueprintPath(path);
        }
        return building;
    }

    /**
     * Asks for the farm's next level as a player does from its hut: the order waits in {@link FarmChoice} for the crop.
     * Answer with {@link #answer} a little later, as a player's click does: MineColonies starts loading the upgrade's plan
     * as the order is made, and a second load asked while that one runs gets nothing ("Plan introuvable").
     */
    public static void request(final ServerPlayer player, final IBuilding farm)
    {
        BuildContext.begin(player);
        try
        {
            farm.requestUpgrade(player, BlockPos.ZERO);
        }
        finally
        {
            BuildContext.end();
        }
    }

    /**
     * The crop window's answer: the order goes on to {@code InstantBuilder}, paid by this player (free in creative).
     */
    public static void answer(final ServerPlayer player, final IBuilding farm, final Farms.Crop crop)
    {
        FarmChoice.onChoice(new FarmCropPayload(farm.getPosition(), crop.id()), context(player));
    }

    /** Ticks between the request and the crop window's answer, about a player's click. */
    public static final int ANSWER_TICKS = 40;

    private Runnable pendingAnswer;
    private long answerAt;

    private void ask(final ServerPlayer player, final IBuilding building, final Farms.Crop crop, final long now)
    {
        request(player, building);
        pendingAnswer = () -> answer(player, building, crop);
        answerAt = now + ANSWER_TICKS;
    }

    /**
     * The network context of the crop window's answer, for a player who has no client: its work runs at once.
     */
    private static IPayloadContext context(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) ->
          switch (method.getName())
          {
              case "player" -> player;
              case "enqueueWork" ->
              {
                  if (args[0] instanceof Runnable work)
                  {
                      work.run();
                      yield CompletableFuture.completedFuture(null);
                  }
                  yield CompletableFuture.completedFuture(((Supplier<?>) args[0]).get());
              }
              case "hashCode" -> System.identityHashCode(proxy);
              case "equals" -> proxy == args[0];
              case "toString" -> "FarmFieldScenario payload context";
              default -> throw new UnsupportedOperationException(method.getName());
          });
    }

    // ---- server log ----

    /**
     * Collects the errors logged while the scenario runs, and those of step 5 apart. Only errors are counted: MineColonies
     * warns a lot on its own.
     */
    private void listenToLog()
    {
        appender = new AbstractAppender("ferme-champ-scenario", null, null, true, Property.EMPTY_ARRAY)
        {
            @Override
            public void append(final LogEvent event)
            {
                if (!event.getLevel().isMoreSpecificThan(Level.ERROR))
                {
                    return;
                }
                final StringBuilder text = new StringBuilder("[").append(step).append(doing.isEmpty() ? "" : ", " + doing).append("] ").append(event.getLoggerName()).append(": ").append(event.getMessage().getFormattedMessage());
                final Throwable thrown = event.getThrown();
                if (thrown != null)
                {
                    text.append(" / ").append(thrown);
                }
                errors.add(text.toString());
                if (watchingOldWorld)
                {
                    oldWorldErrors.add(text.toString());
                }
            }
        };
        appender.start();
        ((Logger) LogManager.getRootLogger()).addAppender(appender);
    }

    private void stopListening()
    {
        if (appender != null)
        {
            ((Logger) LogManager.getRootLogger()).removeAppender(appender);
            appender.stop();
            appender = null;
        }
    }

    private static boolean aboutFarms(final String error)
    {
        final String text = error.toLowerCase(Locale.ROOT);
        return text.contains("farm") || text.contains("field") || text.contains("scarecrow") || text.contains("ferme") || text.contains("champ")
                 || text.contains("crop");
    }

    @Override
    public String snapshot(final IColony colony, final ServerLevel level)
    {
        return "étape " + step + ", ferme A niveau " + (farm == null ? "-" : farm.getBuildingLevel()) + ", ferme du jar niveau "
                 + (oldFarm == null ? "-" : oldFarm.getBuildingLevel()) + ", erreurs au journal " + errors.size();
    }

    @Override
    public List<String> verdict(final IColony colony, final ServerLevel level)
    {
        stopListening();
        final List<String> out = new ArrayList<>(lines);
        if (step != Step.DONE)
        {
            out.add("FAIL scénario arrêté à l'étape " + step + " : augmenter ticks");
        }
        final List<String> farmErrors;
        synchronized (errors)
        {
            farmErrors = errors.stream().filter(FarmFieldScenario::aboutFarms).toList();
            out.add(farmErrors.isEmpty() ? "PASS aucune erreur liée aux fermes ou aux champs au journal pendant tout le scénario"
              : "FAIL " + farmErrors.size() + " erreur(s) liée(s) aux fermes ou aux champs au journal : " + farmErrors.getFirst());
            if (errors.size() > farmErrors.size())
            {
                out.add("INFO " + (errors.size() - farmErrors.size()) + " autre(s) erreur(s) au journal, sans lien avec les fermes : " + errors.stream()
                  .filter(Predicate.not(FarmFieldScenario::aboutFarms)).findFirst().orElse(""));
            }
        }
        return out;
    }
}
