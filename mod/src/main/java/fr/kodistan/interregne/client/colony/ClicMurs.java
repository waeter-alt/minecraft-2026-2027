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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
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
    /** Per block class: whether it has a use of its own (a right click does something). */
    private static final Map<Class<?>, Boolean> USAGE = new ConcurrentHashMap<>();

    private ClicMurs()
    {
    }

    /**
     * The building a right click would open now (aimed at within reach, the rules met), or null.
     */
    @Nullable
    public static IBuildingView vise()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.screen != null || !(minecraft.hitResult instanceof BlockHitResult hit)
              || hit.getType() != HitResult.Type.BLOCK)
        {
            return null;
        }
        return ouvrable(minecraft.level, minecraft.player, hit.getBlockPos(), minecraft.player.getMainHandItem());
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
        final IBuildingView building = ouvrable(event.getLevel(), event.getEntity(), event.getPos(), event.getItemStack());
        if (building != null)
        {
            building.openGui(false);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @Nullable
    private static IBuildingView ouvrable(final Level level, final Player player, final BlockPos pos, final ItemStack held)
    {
        if (!ClientConfig.clickOnWalls())
        {
            return null;
        }
        final BlockState state = level.getBlockState(pos);
        final boolean usage = aUnUsage(state, level, pos);
        if (usage || player.isShiftKeyDown())
        {
            return null;
        }
        final IBuildingView building = batiment(level, pos);
        if (building == null)
        {
            return null;
        }
        final MursRegle.Main main = held.isEmpty() ? MursRegle.Main.VIDE : held.getItem() instanceof ItemBuildTool ? MursRegle.Main.BAGUETTE : MursRegle.Main.AUTRE;
        final boolean termine = building.getBuildingLevel() >= 1 && !building.isDeconstructed();
        if (!MursRegle.ouvre(true, false, false, main, termine, cibleDuTuto(building)))
        {
            return null;
        }
        final IColonyView colony = building.getColony();
        return colony != null && colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS) ? building : null;
    }

    private static boolean cibleDuTuto(final IBuildingView building)
    {
        final Parcours.Tache tache = ClientTutorial.actif() ? ClientTutorial.tache() : null;
        return tache != null && tache.type() == Parcours.Tache.Type.OUVRIR && building.getBuildingType() != null
               && tache.cle().equals(building.getBuildingType().getRegistryName().getPath());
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
