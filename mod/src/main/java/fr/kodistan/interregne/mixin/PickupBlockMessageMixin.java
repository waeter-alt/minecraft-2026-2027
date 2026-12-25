package fr.kodistan.interregne.mixin;

import com.minecolonies.core.network.messages.server.PickupBlockMessage;
import fr.kodistan.interregne.colony.Fondation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A town hall the wand put down cost no block: when its founding is given up it goes away, and none lands in the inventory
 * (each try would give one more, and a full inventory would leave the block standing).
 */
@Mixin(value = PickupBlockMessage.class, remap = false)
public abstract class PickupBlockMessageMixin
{
    @Shadow
    BlockPos pos;

    @Redirect(method = "onExecute", at = @At(value = "INVOKE",
      target = "Lcom/minecolonies/api/util/InventoryUtils;addItemStackToItemHandler(Lnet/neoforged/neoforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean interregne$sansBloc(final IItemHandler inventaire, final ItemStack bloc, final IPayloadContext context, final ServerPlayer player)
    {
        final BlockEntity pose = player.level().getBlockEntity(pos);
        return pose != null && pose.getPersistentData().getBoolean(Fondation.POSE_SANS_BLOC)
                 || com.minecolonies.api.util.InventoryUtils.addItemStackToItemHandler(inventaire, bloc);
    }
}
