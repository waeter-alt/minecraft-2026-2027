package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.util.ColonyUtils;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.util.ChunkDataHelper;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.colony.BuildContext;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.economy.RegionalBanks;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.mine.BuildingMineCouronnes;
import fr.kodistan.interregne.economy.mine.MineCollect;
import fr.kodistan.interregne.economy.mine.MineCouronnes;
import fr.kodistan.interregne.economy.mine.MineTuning;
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
import fr.kodistan.interregne.tutorial.TutorialSpeed;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * The whole tutorial course on a real colony, without a client (conception tutoriel-1, section 7): the server side's
 * proof that GameTests cannot give, since their server has no MineColonies colony.
 * <p>
 * A fake player founds a colony at the world spawn as a player does, every construction of the course goes through the
 * real {@code InstantBuilder} (its site's length measured in ticks), the Récolte and the Filons go through the real
 * {@link DepotCollect#onAction} and {@link MineCollect#onAction} (their games judged in real time, so the scenario waits
 * {@code GAME_MIN_MS} + 500 ms of wall clock), the hub and end visits through {@link Tutorial#handle} after the real
 * {@link Tutorial#referenceColony}, and the warehouse is read back for the crates given. A second fake player is added
 * to the colony's permissions halfway: his reference colony must change within 100 ticks, he redoes only the visits, and
 * cashes the Dépôt with « Encaisser ». One PASS / FAIL line per step 1 to 15, and for the second player.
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
            if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof TutorialSyncPayload sync)
            {
                last = sync;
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
     * The town hall's hut block at the world spawn, a colony founded on it by the first player, its treasury given as
     * founding does ({@code CreateColonyMessageMixin}). The town hall's level 1 is ordered by the first phase.
     */
    private void found(final ServerLevel level)
    {
        final BlockPos spawn = level.getSharedSpawnPos();
        level.getChunk(spawn.getX() >> 4, spawn.getZ() >> 4);
        // Built at level 1, room kept for level 2, the last of the course
        final int anchor = BlueprintTagUtils.getGroundAnchorOffset(blueprint(level, ORIGINAL, "fundamentals/townhall1.blueprint"), 1);
        final Blueprint top = blueprint(level, ORIGINAL, "fundamentals/townhall2.blueprint");
        final int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
        final BlockPos pos = new BlockPos(spawn.getX(), ground - 1 + anchor, spawn.getZ());
        final BlockState state = ModBlocks.blockHutTownHall.defaultBlockState();
        level.setBlock(pos, state, Block.UPDATE_ALL);
        ModBlocks.blockHutTownHall.setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hut))
        {
            throw new IllegalStateException("pas d'entité de hutte d'hôtel de ville en " + pos.toShortString());
        }
        hut.setStructurePack(StructurePacks.getStructurePack(ORIGINAL));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        colony = IColonyManager.getInstance().createColony(level, pos, p1, "Colonie du tutoriel", ORIGINAL);
        townHall = colony.getBuildingManager().addNewBuilding(hut, level);
        if (townHall == null)
        {
            throw new IllegalStateException("hôtel de ville non enregistré");
        }
        IMinecoloniesAPI.getInstance().getEventBus().post(new ColonyCreatedModEvent(colony));
        RegionalTreasury.get(level.getServer()).credit(colony, Config.FOUNDING_TREASURY.get());
        forceAndClaim(level, pos);
        final Tuple<BlockPos, BlockPos> corners = ColonyUtils.calculateCorners(pos, level, top, RotationMirror.NONE);
        taken.add(AABB.encapsulatingFullBlocks(corners.getA(), corners.getB()).inflate(4));
        p1.moveTo(pos.getX() + 0.5, ground, pos.getZ() + 6.5);
        lines.add("colonie « " + colony.getName() + " » (id " + colony.getID() + ") fondée en " + pos.toShortString() + " par " + p1.getGameProfile().getName()
                    + " (survie), trésor de fondation " + Config.FOUNDING_TREASURY.get());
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
        phases.add(new Build(Parcours.MINE, 1, () -> {
            final IBuilding mine = placeHut(level(), MineCouronnes.BLOCK.get(), OURS, "mine/mine1.blueprint");
            minePos = mine.getPosition();
            return mine;
        }));
        phases.add(new Filons());
        phases.add(new Build(Parcours.RESIDENCE, 1, () -> placeHut(level(), ModBlocks.blockHutHome, ORIGINAL, "fundamentals/residence1.blueprint")));
        phases.add(new Build(Parcours.RESTAURANT, 1, () -> placeHut(level(), ModBlocks.blockHutCook, ORIGINAL, "fundamentals/cook1.blueprint")));
        phases.add(new Farm());
        phases.add(new Build(Parcours.BUCHERON, 1, () -> placeHut(level(), ModBlocks.blockHutLumberjack, ORIGINAL, "fundamentals/lumberjack1.blueprint")));
        phases.add(new Poulailler());
        phases.add(new Build(Parcours.HOTEL_DE_VILLE_2, 2, () -> townHall));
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
     * A construction of the course: hut put (or already there), level asked, the site watched from its first to its last tick.
     */
    private final class Build extends Phase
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
            request(building);
        }

        /** Build window and catalogue card: the duration shown on the button, before the click. */
        void showBefore()
        {
            target = building.getBuildingLevel() + 1;
            shownBefore = shownSeconds(p1, building, target);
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
            final String what = fr.kodistan.interregne.production.Huts.id(building) + " niveau " + building.getBuildingLevel() + " en "
                                  + building.getPosition().toShortString() + ", chantier " + measured + " ticks (accéléré attendu " + expected + ", base " + base
                                  + "), objectif " + (entry().objectifs().contains(id) ? "atteint" : "MANQUANT") + ", récompense "
                                  + (entry().recompensees().contains(id) ? "versée" : "MANQUANTE") + ", trésor " + treasuryBefore + " -> " + treasury()
                                  + ", étape en cours du joueur 1 : " + current(p1) + ", durée affichée au client " + shownBefore + " s avant la commande, "
                                  + shownDuring + " s pendant le chantier, " + shownAfter + " s une fois l'étape atteinte" + (shown ? "" : " (FAUSSE)");
            return (fast && paid && shown ? "PASS " : "FAIL ") + label + " : " + what;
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
            Tutorial.handle(p2, Tutorial.referenceColony(p2), TutorialActionPayload.visit(Parcours.HUB));
            final String afterHub = current(p2);
            final boolean ok = delay <= 100 && Parcours.HUB.equals(atHub) && Parcours.RECOLTE.equals(afterHub) && treasury() == treasuryBefore;
            return (ok ? "PASS " : "FAIL ") + "2e joueur : étape " + before + " sans colonie, colonie de référence changée en " + delay
                     + " tick(s) après l'ajout dans Permissions (100 au plus), puis étape " + atHub + " (constructions déjà faites), visite du hub -> " + afterHub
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

    /** Step 15: the end message read, the course over for the first player, the second chantier's hook called. */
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
            final boolean ok = Parcours.FIN.equals(before) && "aucune".equals(current(p1)) && entry.recompensees().contains(Parcours.FIN) && entry.fini() && hookCalled;
            return (ok ? "PASS " : "FAIL ") + label + " : étape " + before + " -> " + current(p1) + ", parcours de la colonie " + (entry.fini() ? "fini" : "PAS FINI")
                     + ", " + entry.recompensees().size() + " récompenses versées, accroche du chantier n°2 " + (hookCalled ? "appelée" : "PAS APPELÉE")
                     + ", trésor final " + treasury() + ", 2e joueur à l'étape " + current(p2);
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
