package fr.kodistan.interregne.mixin;

import com.minecolonies.api.blocks.decorative.AbstractBlockGate;
import com.minecolonies.api.entity.mobs.AbstractEntityMinecoloniesRaider;
import com.minecolonies.core.entity.pathfinding.MNode;
import com.minecolonies.core.entity.pathfinding.pathjobs.AbstractPathJob;
import fr.kodistan.interregne.walls.Herses;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * MineColonies' pathfinder walks through any door, shut or not. The people of the town do pass a shut portcullis; an assault
 * troop or a raider does not, and would stand against it for good, its way never recomputed. Runs on the pathfinder's threads.
 */
@Mixin(value = AbstractPathJob.class, remap = false)
public abstract class CheminHerseMixin
{
    @Shadow
    @Final
    private Level actualWorld;

    @Shadow
    protected Mob entity;

    @Inject(method = "isPassable(Lnet/minecraft/world/level/block/state/BlockState;IIILcom/minecolonies/core/entity/pathfinding/MNode;Z)Z", at = @At("HEAD"), cancellable = true)
    private void interregne$herseFermee(final BlockState block, final int x, final int y, final int z, final MNode parent, final boolean head,
      final CallbackInfoReturnable<Boolean> cir)
    {
        if (block.getBlock() instanceof AbstractBlockGate && !block.getValue(DoorBlock.OPEN) && entity instanceof AbstractEntityMinecoloniesRaider
              && Herses.de(actualWorld, new BlockPos(x, y, z)) != null)
        {
            cir.setReturnValue(false);
        }
    }
}
