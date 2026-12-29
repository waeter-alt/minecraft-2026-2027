package fr.kodistan.interregne.mixin;

import com.minecolonies.api.blocks.decorative.AbstractBlockGate;
import fr.kodistan.interregne.walls.Herses;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A gate of a town's wall answers to {@link Herses} only; every other gate stays MineColonies'. Without this, anybody
 * allowed to click opens it, and any block changed beside an open one shuts it ({@code neighborChanged} compares it with a
 * redstone signal it never has).
 */
@Mixin(value = AbstractBlockGate.class, remap = false)
public abstract class HerseMixin extends DoorBlock
{
    private HerseMixin(final BlockSetType type, final Properties properties)
    {
        super(type, properties);
    }

    /** An explosion drops what it breaks without the event the other ways go through. */
    @Override
    public boolean canDropFromExplosion(final BlockState state, final BlockGetter level, final BlockPos pos, final Explosion explosion)
    {
        return !(level instanceof ServerLevel serveur && Herses.de(serveur, pos) != null) && super.canDropFromExplosion(state, level, pos, explosion);
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void interregne$clic(final ItemStack stack, final BlockState state, final Level level, final BlockPos pos, final Player player,
      final InteractionHand hand, final BlockHitResult hit, final CallbackInfoReturnable<ItemInteractionResult> cir)
    {
        if (Herses.estHerse(level, pos))
        {
            // The client changes nothing by itself: the server may refuse
            if (level instanceof ServerLevel serveur)
            {
                Herses.clic(serveur, pos, player);
            }
            cir.setReturnValue(ItemInteractionResult.SUCCESS);
        }
    }

    @Inject(method = "setOpen", at = @At("HEAD"), cancellable = true)
    private void interregne$pasLesHabitants(@Nullable final Entity entity, final Level level, final BlockState state, final BlockPos pos, final boolean open,
      final CallbackInfo ci)
    {
        if (Herses.estHerse(level, pos))
        {
            ci.cancel();
        }
    }

    @Inject(method = "neighborChanged", at = @At("HEAD"), cancellable = true)
    private void interregne$pasLesVoisins(final BlockState state, final Level level, final BlockPos pos, final Block block, final BlockPos from, final boolean moving,
      final CallbackInfo ci)
    {
        if (Herses.estHerse(level, pos))
        {
            ci.cancel();
        }
    }

    @Inject(method = "playerWillDestroy", at = @At("HEAD"), cancellable = true)
    private void interregne$casse(final Level level, final BlockPos pos, final BlockState state, final Player player, final CallbackInfoReturnable<BlockState> cir)
    {
        if (Herses.estHerse(level, pos))
        {
            level.levelEvent(player, 2001, pos, Block.getId(state));
            if (level instanceof ServerLevel serveur)
            {
                Herses.abattre(serveur, pos);
            }
            cir.setReturnValue(state);
        }
    }

    @Inject(method = "getCollisionShape", at = @At("HEAD"), cancellable = true)
    private void interregne$passants(final BlockState state, final BlockGetter getter, final BlockPos pos, final CollisionContext context,
      final CallbackInfoReturnable<VoxelShape> cir)
    {
        if (!state.getValue(DoorBlock.OPEN) && context instanceof EntityCollisionContext par && par.getEntity() != null && !par.getEntity().level().isClientSide)
        {
            final Herses.Herse herse = Herses.de(par.getEntity().level(), pos);
            if (herse != null && Herses.traverse(par.getEntity(), herse))
            {
                cir.setReturnValue(Shapes.empty());
            }
        }
    }
}
