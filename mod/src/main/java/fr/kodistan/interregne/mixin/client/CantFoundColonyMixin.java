package fr.kodistan.interregne.mixin.client;

import com.minecolonies.core.network.messages.client.OpenCantFoundColonyWarningMessage;
import fr.kodistan.interregne.client.colony.NomVilleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A refused founding spot shows our window, with the reason in one plain sentence and « Choisir un autre endroit », instead
 * of MineColonies' story of Herobrine's family and its « Ramasser la Mairie ».
 */
@Mixin(value = OpenCantFoundColonyWarningMessage.class, remap = false)
public abstract class CantFoundColonyMixin
{
    @Shadow
    private BlockPos townHallPos;

    @Shadow
    private Component warningMessageTranslationKey;

    @Inject(method = "onExecute", at = @At("HEAD"), cancellable = true)
    private void interregne$ourWindow(final IPayloadContext context, final Player player, final CallbackInfo ci)
    {
        NomVilleScreen.refus(townHallPos, warningMessageTranslationKey);
        ci.cancel();
    }
}
