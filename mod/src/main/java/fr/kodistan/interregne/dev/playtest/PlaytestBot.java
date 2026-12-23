package fr.kodistan.interregne.dev.playtest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayDeque;
import java.util.Deque;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Playtest bot: plays one colony so a human can trade against it without a second client.
 * <p>
 * It is a "logical actor": it never logs in. It reuses the admin paths of {@code /commerce} and {@code /diplomatie}, so rules those skip
 * (influence cost, rank checks) are not tested here and stay a human check. Commands: {@code /playtest start <humain> <bot>}, {@code stop}, {@code etat}.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class PlaytestBot
{
    private static final int PERIOD_TICKS = 100;
    private static final int MAX_EVENTS = 20;
    private static final long TREASURY = 5000;
    private static final long UNIT_PRICE = 10;
    private static final int OFFER_QUANTITY = 5;
    // 1 only: a Relais level 1 allows 2 contracts per colony and the bot's open offers count against the human's slots too
    private static final int MAX_OPEN_OFFERS = 1;
    private static final int MIN_STOCK = 10;
    private static final int RESTOCK = 30;
    private static final Crate[] CRATES = {Crate.byId("bois"), Crate.byId("ble"), Crate.byId("pierre")};

    private static final Deque<String> EVENTS = new ArrayDeque<>();
    private static int human = -1;
    private static int bot = -1;
    private static int offersMade;
    private static String lastRefusal = "";
    private static int tick;

    private PlaytestBot()
    {
    }

    @SubscribeEvent
    public static void onCommands(final RegisterCommandsEvent event)
    {
        final var root = literal("playtest").requires(source -> source.hasPermission(2));
        root.then(literal("start").then(argument("humain", IntegerArgumentType.integer(1)).then(argument("bot", IntegerArgumentType.integer(1)).executes(ctx ->
          start(ctx.getSource().getServer(), IntegerArgumentType.getInteger(ctx, "humain"), IntegerArgumentType.getInteger(ctx, "bot"), ctx.getSource())))));
        root.then(literal("stop").executes(ctx ->
        {
            human = -1;
            bot = -1;
            ctx.getSource().sendSuccess(() -> Component.literal("Bot arrêté."), false);
            return 1;
        }));
        root.then(literal("hutte").then(argument("colonie", IntegerArgumentType.integer(1))
          // A farm is built for real, level after level, with its crop: /playtest hutte <colonie> ferme ["pack"] ["variante"] [niveau] [culture]
          .then(literal("ferme").executes(ctx -> farm(ctx, null, null, 1, null))
            .then(argument("pack", StringArgumentType.string()).executes(ctx -> farm(ctx, StringArgumentType.getString(ctx, "pack"), null, 1, null))
              .then(argument("variante", StringArgumentType.string()).executes(ctx -> farm(ctx, StringArgumentType.getString(ctx, "pack"),
                  StringArgumentType.getString(ctx, "variante"), 1, null))
                .then(argument("niveau", IntegerArgumentType.integer(1, 5)).executes(ctx -> farm(ctx, StringArgumentType.getString(ctx, "pack"),
                    StringArgumentType.getString(ctx, "variante"), IntegerArgumentType.getInteger(ctx, "niveau"), null))
                  .then(argument("culture", StringArgumentType.word()).executes(ctx -> farm(ctx, StringArgumentType.getString(ctx, "pack"),
                    StringArgumentType.getString(ctx, "variante"), IntegerArgumentType.getInteger(ctx, "niveau"), StringArgumentType.getString(ctx, "culture"))))))))
          // The Écurie is built for real too, level after level, from the shared pack: /playtest hutte <colonie> ecurie <niveau>
          .then(literal("ecurie").then(argument("niveau", IntegerArgumentType.integer(1, 5)).executes(ctx -> ecurie(ctx.getSource(),
            IntegerArgumentType.getInteger(ctx, "colonie"), IntegerArgumentType.getInteger(ctx, "niveau")))))
          .then(argument("type", StringArgumentType.word())
          .then(argument("niveau", IntegerArgumentType.integer(1, 5)).executes(ctx -> hut(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "colonie"),
            StringArgumentType.getString(ctx, "type"), IntegerArgumentType.getInteger(ctx, "niveau")))))));
        root.then(literal("fonder").then(argument("nom", StringArgumentType.word()).executes(ctx ->
          found(ctx.getSource(), StringArgumentType.getString(ctx, "nom")))));
        root.then(literal("inspecter").then(argument("colonie", IntegerArgumentType.integer(1)).executes(ctx -> inspect(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "colonie")))));
        root.then(literal("etat").executes(ctx ->
        {
            ctx.getSource().sendSuccess(() -> Component.literal(report(ctx.getSource().getServer())), false);
            return 1;
        }));
        event.getDispatcher().register(root);
    }

    private static final String TOWNHALL_PACK = "Minecolonies Original";
    private static final String TOWNHALL_PATH = "fundamentals/townhall1.blueprint";
    /** The dev player of the test client: the colony is theirs, so the client opens it as its owner. */
    private static final com.mojang.authlib.GameProfile DEV = new com.mojang.authlib.GameProfile(java.util.UUID.fromString("380df991-f603-344c-a090-369bad2a924a"), "Dev");

    private static net.minecraft.core.BlockPos foundAt;
    private static String foundName;
    private static int foundWait;

    /**
     * Sets a town hall hut block at the world spawn and founds a colony on it at level 1, owned by the dev player, for a test world from zero.
     */
    private static int found(final net.minecraft.commands.CommandSourceStack source, final String name)
    {
        final var world = source.getServer().overworld();
        final var spawn = world.getSharedSpawnPos();
        world.getChunk(spawn.getX() >> 4, spawn.getZ() >> 4);
        final var pos = new net.minecraft.core.BlockPos(spawn.getX(), world.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ()), spawn.getZ());
        // Bare hut block only: Structurize's placement queue does nothing for a fake player on a dedicated server.
        final var block = com.minecolonies.api.blocks.ModBlocks.blockHutTownHall;
        final var state = block.defaultBlockState();
        world.setBlock(pos, state, 3);
        block.setPlacedBy(world, pos, state, null, net.minecraft.world.item.ItemStack.EMPTY);
        foundAt = pos;
        foundName = name;
        foundWait = 0;
        source.sendSuccess(() -> Component.literal("Hôtel de ville en construction en " + pos.toShortString() + ", fondation dès qu'il est posé."), false);
        return 1;
    }

    private static void tickFounding(final MinecraftServer server)
    {
        final var world = server.overworld();
        if (!(world.getBlockEntity(foundAt) instanceof com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding hut))
        {
            if (++foundWait > 1200)
            {
                InterregneMod.LOGGER.warn("[Playtest] Pas d'hôtel de ville en {} après 60 s, fondation abandonnée", foundAt);
                foundAt = null;
            }
            return;
        }
        final var pos = foundAt;
        foundAt = null;
        hut.setStructurePack(com.ldtteam.structurize.storage.StructurePacks.getStructurePack(TOWNHALL_PACK));
        hut.setBlueprintPath(TOWNHALL_PATH);
        final var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(world, DEV);
        final IColony colony = IColonyManager.getInstance().createColony(world, pos, player, foundName, TOWNHALL_PACK);
        final var building = colony.getBuildingManager().addNewBuilding(hut, world);
        if (building != null && building.getBuildingLevel() < 1)
        {
            building.setBuildingLevel(1);
        }
        com.minecolonies.api.IMinecoloniesAPI.getInstance().getEventBus().post(new com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent(colony));
        // A test tool's colony: no tutorial speed-up, reward or message, so its durations and treasury stay comparable
        fr.kodistan.interregne.tutorial.Tutorial.exempt(colony);
        InterregneMod.LOGGER.info("[Playtest] Colonie {} fondée en {} (id {}), hôtel de ville niveau {}", foundName, pos, colony.getID(),
          building == null ? "?" : building.getBuildingLevel());
    }

    /**
     * Sets a bank, a depot, a relais or a Mine à couronnes of this level near the colony's centre, registered as a building (to see their hut windows).
     */
    private static int hut(final net.minecraft.commands.CommandSourceStack source, final int colonyId, final String type, final int level)
    {
        final var server = source.getServer();
        final var world = server.overworld();
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(colonyId, world);
        final net.minecraft.world.level.block.Block block = switch (type)
        {
            case "banque" -> fr.kodistan.interregne.economy.RegionalBanks.BANK.get();
            case "depot" -> fr.kodistan.interregne.region.Crates.DEPOT.get();
            case "relais" -> fr.kodistan.interregne.commerce.Commerce.RELAIS_BLOCK.get();
            case "mine" -> fr.kodistan.interregne.economy.mine.MineCouronnes.BLOCK.get();
            case "restaurant" -> com.minecolonies.api.blocks.ModBlocks.blockHutCook;
            case "mineur" -> com.minecolonies.api.blocks.ModBlocks.blockHutMiner;
            case "nether" -> com.minecolonies.api.blocks.ModBlocks.blockHutNetherWorker;
            case "carriere" -> com.minecolonies.api.blocks.ModBlocks.blockSimpleQuarry;
            case "composteur" -> com.minecolonies.api.blocks.ModBlocks.blockHutComposter;
            case "hopital" -> com.minecolonies.api.blocks.ModBlocks.blockHutHospital;
            case "ecole" -> com.minecolonies.api.blocks.ModBlocks.blockHutSchool;
            case "bibliotheque" -> com.minecolonies.api.blocks.ModBlocks.blockHutLibrary;
            default -> null;
        };
        if (colony == null || block == null)
        {
            source.sendFailure(Component.literal("Ville inconnue ou type inconnu (banque, depot, relais, mine, restaurant, mineur, nether, carriere, composteur, hopital, ecole, bibliotheque, ferme, ecurie)."));
            return 0;
        }
        final int dx = switch (type) { case "banque" -> 8; case "depot" -> -8; case "mine" -> -24; case "mineur" -> 20; case "nether" -> -20; case "carriere" -> 28; case "composteur" -> 0; case "hopital" -> 0; case "ecole" -> -28; case "bibliotheque" -> 16; default -> 8; };
        final int dz = switch (type) { case "composteur" -> -28; case "hopital" -> 28; case "ecole" -> 0; case "bibliotheque" -> 28; case "banque" -> -8; case "depot" -> 8; case "mine" -> -24; case "mineur" -> -20; case "nether" -> 20; case "carriere" -> 0; default -> 8; };
        final var centre = colony.getCenter();
        final int x = centre.getX() + dx;
        final int z = centre.getZ() + dz;
        world.getChunk(x >> 4, z >> 4);
        final net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(x, world.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        final var state = block.defaultBlockState();
        world.setBlock(pos, state, 3);
        block.setPlacedBy(world, pos, state, null, net.minecraft.world.item.ItemStack.EMPTY);
        final var building = colony.getBuildingManager().getBuilding(pos);
        if (building == null)
        {
            source.sendFailure(Component.literal("Pas reconnu par la ville en " + pos.toShortString()));
            return 0;
        }
        building.setBuildingLevel(level);
        source.sendSuccess(() -> Component.literal(type + " posé en " + pos.toShortString() + ", niveau " + level), false);
        return 1;
    }

    /** A farm being built level after level by /playtest hutte ferme, one at a time. */
    private record FarmJob(IColony colony, com.minecolonies.api.colony.buildings.IBuilding farm, int target, fr.kodistan.interregne.production.Farms.Crop crop,
                           ServerPlayer player, net.minecraft.commands.CommandSourceStack source)
    {
    }

    private static FarmJob farmJob;
    private static int farmAsked;
    private static int farmWait;

    /**
     * Puts a farm hut in a free spot of the colony and builds it up to this level the way a player does (crop window then
     * instant building site, free in creative), each level with this crop: the field shows it once planted.
     */
    private static int farm(final CommandContext<net.minecraft.commands.CommandSourceStack> ctx, final String pack, final String variant, final int level,
      final String cropId)
    {
        final var source = ctx.getSource();
        final var world = source.getServer().overworld();
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(IntegerArgumentType.getInteger(ctx, "colonie"), world);
        final var crop = cropId == null ? fr.kodistan.interregne.production.Farms.Crop.BLE : fr.kodistan.interregne.production.Farms.Crop.byId(cropId);
        if (colony == null || crop == null)
        {
            source.sendFailure(Component.literal(colony == null ? "Ville inconnue." : "Culture inconnue : " + cropId + " (ble, riz, mais, carotte…)."));
            return 0;
        }
        if (farmJob != null)
        {
            source.sendFailure(Component.literal("Une ferme est déjà en construction en " + farmJob.farm().getPosition().toShortString() + "."));
            return 0;
        }
        final String packName = pack == null ? fr.kodistan.interregne.dev.FarmFieldScenario.PACK : pack;
        final String variantName = variant == null ? "farmer" : variant;
        final var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(world, FARM_BUILDER);
        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        final var taken = new java.util.ArrayList<net.minecraft.world.phys.AABB>();
        for (final var building : colony.getBuildingManager().getBuildings().values())
        {
            final var corners = building.getCorners();
            if (corners != null)
            {
                taken.add(net.minecraft.world.phys.AABB.encapsulatingFullBlocks(corners.getA(), corners.getB()).inflate(3));
            }
        }
        final com.minecolonies.api.colony.buildings.IBuilding farm;
        try
        {
            farm = fr.kodistan.interregne.dev.FarmFieldScenario.placeFarm(world, colony, packName, variantName, player, taken);
        }
        catch (final RuntimeException e)
        {
            source.sendFailure(Component.literal("Ferme impossible à poser : " + e.getMessage()));
            return 0;
        }
        final var townHall = colony.getBuildingManager().getTownHall();
        if (townHall != null && townHall.getBuildingLevel() < level)
        {
            townHall.setBuildingLevel(level);
            source.sendSuccess(() -> Component.literal("Hôtel de ville relevé au niveau " + level + " pour autoriser la ferme."), false);
        }
        farmJob = new FarmJob(colony, farm, level, crop, player, source);
        farmAsked = 0;
        farmWait = 0;
        source.sendSuccess(() -> Component.literal("Ferme " + packName + " " + variantName + " posée en " + farm.getPosition().toShortString() + ", construction jusqu'au niveau "
                                                     + level + " en " + crop.label()), false);
        return 1;
    }

    /**
     * Asks for the farm's next level once the previous site is finished, until the target level.
     */
    private static void tickFarm()
    {
        final FarmJob job = farmJob;
        final int current = job.farm().getBuildingLevel();
        final boolean idle = fr.kodistan.interregne.colony.ConstructionManager.siteLevel(job.farm()) == null;
        if (idle && current >= job.target())
        {
            farmJob = null;
            job.source().sendSuccess(() -> Component.literal("Ferme niveau " + current + " finie en " + job.farm().getPosition().toShortString() + "."), false);
            return;
        }
        if (idle && current >= farmAsked)
        {
            farmAsked = current + 1;
            farmWait = 0;
            fr.kodistan.interregne.dev.FarmFieldScenario.request(job.player(), job.farm());
            return;
        }
        if (farmWait == fr.kodistan.interregne.dev.FarmFieldScenario.ANSWER_TICKS)
        {
            fr.kodistan.interregne.dev.FarmFieldScenario.answer(job.player(), job.farm(), job.crop());
        }
        if (++farmWait > 6000)
        {
            farmJob = null;
            job.source().sendFailure(Component.literal("Ferme bloquée au niveau " + current + " (niveau " + farmAsked + " demandé) : abandon."));
        }
    }

    /** An Écurie being built level after level by /playtest hutte ecurie, one at a time. */
    private record EcurieJob(com.minecolonies.api.colony.buildings.IBuilding ecurie, int target, ServerPlayer player, net.minecraft.commands.CommandSourceStack source)
    {
    }

    private static EcurieJob ecurieJob;
    private static int ecurieAsked;
    private static int ecurieWait;

    private static final String ECURIE_PACK = "Couronne Vacante";

    /**
     * Puts a bare Écurie hut (level 0) in a free spot of the colony, room left for its level 5 plan, and builds it up to this
     * level the way a player does: the upgrade order goes to the instant building site, free in creative. A town that already
     * has an Écurie gets it built on, since a town has only one.
     */
    private static int ecurie(final net.minecraft.commands.CommandSourceStack source, final int colonyId, final int level)
    {
        final var world = source.getServer().overworld();
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(colonyId, world);
        if (colony == null)
        {
            source.sendFailure(Component.literal("Ville inconnue."));
            return 0;
        }
        if (ecurieJob != null)
        {
            source.sendFailure(Component.literal("Une écurie est déjà en construction en " + ecurieJob.ecurie().getPosition().toShortString() + "."));
            return 0;
        }
        final var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(world, FARM_BUILDER);
        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        com.minecolonies.api.colony.buildings.IBuilding ecurie = null;
        final var taken = new java.util.ArrayList<net.minecraft.world.phys.AABB>();
        for (final var building : colony.getBuildingManager().getBuildings().values())
        {
            if (building.getBuildingType() == fr.kodistan.interregne.ecurie.hutte.EcurieHutte.ENTRY.get())
            {
                ecurie = building;
            }
            final var corners = building.getCorners();
            if (corners != null)
            {
                taken.add(net.minecraft.world.phys.AABB.encapsulatingFullBlocks(corners.getA(), corners.getB()).inflate(3));
            }
        }
        if (ecurie == null)
        {
            com.ldtteam.structurize.storage.StructurePacks.waitUntilFinishedLoading();
            final var top = com.ldtteam.structurize.storage.StructurePacks.getBlueprint(ECURIE_PACK, "ecurie/ecurie5.blueprint", world.registryAccess());
            if (top == null)
            {
                source.sendFailure(Component.literal("Plan ecurie/ecurie5 introuvable dans " + ECURIE_PACK + "."));
                return 0;
            }
            final var hut = ecurieSpot(world, colony, top, taken);
            if (hut == null)
            {
                source.sendFailure(Component.literal("Pas de place libre pour une écurie dans la ville."));
                return 0;
            }
            final var state = top.getBlockState(top.getPrimaryBlockOffset());
            world.setBlock(hut, state, net.minecraft.world.level.block.Block.UPDATE_ALL);
            if (world.getBlockEntity(hut) instanceof com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding be)
            {
                be.setStructurePack(com.ldtteam.structurize.storage.StructurePacks.getStructurePack(ECURIE_PACK));
                be.setBlueprintPath("ecurie/ecurie1.blueprint");
            }
            state.getBlock().setPlacedBy(world, hut, state, player, net.minecraft.world.item.ItemStack.EMPTY);
            ecurie = colony.getBuildingManager().getBuilding(hut);
            if (ecurie == null)
            {
                source.sendFailure(Component.literal("Écurie posée en " + hut.toShortString() + " mais pas reconnue par la ville."));
                return 0;
            }
            if (world.getBlockEntity(hut) instanceof com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding be)
            {
                be.setStructurePack(com.ldtteam.structurize.storage.StructurePacks.getStructurePack(ECURIE_PACK));
                be.setBlueprintPath("ecurie/ecurie1.blueprint");
            }
        }
        // A hut's level never passes the town hall's
        final var townHall = colony.getBuildingManager().getTownHall();
        if (townHall != null && townHall.getBuildingLevel() < level)
        {
            townHall.setBuildingLevel(level);
            source.sendSuccess(() -> Component.literal("Hôtel de ville relevé au niveau " + level + " pour autoriser l'écurie."), false);
        }
        ecurieJob = new EcurieJob(ecurie, level, player, source);
        ecurieAsked = 0;
        ecurieWait = 0;
        final var at = ecurie.getPosition();
        source.sendSuccess(() -> Component.literal("Écurie en " + at.toShortString() + ", construction jusqu'au niveau " + level), false);
        return 1;
    }

    /**
     * Where a player's build tool puts the hut (the plan's ground layer on the ground block), in a ring around the colony's
     * centre, clear of the other buildings and inside the colony; null when there is no room.
     */
    @org.jetbrains.annotations.Nullable
    private static net.minecraft.core.BlockPos ecurieSpot(final net.minecraft.server.level.ServerLevel world, final IColony colony,
      final com.ldtteam.structurize.blueprints.v1.Blueprint blueprint, final java.util.List<net.minecraft.world.phys.AABB> taken)
    {
        final int anchorHeight = com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils.getGroundAnchorOffset(blueprint, 1);
        final var c = colony.getCenter();
        for (int r = 20; r <= 110; r += 4)
        {
            for (int a = 0; a < 24; a++)
            {
                final double angle = a * Math.PI * 2 / 24;
                final int x = c.getX() + (int) (Math.cos(angle) * r);
                final int z = c.getZ() + (int) (Math.sin(angle) * r);
                world.getChunk(x >> 4, z >> 4);
                final int ground = world.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                final var hut = new net.minecraft.core.BlockPos(x, ground - 1 + anchorHeight, z);
                final var corners = com.minecolonies.api.util.ColonyUtils.calculateCorners(hut, world, blueprint, com.ldtteam.structurize.api.RotationMirror.NONE);
                final var box = net.minecraft.world.phys.AABB.encapsulatingFullBlocks(corners.getA(), corners.getB());
                final var a1 = corners.getA();
                final var b1 = corners.getB();
                if (taken.stream().anyMatch(box::intersects) || !colony.isCoordInColony(world, a1) || !colony.isCoordInColony(world, b1)
                      || !colony.isCoordInColony(world, new net.minecraft.core.BlockPos(a1.getX(), a1.getY(), b1.getZ()))
                      || !colony.isCoordInColony(world, new net.minecraft.core.BlockPos(b1.getX(), a1.getY(), a1.getZ())))
                {
                    continue;
                }
                return hut;
            }
        }
        return null;
    }

    /**
     * Asks for the Écurie's next level once the previous site is finished, until the target level.
     */
    private static void tickEcurie()
    {
        final EcurieJob job = ecurieJob;
        final int current = job.ecurie().getBuildingLevel();
        final boolean idle = fr.kodistan.interregne.colony.ConstructionManager.siteLevel(job.ecurie()) == null;
        if (idle && current >= job.target())
        {
            ecurieJob = null;
            InterregneMod.LOGGER.info("[Playtest] Écurie niveau {} finie en {}", current, job.ecurie().getPosition());
            job.source().sendSuccess(() -> Component.literal("Écurie niveau " + current + " finie en " + job.ecurie().getPosition().toShortString() + "."), false);
            return;
        }
        if (idle && current >= ecurieAsked)
        {
            ecurieAsked = current + 1;
            ecurieWait = 0;
            fr.kodistan.interregne.dev.FarmFieldScenario.request(job.player(), job.ecurie());
            return;
        }
        if (++ecurieWait > 6000)
        {
            ecurieJob = null;
            job.source().sendFailure(Component.literal("Écurie bloquée au niveau " + current + " (niveau " + ecurieAsked + " demandé) : abandon."));
        }
    }

    private static final com.mojang.authlib.GameProfile FARM_BUILDER = new com.mojang.authlib.GameProfile(java.util.UUID.fromString("6a1b0c52-6f2e-4f1e-9a51-0f3c5e7d2b11"),
      "ferme-playtest");

    /**
     * Lists the buildings of a colony with their class, level and position, and what the bank and depot lookups find.
     */
    private static int inspect(final net.minecraft.commands.CommandSourceStack source, final int colonyId)
    {
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(colonyId, source.getServer().overworld());
        if (colony == null)
        {
            source.sendFailure(Component.literal("Ville inconnue."));
            return 0;
        }
        for (final var building : colony.getBuildingManager().getBuildings().values())
        {
            final String line = building.getBuildingType().getRegistryName().getPath() + " " + building.getClass().getSimpleName() + " niv " + building.getBuildingLevel()
                                  + " en " + building.getPosition().toShortString();
            source.sendSuccess(() -> Component.literal(line), false);
        }
        final var bank = fr.kodistan.interregne.economy.RegionalBank.of(colony);
        final var depot = fr.kodistan.interregne.region.DepotRegional.of(colony);
        source.sendSuccess(() -> Component.literal("RegionalBank.of -> " + (bank == null ? "null" : bank.getPosition().toShortString()) + " ; DepotRegional.of -> "
                                                     + (depot == null ? "null" : depot.getPosition().toShortString())), false);
        return 1;
    }

    @SubscribeEvent
    public static void onStopping(final ServerStoppingEvent event)
    {
        farmJob = null;
        ecurieJob = null;
        human = -1;
        bot = -1;
        EVENTS.clear();
    }

    private static int start(final MinecraftServer server, final int humanId, final int botId, final net.minecraft.commands.CommandSourceStack source)
    {
        final var level = server.overworld();
        final IColony h = IColonyManager.getInstance().getColonyByWorld(humanId, level);
        final IColony b = IColonyManager.getInstance().getColonyByWorld(botId, level);
        if (h == null || b == null || humanId == botId)
        {
            source.sendFailure(Component.literal("Deux villes différentes de l'overworld sont attendues (numéros)."));
            return 0;
        }
        human = humanId;
        bot = botId;
        offersMade = 0;
        EVENTS.clear();
        // contracts survive in the world: drop the bot's stale open offers so every run starts from the same state
        final Contracts contracts = Contracts.get(server);
        for (final Contract stale : new java.util.ArrayList<>(contracts.all()))
        {
            if (stale.state == Contract.OFFER && stale.seller == botId)
            {
                contracts.cancel(null, b, stale.id);
            }
        }
        // alliance and relais are prerequisites of trade; the road is not built here (use a world that already has one)
        run(server, "diplomatie allier " + humanId + " " + botId + " true");
        for (final IColony colony : new IColony[] {h, b})
        {
            if (Contracts.relaisLevel(colony) < 1)
            {
                run(server, "commerce relais " + colony.getID() + " 1");
            }
            run(server, "commerce tresor " + colony.getID() + " " + TREASURY);
        }
        if (!Contracts.mayTrade(server, humanId, botId))
        {
            event("ATTENTION : alliance posée mais pas de route entre " + humanId + " et " + botId + " : aucun contrat possible.");
        }
        event("Bot lancé : il joue la ville " + botId + " (" + b.getName() + ") face à la ville " + humanId + " (" + h.getName() + ").");
        source.sendSuccess(() -> Component.literal("Bot lancé. Suivi : /playtest etat"), false);
        return 1;
    }

    @SubscribeEvent
    public static void onTick(final ServerTickEvent.Post event)
    {
        if (foundAt != null)
        {
            tickFounding(event.getServer());
        }
        if (farmJob != null)
        {
            tickFarm();
        }
        if (ecurieJob != null)
        {
            tickEcurie();
        }
        if (bot < 0 || ++tick % PERIOD_TICKS != 0)
        {
            return;
        }
        final MinecraftServer server = event.getServer();
        final IColony botColony = IColonyManager.getInstance().getColonyByWorld(bot, server.overworld());
        final IColony humanColony = IColonyManager.getInstance().getColonyByWorld(human, server.overworld());
        if (botColony == null || humanColony == null)
        {
            event("Ville introuvable : bot arrêté.");
            bot = -1;
            return;
        }
        final Contracts contracts = Contracts.get(server);
        int open = 0;
        for (final Contract contract : contracts.all())
        {
            if (contract.state != Contract.OFFER)
            {
                continue;
            }
            if (contract.buyer == bot)
            {
                // the human offers to the bot: it always accepts, which also exercises the buyer-side flow
                final String refusal = contracts.accept(null, server, botColony, contract.id);
                event(refusal == null ? "A accepté l'offre #" + contract.id + " (" + contract.quantity + " " + contract.crate + ")."
                        : "N'a pas pu accepter #" + contract.id + " : " + refusal);
            }
            else if (contract.seller == bot)
            {
                open++;
            }
        }
        final Crate crate = CRATES[offersMade % CRATES.length];
        // the game counts every contract of a colony (offers, caravans, both directions) against its capacity: don't even try when full
        final boolean room = contracts.of(bot).size() < Contracts.capacity(botColony) && contracts.of(human).size() < Contracts.capacity(humanColony);
        if (open < MAX_OPEN_OFFERS && room && crate != null)
        {
            if (Contracts.stockOf(botColony, crate) < MIN_STOCK)
            {
                Contracts.store(botColony, crate, RESTOCK);
            }
            final String refusal = contracts.offer(null, server, botColony, humanColony, crate, OFFER_QUANTITY, UNIT_PRICE, 0);
            if (refusal == null)
            {
                offersMade++;
                event("A proposé " + OFFER_QUANTITY + " " + crate.id() + " à " + UNIT_PRICE + " pièce l'unité (offre n° " + offersMade + ").");
            }
            else
            {
                offersMade++;
                // same refusal as last time: stay quiet, otherwise the ops' chat is flooded every 5 s
                if (!refusal.equals(lastRefusal))
                {
                    event("Offre refusée par le jeu : " + refusal);
                    lastRefusal = refusal;
                }
            }
        }
    }

    private static String report(final MinecraftServer server)
    {
        final StringBuilder out = new StringBuilder();
        out.append(bot < 0 ? "Bot inactif." : "Bot actif sur la ville " + bot + " face à " + human + ".");
        for (final Contract c : Contracts.get(server).all())
        {
            if (c.seller == bot || c.buyer == bot)
            {
                out.append("\n#").append(c.id).append(' ').append(c.seller).append("→").append(c.buyer).append(' ').append(c.quantity).append('×').append(c.crate)
                  .append(" état ").append(c.state);
            }
        }
        for (final String line : EVENTS)
        {
            out.append("\n- ").append(line);
        }
        return out.toString();
    }

    private static void event(final String text)
    {
        if (EVENTS.size() >= MAX_EVENTS)
        {
            EVENTS.removeFirst();
        }
        EVENTS.addLast(text);
        InterregneMod.LOGGER.info("[Playtest] {}", text);
        final MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null)
        {
            final Component message = Component.literal("[Playtest] " + text).withStyle(ChatFormatting.AQUA);
            for (final ServerPlayer player : server.getPlayerList().getPlayers())
            {
                if (player.hasPermissions(2))
                {
                    player.sendSystemMessage(message);
                }
            }
        }
    }

    private static void run(final MinecraftServer server, final String command)
    {
        try
        {
            server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack());
        }
        catch (final CommandSyntaxException e)
        {
            event("Commande échouée : /" + command + " : " + e.getMessage());
        }
    }
}
