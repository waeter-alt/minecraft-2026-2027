package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.politics.Empire;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.LeadItem;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DragonEggBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.PumpkinBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.AnvilRepairEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The imperial city's lands belong to the Intendants (pretest-complet, A): the saved {@link CityZone} (walls, towers,
 * barbican, bridge) grown by {@code cite.marge} blocks, so the mound, the river and its banks are kept too. Inside, a player
 * who is neither an Intendant nor an operator in creative breaks, places, pours, tramples, tills or strips nothing, takes
 * nothing from the decor's frames, armour stands, vanilla containers and pots, and hurts no animal or NPC; explosions and
 * fire leave the blocks whole; no monster appears and none grieves; no piston from outside pushes in; and, unless
 * {@code cite.citePvp}, players do not fight each other (the city is the safe zone Duncan described, faubourgs included).
 * <p>
 * Everything the city is for keeps working: only vanilla blocks whose use changes the decor are refused (chests, barrels,
 * pots, lecterns, signs, cakes, note blocks…); doors, trapdoors, gates, buttons, levers, bells, beds, crafting and every block
 * of a mod (our counters, boards, portals, seats, throne, Table de Liaison, the casino's tables, MineColonies) are left alone,
 * as are the shopkeepers' and the horses' own interactions (a bought horse is its owner's).
 * <p>
 * Server side only: the client is corrected by the block updates, as with MineColonies' own protection. Fire is a mixin
 * (CiteFireBlockMixin), the towns' claims another (ChunkClaimCiteMixin). GameTests: {@code CiteGardeTests}.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class CiteGarde
{
    public static final String DECOR = "La cité impériale est protégée : pas touche au décor.";
    public static final String COMBAT = "Pas de combat entre joueurs dans la cité impériale.";
    /** Ticks before the same message shows again to the same player: a held click would flood the action bar. */
    private static final int REPEAT_TICKS = 40;
    /** Half the diagonal of a chunk, plus a little: a chunk whose centre is this close to the lands touches them. */
    private static final double CHUNK_REACH = 11.4;
    /** Spawns that are someone's will (an operator's command, an egg he was allowed to use), not the world's. */
    private static final Set<MobSpawnType> VOULUS = Set.of(MobSpawnType.COMMAND, MobSpawnType.SPAWN_EGG, MobSpawnType.BUCKET);

    /** Who boarded a boat or minecart last, outside the lands (saved with the entity). */
    private static final String PROPRIO = "interregne_proprio";
    private static final Map<UUID, String> LAST_TEXT = new HashMap<>();
    private static final Map<UUID, Long> LAST_TICK = new HashMap<>();

    private CiteGarde()
    {
    }

    // --- The rules, pure ---

    /**
     * Whether (x, z) lies in the city's lands: within {@code marge} blocks of its zone, in the zone's dimension.
     */
    public static boolean dansLesTerres(@Nullable final CityZone zone, final String dimension, final double x, final double z, final int marge)
    {
        return zone != null && zone.dimension().equals(dimension) && zone.distance(x, z) <= marge;
    }

    /**
     * Whether a chunk touches the city's lands: no town may claim it.
     */
    public static boolean chunkDansLesTerres(@Nullable final CityZone zone, final String dimension, final int chunkX, final int chunkZ, final int marge)
    {
        return zone != null && zone.dimension().equals(dimension) && zone.distance((chunkX << 4) + 8, (chunkZ << 4) + 8) <= marge + CHUNK_REACH;
    }

    // --- Where, and who ---

    public static boolean enabled()
    {
        try
        {
            return Config.CITE_GARDE.get();
        }
        catch (final IllegalStateException e)
        {
            return true;
        }
    }

    public static int marge()
    {
        try
        {
            return Config.CITE_MARGE.get();
        }
        catch (final IllegalStateException e)
        {
            return 120;
        }
    }

    private static boolean pvpAllowed()
    {
        try
        {
            return Config.CITE_PVP.get();
        }
        catch (final IllegalStateException e)
        {
            return false;
        }
    }

    /**
     * Whether this spot of a server level lies in the city's lands, the guard being on.
     */
    public static boolean protege(@Nullable final LevelAccessor accessor, final BlockPos pos)
    {
        if (!(accessor instanceof final Level level) || level.isClientSide() || level.getServer() == null || !enabled())
        {
            return false;
        }
        final CityZone zone = Empire.get(level.getServer()).cityZone();
        return zone != null && dansLesTerres(zone, level.dimension().location().toString(), pos.getX() + 0.5, pos.getZ() + 0.5, marge());
    }

    public static boolean protege(final Entity entity)
    {
        return protege(entity.level(), entity.blockPosition());
    }

    /**
     * Whether a chunk of this level touches the city's lands (the towns' claims).
     */
    public static boolean chunkProtege(final Level level, final int chunkX, final int chunkZ)
    {
        if (level.isClientSide() || level.getServer() == null || !enabled())
        {
            return false;
        }
        return chunkDansLesTerres(Empire.get(level.getServer()).cityZone(), level.dimension().location().toString(), chunkX, chunkZ, marge());
    }

    /**
     * An Intendant, in any game mode, or an operator in creative: the people who keep and change the city.
     */
    public static boolean libre(@Nullable final Player player)
    {
        if (player == null)
        {
            return false;
        }
        final MinecraftServer server = player.getServer();
        if (server != null && Empire.get(server).isIntendant(player.getUUID()))
        {
            return true;
        }
        return player.isCreative() && player.hasPermissions(2);
    }

    /** A spot the player may not change: in the lands, and he is not free there. */
    private static boolean refuse(@Nullable final Player player, final LevelAccessor level, final BlockPos pos)
    {
        return protege(level, pos) && !libre(player);
    }

    /**
     * A vanilla block whose use changes the decor: a container, a pot, a lectern's book, a sign's text, a cake, a note… The
     * blocks of the mods (ours, the casino's, MineColonies') are the city's gameplay and never refused.
     */
    public static boolean decorFige(final BlockState state, @Nullable final BlockEntity blockEntity)
    {
        if (!"minecraft".equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace()))
        {
            return false;
        }
        if (blockEntity instanceof Container)
        {
            return true;
        }
        final Block b = state.getBlock();
        return b instanceof FlowerPotBlock || b instanceof DecoratedPotBlock || b instanceof LecternBlock || b instanceof JukeboxBlock
               || b instanceof ChiseledBookShelfBlock || b instanceof CampfireBlock || b instanceof ComposterBlock || b instanceof AbstractCauldronBlock
               || b instanceof CakeBlock || b instanceof AbstractCandleBlock || b instanceof NoteBlock || b instanceof DiodeBlock
               || b instanceof DaylightDetectorBlock || b instanceof SignBlock || b instanceof BeehiveBlock || b instanceof SweetBerryBushBlock
               || b instanceof CaveVines || b instanceof RespawnAnchorBlock || b instanceof PumpkinBlock || b instanceof TntBlock
               || b instanceof RedStoneWireBlock || b instanceof DragonEggBlock;
    }

    /** Items that put an entity or a fluid in the world, or tie an animal: never used in the lands. */
    public static boolean objetInterdit(final Item item)
    {
        return item instanceof BucketItem || item instanceof SolidBucketItem || item instanceof HangingEntityItem || item instanceof ArmorStandItem
               || item instanceof SpawnEggItem || item instanceof MinecartItem || item instanceof BoatItem || item instanceof EndCrystalItem
               || item instanceof LeadItem;
    }

    /** What lives in the city and is nobody's prey: anything but a player and a monster. */
    private static boolean decorVivant(final Entity entity)
    {
        return !(entity instanceof Player) && !(entity instanceof Enemy);
    }

    private static boolean hostile(final EntityType<?> type, final boolean enemy)
    {
        return enemy || type.getCategory() == MobCategory.MONSTER;
    }

    static void dire(@Nullable final Player player, final String text)
    {
        if (!(player instanceof final ServerPlayer sp))
        {
            return;
        }
        final long now = sp.serverLevel().getGameTime();
        final Long last = LAST_TICK.get(sp.getUUID());
        if (text.equals(LAST_TEXT.get(sp.getUUID())) && last != null && now - last < REPEAT_TICKS)
        {
            return;
        }
        LAST_TEXT.put(sp.getUUID(), text);
        LAST_TICK.put(sp.getUUID(), now);
        sp.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.GOLD), true);
    }

    // --- Blocks ---

    @SubscribeEvent
    public static void onBreak(final BlockEvent.BreakEvent event)
    {
        if (refuse(event.getPlayer(), event.getLevel(), event.getPos()))
        {
            event.setCanceled(true);
            dire(event.getPlayer(), DECOR);
        }
    }

    @SubscribeEvent
    public static void onPlace(final BlockEvent.EntityPlaceEvent event)
    {
        final Player player = event.getEntity() instanceof final Player p ? p : null;
        // No entity: a dispenser, a growing plant… the world's own doing; anything else alive (an enderman) is refused
        if (event.getEntity() != null && refuse(player, event.getLevel(), event.getPos()))
        {
            event.setCanceled(true);
            dire(player, DECOR);
        }
    }

    @SubscribeEvent
    public static void onTrample(final BlockEvent.FarmlandTrampleEvent event)
    {
        if (protege(event.getLevel(), event.getPos()))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onToolUse(final BlockEvent.BlockToolModificationEvent event)
    {
        if (refuse(event.getPlayer(), event.getLevel(), event.getPos()))
        {
            event.setCanceled(true);
            if (!event.isSimulated())
            {
                dire(event.getPlayer(), DECOR);
            }
        }
    }

    @SubscribeEvent
    public static void onFluidPlace(final BlockEvent.FluidPlaceBlockEvent event)
    {
        if (protege(event.getLevel(), event.getPos()))
        {
            event.setNewState(event.getOriginalState());
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(final PlayerInteractEvent.RightClickBlock event)
    {
        final Player player = event.getEntity();
        if (!refuse(player, event.getLevel(), event.getPos()))
        {
            return;
        }
        final BlockState state = event.getLevel().getBlockState(event.getPos());
        if (state.getBlock() instanceof LecternBlock && state.getValue(LecternBlock.HAS_BOOK))
        {
            // A book on a lectern is there to be read; taking it is refused in its menu (LecternMenuMixin)
            event.setUseItem(TriState.FALSE);
            return;
        }
        if (decorFige(state, event.getLevel().getBlockEntity(event.getPos())))
        {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            dire(player, DECOR);
        }
        else if (objetInterdit(event.getItemStack().getItem()))
        {
            // The door still opens with a bucket in hand: only the bucket is refused
            event.setUseItem(TriState.FALSE);
            dire(player, DECOR);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(final PlayerInteractEvent.RightClickItem event)
    {
        final Player player = event.getEntity();
        if (objetInterdit(event.getItemStack().getItem()) && refuse(player, event.getLevel(), player.blockPosition()))
        {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            dire(player, DECOR);
        }
    }

    @SubscribeEvent
    public static void onPiston(final PistonEvent.Pre event)
    {
        if (!(event.getLevel() instanceof final Level level) || protege(level, event.getPos()))
        {
            // A piston in the lands was set there by an Intendant, or is the decor's own
            return;
        }
        final List<BlockPos> touched = new ArrayList<>();
        touched.add(event.getFaceOffsetPos());
        final PistonStructureResolver resolver = event.getStructureHelper();
        if (resolver != null && resolver.resolve())
        {
            for (final BlockPos pos : resolver.getToPush())
            {
                touched.add(pos);
                touched.add(pos.relative(resolver.getPushDirection()));
            }
            touched.addAll(resolver.getToDestroy());
        }
        for (final BlockPos pos : touched)
        {
            if (protege(level, pos))
            {
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onExplosion(final ExplosionEvent.Detonate event)
    {
        final Level level = event.getLevel();
        if (level.isClientSide())
        {
            return;
        }
        event.getAffectedBlocks().removeIf(pos -> protege(level, pos));
        // Frames, paintings, armour stands, animals and NPCs; players and monsters still take the blast
        event.getAffectedEntities().removeIf(entity -> decorVivant(entity) && protege(entity));
    }

    // --- Entities ---

    /** Whether this player may not take the book of the lectern he reads: he stands in the lands and is not free there. */
    public static boolean livreRefuse(final Player player)
    {
        if (protege(player) && !libre(player))
        {
            dire(player, DECOR);
            return true;
        }
        return false;
    }

    /** The decor's anvils are used by everyone all evening: they never wear out under a visitor. */
    @SubscribeEvent
    public static void onAnvilRepair(final AnvilRepairEvent event)
    {
        if (protege(event.getEntity()) && !libre(event.getEntity()))
        {
            event.setBreakChance(0f);
        }
    }

    /**
     * A boat or minecart a player boards outside the lands is his: placing one is refused in the lands, so this is how
     * his own comes in (by river or rail), and he may still break it there.
     */
    @SubscribeEvent
    public static void onMount(final EntityMountEvent event)
    {
        if (event.isMounting() && event.getEntityMounting() instanceof final Player player && event.getEntityBeingMounted() instanceof final VehicleEntity vehicle
              && !event.getLevel().isClientSide() && !protege(vehicle))
        {
            vehicle.getPersistentData().putUUID(PROPRIO, player.getUUID());
        }
    }

    private static boolean sonVehicule(final Player player, final Entity target)
    {
        return target instanceof VehicleEntity && target.getPersistentData().hasUUID(PROPRIO) && player.getUUID().equals(target.getPersistentData().getUUID(PROPRIO));
    }

    @SubscribeEvent
    public static void onAttack(final AttackEntityEvent event)
    {
        if (decorVivant(event.getTarget()) && protege(event.getTarget()) && !libre(event.getEntity()) && !sonVehicule(event.getEntity(), event.getTarget()))
        {
            event.setCanceled(true);
            dire(event.getEntity(), DECOR);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(final PlayerInteractEvent.EntityInteract event)
    {
        if (interactionRefusee(event.getEntity(), event.getTarget()))
        {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            dire(event.getEntity(), DECOR);
        }
    }

    @SubscribeEvent
    public static void onEntityInteractAt(final PlayerInteractEvent.EntityInteractSpecific event)
    {
        if (interactionRefusee(event.getEntity(), event.getTarget()))
        {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            dire(event.getEntity(), DECOR);
        }
    }

    /**
     * A frame or an armour stand of the decor, or an animal that is not the player's own (a bought horse is): nothing to take,
     * tie, shear or tame. The shopkeepers and the rest keep their own interactions.
     */
    private static boolean interactionRefusee(final Player player, final Entity target)
    {
        if (!(target instanceof ItemFrame || target instanceof ArmorStand || target instanceof Animal) || !protege(target) || libre(player))
        {
            return false;
        }
        return !(target instanceof final OwnableEntity owned && player.getUUID().equals(owned.getOwnerUUID()));
    }

    @SubscribeEvent
    public static void onProjectile(final ProjectileImpactEvent event)
    {
        final HitResult hit = event.getRayTraceResult();
        final Player shooter = event.getProjectile().getOwner() instanceof final Player p ? p : null;
        if (hit instanceof final EntityHitResult entityHit)
        {
            if (decorVivant(entityHit.getEntity()) && protege(entityHit.getEntity()) && !libre(shooter))
            {
                event.setCanceled(true);
            }
        }
        else if (hit instanceof final BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK)
        {
            final Level level = event.getProjectile().level();
            final BlockState state = level.getBlockState(blockHit.getBlockPos());
            // An arrow breaks a pot, lights a candle, a campfire or TNT
            final Block b = state.getBlock();
            if ((b instanceof DecoratedPotBlock || b instanceof AbstractCandleBlock || b instanceof CampfireBlock || b instanceof TntBlock)
                && refuse(shooter, level, blockHit.getBlockPos()))
            {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDamage(final LivingIncomingDamageEvent event)
    {
        final LivingEntity victim = event.getEntity();
        if (!(event.getSource().getEntity() instanceof final Player attacker) || attacker == victim || victim.level().isClientSide())
        {
            return;
        }
        if (victim instanceof Player)
        {
            if (!pvpAllowed() && (protege(victim) || protege(attacker)))
            {
                event.setCanceled(true);
                dire(attacker, COMBAT);
            }
            return;
        }
        if (decorVivant(victim) && protege(victim) && !libre(attacker))
        {
            event.setCanceled(true);
            dire(attacker, DECOR);
        }
    }

    // --- Monsters ---

    @SubscribeEvent
    public static void onFinalizeSpawn(final FinalizeSpawnEvent event)
    {
        if (!VOULUS.contains(event.getSpawnType()) && hostile(event.getEntity().getType(), event.getEntity() instanceof Enemy)
            && protege(event.getLevel().getLevel(), BlockPos.containing(event.getX(), event.getY(), event.getZ())))
        {
            event.setSpawnCancelled(true);
        }
    }

    @SubscribeEvent
    public static void onSpawnPlacement(final MobSpawnEvent.SpawnPlacementCheck event)
    {
        if (!VOULUS.contains(event.getSpawnType()) && hostile(event.getEntityType(), false) && protege(event.getLevel().getLevel(), event.getPos()))
        {
            event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
        }
    }

    @SubscribeEvent
    public static void onMobGriefing(final EntityMobGriefingEvent event)
    {
        if (event.getEntity() != null && !(event.getEntity() instanceof Player) && protege(event.getEntity()))
        {
            event.setCanGrief(false);
        }
    }

    // --- Fire (CiteFireBlockMixin) ---

    /**
     * What a fire in the lands does at its tick: null to burn as usual (outside), true to stay lit without spreading (on its
     * eternal block: a brazier of netherrack), false to go out.
     */
    @Nullable
    public static Boolean feuDansLesTerres(final Level level, final BlockPos pos)
    {
        if (!protege(level, pos))
        {
            return null;
        }
        return level.getBlockState(pos.below()).is(level.dimensionType().infiniburn());
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        LAST_TEXT.remove(event.getEntity().getUUID());
        LAST_TICK.remove(event.getEntity().getUUID());
    }
}
