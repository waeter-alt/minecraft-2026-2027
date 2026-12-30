package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.routes.BlocsPoses;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Water a player pours is his, a road leaves it alone: emptying a bucket fires no event. */
@Mixin(BucketItem.class)
public abstract class SeauPoseMixin
{
    @Inject(method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"))
    private void interregne$noter(@Nullable final Player player, final Level level, final BlockPos pos, @Nullable final BlockHitResult hit, @Nullable final ItemStack seau,
      final CallbackInfoReturnable<Boolean> cir)
    {
        if (cir.getReturnValueZ())
        {
            BlocsPoses.onSeau(player, level, pos);
        }
    }
}
