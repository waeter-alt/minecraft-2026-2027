package fr.kodistan.interregne.production;

import com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.core.blocks.MinecoloniesCropBlock;
import com.minecolonies.core.blocks.MinecoloniesFarmland;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/**
 * The field a farm's own plan carries: its farmland cells are tagged {@value #TAG} in the plan, so Structurize turns
 * them with the hut. After each construction, upgrade or repair the field is planted ripe with the farm's crop, then
 * kept from trampling and (outside creative) breaking. It is scenery only: production stays in {@link Farms}.
 * Scarecrow fields are gone: a scarecrow left in an old world can neither be placed nor opened.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class FarmFields
{
    public static final String TAG = "interregne_champ";

    /**
     * How often the field is wetted again. Farmland far from water dries by one step per random tick (about one a
     * minute) and MineColonies' farmland under one of its own crops turns to dirt once dry, dropping the crop: seven
     * random ticks in thirty seconds never happen in practice.
     */
    private static final int MOISTEN_TICKS = 600;

    private FarmFields()
    {
    }

    /**
     * The farmland cells of a farm's field, in world coordinates; empty for a hut without the tag (an old world's farm).
     */
    public static Set<BlockPos> cells(final ServerLevel level, final BlockPos hut)
    {
        if (level.getBlockEntity(hut) instanceof IBlueprintDataProviderBE provider)
        {
            final Set<BlockPos> cells = provider.getWorldTagNamePosMap().get(TAG);
            if (cells != null)
            {
                return new HashSet<>(cells);
            }
        }
        return new HashSet<>();
    }

    /**
     * Plant the whole field ripe with this crop, on the soil it needs, and protect it from now on. A cell a player has
     * covered with anything but a plant is left alone.
     */
    public static void plant(final ServerLevel level, final BlockPos hut, final Farms.Crop crop)
    {
        final Set<BlockPos> cells = cells(level, hut);
        final BlockState ripe = crop.ripe();
        if (ripe != null)
        {
            for (final BlockPos cell : cells)
            {
                final BlockPos above = cell.above();
                final BlockState top = level.getBlockState(above);
                if (!top.isAir() && !isCrop(top))
                {
                    continue;
                }
                // Without neighbour updates: the old plant would otherwise pop off as the soil changes under it
                level.setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlockAndUpdate(cell, dry(crop.farmland()));
                level.setBlockAndUpdate(above, ripe);
            }
        }
        FarmFieldsData.get(level).replace(hut, cells);
    }

    /**
     * Forget a farm's field, so what is left of it can be broken.
     */
    public static void forget(final ServerLevel level, final BlockPos hut)
    {
        FarmFieldsData.get(level).remove(hut);
    }

    /**
     * True for the farmland of a field cell and for the plant on it; anything else a player put there stays breakable.
     */
    public static boolean protects(final LevelAccessor accessor, final BlockPos pos)
    {
        if (!(accessor instanceof ServerLevel level))
        {
            return false;
        }
        final BlockState state = level.getBlockState(pos);
        final BlockPos cell;
        if (isFarmland(state))
        {
            cell = pos;
        }
        else if (isCrop(state))
        {
            cell = pos.below();
        }
        else
        {
            return false;
        }
        final FarmFieldsData data = FarmFieldsData.get(level);
        final BlockPos hut = data.hutOf(cell);
        if (hut == null)
        {
            return false;
        }
        if (level.isLoaded(hut) && !level.getBlockState(hut).is(ModBlocks.blockHutFarmer))
        {
            data.remove(hut);
            return false;
        }
        return true;
    }

    /**
     * This soil without water in it. MineColonies' flooded farmland (rice) is waterlogged by default, so it is a water source:
     * on the edge of a field next to a hole or a slope it would pour out, and a player digging beside a rice field would flood
     * it. The field keeps its moisture from {@link #onLevelTick}, not from the water.
     */
    static BlockState dry(final BlockState state)
    {
        return state.hasProperty(MinecoloniesFarmland.WATERLOGGED) && state.getValue(MinecoloniesFarmland.WATERLOGGED)
                 ? state.setValue(MinecoloniesFarmland.WATERLOGGED, false) : state;
    }

    /**
     * Keep every loaded field cell at full moisture: the plans carry no water, and a dry MineColonies farmland would
     * otherwise turn to dirt under its crop (it only stays farmland under its own special plants), with no break event
     * to cancel.
     */
    @SubscribeEvent
    public static void onLevelTick(final LevelTickEvent.Post event)
    {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % MOISTEN_TICKS != 0)
        {
            return;
        }
        for (final BlockPos cell : new ArrayList<>(FarmFieldsData.get(level).allCells()))
        {
            if (!level.isLoaded(cell))
            {
                continue;
            }
            final BlockState state = level.getBlockState(cell);
            final BlockState wet = moistened(state);
            if (wet != state)
            {
                // Neighbours are told only when water leaves the cell, so the water it already let out drains away
                level.setBlock(cell, wet, state.getFluidState().isEmpty() ? Block.UPDATE_CLIENTS : Block.UPDATE_ALL);
            }
        }
    }

    /**
     * This farmland at full moisture and without water in it (a rice cell planted before {@link #dry}), or the same state
     * when there is nothing to change or it is not farmland.
     */
    static BlockState moistened(final BlockState state)
    {
        if (state.getBlock() instanceof MinecoloniesFarmland && state.hasProperty(MinecoloniesFarmland.MOISTURE))
        {
            final BlockState dry = dry(state);
            return dry.getValue(MinecoloniesFarmland.MOISTURE) < FarmBlock.MAX_MOISTURE
                     ? dry.setValue(MinecoloniesFarmland.MOISTURE, FarmBlock.MAX_MOISTURE) : dry;
        }
        if (state.is(Blocks.FARMLAND) && state.getValue(FarmBlock.MOISTURE) < FarmBlock.MAX_MOISTURE)
        {
            return state.setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE);
        }
        return state;
    }

    @SubscribeEvent
    public static void onTrample(final BlockEvent.FarmlandTrampleEvent event)
    {
        if (protects(event.getLevel(), event.getPos()))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onBreak(final BlockEvent.BreakEvent event)
    {
        if (!event.getPlayer().isCreative() && protects(event.getLevel(), event.getPos()))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlace(final BlockEvent.EntityPlaceEvent event)
    {
        if (event.getPlacedBlock().is(ModBlocks.blockScarecrow) && event.getEntity() instanceof Player player)
        {
            event.setCanceled(true);
            if (player instanceof ServerPlayer serverPlayer)
            {
                tell(serverPlayer);
            }
        }
    }

    @SubscribeEvent
    public static void onUse(final PlayerInteractEvent.RightClickBlock event)
    {
        if (event.getLevel().getBlockState(event.getPos()).is(ModBlocks.blockScarecrow))
        {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player)
            {
                tell(player);
            }
        }
    }

    private static void tell(final ServerPlayer player)
    {
        player.sendSystemMessage(Component.literal(BuildingUnlocks.FARM_FIELD_REFUSAL).withStyle(ChatFormatting.RED));
    }

    private static boolean isCrop(final BlockState state)
    {
        return state.getBlock() instanceof CropBlock || state.getBlock() instanceof MinecoloniesCropBlock;
    }

    private static boolean isFarmland(final BlockState state)
    {
        return state.is(Blocks.FARMLAND) || state.getBlock() instanceof MinecoloniesFarmland;
    }
}
