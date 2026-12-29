package fr.kodistan.interregne.walls;

import com.minecolonies.api.blocks.decorative.AbstractBlockGate;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.mobs.AbstractEntityMinecoloniesRaider;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.ArenaShakePayload;
import fr.kodistan.interregne.politics.Wars;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The portcullises of the town walls: real MineColonies gates, but only this class opens and shuts them (the mixin on
 * {@code AbstractBlockGate} sends everything here). The members' click, the war that begins and the peace, the people of the
 * town who pass, whoever stands underneath, and the assault that aims at them. Rules in {@link HerseRegles}.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Herses
{
    /** How far the fall and the way up are seen. */
    private static final double VUE = 64;
    private static final double SECOUSSE_PORTEE = 12;
    private static final double PASSANT_PORTEE = 3;
    private static final double ENNEMI_PORTEE = 10;
    /** A gate this close to where the assault meets the wall is what it breaks. */
    private static final double VISEE = 40;
    /** How far out a stranger's way out is looked for. */
    private static final int SORTIE = 8;
    private static final int POSE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static final ResourceLocation BOIS = ResourceLocation.fromNamespaceAndPath("minecolonies", AbstractBlockGate.WOODEN_GATE);
    private static final ResourceLocation FER = ResourceLocation.fromNamespaceAndPath("minecolonies", AbstractBlockGate.IRON_GATE);

    /**
     * One portcullis, three blocks wide.
     *
     * @param ville     the town's key ({@code RegionalTreasury.keyOf})
     * @param pied      its lowest middle block
     * @param selonX    the wall runs along x there (the passage along z)
     * @param interieur +1 or -1: which way the town lies along the passage
     * @param recul     how far inside the middle of the wall is
     */
    public record Herse(String ville, int colonie, BlockPos pied, boolean selonX, int hauteur, boolean bois, int interieur, int recul)
    {
        /** The middle of its gatehouse, on the ground: where the wall's trace runs. */
        public BlockPos milieu()
        {
            return pied.offset(selonX ? 0 : interieur * recul, 0, selonX ? interieur * recul : 0);
        }

        public List<BlockPos> blocs()
        {
            final List<BlockPos> out = new ArrayList<>();
            for (int y = 0; y < hauteur; y++)
            {
                for (int along = -WallLayout.PASSAGE_HALF; along <= WallLayout.PASSAGE_HALF; along++)
                {
                    out.add(pied.offset(selonX ? along : 0, y, selonX ? 0 : along));
                }
            }
            return out;
        }

        AABB boite()
        {
            final double cx = pied.getX() + 0.5;
            final double cz = pied.getZ() + 0.5;
            final double l = WallLayout.PASSAGE_HALF + 0.5;
            return new AABB(cx - (selonX ? l : 0.2), pied.getY(), cz - (selonX ? 0.2 : l), cx + (selonX ? l : 0.2), pied.getY() + hauteur, cz + (selonX ? 0.2 : l));
        }

        private double plan()
        {
            return (selonX ? pied.getZ() : pied.getX()) + 0.5;
        }

        private double lelong(final Entity entity)
        {
            return selonX ? entity.getZ() : entity.getX();
        }
    }

    /**
     * Every block of every portcullis, by dimension. Read off the server thread (the pathfinder's), so never changed: a
     * new one takes its place.
     */
    private static volatile Map<ResourceKey<Level>, Long2ObjectMap<Herse>> index = Map.of();

    /** Client side: whether a gate block belongs to a town wall, set by the client's own class. */
    public static volatile Predicate<BlockPos> clientPorte = pos -> false;

    /** Those falling now, to the game time they land. */
    private static final Map<Herse, Long> CHUTES = new HashMap<>();

    private static int ticks;

    private Herses()
    {
    }

    // --- What the walls lay ---

    /** The gate of this level. Looked up when needed: MineColonies' blocks may not be there yet when our classes load. */
    static BlockState bloc(final boolean bois, final Direction passage)
    {
        final Block gate = BuiltInRegistries.BLOCK.get(bois ? BOIS : FER);
        return gate.defaultBlockState().setValue(DoorBlock.FACING, passage);
    }

    static boolean bois(final int wallLevel)
    {
        return wallLevel <= 1;
    }

    /** As the wall lays it: up, its teeth alone showing under the lintel. */
    static BlockState ouverte(final BlockState state, final boolean rangDuHaut)
    {
        return rangDuHaut ? state.setValue(DoorBlock.OPEN, false).setValue(DoorBlock.HINGE, DoorHingeSide.RIGHT) : state.setValue(DoorBlock.OPEN, true);
    }

    /**
     * A wall's site starts: its gates are ours from the first block set, those of the old wall until the last one is gone.
     */
    static void chantier(final ServerLevel level, final IColony colony, final WallLayout layout, final int wallLevel)
    {
        final HersesData data = HersesData.get(level.getServer());
        final String key = RegionalTreasury.keyOf(colony);
        HersesData.Ville ville = data.villes().get(key);
        if (ville == null || ville.colonie != colony.getID())
        {
            ville = new HersesData.Ville(colony.getID());
            ville.guerre = enGuerre(level.getServer(), colony.getID());
            data.villes().put(key, ville);
        }
        final List<Herse> toutes = new ArrayList<>(herses(key, colony, layout, wallLevel));
        final Set<BlockPos> pieds = new HashSet<>();
        toutes.forEach(each -> pieds.add(each.pied()));
        final Set<BlockPos> connus = new HashSet<>();
        for (final Herse each : ville.herses)
        {
            connus.add(each.pied());
            if (pieds.add(each.pied()))
            {
                toutes.add(each);
            }
        }
        if (ville.guerre)
        {
            pieds.stream().filter(pied -> !connus.contains(pied)).forEach(ville.fermees::add);
        }
        ville.herses = List.copyOf(toutes);
        data.setDirty();
        reindexer(data);
    }

    /** The site is done: only the new wall's gates are left. They take the state wanted of them at the next look. */
    static void batie(final ServerLevel level, final IColony colony, final WallLayout layout, final int wallLevel)
    {
        final HersesData data = HersesData.get(level.getServer());
        final String key = RegionalTreasury.keyOf(colony);
        final HersesData.Ville ville = data.villes().get(key);
        if (ville == null)
        {
            return;
        }
        ville.herses = List.copyOf(herses(key, colony, layout, wallLevel));
        final Set<BlockPos> pieds = new HashSet<>();
        ville.herses.forEach(each -> pieds.add(each.pied()));
        ville.fermees.retainAll(pieds);
        data.setDirty();
        reindexer(data);
        for (final Herse herse : ville.herses)
        {
            final Boolean ouverte = chargee(level, herse) ? ouverte(level, herse) : null;
            if (ouverte != null)
            {
                // A wall raised a level keeps the blocks already there: the old top row's teeth are now half way up
                poser(level, herse, ouverte);
            }
        }
    }

    private static List<Herse> herses(final String key, final IColony colony, final WallLayout layout, final int wallLevel)
    {
        final List<Herse> out = new ArrayList<>();
        for (final WallLayout.Gate gate : layout.gates())
        {
            if (gate.status() == WallLayout.Status.OK)
            {
                final boolean selonX = gate.ux() != 0;
                final int interieur = layout.interieur(gate, colony.getCenter()) * (selonX ? gate.ux() : -gate.uz());
                final int dehors = -interieur * gate.recul();
                out.add(new Herse(key, colony.getID(), new BlockPos(gate.x() + (selonX ? 0 : dehors), gate.floor() + 1, gate.z() + (selonX ? dehors : 0)), selonX,
                  HerseRegles.hauteur(gate.floor(), gate.crest(), bois(wallLevel)), bois(wallLevel), interieur, gate.recul()));
            }
        }
        return out;
    }

    private static void reindexer(final HersesData data)
    {
        final Map<ResourceKey<Level>, Long2ObjectMap<Herse>> neuf = new HashMap<>();
        data.villes().forEach((key, ville) -> {
            final ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(key.substring(0, key.indexOf('|'))));
            final Long2ObjectMap<Herse> ici = neuf.computeIfAbsent(dimension, k -> new Long2ObjectOpenHashMap<>());
            for (final Herse herse : ville.herses)
            {
                herse.blocs().forEach(pos -> ici.put(pos.asLong(), herse));
            }
        });
        index = Map.copyOf(neuf);
    }

    // --- What the mixins ask ---

    /** The portcullis this block belongs to, or null: any thread, the server's side only. */
    @Nullable
    public static Herse de(final Level level, final BlockPos pos)
    {
        final Long2ObjectMap<Herse> ici = index.get(level.dimension());
        return ici == null ? null : ici.get(pos.asLong());
    }

    /** Same on either side: the client only knows where the walls' gates are. */
    public static boolean estHerse(final Level level, final BlockPos pos)
    {
        return level.isClientSide ? clientPorte.test(pos) : de(level, pos) != null;
    }

    /**
     * Whether a shut portcullis lets this one through, whatever its state, so that nobody of the town is ever stuck by it:
     * its inhabitants and visitors, what carries them, the arrows they shoot through the bars. An assault troop's own colony
     * is the one it attacks: never.
     */
    public static boolean traverse(final Entity entity, final Herse herse)
    {
        if (entity instanceof AbstractEntityCitizen citizen)
        {
            return citizen.getCitizenColonyHandler().getColonyId() == herse.colonie();
        }
        if (entity instanceof Projectile projectile)
        {
            return projectile.getOwner() instanceof AbstractEntityCitizen tireur && traverse(tireur, herse);
        }
        return entity.getFirstPassenger() instanceof AbstractEntityCitizen passager && traverse(passager, herse);
    }

    /** A member's click opens or shuts it. */
    public static void clic(final ServerLevel level, final BlockPos pos, final Player player)
    {
        final Herse herse = de(level, pos);
        final HersesData data = HersesData.get(level.getServer());
        final HersesData.Ville ville = herse == null ? null : data.villes().get(herse.ville());
        final IColony colony = herse == null ? null : IColonyManager.getInstance().getColonyByWorld(herse.colonie(), level);
        if (ville == null || colony == null || CHUTES.containsKey(herse))
        {
            return;
        }
        if (!colony.getPermissions().isColonyMember(player))
        {
            player.displayClientMessage(Component.literal("Seuls les membres de " + colony.getName() + " ouvrent cette porte."), true);
            return;
        }
        final Boolean ouverte = ouverte(level, herse);
        if (ouverte == null)
        {
            return;
        }
        if (ouverte)
        {
            ville.fermees.add(herse.pied());
            lacher(level, herse);
        }
        else
        {
            ville.fermees.remove(herse.pied());
            lever(level, herse);
        }
        data.setDirty();
    }

    /** The same click from further than the hand reaches, sent by the client ({@code HerseClicPayload}): checked as the game checks its own, a block of margin included. */
    public static void deLoin(final ServerPlayer player, final BlockHitResult vise)
    {
        final Vec3 oeil = player.getEyePosition();
        final Vec3 la = vise.getLocation();
        final Herse herse = player.isSpectator() || !player.isAlive() || !(oeil.distanceTo(la) <= HerseRegles.PORTEE + 1) ? null : de(player.level(), vise.getBlockPos());
        if (herse == null || !new AABB(vise.getBlockPos()).inflate(0.1).contains(la))
        {
            return;
        }
        final BlockHitResult vu = player.level().clip(new ClipContext(oeil, la, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (vu.getType() == HitResult.Type.MISS || herse.equals(de(player.level(), vu.getBlockPos())))
        {
            clic(player.serverLevel(), vise.getBlockPos(), player);
        }
    }

    /**
     * A stranger shut in is never stuck: his click on a shut gate, from the town's side, sets him outside. Before
     * MineColonies' rights and ours, which refuse the click of somebody holding food.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClic(final PlayerInteractEvent.RightClickBlock event)
    {
        final Player player = event.getEntity();
        // Sneaking with something in hand, the click is the item's
        if (event.getLevel() instanceof ServerLevel level && !(player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty()))
              && sortir(level, event.getPos(), player))
        {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    private static boolean sortir(final ServerLevel level, final BlockPos pos, final Player player)
    {
        final Herse herse = de(level, pos);
        final IColony colony = herse == null ? null : IColonyManager.getInstance().getColonyByWorld(herse.colonie(), level);
        if (colony == null || player.isSpectator() || colony.getPermissions().isColonyMember(player) || !Boolean.FALSE.equals(ouverte(level, herse))
              || Math.signum(herse.lelong(player) - herse.plan()) != herse.interieur())
        {
            return false;
        }
        if (player.getRootVehicle().getSelfAndPassengers().anyMatch(each -> each instanceof Player membre && colony.getPermissions().isColonyMember(membre)))
        {
            // The member he rides along with stays inside
            player.stopRiding();
        }
        final Entity entity = player.getRootVehicle();
        final Vec3 place = dehors(level, herse, entity);
        if (place == null)
        {
            player.displayClientMessage(Component.literal("Dehors, le passage est bouché."), true);
            return true;
        }
        deplacer(entity, place);
        return true;
    }

    /** The nearest spot in front of the gate, outside, where this one stands with all it carries; null if there is none. */
    @Nullable
    private static Vec3 dehors(final ServerLevel level, final Herse herse, final Entity entity)
    {
        for (int loin = 1; loin <= SORTIE; loin++)
        {
            for (final int cote : new int[] {0, 1, -1, 2, -2, 3, -3})
            {
                // Still between the gatehouse's walls
                if (Math.abs(cote) > WallLayout.PASSAGE_HALF && loin <= 1)
                {
                    continue;
                }
                for (final int haut : new int[] {0, 1, -1, 2, -2, -3})
                {
                    final int vers = -herse.interieur() * loin;
                    final BlockPos pos = herse.pied().offset(herse.selonX() ? cote : vers, haut, herse.selonX() ? vers : cote);
                    final Vec3 place = level.isLoaded(pos) ? DismountHelper.findSafeDismountLocation(entity.getType(), level, pos, true) : null;
                    if (place != null && entity.getSelfAndPassengers().map(each -> each.getBoundingBox().move(place.subtract(entity.position())))
                          .allMatch(boite -> level.noCollision(entity, boite) && !level.containsAnyLiquid(boite)))
                    {
                        return place;
                    }
                }
            }
        }
        return null;
    }

    /** A mount is moved by its rider's own game, which must be told, or it brings it back. */
    private static void deplacer(final Entity entity, final Vec3 la)
    {
        entity.teleportTo(la.x, la.y, la.z);
        if (entity.getControllingPassenger() instanceof ServerPlayer cavalier)
        {
            cavalier.connection.send(new ClientboundMoveVehiclePacket(entity));
        }
    }

    /** One of its blocks is broken by hand: the rest goes with it, and nothing of it can be picked up. */
    public static void abattre(final ServerLevel level, final BlockPos casse)
    {
        final Herse herse = de(level, casse);
        if (herse == null)
        {
            return;
        }
        for (final BlockPos pos : herse.blocs())
        {
            final BlockState state = level.getBlockState(pos);
            if (!pos.equals(casse) && state.getBlock() instanceof AbstractBlockGate)
            {
                level.levelEvent(2001, pos, Block.getId(state));
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), POSE | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
    }

    @SubscribeEvent
    public static void onDrops(final BlockDropsEvent event)
    {
        if (event.getState().getBlock() instanceof AbstractBlockGate && de(event.getLevel(), event.getPos()) != null)
        {
            event.setCanceled(true);
        }
    }

    /** On hard, a zombie breaks doors, and a gate is one. */
    @SubscribeEvent
    public static void onZombie(final LivingDestroyBlockEvent event)
    {
        if (event.getState().getBlock() instanceof AbstractBlockGate && !event.getEntity().level().isClientSide && de(event.getEntity().level(), event.getPos()) != null)
        {
            event.setCanceled(true);
        }
    }

    // --- The assault ---

    /** Builds a breach from its centre, the way the wall runs and the way out. */
    @FunctionalInterface
    public interface Breche<B>
    {
        B de(BlockPos centre, int alongX, int alongZ, int outX, int outZ);
    }

    /**
     * Where the assault breaks in: the gate standing closest to the point it had picked, if there is one near enough. One
     * block further out than the middle of the wall: a gatehouse is a block deeper than the wall on each face.
     */
    public static <B> B viser(final ServerLevel level, final IColony defender, final B breche, final Function<B, BlockPos> centre, final Breche<B> nouvelle)
    {
        final HersesData.Ville ville = HersesData.get(level.getServer()).villes().get(RegionalTreasury.keyOf(defender));
        Herse choisie = null;
        double mieux = VISEE * VISEE;
        for (final Herse herse : ville == null ? List.<Herse>of() : ville.herses)
        {
            final double dx = herse.pied().getX() - centre.apply(breche).getX();
            final double dz = herse.pied().getZ() - centre.apply(breche).getZ();
            if (dx * dx + dz * dz <= mieux && ouverte(level, herse) != null)
            {
                mieux = dx * dx + dz * dz;
                choisie = herse;
            }
        }
        if (choisie == null)
        {
            return breche;
        }
        final int outX = choisie.selonX() ? 0 : -choisie.interieur();
        final int outZ = choisie.selonX() ? -choisie.interieur() : 0;
        final int x = choisie.milieu().getX() + outX;
        final int z = choisie.milieu().getZ() + outZ;
        return nouvelle.de(new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z), choisie.selonX() ? 1 : 0, choisie.selonX() ? 0 : 1, outX, outZ);
    }

    // --- Their life ---

    @SubscribeEvent
    public static void onStarted(final ServerStartedEvent event)
    {
        CHUTES.clear();
        reindexer(HersesData.get(event.getServer()));
    }

    @SubscribeEvent
    public static void onStopped(final ServerStoppedEvent event)
    {
        CHUTES.clear();
        index = Map.of();
    }

    @SubscribeEvent
    public static void onTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        final HersesData data = HersesData.get(server);
        if (data.villes().isEmpty())
        {
            return;
        }
        ticks++;
        if (ticks % 20 == 0)
        {
            guerres(server, data);
        }
        for (final Map.Entry<Herse, Long> chute : List.copyOf(CHUTES.entrySet()))
        {
            final ServerLevel level = niveau(server, chute.getKey());
            if (level == null || level.getGameTime() >= chute.getValue())
            {
                CHUTES.remove(chute.getKey());
                if (level != null && chargee(level, chute.getKey()))
                {
                    impact(level, chute.getKey());
                }
            }
        }
        if (ticks % 5 == 0)
        {
            data.villes().forEach((key, ville) -> {
                if (!Walls.building(key))
                {
                    ville.herses.forEach(herse -> regler(server, ville, herse));
                }
            });
        }
    }

    /** Which towns went to war or found peace since the last look; those whose wall is gone are forgotten. */
    private static void guerres(final MinecraftServer server, final HersesData data)
    {
        if (data.villes().keySet().retainAll(WallRegistry.get(server).all().keySet()))
        {
            data.setDirty();
            reindexer(data);
        }
        for (final HersesData.Ville ville : data.villes().values())
        {
            final HerseRegles.Bascule bascule = HerseRegles.bascule(ville.guerre, enGuerre(server, ville.colonie));
            if (bascule == HerseRegles.Bascule.RIEN)
            {
                continue;
            }
            ville.guerre = bascule == HerseRegles.Bascule.FERMER;
            ville.fermees.clear();
            if (ville.guerre)
            {
                ville.herses.forEach(herse -> ville.fermees.add(herse.pied()));
                prevenir(server, ville);
            }
            data.setDirty();
        }
    }

    private static boolean enGuerre(final MinecraftServer server, final int colonie)
    {
        return Wars.get(server).all().stream().anyMatch(war -> war.attacker() == colonie || war.defender() == colonie);
    }

    private static void prevenir(final MinecraftServer server, final HersesData.Ville ville)
    {
        if (ville.herses.isEmpty())
        {
            return;
        }
        final ServerLevel level = niveau(server, ville.herses.getFirst());
        final IColony colony = level == null ? null : IColonyManager.getInstance().getColonyByWorld(ville.colonie, level);
        // The last one declared is the one that has just shut the gates
        final IColony ennemi = colony == null ? null : Wars.get(server).all().stream().filter(war -> war.attacker() == ville.colonie || war.defender() == ville.colonie)
          .max(java.util.Comparator.comparingLong(Wars.War::declaredAt))
          .map(war -> IColonyManager.getInstance().getColonyByWorld(war.attacker() == ville.colonie ? war.defender() : war.attacker(), level)).orElse(null);
        if (ennemi == null)
        {
            return;
        }
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (player.connection != null && colony.getPermissions().isColonyMember(player))
            {
                PacketDistributor.sendToPlayer(player, new WallsNetwork.HerseGuerrePayload(ennemi.getName()));
            }
        }
    }

    /** Brings one portcullis to the state wanted of it now. */
    private static void regler(final MinecraftServer server, final HersesData.Ville ville, final Herse herse)
    {
        final ServerLevel level = niveau(server, herse);
        if (level == null || CHUTES.containsKey(herse) || !chargee(level, herse))
        {
            return;
        }
        final Boolean ouverte = ouverte(level, herse);
        if (ouverte == null)
        {
            return;
        }
        final boolean fermee = ville.fermees.contains(herse.pied());
        final boolean passant = fermee && !ville.guerre && passant(level, herse, ouverte);
        final boolean ennemi = passant && !level.getEntitiesOfClass(AbstractEntityMinecoloniesRaider.class, herse.boite().inflate(ENNEMI_PORTEE), Entity::isAlive).isEmpty();
        final boolean levee = HerseRegles.levee(fermee, ville.guerre, passant, ennemi);
        if (levee && !ouverte)
        {
            lever(level, herse);
        }
        else if (!levee && ouverte)
        {
            lacher(level, herse);
        }
    }

    /** Somebody of the town whose way goes through it; once up, it waits for whoever is still underneath. */
    private static boolean passant(final ServerLevel level, final Herse herse, final boolean ouverte)
    {
        for (final AbstractEntityCitizen citizen : level.getEntitiesOfClass(AbstractEntityCitizen.class, herse.boite().inflate(PASSANT_PORTEE), each -> traverse(each, herse)))
        {
            if (ouverte && Math.abs(herse.lelong(citizen) - herse.plan()) < 1.2 || vaPasser(citizen, herse))
            {
                return true;
            }
        }
        return false;
    }

    private static boolean vaPasser(final AbstractEntityCitizen citizen, final Herse herse)
    {
        final Path path = citizen.getNavigation().getPath();
        if (path == null || path.isDone())
        {
            return false;
        }
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++)
        {
            final Node node = path.getNode(i);
            if (herse.equals(de(citizen.level(), new BlockPos(node.x, node.y, node.z))))
            {
                return true;
            }
        }
        return false;
    }

    /** Up or down now, told by any block still standing under the top row (an explosion may take some); null when it is no longer there. */
    @Nullable
    public static Boolean ouverte(final Level level, final Herse herse)
    {
        final int haut = herse.pied().getY() + herse.hauteur() - 1;
        for (final BlockPos pos : herse.blocs())
        {
            final BlockState state = level.getBlockState(pos);
            if (pos.getY() < haut && state.getBlock() instanceof AbstractBlockGate)
            {
                return state.getValue(DoorBlock.OPEN);
            }
        }
        return null;
    }

    private static void poser(final ServerLevel level, final Herse herse, final boolean ouverte)
    {
        for (final BlockPos pos : herse.blocs())
        {
            final BlockState state = level.getBlockState(pos);
            // What an assault broke stays broken: only the wall's own site puts it back
            if (state.getBlock() instanceof AbstractBlockGate)
            {
                final boolean haut = pos.getY() == herse.pied().getY() + herse.hauteur() - 1;
                level.setBlock(pos, ouverte ? ouverte(state, haut) : state.setValue(DoorBlock.OPEN, false).setValue(DoorBlock.HINGE, DoorHingeSide.LEFT), POSE);
            }
        }
    }

    private static void lever(final ServerLevel level, final Herse herse)
    {
        poser(level, herse, true);
        montrer(level, herse, false);
        son(level, herse, herse.bois() ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.IRON_DOOR_OPEN, 1.0F, 0.6F);
    }

    private static void lacher(final ServerLevel level, final Herse herse)
    {
        CHUTES.put(herse, level.getGameTime() + HerseRegles.CHUTE);
        montrer(level, herse, true);
        son(level, herse, SoundEvents.CHAIN_BREAK, 1.2F, 0.7F);
    }

    private static void impact(final ServerLevel level, final Herse herse)
    {
        if (ouverte(level, herse) == null)
        {
            return;
        }
        degager(level, herse);
        poser(level, herse, false);
        final double cx = herse.pied().getX() + 0.5;
        final double cz = herse.pied().getZ() + 0.5;
        final double y = herse.pied().getY() + 0.1;
        final double sx = herse.selonX() ? 0.9 : 0.25;
        final double sz = herse.selonX() ? 0.25 : 0.9;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(herse.pied().below())), cx, y, cz, 40, sx, 0.1, sz, 0.12);
        level.sendParticles(ParticleTypes.CLOUD, cx, y + 0.1, cz, 18, sx, 0.05, sz, 0.05);
        son(level, herse, herse.bois() ? SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR : SoundEvents.ANVIL_LAND, herse.bois() ? 0.9F : 0.7F, herse.bois() ? 0.6F : 0.55F);
        for (final ServerPlayer player : level.players())
        {
            final double distance = Math.sqrt(player.distanceToSqr(cx, y, cz));
            if (player.connection != null && distance < SECOUSSE_PORTEE)
            {
                PacketDistributor.sendToPlayer(player, new ArenaShakePayload((float) (1.2 * (1 - distance / SECOUSSE_PORTEE)), 8));
            }
        }
    }

    /** Whoever stands in its way is set beside it, on the side he was on. */
    private static void degager(final ServerLevel level, final Herse herse)
    {
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(herse.colonie(), level);
        for (final Entity entity : level.getEntities((Entity) null, herse.boite(), each -> (each instanceof LivingEntity || each instanceof VehicleEntity)
                                                                                          && !each.isPassenger() && !each.isSpectator() && !traverse(each, herse)))
        {
            final double demi = entity.getBbWidth() / 2;
            if (!HerseRegles.dansLePlan(herse.lelong(entity), demi, herse.plan()))
            {
                continue;
            }
            final boolean membre = colony != null
                                     && (entity instanceof Player seul && colony.getPermissions().isColonyMember(seul)
                                           || entity.getFirstPassenger() instanceof Player cavalier && colony.getPermissions().isColonyMember(cavalier));
            final double la = HerseRegles.pousse(herse.lelong(entity), demi, herse.plan(), herse.interieur(), membre);
            deplacer(entity, new Vec3(herse.selonX() ? entity.getX() : la, entity.getY(), herse.selonX() ? la : entity.getZ()));
        }
    }

    private static void montrer(final ServerLevel level, final Herse herse, final boolean fermeture)
    {
        PacketDistributor.sendToPlayersNear(level, null, herse.pied().getX() + 0.5, herse.pied().getY(), herse.pied().getZ() + 0.5, VUE,
          new HersePayload(herse.pied(), herse.selonX(), herse.hauteur(), herse.bois(), fermeture));
    }

    private static void son(final ServerLevel level, final Herse herse, final net.minecraft.sounds.SoundEvent son, final float volume, final float ton)
    {
        level.playSound(null, herse.pied(), son, SoundSource.BLOCKS, volume, ton);
    }

    private static boolean chargee(final ServerLevel level, final Herse herse)
    {
        final int bout = WallLayout.PASSAGE_HALF;
        return level.isLoaded(herse.pied().offset(herse.selonX() ? -bout : 0, 0, herse.selonX() ? 0 : -bout))
                 && level.isLoaded(herse.pied().offset(herse.selonX() ? bout : 0, 0, herse.selonX() ? 0 : bout));
    }

    @Nullable
    private static ServerLevel niveau(final MinecraftServer server, final Herse herse)
    {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(herse.ville().substring(0, herse.ville().indexOf('|')))));
    }

    /** A town's portcullises (tests, captures). */
    public static List<Herse> toutes(final MinecraftServer server, final IColony colony)
    {
        final HersesData.Ville ville = HersesData.get(server).villes().get(RegionalTreasury.keyOf(colony));
        return ville == null ? List.of() : ville.herses;
    }
}
