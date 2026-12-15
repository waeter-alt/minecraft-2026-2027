package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.util.ColonyUtils;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.network.messages.client.colony.OpenBuildingUIMessage;
import com.minecolonies.core.network.messages.server.CreateColonyMessage;
import com.minecolonies.core.util.ChunkDataHelper;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.colony.BuildContext;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.commerce.Commerce;
import fr.kodistan.interregne.economy.RegionalBanks;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.mine.BuildingMineCouronnes;
import fr.kodistan.interregne.economy.mine.MineCollect;
import fr.kodistan.interregne.economy.mine.MineCouronnes;
import fr.kodistan.interregne.economy.mine.MineTuning;
import fr.kodistan.interregne.garrison.CaserneRules;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.network.MineActionPayload;
import fr.kodistan.interregne.network.RegionActionPayload;
import fr.kodistan.interregne.network.TutorialActionPayload;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.production.Farms;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.region.Crates;
import fr.kodistan.interregne.region.DepotCollect;
import fr.kodistan.interregne.region.DepotRegional;
import fr.kodistan.interregne.region.DepotTuning;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import fr.kodistan.interregne.tutorial.TutorialHooks;
import fr.kodistan.interregne.tutorial.TutorialRewards;
import fr.kodistan.interregne.tutorial.TutorialSpeed;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * The whole tutorial course on a real colony, without a client (conception tutoriel-1b, 2.5 and 5): the server side's
 * proof that GameTests cannot give, since their server has no MineColonies colony.
 * <ul>
 *     <li>A fake player founds the colony at the world spawn through MineColonies' own {@code CreateColonyMessage}, as the
 *     founding window does: the town hall's level 1 is ordered by our mixin, and its connection must receive no
 *     {@code OpenBuildingUIMessage} (no window ever opens by itself, Duncan's point 4); a control message sent afterwards
 *     shows the connection does catch one.</li>
 *     <li>Every construction of the course goes through the real {@code InstantBuilder} (its site's length measured in
 *     ticks). Its visit (the player opening the building's window, {@link Tutorial#handle}) is refused while the site runs,
 *     then accepted once it is built, and moves the player on.</li>
 *     <li>The warehouse's starting stock is read back in its racks; the 5 habitations are counted placed (4 do not reach
 *     the step); the Caserne is put near the centre and must fit the colony ({@link CaserneRules}).</li>
 *     <li>The Récolte and the Filons go through the real {@link DepotCollect#onAction} and {@link MineCollect#onAction} (their
 *     games judged in real time, so the scenario waits {@code GAME_MIN_MS} + 500 ms of wall clock), the recruiting through
 *     the real {@link Garrison#buy}, the end through {@link Tutorial#handle}.</li>
 *     <li>A second fake player is added to the colony's permissions halfway: his reference colony must change within 100
 *     ticks, he redoes only the visits (a building step: the Banque), cashes the Dépôt with « Encaisser », and at the
 *     recruiting only opens the Académie: no second legionary bought from the treasury.</li>
 * </ul>
 * One PASS / FAIL line per step 1 to 21, for the founding, the warehouse's stock, and for the second player.
 * <p>
 * Every construction also checks the duration the player's client shows: the first player's connection keeps the
 * {@link TutorialSyncPayload} the server really sends him ({@link Tutorial#sync}), read back through its wire codec, and
 * the client's own formula ({@code TutorialSpeed.apply(base, accelerated.contains(type, level))}, the one of the build
 * window, the catalogue card, the hut's « Construction en cours » and the hub's « encore X environ ») must give the
 * site's measured length, before the order and while it runs, then the base length once the step is reached.
 * <p>
 * Run on a fresh world ({@code tools/tuto_world.sh --scenario}): the course's state is saved in the world.
 */
final class TutorielScenario implements ScenarioRunner.WithoutColony
{
    private static final String ORIGINAL = "Minecolonies Original";
    private static final String OURS = "Couronne Vacante";

    /** Chunks forced around the town hall, so the sites and the warehouse tick without anyone there. */
    private static final int AREA = 96;

    /** Longest wait for one phase, in ticks (sprinted): a site is 160 to 600 ticks, a Dépôt crate 6000. */
    private static final int TIMEOUT = 2400;
    private static final int DEPOT_TIMEOUT = 14000;
    /** A game judged on the wall clock: played at normal speed (see {@link #pauseSprint}), so about 210 ticks. */
    private static final int REAL_TIME = 2400;
    /** Sprint asked again once a game is judged: more than the scenario can ever need. */
    private static final int SPRINT_AGAIN = 400000;

    /** Margin on a measured site length: the site starts and ends on its own ticks. */
    private static final int MARGIN = 40;

    private final List<String> lines = new ArrayList<>();
    private final List<Phase> phases = new ArrayList<>();
    private final List<AABB> taken = new ArrayList<>();
    private final List<long[]> forcedChunks = new ArrayList<>();
    private int index;
    private boolean finished;
    private int passes;
    private int fails;

    private ServerPlayer p1;
    private ServerPlayer p2;
    private IColony colony;
    private IBuilding townHall;
    private BlockPos depotPos;
    private BlockPos minePos;
    private boolean hookCalled;
    private final BiConsumer<ServerPlayer, IColony> hook = (player, c) -> hookCalled = true;

    /**
     * One part of the course, run until it says PASS or FAIL, or times out.
     */
    private abstract static class Phase
    {
        final String label;
        final int timeout;
        long startedAt = -1;

        Phase(final String label, final int timeout)
        {
            this.label = label;
            this.timeout = timeout;
        }

        abstract void begin(ServerLevel level, long tick);

        /**
         * @return null to keep waiting, else the verdict line (starting with PASS or FAIL).
         */
        @Nullable
        abstract String poll(ServerLevel level, long tick);

        /** What is known when it times out. */
        String stuck()
        {
            return "";
        }
    }

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        for (final String command : List.of("gamerule doMobSpawning false", "gamerule doPatrolSpawning false", "gamerule doTraderSpawning false",
          "gamerule doInsomnia false", "difficulty peaceful"))
        {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
        }
        if (!Tutorial.enabled())
        {
            lines.add("FAIL tutoriel coupé dans la config serveur (tutorial.enabled = false)");
            finished = true;
            return lines;
        }
        if (!IColonyManager.getInstance().getAllColonies().isEmpty())
        {
            lines.add("FAIL ce monde a déjà des colonies : le scénario tutoriel demande un monde neuf (tools/tuto_world.sh --scenario)");
            finished = true;
            return lines;
        }
        StructurePacks.waitUntilFinishedLoading();
        p1 = fakePlayer(level, "tuto-joueur-1");
        p2 = fakePlayer(level, "tuto-joueur-2");
        TutorialHooks.AFTER_PARCOURS.add(hook);
        try
        {
            found(level);
        }
        catch (final RuntimeException e)
        {
            lines.add("FAIL fondation : " + e);
            finished = true;
            return lines;
        }
        plan();
        return lines;
    }

    private static ServerPlayer fakePlayer(final ServerLevel level, final String name)
    {
        final ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
        player.setGameMode(GameType.SURVIVAL);
        new Listening(level.getServer(), player);
        return player;
    }

    /**
     * The fake player's connection, keeping the last tutorial state sent to him instead of dropping every packet (the
     * factory's own connection sends nothing anywhere either).
     */
    private static final class Listening extends ServerGamePacketListenerImpl
    {
        @Nullable
        private TutorialSyncPayload last;
        /** Simple class names of every custom payload sent to the player, in order. */
        private final List<String> payloads = new ArrayList<>();

        Listening(final MinecraftServer server, final ServerPlayer player)
        {
            super(server, new Connection(PacketFlow.SERVERBOUND)
            {
                @Override
                public void setListenerForServerboundHandshake(final PacketListener listener)
                {
                }
            }, player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
        }

        @Override
        public void send(final Packet<?> packet)
        {
            keep(packet);
        }

        @Override
        public void send(final Packet<?> packet, @Nullable final PacketSendListener listener)
        {
            keep(packet);
        }

        private void keep(final Packet<?> packet)
        {
            if (packet instanceof ClientboundCustomPayloadPacket custom)
            {
                payloads.add(custom.payload().getClass().getSimpleName());
                if (custom.payload() instanceof TutorialSyncPayload sync)
                {
                    last = sync;
                }
            }
            else if (packet instanceof BundlePacket<?> bundle)
            {
                bundle.subPackets().forEach(this::keep);
            }
        }

        @Override
        public void tick()
        {
        }

        @Override
        public void resetPosition()
        {
        }

        @Override
        public void disconnect(final Component reason)
        {
        }

        @Override
        public void onDisconnect(final DisconnectionDetails details)
        {
        }
    }

    /**
     * What the player's client holds after the server sent him his state now: the real {@link Tutorial#sync}, encoded and
     * decoded as on the wire.
     */
    private static TutorialSyncPayload synced(final ServerPlayer player)
    {
        if (!(player.connection instanceof Listening listening))
        {
            throw new IllegalStateException(player.getGameProfile().getName() + " n'a pas la connexion d'écoute du scénario");
        }
        listening.last = null;
        Tutorial.sync(player);
        if (listening.last == null)
        {
            throw new IllegalStateException("Tutorial.sync n'a rien envoyé à " + player.getGameProfile().getName());
        }
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        TutorialSyncPayload.STREAM_CODEC.encode(buf, listening.last);
        return TutorialSyncPayload.STREAM_CODEC.decode(buf);
    }

    /**
     * The site duration, in seconds, the player's client shows for this building to this level, by the client's formula
     * ({@code ClientTutorial.isAccelerated}: the type's registry path, as {@code IBuildingView} gives it, and the level).
     */
    private static int shownSeconds(final ServerPlayer player, final IBuilding building, final int target)
    {
        final boolean accelerated = synced(player).accelerated().contains(new Parcours.Cible(building.getBuildingType().getRegistryName().getPath(), target));
        return TutorialSpeed.apply(BuildCosts.secondsForLevel(target), accelerated);
    }

    // ---- founding ----

    /**
     * The town hall's hut block at the world spawn, and the colony founded on it by the first player through MineColonies'
     * own {@code CreateColonyMessage} handler, as the founding window's confirmation does. Our mixin gives the founding
     * treasury and orders the town hall's level 1; during the tutorial it must not send the town hall's window
     * ({@code OpenBuildingUIMessage}): the player opens the hub himself once the site is finished.
     */
    private void found(final ServerLevel level)
    {
        final BlockPos spawn = level.getSharedSpawnPos();
        level.getChunk(spawn.getX() >> 4, spawn.getZ() >> 4);
        // Built at level 1, room kept for level 2
        final int anchor = BlueprintTagUtils.getGroundAnchorOffset(blueprint(level, ORIGINAL, "fundamentals/townhall1.blueprint"), 1);
        final Blueprint top = blueprint(level, ORIGINAL, "fundamentals/townhall2.blueprint");
        final int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
        final BlockPos pos = new BlockPos(spawn.getX(), ground - 1 + anchor, spawn.getZ());
        final BlockState state = ModBlocks.blockHutTownHall.defaultBlockState();
        level.setBlock(pos, state, Block.UPDATE_ALL);
        ModBlocks.blockHutTownHall.setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding))
        {
            throw new IllegalStateException("pas d'entité de hutte d'hôtel de ville en " + pos.toShortString());
        }
        final Listening listening = (Listening) p1.connection;
        listening.payloads.clear();
        try
        {
            final Method execute = CreateColonyMessage.class.getDeclaredMethod("onExecute", IPayloadContext.class, ServerPlayer.class);
            execute.setAccessible(true);
            execute.invoke(new CreateColonyMessage(pos, true, "Colonie du tutoriel", ORIGINAL, "fundamentals/townhall1.blueprint"), null, p1);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("CreateColonyMessage.onExecute : " + (e.getCause() != null ? e.getCause() : e), e);
        }
        colony = IColonyManager.getInstance().getIColonyByOwner(level, p1);
        if (colony == null)
        {
            throw new IllegalStateException("CreateColonyMessage n'a pas fondé de colonie (" + listening.payloads + ")");
        }
        townHall = colony.getBuildingManager().getBuilding(pos);
        if (townHall == null)
        {
            throw new IllegalStateException("hôtel de ville non enregistré");
        }
        final List<String> sent = List.copyOf(listening.payloads);
        final boolean held = Tutorial.holdsFoundingWindow(p1, colony);
        final long treasury = treasury();

        // Control: the same message sent by hand does reach the listening connection, so its absence above means something
        new OpenBuildingUIMessage(townHall).sendToPlayer(p1);
        final boolean control = listening.payloads.contains(OpenBuildingUIMessage.class.getSimpleName());
        final boolean ok = !sent.contains(OpenBuildingUIMessage.class.getSimpleName()) && control && held && treasury == Config.FOUNDING_TREASURY.get();
        forceAndClaim(level, pos);
        final Tuple<BlockPos, BlockPos> corners = ColonyUtils.calculateCorners(pos, level, top, RotationMirror.NONE);
        taken.add(AABB.encapsulatingFullBlocks(corners.getA(), corners.getB()).inflate(4));
        p1.moveTo(pos.getX() + 0.5, ground, pos.getZ() + 6.5);
        lines.add((ok ? "PASS " : "FAIL ") + "fondation sans hub : colonie « " + colony.getName() + " » (id " + colony.getID() + ") fondée en " + pos.toShortString()
                    + " par " + p1.getGameProfile().getName() + " (survie) via CreateColonyMessage, paquets reçus " + sent + ", OpenBuildingUIMessage "
                    + (sent.contains(OpenBuildingUIMessage.class.getSimpleName()) ? "ENVOYÉ" : "retenu") + " (témoin envoyé à la main "
                    + (control ? "bien reçu" : "PAS REÇU") + "), décision du tuto " + (held ? "retenir" : "OUVRIR") + ", trésor de fondation " + treasury
                    + " (attendu " + Config.FOUNDING_TREASURY.get() + "), niveau 1 de l'hôtel de ville commandé par la fondation seule (son chantier est l'étape 1)");
        if (!ok)
        {
            fails++;
        }
    }

    /**
     * Force the chunks around the town hall (no player keeps them loaded) and give them to the colony, so every hut of
     * the course is inside it whatever the claim radius of a level 1 town hall.
     */
    private void forceAndClaim(final ServerLevel level, final BlockPos centre)
    {
        int count = 0;
        for (int cx = (centre.getX() - AREA) >> 4; cx <= (centre.getX() + AREA) >> 4; cx++)
        {
            for (int cz = (centre.getZ() - AREA) >> 4; cz <= (centre.getZ() + AREA) >> 4; cz++)
            {
                level.getChunk(cx, cz);
                if (level.setChunkForced(cx, cz, true))
                {
                    forcedChunks.add(new long[] {cx, cz});
                }
                ChunkDataHelper.tryClaim(level, new BlockPos(cx << 4, 0, cz << 4), true, (Colony) colony, false);
                count++;
            }
        }
        lines.add(count + " chunks chargés et réclamés autour de l'hôtel de ville");
    }

    private static Blueprint blueprint(final ServerLevel level, final String pack, final String path)
    {
        final Blueprint blueprint = StructurePacks.getBlueprint(pack, path, level.registryAccess());
        if (blueprint == null)
        {
            throw new IllegalStateException(pack + " " + path + " ne se charge pas");
        }
        return blueprint;
    }

    /**
     * A bare hut (level 0) in a free spot of the colony, its level 1 plan room left, registered as a building, the way the
     * build tool leaves it.
     */
    private IBuilding placeHut(final ServerLevel level, final Block block, final String pack, final String path)
    {
        final Blueprint blueprint = blueprint(level, pack, path);
        final int anchor = BlueprintTagUtils.getGroundAnchorOffset(blueprint, 1);
        final BlockPos c = colony.getCenter();
        for (int r = 20; r <= AREA - 16; r += 4)
        {
            for (int a = 0; a < 24; a++)
            {
                final double angle = a * Math.PI * 2 / 24;
                final int x = c.getX() + (int) (Math.cos(angle) * r);
                final int z = c.getZ() + (int) (Math.sin(angle) * r);
                final int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                final BlockPos hut = new BlockPos(x, ground - 1 + anchor, z);
                final Tuple<BlockPos, BlockPos> corners = ColonyUtils.calculateCorners(hut, level, blueprint, RotationMirror.NONE);
                final AABB box = AABB.encapsulatingFullBlocks(corners.getA(), corners.getB());
                if (taken.stream().anyMatch(box::intersects) || !colony.isCoordInColony(level, corners.getA()) || !colony.isCoordInColony(level, corners.getB()))
                {
                    continue;
                }
                taken.add(box.inflate(4));
                final BlockState state = block.defaultBlockState();
                level.setBlock(hut, state, Block.UPDATE_ALL);
                if (level.getBlockEntity(hut) instanceof AbstractTileEntityColonyBuilding be)
                {
                    be.setStructurePack(StructurePacks.getStructurePack(pack));
                    be.setBlueprintPath(path);
                }
                block.setPlacedBy(level, hut, state, p1, ItemStack.EMPTY);
                final IBuilding building = colony.getBuildingManager().getBuilding(hut);
                if (building == null)
                {
                    throw new IllegalStateException(path + " posé en " + hut.toShortString() + " mais pas reconnu par la colonie");
                }
                if (level.getBlockEntity(hut) instanceof AbstractTileEntityColonyBuilding be)
                {
                    be.setStructurePack(StructurePacks.getStructurePack(pack));
                    be.setBlueprintPath(path);
                }
                return building;
            }
        }
        throw new IllegalStateException("plus de place dans la colonie pour " + path);
    }

    /**
     * Ask for the building's next level as a click on its Build button does, paid by the first player.
     */
    private void request(final IBuilding building)
    {
        BuildContext.begin(p1);
        try
        {
            building.requestUpgrade(p1, BlockPos.ZERO);
        }
        finally
        {
            BuildContext.end();
        }
    }

    // ---- the course ----

    private void plan()
    {
        phases.add(new Build(Parcours.HOTEL_DE_VILLE, 1, () -> townHall));
        phases.add(new HubVisit());
        phases.add(new Build(Parcours.ENTREPOT, 1, () -> placeHut(level(), ModBlocks.blockHutWareHouse, ORIGINAL, "craftsmanship/storage/warehouse1.blueprint")));
        phases.add(new Dotation());
        phases.add(new Build(Parcours.DEPOT, 1, () -> {
            final IBuilding depot = placeHut(level(), Crates.DEPOT.get(), OURS, "regions/depot1.blueprint");
            depotPos = depot.getPosition();
            return depot;
        }));
        phases.add(new DepotReward());
        phases.add(new Recolte());
        phases.add(new SecondPlayer());
        phases.add(new Encaisser());
        phases.add(new Build(Parcours.BANQUE, 1, () -> placeHut(level(), RegionalBanks.BANK.get(), OURS, "regions/banque1.blueprint")));
        phases.add(new SecondBuilding());
        phases.add(new Build(Parcours.MINE, 1, () -> {
            final IBuilding mine = placeHut(level(), MineCouronnes.BLOCK.get(), OURS, "mine/mine1.blueprint");
            minePos = mine.getPosition();
            return mine;
        }));
        phases.add(new Filons());
        phases.add(new Habitations());
        phases.add(new Build(Parcours.RESTAURANT, 1, () -> placeHut(level(), ModBlocks.blockHutCook, ORIGINAL, "fundamentals/cook1.blueprint")));
        phases.add(new Farm());
        phases.add(new Build(Parcours.BUCHERON, 1, () -> placeHut(level(), ModBlocks.blockHutLumberjack, ORIGINAL, "fundamentals/lumberjack1.blueprint")));
        phases.add(new Poulailler());
        phases.add(new Build(Parcours.HOTEL_DE_VILLE_2, 2, () -> townHall));
        // Unlocked by the town hall's level 2 (BuildingUnlocks)
        phases.add(new Build(Parcours.TAVERNE, 1, () -> placeHut(level(), ModBlocks.blockHutTavern, ORIGINAL, "fundamentals/tavern1.blueprint")));
        phases.add(new Build(Parcours.RELAIS, 1, () -> placeHut(level(), Commerce.RELAIS_BLOCK.get(), OURS, "commerce/relais1.blueprint")));
        phases.add(new CaserneBuild());
        phases.add(new Build(Parcours.TOUR_DE_GARDE, 1, () -> placeHut(level(), ModBlocks.blockHutGuardTower, ORIGINAL, "military/guardtower1.blueprint")));
        phases.add(new Build(Parcours.ACADEMIE, 1, () -> placeHut(level(), ModBlocks.blockHutCombatAcademy, ORIGINAL, "military/combatacademy1.blueprint")));
        phases.add(new Recrutement());
        phases.add(new SecondRecrutement());
        phases.add(new Fin());
    }

    private ServerLevel level()
    {
        return (ServerLevel) colony.getWorld();
    }

    private MinecraftServer server()
    {
        return colony.getWorld().getServer();
    }

    private TutorialData data()
    {
        return TutorialData.get(server());
    }

    private TutorialData.Colony entry()
    {
        return Tutorial.entry(server(), colony);
    }

    private Set<String> visites(final ServerPlayer player)
    {
        return data().player(player.getUUID()).visites();
    }

    /**
     * The player's current step id, "aucune" once the course is done, from what the server stores for his colony.
     */
    private String current(final ServerPlayer player)
    {
        final IColony reference = Tutorial.referenceColony(player);
        final Set<String> objectifs = reference == null ? Set.of() : Tutorial.entry(server(), reference).objectifs();
        final Parcours.Etape etape = Parcours.current(objectifs, visites(player));
        return etape == null ? "aucune" : etape.id();
    }

    /**
     * The games are judged on the wall clock: sprinted, the world would run some 200 000 ticks during one (the Dépôt
     * filling up meanwhile), so they are played at normal speed, as a player does.
     */
    private void pauseSprint()
    {
        if (server().tickRateManager().isSprinting())
        {
            server().tickRateManager().stopSprinting();
        }
    }

    private void resumeSprint()
    {
        server().tickRateManager().requestGameToSprint(SPRINT_AGAIN);
    }

    private long treasury()
    {
        return RegionalTreasury.get(server()).balance(colony);
    }

    private int warehouseCrates(final Crate crate)
    {
        return CrateStores.count(CrateStores.warehouseRacks(colony), crate);
    }

    private static String step(final String id)
    {
        return "étape " + Parcours.number(id) + " " + id;
    }

    /**
     * Whether the colony's objective of this step is reached and its reward paid.
     */
    private boolean reachedAndPaid(final String id)
    {
        final TutorialData.Colony entry = entry();
        return entry.objectifs().contains(id) && entry.recompensees().contains(id);
    }

    /**
     * The step after this one, "aucune" after the last.
     */
    private static String next(final String id)
    {
        final int number = Parcours.number(id);
        return number < Parcours.count() ? Parcours.steps().get(number).id() : "aucune";
    }

    /**
     * The first player opens the window of the step's building (what the client reports with a visit packet): refused while
     * the objective is not reached, else accepted, moving him to the next step and paying nothing.
     *
     * @return the text of what happened, starting with "ok" when the visit went as expected.
     */
    private String visit(final ServerPlayer player, final String id, final boolean expected)
    {
        final String before = current(player);
        final long treasuryBefore = treasury();
        Tutorial.handle(player, Tutorial.referenceColony(player), TutorialActionPayload.visit(id));
        final boolean visited = visites(player).contains(id);
        final String after = current(player);
        final boolean ok = visited == expected && treasury() == treasuryBefore && (expected ? next(id).equals(after) : before.equals(after));
        return (ok ? "ok" : "FAUX") + " (visite " + id + " " + (visited ? "acceptée" : "refusée") + ", étape " + before + " -> " + after + ", trésor "
                 + treasuryBefore + " -> " + treasury() + ")";
    }

    /**
     * A construction of the course: hut put (or already there), level asked, the site watched from its first to its last tick.
     * The visit of a step that has one is tried while the site runs (refused: no window before the building exists), then
     * made once it is built: the step waits for it, and it moves the player on.
     */
    private class Build extends Phase
    {
        private final String id;
        private final int levelWanted;
        private final Supplier<IBuilding> hut;
        private IBuilding building;
        private long siteStart = -1;
        private long treasuryBefore;
        /** The level the client offers (its level + 1), and the durations it shows before the order and while the site runs. */
        private int target;
        private int shownBefore = -1;
        private int shownDuring = -1;
        /** The visit tried while the site runs, refused as it must be; null before it is tried. */
        @Nullable
        private String earlyVisit;

        Build(final String id, final int levelWanted, final Supplier<IBuilding> hut)
        {
            super(step(id), TIMEOUT);
            this.id = id;
            this.levelWanted = levelWanted;
            this.hut = hut;
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
            building = hut.get();
            treasuryBefore = treasury();
            showBefore();
            // The founding already ordered the town hall's level 1 (CreateColonyMessageMixin): its site starts once its
            // blueprint is loaded, a tick or so later. Ordering it again would run two sites on the same plan
            if (building != townHall || building.getBuildingLevel() > 0)
            {
                request(building);
            }
            tryEarlyVisit();
        }

        /** Build window and catalogue card: the duration shown on the button, before the click. */
        void showBefore()
        {
            target = building.getBuildingLevel() + 1;
            shownBefore = shownSeconds(p1, building, target);
        }

        /**
         * The window opened while the site runs: the step's own visit, or the hub's while the town hall is built.
         */
        void tryEarlyVisit()
        {
            final Parcours.Etape etape = Parcours.byId(id);
            final String visitId = etape != null && etape.visit() ? id : Parcours.HOTEL_DE_VILLE.equals(id) ? Parcours.HUB : null;
            earlyVisit = visitId == null ? "" : visit(p1, visitId, false);
        }

        /**
         * The step's visit once built; "" for a step without one.
         */
        String lateVisit()
        {
            final Parcours.Etape etape = Parcours.byId(id);
            if (etape == null || !etape.visit())
            {
                return next(id).equals(current(p1)) ? "ok" : "FAUX (étape suivante " + current(p1) + ", attendue " + next(id) + ")";
            }
            final String waiting = current(p1);
            if (!id.equals(waiting))
            {
                return "FAUX (bâtiment fini, l'étape devrait attendre la visite, étape en cours " + waiting + ")";
            }
            return visit(p1, id, true);
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            final Integer site = ConstructionManager.siteLevel(building);
            if (site != null && siteStart < 0)
            {
                siteStart = tick;
                // Hut window « Construction en cours » and hub « encore X environ »: the same duration, the order being placed
                shownDuring = shownSeconds(p1, building, target);
                return null;
            }
            if (site != null || building.getBuildingLevel() < levelWanted || siteStart < 0)
            {
                return null;
            }
            final long measured = tick - siteStart;
            final int base = BuildCosts.secondsForLevel(levelWanted) * 20;
            final int expected = TutorialSpeed.apply(BuildCosts.secondsForLevel(levelWanted), true) * 20;
            final boolean fast = measured <= expected + MARGIN && (expected >= base || measured < base);
            final boolean paid = reachedAndPaid(id);
            // Once reached, a second one of this type and level is no longer sped up: the client must show the base again
            final int shownAfter = shownSeconds(p1, building, target);
            final boolean shown = target == levelWanted && Math.abs(measured - shownBefore * 20L) <= MARGIN && shownDuring == shownBefore && shownAfter * 20 == base;
            final long treasuryBuilt = treasury();
            final String late = lateVisit();
            final boolean visits = earlyVisit != null && (earlyVisit.isEmpty() || earlyVisit.startsWith("ok")) && late.startsWith("ok");
            final String what = fr.kodistan.interregne.production.Huts.id(building) + " niveau " + building.getBuildingLevel() + " en "
                                  + building.getPosition().toShortString() + ", chantier " + measured + " ticks (accéléré attendu " + expected + ", base " + base
                                  + "), objectif " + (entry().objectifs().contains(id) ? "atteint" : "MANQUANT") + ", récompense "
                                  + (entry().recompensees().contains(id) ? "versée" : "MANQUANTE") + ", trésor " + treasuryBefore + " -> " + treasuryBuilt
                                  + ", durée affichée au client " + shownBefore + " s avant la commande, " + shownDuring + " s pendant le chantier, " + shownAfter
                                  + " s une fois l'étape atteinte" + (shown ? "" : " (FAUSSE)") + ", pendant le chantier "
                                  + (earlyVisit == null || earlyVisit.isEmpty() ? "pas de visite" : earlyVisit) + ", une fois construit " + late
                                  + ", étape en cours du joueur 1 : " + current(p1);
            return (fast && paid && shown && visits ? "PASS " : "FAIL ") + label + " : " + what;
        }

        @Override
        String stuck()
        {
            return building == null ? "hutte non posée" : "niveau " + building.getBuildingLevel() + ", chantier " + ConstructionManager.siteLevel(building)
                                                            + (siteStart < 0 ? ", jamais démarré (refusé ? prix, caisses, territoire)" : "");
        }
    }

    /** The farm: our farm blueprints, and its crop window answered a moment later, as a player's click does. */
    private final class Farm extends Phase
    {
        private final Build build;
        private long answerAt = -1;
        private boolean asked;

        Farm()
        {
            super(step(Parcours.FERME), TIMEOUT);
            // Farm.begin puts the hut and asks through the crop window: build.begin is never called
            build = new Build(Parcours.FERME, 1, () -> FarmFieldScenario.placeFarm(level(), colony, FarmFieldScenario.PACK, "farmer", p1, taken));
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
            build.building = build.hut.get();
            build.treasuryBefore = treasury();
            build.showBefore();
            FarmFieldScenario.request(p1, build.building);
            build.tryEarlyVisit();
            answerAt = tick + FarmFieldScenario.ANSWER_TICKS;
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            if (!asked && tick >= answerAt)
            {
                asked = true;
                FarmFieldScenario.answer(p1, build.building, Farms.Crop.BLE);
            }
            return asked ? build.poll(level, tick) : null;
        }

        @Override
        String stuck()
        {
            return build.stuck();
        }
    }

    /** Step 2, visited while the town hall's site runs would also be accepted (2.6): here, the plain case once it is built. */
    private final class HubVisit extends Phase
    {
        HubVisit()
        {
            super(step(Parcours.HUB), 20);
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            final String before = current(p1);
            final long treasuryBefore = treasury();
            final IColony reference = Tutorial.referenceColony(p1);
            Tutorial.handle(p1, reference, TutorialActionPayload.visit(Parcours.HUB));
            final boolean ok = reference == colony && Parcours.HUB.equals(before) && visites(p1).contains(Parcours.HUB) && entry().recompensees().contains(Parcours.HUB)
                                 && Parcours.ENTREPOT.equals(current(p1));
            return (ok ? "PASS " : "FAIL ") + label + " : colonie de référence du joueur 1 " + (reference == colony ? "trouvée" : "FAUSSE") + ", étape " + before
                     + " -> " + current(p1) + ", trésor " + treasuryBefore + " -> " + treasury();
        }
    }

    /** The Dépôt's reward: 3 crates of the region in its reserve once the colony has a region (given a little after founding). */
    private final class DepotReward extends Phase
    {
        DepotReward()
        {
            super("récompense du Dépôt", TIMEOUT);
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            final RegionData regions = RegionData.get(server());
            if (!regions.hasRegion(colony))
            {
                return null;
            }
            // What the tutorial's 100-tick pass does for an online member (a fake player is not in the player list)
            Tutorial.flushCrates(server(), colony, entry());
            final int stock = regions.comptoir(colony).stock;
            final boolean ok = stock >= 3 && entry().caissesEnAttenteTotal() == 0;
            return (ok ? "PASS " : "FAIL ") + label + " : région " + regions.regionOf(colony).id() + ", réserve " + stock + " caisse(s), en attente "
                     + entry().caissesEnAttenteTotal();
        }
    }

    /** Step 5 by the first player: a game of La récolte started, then cashed after its real minimum length. */
    private final class Recolte extends Phase
    {
        private long startMs;
        private int before;
        private Crate region;

        Recolte()
        {
            super(step(Parcours.RECOLTE), REAL_TIME);
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
            region = RegionData.get(server()).regionOf(colony);
            before = warehouseCrates(region);
            p1.moveTo(depotPos.getX() + 0.5, depotPos.getY(), depotPos.getZ() + 0.5);
            pauseSprint();
            DepotCollect.onAction(new RegionActionPayload(depotPos, RegionActionPayload.COMPTOIR_GAME_START, 0, 0), p1);
            startMs = Util.getMillis();
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            final long waited = Util.getMillis() - startMs;
            if (waited < DepotTuning.GAME_MIN_MS + 500)
            {
                return null;
            }
            final int catches = DepotTuning.MAX_PLAUSIBLE_CATCHES / 2;
            DepotCollect.onAction(new RegionActionPayload(depotPos, RegionActionPayload.COMPTOIR_CASH_BONUS, 1, catches), p1);
            resumeSprint();
            final int after = warehouseCrates(region);
            final boolean ok = after > before && reachedAndPaid(Parcours.RECOLTE) && visites(p1).contains(Parcours.RECOLTE);
            return (ok ? "PASS " : "FAIL ") + label + " (Récolter) : partie jugée après " + waited + " ms réelles, " + catches + " prises, entrepôt "
                     + region.id() + " " + before + " -> " + after + ", objectif " + (entry().objectifs().contains(Parcours.RECOLTE) ? "atteint" : "MANQUANT")
                     + ", étape en cours du joueur 1 : " + current(p1);
        }
    }

    /**
     * The second player, without a colony, then added to its permissions: no login, his reference colony found again by
     * the server's own lookup; he has only the visits left, and his hub visit pays nothing a second time.
     */
    private final class SecondPlayer extends Phase
    {
        private boolean added;
        private long addedAt;
        private String before;

        SecondPlayer()
        {
            super("2e joueur", 200);
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
            before = current(p2);
            if (Tutorial.referenceColony(p2) != null || !Parcours.HOTEL_DE_VILLE.equals(before))
            {
                lines.add("FAIL 2e joueur avant d'être ajouté : colonie " + Tutorial.referenceColony(p2) + ", étape " + before);
                fails++;
            }
            colony.getPermissions().addPlayer(p2.getGameProfile(), colony.getPermissions().getRankOfficer());
            added = true;
            addedAt = tick;
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            if (!added || Tutorial.referenceColony(p2) != colony)
            {
                return tick - addedAt > 100 ? "FAIL 2e joueur : colonie de référence inchangée " + (tick - addedAt) + " ticks après son ajout" : null;
            }
            final long delay = tick - addedAt;
            final String atHub = current(p2);
            final long treasuryBefore = treasury();
            // His visits of the steps already built by the colony: he opens each window himself, nothing is paid again
            final List<String> path = new ArrayList<>();
            for (final String id : List.of(Parcours.HUB, Parcours.ENTREPOT, Parcours.DEPOT))
            {
                Tutorial.handle(p2, Tutorial.referenceColony(p2), TutorialActionPayload.visit(id));
                path.add(id + " -> " + current(p2));
            }
            final String after = current(p2);
            final boolean ok = delay <= 100 && Parcours.HUB.equals(atHub) && Parcours.RECOLTE.equals(after) && treasury() == treasuryBefore;
            return (ok ? "PASS " : "FAIL ") + "2e joueur : étape " + before + " sans colonie, colonie de référence changée en " + delay
                     + " tick(s) après l'ajout dans Permissions (100 au plus), puis étape " + atHub + " (constructions déjà faites), visites " + path
                     + ", trésor " + treasuryBefore + " -> " + treasury() + " (pas de 2e récompense)";
        }
    }

    /** The second player cashes the Dépôt without the game (« Encaisser »), once the reserve has made a crate again. */
    private final class Encaisser extends Phase
    {
        private Crate region;

        Encaisser()
        {
            super("2e joueur, Encaisser", DEPOT_TIMEOUT);
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
            region = RegionData.get(server()).regionOf(colony);
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            if (RegionData.get(server()).comptoir(colony).stock <= 0)
            {
                return null;
            }
            final int before = warehouseCrates(region);
            p2.moveTo(depotPos.getX() + 0.5, depotPos.getY(), depotPos.getZ() + 0.5);
            DepotCollect.onAction(new RegionActionPayload(depotPos, RegionActionPayload.COMPTOIR_CASH, 0, 0), p2);
            final int after = warehouseCrates(region);
            final boolean ok = after > before && visites(p2).contains(Parcours.RECOLTE) && Parcours.BANQUE.equals(current(p2));
            return (ok ? "PASS " : "FAIL ") + label + " : réserve encaissée sans jeu après " + (tick - startedAt) + " ticks d'attente, entrepôt " + before + " -> "
                     + after + ", visite " + Parcours.RECOLTE + " " + (visites(p2).contains(Parcours.RECOLTE) ? "faite" : "MANQUANTE") + ", étape en cours "
                     + current(p2);
        }

        @Override
        String stuck()
        {
            return "réserve du Dépôt toujours vide";
        }
    }

    /** Step 8: the Mine's stock given at step 7, then a game of Les filons collected after its real minimum length. */
    private final class Filons extends Phase
    {
        private long startMs;
        private long treasuryBefore;
        private long stock;

        Filons()
        {
            super(step(Parcours.FILONS), REAL_TIME);
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
            stock = colony.getBuildingManager().getBuilding(minePos) instanceof BuildingMineCouronnes mine ? mine.stock() : -1;
            treasuryBefore = treasury();
            p1.moveTo(minePos.getX() + 0.5, minePos.getY(), minePos.getZ() + 0.5);
            pauseSprint();
            MineCollect.onAction(new MineActionPayload(minePos, MineActionPayload.GAME_START, 0, 0), p1);
            startMs = Util.getMillis();
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            final long waited = Util.getMillis() - startMs;
            if (waited < MineTuning.GAME_MIN_MS + 500)
            {
                return null;
            }
            MineCollect.onAction(new MineActionPayload(minePos, MineActionPayload.COLLECT_BONUS, 20, 25), p1);
            resumeSprint();
            final boolean ok = stock >= 40 && treasury() > treasuryBefore && reachedAndPaid(Parcours.FILONS) && visites(p1).contains(Parcours.FILONS);
            return (ok ? "PASS " : "FAIL ") + label + " : stock de la Mine " + stock + " (40 donnés à l'étape 7), partie jugée après " + waited
                     + " ms réelles, trésor " + treasuryBefore + " -> " + treasury() + ", étape en cours du joueur 1 : " + current(p1);
        }
    }

    /** Step 13, and the warehouse read back for its reward: the wood and stone crates the town hall's level 2 asks for. */
    private final class Poulailler extends Phase
    {
        private final Build build;
        private int bois;
        private int pierre;

        Poulailler()
        {
            super(step(Parcours.POULAILLER), TIMEOUT);
            build = new Build(Parcours.POULAILLER, 1,
              () -> placeHut(level(), ModBlocks.blockHutChickenHerder, ORIGINAL, "agriculture/husbandry/chickenherder1.blueprint"));
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
            bois = warehouseCrates(Crate.BOIS);
            pierre = warehouseCrates(Crate.PIERRE);
            build.begin(level, tick);
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            final String line = build.poll(level, tick);
            if (line == null)
            {
                return null;
            }
            final int boisAfter = warehouseCrates(Crate.BOIS);
            final int pierreAfter = warehouseCrates(Crate.PIERRE);
            final boolean crates = boisAfter == bois + 1 && pierreAfter == pierre + 1;
            final String text = line + ", entrepôt relu : bois " + bois + " -> " + boisAfter + ", pierre " + pierre + " -> " + pierreAfter;
            return crates || !line.startsWith("PASS") ? text : "FAIL" + text.substring(4);
        }

        @Override
        String stuck()
        {
            return build.stuck();
        }
    }

    /**
     * Items of this id in the warehouse's racks.
     */
    private int warehouseItems(final String itemId)
    {
        final IItemHandler racks = CrateStores.warehouseRacks(colony);
        if (racks == null)
        {
            return 0;
        }
        final Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(itemId));
        int count = 0;
        for (int slot = 0; slot < racks.getSlots(); slot++)
        {
            final ItemStack stack = racks.getStackInSlot(slot);
            if (stack.is(item))
            {
                count += stack.getCount();
            }
        }
        return count;
    }

    /**
     * Step 3's reward read back in the warehouse's racks (Duncan's point 7): its crates and its items, nothing left waiting.
     */
    private final class Dotation extends Phase
    {
        Dotation()
        {
            super("dotation de l'entrepôt", 20);
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            final int waitingBefore = entry().caissesEnAttenteTotal() + entry().objetsEnAttente().values().stream().mapToInt(Integer::intValue).sum();
            // What the tutorial's 100-tick pass does for an online member (a fake player is not in the player list)
            Tutorial.flushCrates(server(), colony, entry());
            final StringBuilder read = new StringBuilder();
            boolean ok = true;
            for (final var wanted : TutorialRewards.DOTATION_CAISSES.entrySet())
            {
                final Crate crate = Crate.byId(wanted.getKey());
                final int there = crate == null ? 0 : warehouseCrates(crate);
                ok &= there >= wanted.getValue();
                read.append(", caisses ").append(wanted.getKey()).append(' ').append(there).append('/').append(wanted.getValue());
            }
            for (final var wanted : TutorialRewards.DOTATION_OBJETS.entrySet())
            {
                final int there = warehouseItems(wanted.getKey());
                ok &= there == wanted.getValue();
                read.append(", ").append(wanted.getKey()).append(' ').append(there).append('/').append(wanted.getValue());
            }
            final int waiting = entry().caissesEnAttenteTotal() + entry().objetsEnAttente().values().stream().mapToInt(Integer::intValue).sum();
            ok &= waiting == 0;
            return (ok ? "PASS " : "FAIL ") + label + " : relue dans les rayons" + read + ", en attente " + waitingBefore + " -> " + waiting;
        }
    }

    /**
     * The second player's visit of a building step (the Banque, built by the first one): he opens its window, it counts for
     * him, pays nothing, and moves him on.
     */
    private final class SecondBuilding extends Phase
    {
        SecondBuilding()
        {
            super("2e joueur, étape de bâtiment", 20);
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            final String result = visit(p2, Parcours.BANQUE, true);
            return (result.startsWith("ok") ? "PASS " : "FAIL ") + label + " : Banque construite par le joueur 1, " + result;
        }
    }

    /**
     * Step 9 (Duncan's point 10): the habitations are counted placed. Four placed and one built do not reach the step; the
     * fifth placed and built does, accelerated, and the step then waits for the visit of one of them.
     */
    private final class Habitations extends Phase
    {
        private final List<IBuilding> placed = new ArrayList<>();
        private Build fifth;
        private String four;

        Habitations()
        {
            super(step(Parcours.RESIDENCE), TIMEOUT * 2);
        }

        private IBuilding place()
        {
            final IBuilding residence = placeHut(level(), ModBlocks.blockHutHome, ORIGINAL, "fundamentals/residence1.blueprint");
            placed.add(residence);
            return residence;
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
            for (int i = 0; i < Parcours.HABITATIONS - 1; i++)
            {
                place();
            }
            request(placed.get(0));
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            if (fifth == null)
            {
                final IBuilding first = placed.get(0);
                if (first.getBuildingLevel() < 1 || ConstructionManager.siteLevel(first) != null)
                {
                    return null;
                }
                final boolean reached = entry().objectifs().contains(Parcours.RESIDENCE);
                four = (reached ? "FAUX" : "ok") + " (" + placed.size() + " posées, une construite : objectif " + (reached ? "ATTEINT trop tôt" : "pas atteint")
                         + ", étape " + current(p1) + ")";
                fifth = new Build(Parcours.RESIDENCE, 1, this::place);
                fifth.startedAt = tick;
                fifth.begin(level, tick);
                return null;
            }
            final String line = fifth.poll(level, tick);
            if (line == null)
            {
                return null;
            }
            final String text = line + ", avant la 5e : " + four + ", habitations posées " + placed.size() + "/" + Parcours.HABITATIONS;
            return four.startsWith("ok") || !line.startsWith("PASS") ? text : "FAIL" + text.substring(4);
        }

        @Override
        String stuck()
        {
            return fifth == null ? "première habitation pas finie" : fifth.stuck();
        }
    }

    /**
     * Step 17: the Caserne put as near the centre as it fits (a player is told to put it near the centre), its whole footprint,
     * towers included, inside the colony ({@link CaserneRules}: refused otherwise), then built and visited.
     */
    private final class CaserneBuild extends Phase
    {
        private final Build build;
        private String fits = "";

        CaserneBuild()
        {
            super(step(Parcours.CASERNE), TIMEOUT);
            build = new Build(Parcours.CASERNE, 1, () -> {
                final IBuilding caserne = placeHut(level(), ModBlocks.blockHutBarracks, ORIGINAL, "military/barracks1.blueprint");
                final String refusal = CaserneRules.refusal(colony, caserne);
                final Tuple<BlockPos, BlockPos> corners = caserne.getCorners();
                final BlockPos c = colony.getCenter();
                int far = 0;
                if (corners != null)
                {
                    for (final BlockPos corner : List.of(corners.getA(), corners.getB()))
                    {
                        far = Math.max(far, Math.max(Math.abs(corner.getX() - c.getX()), Math.abs(corner.getZ() - c.getZ())));
                    }
                }
                fits = (refusal == null ? "ok" : "FAUX") + " (empreinte avec ses tours " + (corners == null ? "inconnue"
                         : corners.getA().toShortString() + " / " + corners.getB().toShortString()) + ", à " + far + " blocs au plus du centre, "
                         + (refusal == null ? "acceptée par CaserneRules" : "refusée : " + refusal) + ")";
                return caserne;
            });
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
            build.begin(level, tick);
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            final String line = build.poll(level, tick);
            if (line == null)
            {
                return null;
            }
            final String text = line + ", caserne " + fits + ", places de garnison " + Garrison.cap(colony);
            return fits.startsWith("ok") || !line.startsWith("PASS") ? text : "FAIL" + text.substring(4);
        }

        @Override
        String stuck()
        {
            return build.stuck() + " " + fits;
        }
    }

    /**
     * Step 20: a real recruit through {@link Garrison#buy}, what the Académie's button sends. Its visit is refused before (an
     * action step is done by its action), the legionary is paid from the treasury, enlisted in a free place, and the step is
     * reached and paid once.
     */
    private final class Recrutement extends Phase
    {
        Recrutement()
        {
            super(step(Parcours.RECRUTEMENT), 20);
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            final String early = visit(p1, Parcours.RECRUTEMENT, false);
            final long treasuryBefore = treasury();
            final int guards = Garrison.count(colony, -1);
            final int cap = Garrison.cap(colony);
            final int troop = Garrison.troopLevel(colony, Garrison.LEGIONNAIRE);
            final long price = Garrison.price(troop);
            final String refusal = Garrison.buy(p1, colony, Garrison.LEGIONNAIRE);
            final long reward = TutorialRewards.of(Parcours.RECRUTEMENT).couronnes();
            final boolean ok = early.startsWith("ok") && refusal == null && Garrison.count(colony, -1) == guards + 1
                                 && treasury() == treasuryBefore - price + reward && reachedAndPaid(Parcours.RECRUTEMENT)
                                 && visites(p1).contains(Parcours.RECRUTEMENT) && Parcours.FIN.equals(current(p1));
            return (ok ? "PASS " : "FAIL ") + label + " : avant l'achat " + early + ", Garrison.buy légionnaire niveau " + troop + " -> "
                     + (refusal == null ? "accepté" : "refusé : " + refusal) + ", gardes " + guards + " -> " + Garrison.count(colony, -1) + " (places " + cap
                     + "), trésor " + treasuryBefore + " -> " + treasury() + " (prix " + price + ", récompense " + reward + "), objectif "
                     + (entry().objectifs().contains(Parcours.RECRUTEMENT) ? "atteint" : "MANQUANT") + ", étape en cours du joueur 1 : " + current(p1);
        }
    }

    /**
     * The second player catches up with his visits (he opens each building's window), then at the recruiting only opens the
     * Académie: his visit counts without buying anything, the treasury and the garrison do not move.
     */
    private final class SecondRecrutement extends Phase
    {
        SecondRecrutement()
        {
            super("2e joueur, recrutement sans achat", 20);
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            final long treasuryBefore = treasury();
            final int guards = Garrison.count(colony, -1);
            final List<String> path = new ArrayList<>();
            String at = current(p2);
            boolean caughtUp = true;
            while (!Parcours.RECRUTEMENT.equals(at) && !"aucune".equals(at) && path.size() < Parcours.count())
            {
                Tutorial.handle(p2, Tutorial.referenceColony(p2), TutorialActionPayload.visit(at));
                final String after = current(p2);
                // A step without a visit (the town hall's level 2) is skipped: the colony reached it
                caughtUp &= visites(p2).contains(at) && !after.equals(at);
                path.add(at);
                at = after;
            }
            final String result = Parcours.RECRUTEMENT.equals(at) ? visit(p2, Parcours.RECRUTEMENT, true) : "FAUX (jamais arrivé au recrutement, étape " + at + ")";
            final boolean ok = caughtUp && result.startsWith("ok") && treasury() == treasuryBefore && Garrison.count(colony, -1) == guards
                                 && Parcours.FIN.equals(current(p2));
            return (ok ? "PASS " : "FAIL ") + label + " : visites rattrapées " + path + ", Académie ouverte " + result + ", gardes " + guards + " -> "
                     + Garrison.count(colony, -1) + ", étape en cours du 2e joueur : " + current(p2);
        }
    }

    /** Step 21: the end message read, the course over for the first player, the second chantier's hook called. */
    private final class Fin extends Phase
    {
        Fin()
        {
            super(step(Parcours.FIN), 20);
        }

        @Override
        void begin(final ServerLevel level, final long tick)
        {
        }

        @Override
        String poll(final ServerLevel level, final long tick)
        {
            final String before = current(p1);
            Tutorial.handle(p1, Tutorial.referenceColony(p1), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
            final TutorialData.Colony entry = entry();
            final List<String> missing = Parcours.steps(Parcours.Chapitre.COLONIE).stream().map(Parcours.Etape::id)
              .filter(id -> !entry.recompensees().contains(id)).toList();
            final boolean ok = Parcours.FIN.equals(before) && "aucune".equals(current(p1)) && missing.isEmpty() && entry.fini() && hookCalled
                                 && Parcours.FIN.equals(current(p2));
            return (ok ? "PASS " : "FAIL ") + label + " : étape " + before + " -> " + current(p1) + ", parcours de la colonie " + (entry.fini() ? "fini" : "PAS FINI")
                     + ", " + entry.recompensees().size() + " récompenses versées" + (missing.isEmpty() ? "" : " (MANQUENT " + missing + ")")
                     + ", accroche du chantier n°2 " + (hookCalled ? "appelée" : "PAS APPELÉE") + ", trésor final " + treasury()
                     + ", 2e joueur à l'étape " + current(p2);
        }
    }

    // ---- runner ----

    @Override
    public void tick(final IColony ignored, final ServerLevel level, final long tick)
    {
        if (finished)
        {
            return;
        }
        if (index >= phases.size())
        {
            finished = true;
            return;
        }
        final Phase phase = phases.get(index);
        String verdict;
        try
        {
            if (phase.startedAt < 0)
            {
                phase.startedAt = tick;
                phase.begin(level, tick);
            }
            verdict = phase.poll(level, tick);
            if (verdict == null && tick - phase.startedAt > phase.timeout)
            {
                verdict = "FAIL " + phase.label + " : rien après " + phase.timeout + " ticks. " + phase.stuck();
            }
        }
        catch (final RuntimeException e)
        {
            fr.kodistan.interregne.InterregneMod.LOGGER.error("Scénario tutoriel : {} a échoué", phase.label, e);
            verdict = "FAIL " + phase.label + " : " + e;
        }
        if (verdict == null)
        {
            return;
        }
        lines.add(verdict);
        if (verdict.startsWith("PASS"))
        {
            passes++;
            index++;
        }
        else
        {
            fails++;
            // A failed step leaves the colony short of what the next ones need: stop rather than pile up false FAILs
            finished = true;
        }
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return finished;
    }

    @Override
    public String snapshot(final IColony ignored, final ServerLevel level)
    {
        if (colony == null)
        {
            return "pas de colonie";
        }
        return "phase " + Math.min(index + 1, phases.size()) + "/" + phases.size() + (index < phases.size() ? " (" + phases.get(index).label + ")" : "")
                 + ", trésor " + treasury() + ", joueur 1 à l'étape " + current(p1);
    }

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        TutorialHooks.AFTER_PARCOURS.remove(hook);
        for (final long[] chunk : forcedChunks)
        {
            level.setChunkForced((int) chunk[0], (int) chunk[1], false);
        }
        final List<String> out = new ArrayList<>(lines);
        if (!finished)
        {
            out.add("FAIL scénario coupé par ticks= à la phase " + (index + 1) + "/" + phases.size());
            fails++;
        }
        else if (index < phases.size() && fails == 0)
        {
            out.add("FAIL scénario arrêté à la phase " + (index + 1) + "/" + phases.size());
            fails++;
        }
        out.add((fails == 0 && passes == phases.size() ? "PASS " : "FAIL ") + passes + "/" + phases.size() + " phases du parcours");
        return out;
    }

    /**
     * Scenario {@code tuto-monde}, for {@code tools/tuto_world.sh}: on the fresh flat world, the spawn is set at the
     * centre of a free 64 x 64 ground (checked), exactly (spawn radius 0), so the new player arrives next to room for his
     * colony. Nothing else is touched: no colony, no player.
     */
    static final class Monde implements ScenarioRunner.WithoutColony
    {
        static final int SIDE = 64;

        private final List<String> lines = new ArrayList<>();

        @Override
        public List<String> setup(final IColony ignored, final ServerLevel level)
        {
            final MinecraftServer server = level.getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), "gamerule spawnRadius 0");
            final BlockPos shared = level.getSharedSpawnPos();
            final int ground = level.getHeight(Heightmap.Types.WORLD_SURFACE, shared.getX(), shared.getZ());
            // A new world gets its first Marché impérial just east of the spawn (ImperialMarketSeed): the free ground is
            // looked for around it, the nearest first
            final int[][] offsets = {{0, 0}, {-48, 0}, {0, -48}, {0, 48}, {-48, -48}, {-48, 48}, {-96, 0}};
            BlockPos spawn = null;
            String last = "";
            for (final int[] offset : offsets)
            {
                final int cx = (shared.getX() + offset[0] >> 4 << 4) + 8;
                final int cz = (shared.getZ() + offset[1] >> 4 << 4) + 8;
                final String obstacle = obstacle(level, cx, cz, ground);
                if (obstacle == null)
                {
                    spawn = new BlockPos(cx, ground, cz);
                    break;
                }
                last = obstacle;
            }
            if (spawn == null)
            {
                lines.add("FAIL aucun terrain libre de " + SIDE + "x" + SIDE + " près de " + shared.toShortString() + " : " + last);
                return lines;
            }
            level.setDefaultSpawnPos(spawn, 0.0F);
            lines.add("PASS terrain libre " + SIDE + "x" + SIDE + " autour de " + spawn.toShortString() + " : sol plat d'herbe en Y " + (ground - 1)
                        + ", rien de posé (apparition d'origine " + shared.toShortString() + ")");
            final boolean ok = level.getSharedSpawnPos().equals(spawn) && IColonyManager.getInstance().getAllColonies().isEmpty();
            lines.add((ok ? "PASS " : "FAIL ") + "point d'apparition fixé en " + level.getSharedSpawnPos().toShortString() + " (rayon 0), "
                        + IColonyManager.getInstance().getAllColonies().size() + " colonie(s), " + server.getPlayerList().getPlayerCount() + " joueur(s)");
            return lines;
        }

        /**
         * What spoils the square of this centre (a column off the ground level, or not grass), null when it is free.
         */
        @Nullable
        private static String obstacle(final ServerLevel level, final int cx, final int cz, final int ground)
        {
            final int x0 = cx - SIDE / 2;
            final int z0 = cz - SIDE / 2;
            for (int x = x0; x < x0 + SIDE; x++)
            {
                for (int z = z0; z < z0 + SIDE; z++)
                {
                    level.getChunk(x >> 4, z >> 4);
                    final int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                    final BlockPos below = new BlockPos(x, ground - 1, z);
                    if (top != ground)
                    {
                        return "en " + x + ", " + z + " : " + level.getBlockState(new BlockPos(x, top - 1, z)).getBlock().getName().getString();
                    }
                    if (!level.getBlockState(below).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK))
                    {
                        return "en " + x + ", " + z + " : pas d'herbe";
                    }
                }
            }
            return null;
        }

        @Override
        public boolean finished(final ServerLevel level, final long tick)
        {
            return true;
        }

        @Override
        public String snapshot(final IColony ignored, final ServerLevel level)
        {
            return "apparition " + level.getSharedSpawnPos().toShortString();
        }

        @Override
        public List<String> verdict(final IColony ignored, final ServerLevel level)
        {
            return List.of();
        }
    }
}
