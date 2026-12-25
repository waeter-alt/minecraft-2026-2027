package fr.kodistan.interregne.mixin;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.minecolonies.core.placementhandlers.main.SurvivalHandler;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.util.SoundUtils;
import com.minecolonies.core.blocks.huts.BlockHutTownHall;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.colony.BuildNow;
import fr.kodistan.interregne.colony.Fondation;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.colony.HutQuotas;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.colony.UniqueHuts;
import fr.kodistan.interregne.terrain.SolAuto;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Huts placed with the build tool need no hut block: the catalogue's buildings are paid in Couronnes. MineColonies'
 * inventory check passes as in creative and nothing is taken from the inventory. After the placement, start the
 * construction if the player chose "Construire maintenant".
 */
@Mixin(value = SurvivalHandler.class, remap = false)
public abstract class SurvivalHandlerMixin
{
    @Redirect(method = "handle", at = @At(value = "INVOKE",
      target = "Lcom/minecolonies/api/util/InventoryUtils;findFirstSlotInItemHandlerWith(Lnet/neoforged/neoforge/items/IItemHandler;Lnet/minecraft/world/level/block/Block;)I"))
    private int interregne$noHutBlockSlot(final IItemHandler handler, final Block block)
    {
        return -1;
    }

    @Redirect(method = "handle", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isCreative()Z"))
    private boolean interregne$noHutBlockNeeded(final Player player)
    {
        return true;
    }

    @Redirect(method = "handle", at = @At(value = "INVOKE",
      target = "Lcom/minecolonies/api/util/InventoryUtils;reduceStackInItemHandler(Lnet/neoforged/neoforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;I)V"))
    private void interregne$keepInventory(final IItemHandler handler, final ItemStack stack, final int quantity)
    {
        // No hut block is consumed
    }

    /**
     * A town hall where no town may be founded (too close to the imperial city or to another town, out of the kingdom:
     * colony.Fondation) is refused before anything is placed, creative or Intendant alike: the hut block never stands there,
     * so nothing has to be picked up again. The build mode already greyed it with the same sentence.
     */
    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private void interregne$foundingLimits(
      final Blueprint blueprint,
      final String packName,
      final String blueprintPath,
      final boolean clientPack,
      final Level world,
      final Player player,
      final BlockPos blockPos,
      final RotationMirror rotMir,
      final CallbackInfo ci)
    {
        if (blueprint == null || !(blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).getBlock() instanceof BlockHutTownHall))
        {
            return;
        }
        final FondationLimites.Refus refus = Fondation.refus(world, blockPos);
        if (refus != null)
        {
            player.sendSystemMessage(Component.literal(refus.phrase()).withStyle(ChatFormatting.RED));
            SoundUtils.playErrorSound(player, player.blockPosition());
            ci.cancel();
            return;
        }
        // A member of a town, or a player still waiting after leaving one, founds nothing (politics/membres)
        final String membre = fr.kodistan.interregne.politics.membres.Membres.refusFondation(player);
        if (membre != null)
        {
            player.sendSystemMessage(Component.literal(membre).withStyle(ChatFormatting.RED));
            SoundUtils.playErrorSound(player, player.blockPosition());
            ci.cancel();
        }
    }

    /**
     * A colony has one relais, one bank, one depot, and as many mines as its town hall allows: one more blueprint of them is
     * refused before anything is placed.
     */
    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private void interregne$oneOfEach(
      final Blueprint blueprint,
      final String packName,
      final String blueprintPath,
      final boolean clientPack,
      final Level world,
      final Player player,
      final BlockPos blockPos,
      final RotationMirror rotMir,
      final CallbackInfo ci)
    {
        if (blueprint == null)
        {
            return;
        }
        final Block hut = blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).getBlock();
        final IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(world, blockPos);
        final String unique = UniqueHuts.refusal(colony, hut);
        final String refusal = unique != null ? unique : HutQuotas.refusal(colony, hut);
        if (refusal != null)
        {
            player.sendSystemMessage(Component.literal(refusal).withStyle(ChatFormatting.RED));
            ci.cancel();
            return;
        }
        // A hut put over another building would have the builder tear the old one down
        if (hut instanceof AbstractBlockHut<?>)
        {
            final Component overlap = PlacementOverlap.refusal(colony, world, blueprint, packName, blueprintPath, blockPos, rotMir);
            if (overlap != null)
            {
                player.sendSystemMessage(overlap);
                SoundUtils.playErrorSound(player, player.blockPosition());
                ci.cancel();
            }
        }
    }

    /**
     * The town hall's level unlocks buildings, aménagements and decorations: a placement the catalogue shows greyed is refused here
     * too, or the build tool's own window would walk around the lock.
     */
    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private void interregne$townHallUnlocks(
      final Blueprint blueprint,
      final String packName,
      final String blueprintPath,
      final boolean clientPack,
      final Level world,
      final Player player,
      final BlockPos blockPos,
      final RotationMirror rotMir,
      final CallbackInfo ci)
    {
        final Block anchor = blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).getBlock();
        final String refusal = BuildingUnlocks.refusal(IColonyManager.getInstance().getColonyByPosFromWorld(world, blockPos), anchor, blueprintPath,
          BuildingUnlocks.hasScarecrow(blueprint));
        if (refusal != null)
        {
            player.sendSystemMessage(Component.literal(refusal).withStyle(ChatFormatting.RED));
            ci.cancel();
        }
    }

    /**
     * The automatic ground (terraformation v2, conception 2.2): no slope is refused any more; only a hut whose ground cannot
     * be made at all (mostly over deep water, lava, a deep rift, or set too high or too low against the ground) is refused
     * before its hut block is put down and before anything is paid. The build mode greys it with the same sentence. The study
     * read here is kept a few ticks and taken over by the construction site, so the ground is read once per placement.
     */
    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private void interregne$solAuto(
      final Blueprint blueprint,
      final String packName,
      final String blueprintPath,
      final boolean clientPack,
      final Level world,
      final Player player,
      final BlockPos blockPos,
      final RotationMirror rotMir,
      final CallbackInfo ci)
    {
        if (ci.isCancelled() || blueprint == null || !Config.TERRA_SOL_AUTO.get() || !(world instanceof ServerLevel level)
              || !(blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).getBlock() instanceof AbstractBlockHut<?>))
        {
            return;
        }
        final IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(world, blockPos);
        final Component refus = SolAuto.refus(level, colony, blueprint, packName, blueprintPath, blockPos, rotMir);
        if (refus != null)
        {
            player.sendSystemMessage(refus);
            SoundUtils.playErrorSound(player, player.blockPosition());
            ci.cancel();
        }
    }

    @Inject(method = "handle", at = @At("RETURN"))
    private void interregne$buildNow(
      final Blueprint blueprint,
      final String packName,
      final String blueprintPath,
      final boolean clientPack,
      final Level world,
      final Player player,
      final BlockPos blockPos,
      final RotationMirror rotMir,
      final CallbackInfo ci)
    {
        // The founding window's « another spot » picks the block up into the inventory, and the placement above takes none back
        if (blueprint != null && blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).getBlock() instanceof BlockHutTownHall hotel
              && world.getBlockState(blockPos).is(hotel))
        {
            player.getInventory().clearOrCountMatchingItems(stack -> stack.is(hotel.asItem()), 1, player.inventoryMenu.getCraftSlots());
        }
        BuildNow.afterPlacement(world, player, blockPos);
    }
}
