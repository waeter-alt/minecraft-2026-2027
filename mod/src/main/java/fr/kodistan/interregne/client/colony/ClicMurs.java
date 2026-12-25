package fr.kodistan.interregne.client.colony;

import com.ldtteam.structurize.items.ItemBuildTool;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.ClientConfig;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Tuple;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A right click on any block of a finished building of the town opens its window, as its hut block does (conception 8.15:
 * twenty gestures were needed to find the way into a town hall with no visible door). Rules in {@link MursRegle}; the
 * window is MineColonies' {@code openGui}, so the hut's own screens and the tutorial's OUVRIR count as for the hut block.
 * <p>
 * {@link #vise()} tells the tutorial's gesture which building such a click would open now (« ⟨clic droit⟩ Ouvrir l'hôtel
 * de ville »).
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ClicMurs
{
    /**
     * How far the building the tutorial asks to open answers a right click, against its box: across the town (naif-2: 14
     * gestures to walk to the Dépôt, and a click « too far » opened the catalogue). Its window's buttons work from there
     * (Ramasser, Récolter, Encaisser, Recruter have no reach); the warehouse's register asks to be close, so it keeps 16.
     */
    private static final double LOIN = 48;
    private static final double LOIN_ENTREPOT = 24;
    /**
     * Any building of the town answers within this reach, a little past the player's own (naif-3, 104: the bank, a few
     * steps too far for a block click, opened the catalogue).
     */
    private static final double PROCHE = 6;
    /**
     * The wand in hand, a block of any finished building of the town aimed at this far opens THAT building; the catalogue
     * opens when no building is aimed at (naif-1b, 026 and 096: « Ouvre ton hôtel de ville », the wand aimed at its walls
     * from ten blocks, and the catalogue came up, twice). A block, not the air around it: {@link #loin} keeps its wider aim
     * for the one building the task sends into.
     */
    private static final double BAGUETTE = 24;
    /** The air this high over the roof still aims at the building: from afar, a click just over it is a click on it. */
    private static final double AU_DESSUS = 3;

    /** Per block class: whether it has a use of its own (a right click does something). */
    private static final Map<Class<?>, Boolean> USAGE = new ConcurrentHashMap<>();

    private ClicMurs()
    {
    }

    /** As far as the server lets a right click reach somebody (three past the player's own reach), with a margin. */
    private static final double PARLER = 5.5;

    /**
     * Whoever sells or carries a message, aimed at a step past the vanilla reach: at three blocks the wand opened the town hall
     * behind the messenger, twice in a row (verif7).
     */
    @Nullable
    private static net.minecraft.world.entity.Entity personne(final Level level, final Player player)
    {
        // With bread, a block or a bow in hand, the click past the vanilla reach stays theirs
        final var main = player.getMainHandItem();
        if (!main.isEmpty() && !(main.getItem() instanceof ItemBuildTool) && !(main.getItem() instanceof net.minecraft.world.item.TieredItem))
        {
            return null;
        }
        final Vec3 eye = player.getEyePosition();
        final Vec3 vue = player.getViewVector(1f).scale(PARLER);
        final HitResult mur = level.clip(new ClipContext(eye, eye.add(vue), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        final Vec3 fin = mur.getLocation();
        final var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(player, eye, fin, player.getBoundingBox().expandTowards(vue).inflate(1),
          each -> each instanceof fr.kodistan.interregne.cite.shop.ShopkeeperEntity && !each.isSpectator(), eye.distanceToSqr(fin));
        return hit == null ? null : hit.getEntity();
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void onParler(final net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (!event.isUseItem() || minecraft.level == null || minecraft.player == null || minecraft.gameMode == null
              || minecraft.hitResult != null && minecraft.hitResult.getType() == HitResult.Type.ENTITY)
        {
            return;
        }
        final net.minecraft.world.entity.Entity lui = personne(minecraft.level, minecraft.player);
        if (lui != null)
        {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND)
            {
                minecraft.gameMode.interact(minecraft.player, lui, event.getHand());
            }
        }
    }

    /**
     * The building a right click would open now (aimed at within reach, the rules met), or null.
     */
    @Nullable
    public static IBuildingView vise()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.screen != null || personne(minecraft.level, minecraft.player) != null)
        {
            return null;
        }
        if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK)
        {
            final IBuildingView near = ouvrable(minecraft.level, minecraft.player, hit, minecraft.player.getMainHandItem());
            if (near != null)
            {
                return near;
            }
        }
        final IBuildingView proche = proche(minecraft.level, minecraft.player);
        return proche != null ? proche : loin(minecraft.level, minecraft.player);
    }

    /**
     * The building whose block is aimed at past the vanilla reach, up to {@link #PROCHE} blocks ({@link #BAGUETTE} with the
     * wand), its rules met; or null.
     */
    @Nullable
    private static IBuildingView proche(final Level level, final Player player)
    {
        final Vec3 eye = player.getEyePosition();
        final double portee = player.getMainHandItem().getItem() instanceof ItemBuildTool ? BAGUETTE : PROCHE;
        final BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(player.getViewVector(1f).scale(portee)), ClipContext.Block.OUTLINE,
          ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK ? ouvrable(level, player, hit, player.getMainHandItem()) : null;
    }

    /**
     * What a right click with nothing aimed within the vanilla reach opens: a building close by, or the one the tutorial asks.
     */
    @Nullable
    private static IBuildingView sansBloc(final Level level, final Player player)
    {
        final IBuildingView proche = proche(level, player);
        return proche != null ? proche : loin(level, player);
    }

    /**
     * The building the tutorial asks to open, aimed at up to {@link #LOIN} blocks (the warehouse {@link #LOIN_ENTREPOT}): the line of sight crosses its box, even
     * through the air just above its roof or over its fence (tour 1, T2: four right clicks a little too high opened the
     * wand instead). Only that building, and a block with a use of its own within reach keeps it (a door, a chest).
     */
    @Nullable
    private static IBuildingView loin(final Level level, final Player player)
    {
        if (!ClientConfig.clickOnWalls() || player.isShiftKeyDown() || !ClientTutorial.actif())
        {
            return null;
        }
        // The binôme (and the grievance) sends to the town hall but is never forced: from afar the wand keeps opening the catalogue (naif-1 of
        // tuto-suite: no more building for 20 gestures, every right click opened the town hall)
        final Parcours.Tache suivie = ClientTutorial.tache();
        if (suivie != null && suivie.type() == Parcours.Tache.Type.ACTION && (Parcours.INVITATION.equals(suivie.cle()) || Parcours.SOIN.equals(suivie.cle())))
        {
            return null;
        }
        final IBuildingView building = cible(level);
        final AABB box = building == null ? null : boite(level, building);
        if (box == null || building.getBuildingLevel() < 1 || building.isDeconstructed())
        {
            return null;
        }
        final boolean entrepot = building.getBuildingType() != null && "warehouse".equals(building.getBuildingType().getRegistryName().getPath());
        final Vec3 eye = player.getEyePosition();
        final Vec3 end = eye.add(player.getViewVector(1f).scale(entrepot ? LOIN_ENTREPOT : LOIN));
        final AABB visee = box.expandTowards(0, AU_DESSUS, 0);
        final double entree = visee.contains(eye) ? 0 : visee.clip(eye, end).map(eye::distanceTo).orElse(-1.0);
        if (entree < 0)
        {
            return null;
        }
        final BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.BLOCK)
        {
            final BlockPos pos = hit.getBlockPos();
            final boolean dedans = box.inflate(1).contains(Vec3.atCenterOf(pos));
            // Something else stands between the player and the building
            if (!dedans && eye.distanceTo(hit.getLocation()) < entree)
            {
                return null;
            }
            final BlockState state = level.getBlockState(pos);
            if (eye.distanceTo(hit.getLocation()) <= player.blockInteractionRange() && !(state.getBlock() instanceof FenceBlock)
                && aUnUsage(state, level, pos))
            {
                return null;
            }
        }
        final IColonyView colony = building.getColony();
        return colony != null && colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS) && !fr.kodistan.interregne.politics.membres.Abandon.vue(colony.getID())
                 ? building : null;
    }

    /**
     * The building's box in the world (its schematic's corners), or null when its hut block is not loaded.
     */
    @Nullable
    private static AABB boite(final Level level, final IBuildingView building)
    {
        if (!(level.getBlockEntity(building.getPosition()) instanceof AbstractTileEntityColonyBuilding hut) || hut.getSchematicCorners() == null
            || hut.getSchematicCorners().getA() == null || hut.getSchematicCorners().getB() == null)
        {
            return null;
        }
        final Tuple<BlockPos, BlockPos> corners = hut.getInWorldCorners();
        final BlockPos a = corners.getA();
        final BlockPos b = corners.getB();
        return new AABB(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
          Math.max(a.getX(), b.getX()) + 1, Math.max(a.getY(), b.getY()) + 1, Math.max(a.getZ(), b.getZ()) + 1);
    }

    @SubscribeEvent
    public static void onRightClickItem(final PlayerInteractEvent.RightClickItem event)
    {
        if (!event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND)
        {
            return;
        }
        final IBuildingView building = sansBloc(event.getLevel(), event.getEntity());
        if (building != null)
        {
            building.openGui(false);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /**
     * Bare hand in the air: no item event fires, the building the tutorial asks opens all the same.
     */
    @SubscribeEvent
    public static void onRightClickEmpty(final PlayerInteractEvent.RightClickEmpty event)
    {
        if (!event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND)
        {
            return;
        }
        final IBuildingView building = sansBloc(event.getLevel(), event.getEntity());
        if (building != null)
        {
            building.openGui(false);
        }
    }

    /**
     * The name a gesture says for this building: « l'hôtel de ville », or its own name.
     */
    public static String nom(final IBuildingView building)
    {
        final String type = building.getBuildingType() == null ? "" : building.getBuildingType().getRegistryName().getPath();
        return "townhall".equals(type) ? "l'hôtel de ville" : building.getBuildingDisplayName();
    }

    @SubscribeEvent
    public static void onRightClick(final PlayerInteractEvent.RightClickBlock event)
    {
        if (!event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND)
        {
            return;
        }
        IBuildingView building = ouvrable(event.getLevel(), event.getEntity(), event.getHitVec(), event.getItemStack());
        if (building == null)
        {
            // Its fence, or a block of the yard: the building the tutorial asks still opens, as its gesture says
            building = loin(event.getLevel(), event.getEntity());
        }
        if (building != null)
        {
            building.openGui(false);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @Nullable
    private static IBuildingView ouvrable(final Level level, final Player player, final BlockHitResult hit, final ItemStack held)
    {
        final BlockPos pos = hit.getBlockPos();
        if (!ClientConfig.clickOnWalls())
        {
            return null;
        }
        final BlockState state = level.getBlockState(pos);
        // A block's own use only counts where the hand reaches it: from afar its door or its hut block is a wall like another
        final boolean usage = player.getEyePosition().distanceTo(hit.getLocation()) <= player.blockInteractionRange() && aUnUsage(state, level, pos);
        if (usage || player.isShiftKeyDown())
        {
            return null;
        }
        final IBuildingView cible = cible(level);
        final IBuildingView building = cible != null && dans(level, cible, pos) ? cible : batiment(level, pos);
        if (building == null)
        {
            return null;
        }
        final MursRegle.Main main = held.isEmpty() ? MursRegle.Main.VIDE : held.getItem() instanceof ItemBuildTool ? MursRegle.Main.BAGUETTE : MursRegle.Main.AUTRE;
        final boolean termine = building.getBuildingLevel() >= 1 && !building.isDeconstructed();
        // The ground: a top face at the player's feet or lower (the yard's floor belongs to the building's box)
        final boolean sol = hit.getDirection() == net.minecraft.core.Direction.UP && pos.getY() < player.getY();
        if (!MursRegle.ouvre(true, false, false, main, termine, cibleDuTuto(building), sol))
        {
            return null;
        }
        final IColonyView colony = building.getColony();
        return colony != null && colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS) && !fr.kodistan.interregne.politics.membres.Abandon.vue(colony.getID())
                 ? building : null;
    }

    /**
     * The building the followed task sends the player into: its window to open, the Mine or the Dépôt of an action, the
     * town hall to upgrade (ClientTutorial.cibleMonde, the world arrow's). The wand in hand, « Ramasse l'or de la mine »
     * opened the catalogue instead of the Mine (integ-1).
     */
    private static boolean cibleDuTuto(final IBuildingView building)
    {
        final BlockPos cible = ClientTutorial.cibleMonde();
        if (cible != null && cible.equals(building.getPosition()))
        {
            return true;
        }
        final Parcours.Tache tache = ClientTutorial.actif() ? ClientTutorial.tache() : null;
        return tache != null && tache.type() == Parcours.Tache.Type.OUVRIR && building.getBuildingType() != null
               && tache.cle().equals(building.getBuildingType().getRegistryName().getPath());
    }

    /**
     * The building the followed task sends the player into (see {@link #cibleDuTuto}), or null.
     */
    @Nullable
    private static IBuildingView cible(final Level level)
    {
        final BlockPos pos = ClientTutorial.cibleMonde();
        if (pos != null)
        {
            final IColonyView colony = IColonyManager.getInstance().getColonyView(level, pos);
            return colony == null ? null : colony.getBuilding(pos);
        }
        final Parcours.Tache tache = ClientTutorial.actif() ? ClientTutorial.tache() : null;
        return tache != null && tache.type() == Parcours.Tache.Type.OUVRIR ? ClientTutorial.building(tache.cle()) : null;
    }

    private static boolean dans(final Level level, final IBuildingView building, final BlockPos pos)
    {
        if (!(level.getBlockEntity(building.getPosition()) instanceof AbstractTileEntityColonyBuilding hut) || hut.getSchematicCorners() == null
            || hut.getSchematicCorners().getA() == null || hut.getSchematicCorners().getB() == null)
        {
            return false;
        }
        final Tuple<BlockPos, BlockPos> corners = hut.getInWorldCorners();
        final BlockPos a = corners.getA();
        final BlockPos b = corners.getB();
        return MursRegle.batiment(List.of(new int[] {a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()}), pos.getX(), pos.getY(), pos.getZ()) == 0;
    }

    /**
     * The town's building whose footprint holds this block, or null.
     */
    @Nullable
    static IBuildingView batiment(final Level level, final BlockPos pos)
    {
        final IColonyView colony = IColonyManager.getInstance().getColonyView(level, pos);
        if (colony == null)
        {
            return null;
        }
        final List<IBuildingView> buildings = new ArrayList<>();
        final List<int[]> boites = new ArrayList<>();
        for (final IBuildingView building : colony.getBuildings())
        {
            if (!(level.getBlockEntity(building.getPosition()) instanceof AbstractTileEntityColonyBuilding hut))
            {
                continue;
            }
            final Tuple<BlockPos, BlockPos> relative = hut.getSchematicCorners();
            if (relative == null || relative.getA() == null || relative.getB() == null)
            {
                continue;
            }
            // The tile entity keeps its corners relative to the hut block
            final Tuple<BlockPos, BlockPos> corners = hut.getInWorldCorners();
            final BlockPos a = corners.getA();
            final BlockPos b = corners.getB();
            buildings.add(building);
            boites.add(new int[] {a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()});
        }
        final int index = MursRegle.batiment(boites, pos.getX(), pos.getY(), pos.getZ());
        return index < 0 ? null : buildings.get(index);
    }

    /**
     * Whether a right click on this block already does something: it opens a menu, or its class answers a click itself
     * (doors, trapdoors, buttons, levers, beds, signs, the hut block…).
     */
    private static boolean aUnUsage(final BlockState state, final Level level, final BlockPos pos)
    {
        if (state.isAir())
        {
            return false;
        }
        if (state.getMenuProvider(level, pos) != null)
        {
            return true;
        }
        return USAGE.computeIfAbsent(state.getBlock().getClass(), ClicMurs::repondAuClic);
    }

    private static boolean repondAuClic(final Class<?> type)
    {
        for (Class<?> c = type; c != null && c != Block.class && c != BlockBehaviour.class; c = c.getSuperclass())
        {
            for (final Method method : c.getDeclaredMethods())
            {
                if (method.getName().equals("useWithoutItem") || method.getName().equals("useItemOn"))
                {
                    return true;
                }
            }
        }
        return false;
    }
}
