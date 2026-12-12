package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.util.ColonyUtils;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.util.ChunkDataHelper;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.production.FarmFields;
import fr.kodistan.interregne.production.Farms;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A gallery of every farm we serve ({@code scenario=fermes-galerie}, the Fermes_galerie test world): one row per variant of
 * {@code interregne_fermes/index.txt}, its levels 1 to 5 from west to east, a sign in front of each farm, so Duncan can
 * look them all over in one visit.
 * <p>
 * Every farm is built the way a player builds it, level after level: the upgrade is asked from the hut, the crop window's
 * answer comes back, then {@code InstantBuilder} lays the plan and {@code FarmFields} plants the field ripe. Nothing is
 * pasted. Each row has its own crop (the first 18 of {@link Farms.Crop}), so the gallery also shows the soils.
 * <p>
 * Run by {@code mod/tools/fermes_galerie_world.sh} on a new flat world whose grass is at Y {@link #GROUND_Y}: thick enough
 * for the plans that dig under their field.
 */
public final class FarmGalleryScenario implements ScenarioRunner.WithoutColony
{
    /** Top block of the flat world written by tools/fermes_galerie_world.sh. */
    static final int GROUND_Y = -40;
    /** Blocks left free between two farms of a row, at level 5. */
    private static final int GAP_X = 12;
    /** Blocks between the back of a row and the walkway of the next one. */
    private static final int GAP_Z = 6;
    /** Width of the walkway along the front (south) of each row. */
    private static final int PATH = 3;
    /** Sites asked at the same time (each with its own builder, since the crop window waits per player). */
    private static final int SLOTS = 4;
    private static final long STEP_TIMEOUT = 6000;
    /** Ticks after the crop's answer without a site: the order is asked again (a plan load can be lost when two overlap). */
    private static final long NO_SITE_RETRY = 400;
    private static final int MAX_TRIES = 3;
    private static final String RESOURCES = "/interregne_fermes/";
    /** The dev player of the test client: the colony is theirs (same profile as /playtest fonder). */
    private static final GameProfile DEV = new GameProfile(UUID.fromString("380df991-f603-344c-a090-369bad2a924a"), "Dev");

    private enum State
    {
        WAITING, ASKED, ANSWERED, BUILDING, DONE, FAILED
    }

    private static final class Job
    {
        final int row;
        final int target;
        final String packName;
        final String variant;
        final Farms.Crop crop;
        final BlockPos hut;
        IBuilding farm;
        State state = State.WAITING;
        int asking;
        int tries;
        long since;
        int slot = -1;
        String why = "";

        Job(final int row, final int target, final String packName, final String variant, final Farms.Crop crop, final BlockPos hut)
        {
            this.row = row;
            this.target = target;
            this.packName = packName;
            this.variant = variant;
            this.crop = crop;
            this.hut = hut;
        }
    }

    /** One row: a variant of the index, laid out from its level 5 box. */
    private record Row(String key, StructurePackMeta pack, String variant, Farms.Crop crop, int minDx, int maxDx, int minDz, int maxDz, int anchorDy,
                       int southZ)
    {
    }

    private final List<String> lines = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final List<Job> jobs = new ArrayList<>();
    private final ServerPlayer[] builders = new ServerPlayer[SLOTS];
    private final Map<Long, Integer> forced = new HashMap<>();
    private IColony colony;
    private BlockPos townHall;
    private BlockPos spawn;
    private int columnPitch;
    private int westX;
    private int eastX;
    private int northZ;
    private int southZ;
    private boolean ready;
    private boolean finished;
    /** The job between its order and its site start: one plan load at a time. */
    private Job loading;
    private long now;

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        for (final String command : List.of("gamerule doDaylightCycle false", "time set 6000", "gamerule doWeatherCycle false", "weather clear",
          "gamerule doMobSpawning false", "gamerule doPatrolSpawning false", "gamerule doTraderSpawning false", "gamerule doInsomnia false",
          "gamerule spawnRadius 0", "difficulty peaceful"))
        {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
        }
        lines.add("règles : midi fixe, beau temps, pas de monstres, paisible");

        level.getChunk(0, 0);
        final int ground = level.getHeight(Heightmap.Types.WORLD_SURFACE, 0, 0) - 1;
        if (ground != GROUND_Y)
        {
            lines.add("FAIL sol du monde en Y " + GROUND_Y + " attendu, trouvé Y " + ground + " : monde plat de tools/fermes_galerie_world.sh requis");
            finished = true;
            return lines;
        }

        StructurePacks.waitUntilFinishedLoading();
        layOut(level);
        if (finished)
        {
            return lines;
        }
        found(level);
        if (colony == null)
        {
            return lines;
        }
        claim(level);
        for (int s = 0; s < SLOTS; s++)
        {
            builders[s] = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(("fermes-galerie-" + s).getBytes(StandardCharsets.UTF_8)),
              "galerie-" + s));
            builders[s].setGameMode(GameType.CREATIVE);
            colony.getPermissions().addPlayer(builders[s].getGameProfile(), colony.getPermissions().getRankOfficer());
        }
        placeHuts(level);
        return lines;
    }

    // ---- layout ----

    private void layOut(final ServerLevel level)
    {
        final Map<String, StructurePackMeta> packs = packsByFolder();
        final List<String> index = index();
        final Farms.Crop[] crops = Farms.Crop.values();
        int widest = 0;
        final List<Object[]> measured = new ArrayList<>();
        for (final String key : index)
        {
            final String folder = key.substring(0, key.indexOf('/'));
            final String variant = key.substring(key.lastIndexOf('/') + 1);
            final StructurePackMeta pack = packs.get(folder);
            if (pack == null)
            {
                lines.add("FAIL " + key + " : aucun pack chargé pour le dossier " + folder);
                finished = true;
                return;
            }
            final Blueprint top = FarmFieldScenario.blueprint(level, pack.getName(), variant, 5);
            final int anchorDy = BlueprintTagUtils.getGroundAnchorOffset(top, 1);
            final BlockPos probe = new BlockPos(0, GROUND_Y + anchorDy, 0);
            final Tuple<BlockPos, BlockPos> corners = ColonyUtils.calculateCorners(probe, level, top, RotationMirror.NONE);
            final int minDx = Math.min(corners.getA().getX(), corners.getB().getX());
            final int maxDx = Math.max(corners.getA().getX(), corners.getB().getX());
            final int minDz = Math.min(corners.getA().getZ(), corners.getB().getZ());
            final int maxDz = Math.max(corners.getA().getZ(), corners.getB().getZ());
            widest = Math.max(widest, maxDx - minDx + 1);
            measured.add(new Object[] {key, pack, variant, minDx, maxDx, minDz, maxDz, anchorDy});
        }
        columnPitch = widest + GAP_X;
        westX = 0;
        eastX = 5 * columnPitch - GAP_X - 1;
        // Row 0 is the nearest to the spawn (south); the next ones go north
        int south = 0;
        southZ = south + 1 + PATH + 2;
        for (int r = 0; r < measured.size(); r++)
        {
            final Object[] m = measured.get(r);
            final int minDz = (int) m[5];
            final int maxDz = (int) m[6];
            final Row row = new Row((String) m[0], (StructurePackMeta) m[1], (String) m[2], crops[r % crops.length], (int) m[3], (int) m[4], minDz, maxDz,
              (int) m[7], south);
            rows.add(row);
            final int depth = maxDz - minDz + 1;
            northZ = south - depth + 1;
            south = northZ - 1 - GAP_Z - PATH - 2;
        }
        lines.add("grille : " + rows.size() + " rangées × 5 niveaux, colonnes tous les " + columnPitch + " blocs, de X " + westX + " à " + eastX
                    + ", de Z " + southZ + " (sud) à " + northZ + " (nord)");
    }

    /** The hut of this row's farm in this column (level - 1): every box starts at its column's west edge, its front on the row's line. */
    private BlockPos hutOf(final Row row, final int column)
    {
        final int x = westX + column * columnPitch - row.minDx();
        final int z = row.southZ() - row.maxDz();
        return new BlockPos(x, GROUND_Y + row.anchorDy(), z);
    }

    // ---- colony ----

    private void found(final ServerLevel level)
    {
        townHall = new BlockPos(westX - 40, GROUND_Y + 1, southZ + 50);
        final BlockState state = ModBlocks.blockHutTownHall.defaultBlockState();
        level.setBlock(townHall, state, Block.UPDATE_ALL);
        ModBlocks.blockHutTownHall.setPlacedBy(level, townHall, state, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(townHall) instanceof AbstractTileEntityColonyBuilding hut))
        {
            lines.add("FAIL hôtel de ville : pas d'entité de hutte en " + townHall.toShortString());
            finished = true;
            return;
        }
        hut.setStructurePack(StructurePacks.getStructurePack("Minecolonies Original"));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        final ServerPlayer dev = FakePlayerFactory.get(level, DEV);
        colony = IColonyManager.getInstance().createColony(level, townHall, dev, "Galerie des fermes", "Minecolonies Original");
        final IBuilding building = colony.getBuildingManager().addNewBuilding(hut, level);
        if (building == null)
        {
            lines.add("FAIL hôtel de ville non enregistré");
            finished = true;
            colony = null;
            return;
        }
        // Farms up to level 5 need a town hall of level 5
        building.setBuildingLevel(5);
        com.minecolonies.api.IMinecoloniesAPI.getInstance().getEventBus().post(new com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent(colony));
        // A test tool's colony: no tutorial speed-up, reward or message, so its durations and treasury stay comparable
        fr.kodistan.interregne.tutorial.Tutorial.exempt(colony);
        lines.add("colonie « Galerie des fermes » (id " + colony.getID() + ") fondée en " + townHall.toShortString() + ", à Dev, hôtel de ville niveau 5");
    }

    /** Every chunk of the grid and of the town hall belongs to the colony, so each hut is inside it. */
    private void claim(final ServerLevel level)
    {
        int claimed = 0;
        final int x0 = Math.min(westX, townHall.getX()) - 16;
        final int x1 = eastX + 16;
        final int z0 = northZ - 16;
        final int z1 = Math.max(southZ, townHall.getZ()) + 32;
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++)
        {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++)
            {
                level.getChunk(cx, cz);
                ChunkDataHelper.tryClaim(level, new BlockPos(cx << 4, 0, cz << 4), true, (Colony) colony, false);
                claimed++;
            }
        }
        lines.add(claimed + " chunks réclamés pour la colonie");
    }

    private void placeHuts(final ServerLevel level)
    {
        int outside = 0;
        for (int r = 0; r < rows.size(); r++)
        {
            final Row row = rows.get(r);
            for (int column = 0; column < 5; column++)
            {
                final BlockPos hut = hutOf(row, column);
                if (!colony.isCoordInColony(level, hut))
                {
                    outside++;
                }
                final Blueprint top = FarmFieldScenario.blueprint(level, row.pack().getName(), row.variant(), 5);
                final Job job = new Job(r, column + 1, row.pack().getName(), row.variant(), row.crop(), hut);
                level.getChunk(hut.getX() >> 4, hut.getZ() >> 4);
                job.farm = FarmFieldScenario.register(level, colony, hut, top.getBlockState(top.getPrimaryBlockOffset()), builders[0], row.pack().getName(),
                  FarmFieldScenario.FOLDER + row.variant() + "1.blueprint");
                jobs.add(job);
            }
        }
        lines.add(jobs.size() + " huttes de ferme posées et enregistrées (niveau 0)" + (outside > 0 ? ", dont " + outside + " HORS de la colonie" : ""));
        if (outside > 0)
        {
            lines.add("FAIL " + outside + " huttes hors de la colonie");
            finished = true;
        }
    }

    // ---- building ----

    @Override
    public void tick(final IColony ignored, final ServerLevel level, final long tick)
    {
        now = tick;
        if (finished || ready || colony == null)
        {
            return;
        }
        int active = 0;
        for (final Job job : jobs)
        {
            if (job.state != State.WAITING && job.state != State.DONE && job.state != State.FAILED)
            {
                step(level, job);
                active += job.state == State.DONE || job.state == State.FAILED ? 0 : 1;
            }
        }
        for (final Job job : jobs)
        {
            if (active >= SLOTS || loading != null)
            {
                break;
            }
            if (job.state == State.WAITING)
            {
                job.slot = freeSlot();
                force(level, job, true);
                ask(job);
                active++;
            }
        }
        if (jobs.stream().allMatch(j -> j.state == State.DONE || j.state == State.FAILED))
        {
            finish(level);
        }
    }

    private int freeSlot()
    {
        for (int s = 0; s < SLOTS; s++)
        {
            final int slot = s;
            if (jobs.stream().noneMatch(j -> j.slot == slot && (j.state == State.ASKED || j.state == State.ANSWERED || j.state == State.BUILDING)))
            {
                return s;
            }
        }
        throw new IllegalStateException("no free builder");
    }

    private void ask(final Job job)
    {
        job.asking = job.farm.getBuildingLevel() + 1;
        FarmFieldScenario.request(builders[job.slot], job.farm);
        job.state = State.ASKED;
        job.since = now;
        loading = job;
    }

    private void step(final ServerLevel level, final Job job)
    {
        final long waited = now - job.since;
        final boolean site = ConstructionManager.siteLevel(job.farm) != null;
        switch (job.state)
        {
            case ASKED ->
            {
                if (waited >= FarmFieldScenario.ANSWER_TICKS)
                {
                    FarmFieldScenario.answer(builders[job.slot], job.farm, job.crop);
                    job.state = State.ANSWERED;
                    job.since = now;
                }
            }
            case ANSWERED ->
            {
                if (site)
                {
                    job.state = State.BUILDING;
                    job.since = now;
                    release(job);
                }
                else if (job.farm.getBuildingLevel() >= job.asking)
                {
                    job.state = State.BUILDING;
                    release(job);
                }
                else if (waited > NO_SITE_RETRY)
                {
                    release(job);
                    if (++job.tries >= MAX_TRIES)
                    {
                        fail(level, job, "aucun chantier pour le niveau " + job.asking + " après " + MAX_TRIES + " demandes");
                    }
                    else
                    {
                        job.state = State.WAITING;
                        force(level, job, false);
                    }
                }
            }
            case BUILDING ->
            {
                if (!site && job.farm.getBuildingLevel() >= job.asking)
                {
                    if (job.farm.getBuildingLevel() >= job.target)
                    {
                        job.state = State.DONE;
                        force(level, job, false);
                    }
                    else if (loading == null)
                    {
                        job.tries = 0;
                        ask(job);
                    }
                }
                else if (waited > STEP_TIMEOUT)
                {
                    fail(level, job, "chantier du niveau " + job.asking + " pas fini après " + STEP_TIMEOUT + " ticks");
                }
            }
            default ->
            {
            }
        }
    }

    private void release(final Job job)
    {
        if (loading == job)
        {
            loading = null;
        }
    }

    private void fail(final ServerLevel level, final Job job, final String why)
    {
        release(job);
        job.state = State.FAILED;
        job.why = why;
        force(level, job, false);
    }

    /** Keeps the farm's chunks loaded while it is built: no player stands on a test server. */
    private void force(final ServerLevel level, final Job job, final boolean on)
    {
        final Row row = rows.get(job.row);
        for (int cx = (job.hut.getX() + row.minDx() - 2) >> 4; cx <= (job.hut.getX() + row.maxDx() + 2) >> 4; cx++)
        {
            for (int cz = (job.hut.getZ() + row.minDz() - 2) >> 4; cz <= (job.hut.getZ() + row.maxDz() + 2) >> 4; cz++)
            {
                final long key = (((long) cx) << 32) ^ (cz & 0xffffffffL);
                final int count = forced.getOrDefault(key, 0) + (on ? 1 : -1);
                if (count <= 0)
                {
                    forced.remove(key);
                    level.setChunkForced(cx, cz, false);
                }
                else
                {
                    forced.put(key, count);
                    if (on && count == 1)
                    {
                        level.setChunkForced(cx, cz, true);
                    }
                }
            }
        }
    }

    // ---- end: signs, walkways, spawn ----

    private void finish(final ServerLevel level)
    {
        ready = true;
        for (final ServerPlayer builder : builders)
        {
            colony.getPermissions().removePlayer(builder.getUUID());
        }
        final BlockState path = Blocks.DIRT_PATH.defaultBlockState();
        for (int r = 0; r < rows.size(); r++)
        {
            final Row row = rows.get(r);
            // Walkway along the front of the row, from the row's label to past level 5
            for (int x = westX - 8; x <= eastX + 4; x++)
            {
                for (int z = row.southZ() + 3; z < row.southZ() + 3 + PATH; z++)
                {
                    level.getChunk(x >> 4, z >> 4);
                    if (level.getBlockState(new BlockPos(x, GROUND_Y, z)).is(Blocks.GRASS_BLOCK) && level.getBlockState(new BlockPos(x, GROUND_Y + 1, z)).isAir())
                    {
                        level.setBlock(new BlockPos(x, GROUND_Y, z), path, Block.UPDATE_CLIENTS);
                    }
                }
            }
            final String[] name = split(row.pack().getName());
            final String variant = row.variant().startsWith("al") ? "ferme alt. (" + row.variant() + ")" : "ferme (" + row.variant() + ")";
            sign(level, new BlockPos(westX - 6, GROUND_Y + 1, row.southZ() + 2), DyeColor.YELLOW,
              "Rangée " + (r + 1), name[0], name[1].isEmpty() ? variant : name[1], name[1].isEmpty() ? row.crop().label() : variant);
            for (int column = 0; column < 5; column++)
            {
                final Job job = jobs.get(r * 5 + column);
                final int x = westX + column * columnPitch + (row.maxDx() - row.minDx()) / 2;
                sign(level, new BlockPos(x, GROUND_Y + 1, row.southZ() + 2), job.state == State.DONE ? DyeColor.WHITE : DyeColor.RED,
                  name[0], name[1].isEmpty() ? variant : name[1], "Niveau " + (column + 1), row.crop().label());
            }
        }
        spawn = new BlockPos((westX + eastX) / 2, GROUND_Y + 1, southZ + 22);
        level.setDefaultSpawnPos(spawn, 180.0F);
        level.getServer().saveEverything(false, true, true);
    }

    private static String[] split(final String name)
    {
        if (name.length() <= 15)
        {
            return new String[] {name, ""};
        }
        final int cut = name.lastIndexOf(' ', 15);
        return cut <= 0 ? new String[] {name.substring(0, 15), name.substring(15)} : new String[] {name.substring(0, cut), name.substring(cut + 1)};
    }

    /** A standing sign facing south (toward the spawn), glowing text, waxed so a click does not open it. */
    private static void sign(final ServerLevel level, final BlockPos pos, final DyeColor color, final String... text)
    {
        level.setBlock(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(pos, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 0), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign)
        {
            SignText front = new SignText().setHasGlowingText(true).setColor(color);
            for (int i = 0; i < 4 && i < text.length; i++)
            {
                front = front.setMessage(i, Component.literal(text[i]));
            }
            sign.setText(front, true);
            sign.setWaxed(true);
            sign.setChanged();
        }
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return finished || ready;
    }

    @Override
    public String snapshot(final IColony ignored, final ServerLevel level)
    {
        final long done = jobs.stream().filter(j -> j.state == State.DONE).count();
        final long failed = jobs.stream().filter(j -> j.state == State.FAILED).count();
        return done + "/" + jobs.size() + " fermes finies, " + failed + " en échec";
    }

    // ---- verdict ----

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        final List<String> out = new ArrayList<>(lines);
        if (colony == null || rows.isEmpty())
        {
            out.add("FAIL rien n'a été construit");
            return out;
        }
        out.add("-- rangées (coordonnées du panneau de rangée, à l'ouest de la grille)");
        for (int r = 0; r < rows.size(); r++)
        {
            final Row row = rows.get(r);
            out.add(String.format("  rangée %2d : %-18s %-10s culture %-16s panneau en %d %d %d, niveau 5 jusqu'à X %d", r + 1, row.pack().getName(), row.variant(),
              row.crop().label(), westX - 6, GROUND_Y + 1, row.southZ() + 2, eastX));
        }
        int good = 0;
        for (final Job job : jobs)
        {
            final String problem = check(level, job);
            if (problem == null)
            {
                good++;
            }
            else
            {
                out.add("FAIL " + job.packName + " " + job.variant + " niveau " + job.target + " (" + job.hut.toShortString() + ") : " + problem);
            }
        }
        out.add((good == jobs.size() ? "PASS " : "FAIL ") + good + "/" + jobs.size() + " fermes au bon niveau, champ complet en culture mûre, au ras du sol");
        final int citizens = colony.getCitizenManager().getCitizens().size();
        out.add("INFO citoyens dans la colonie : " + citizens);
        out.add(check("midi fixe, ni météo ni monstres", !level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)
                                                           && !level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)
                                                           && !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)));
        out.add(check("point d'apparition " + spawn.toShortString() + " face au nord, devant la rangée 1", level.getSharedSpawnPos().equals(spawn)));
        level.getServer().saveEverything(false, true, true);
        return out;
    }

    /** Null when the farm is at its level, its whole field ripe with the row's crop on one soil, flush with the ground. */
    private String check(final ServerLevel level, final Job job)
    {
        if (job.state != State.DONE)
        {
            return "construction inachevée (" + job.state + (job.why.isEmpty() ? "" : ", " + job.why) + ")";
        }
        if (job.farm.getBuildingLevel() != job.target)
        {
            return "niveau " + job.farm.getBuildingLevel() + " au lieu de " + job.target;
        }
        final Farms.Crop crop = Farms.cropOf(level.getServer(), job.farm);
        if (crop != job.crop)
        {
            return "culture " + crop.id() + " au lieu de " + job.crop.id();
        }
        final Set<BlockPos> cells = FarmFields.cells(level, job.hut);
        if (cells.isEmpty())
        {
            return "aucune case de champ étiquetée";
        }
        final Set<Block> plants = new LinkedHashSet<>();
        final Set<Block> soils = new LinkedHashSet<>();
        final Set<Integer> heights = new LinkedHashSet<>();
        int unripe = 0;
        for (final BlockPos cell : cells)
        {
            final BlockState top = level.getBlockState(cell.above());
            plants.add(top.getBlock());
            soils.add(level.getBlockState(cell).getBlock());
            heights.add(cell.getY());
            if (!FarmFieldScenario.ripe(top))
            {
                unripe++;
            }
        }
        if (unripe > 0 || plants.size() != 1 || soils.size() != 1)
        {
            return unripe + "/" + cells.size() + " cases sans culture mûre, plantes " + plants + ", sols " + soils;
        }
        if (heights.size() != 1 || heights.iterator().next() != GROUND_Y)
        {
            return "champ à Y " + heights + " au lieu du sol Y " + GROUND_Y;
        }
        return null;
    }

    private static String check(final String what, final boolean pass)
    {
        return (pass ? "PASS " : "FAIL ") + what;
    }

    // ---- served farms ----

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
        try (InputStream in = FarmGalleryScenario.class.getResourceAsStream(RESOURCES + "index.txt"))
        {
            if (in == null)
            {
                return List.of();
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::strip).filter(l -> !l.isEmpty()).toList();
        }
        catch (final IOException e)
        {
            return List.of();
        }
    }
}
