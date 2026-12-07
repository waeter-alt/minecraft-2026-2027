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
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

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
                level.setBlockAndUpdate(cell, crop.farmland());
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
