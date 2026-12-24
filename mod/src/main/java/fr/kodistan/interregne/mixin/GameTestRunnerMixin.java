package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.dev.gametest.RoutesEnCours;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A batch of GameTests starts with no road work left over from the one before. GameTests only. */
@Mixin(GameTestRunner.class)
public abstract class GameTestRunnerMixin
{
    @Shadow
    @Final
    private ServerLevel level;

    @Inject(method = "runBatch", at = @At("HEAD"))
    private void interregne$noRoadLeftOver(final int index, final CallbackInfo ci)
    {
        RoutesEnCours.abandonner(level.getServer());
    }
}
