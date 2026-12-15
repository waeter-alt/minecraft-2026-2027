package fr.kodistan.interregne.mixin.client;

import com.minecolonies.core.network.messages.client.OpenColonyFoundingCovenantMessage;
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
 * A new town's founding opens our window to name it ({@link NomVilleScreen}) instead of MineColonies' « Convention de
 * règlement ». This message only ever opens a NEW founding: taking over an abandoned town goes through
 * {@code OpenReactivateColonyMessage} and its own windows, left to MineColonies (conception 8.2). The server's message is
 * untouched; only the window it opens changes, and ours sends the same {@code CreateColonyMessage}.
 */
@Mixin(value = OpenColonyFoundingCovenantMessage.class, remap = false)
public abstract class FoundingCovenantMixin
{
    @Shadow
    private String closestName;

    @Shadow
    private int closestDistance;

    @Shadow
    private BlockPos townHallPos;

    @Inject(method = "onExecute", at = @At("HEAD"), cancellable = true)
    private void interregne$ourWindow(final IPayloadContext context, final Player player, final CallbackInfo ci)
    {
        NomVilleScreen.fondation(townHallPos, closestName, closestDistance);
        ci.cancel();
    }
}
