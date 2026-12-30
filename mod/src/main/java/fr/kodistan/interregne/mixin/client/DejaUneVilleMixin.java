package fr.kodistan.interregne.mixin.client;

import com.minecolonies.core.network.messages.client.OpenDeleteAbandonColonyMessage;
import fr.kodistan.interregne.client.colony.NomVilleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A second town hall, for a player who has a town: one sentence, and the block back. MineColonies' window offered to erase the first town.
 */
@Mixin(value = OpenDeleteAbandonColonyMessage.class, remap = false)
public abstract class DejaUneVilleMixin
{
    @Shadow
    private BlockPos currentTownHallPos;

    @Shadow
    private String oldColonyName;


    @Inject(method = "onExecute", at = @At("HEAD"), cancellable = true)
    private void interregne$ourWindow(final IPayloadContext context, final Player player, final CallbackInfo ci)
    {
        NomVilleScreen.dejaUneVille(currentTownHallPos, oldColonyName);
        ci.cancel();
    }
}
