package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/**
 * Lent equipment earns nothing: neither an advancement (its notice covered the clock of the next event) nor the recipes
 * the game teaches through them. Only for the match: the same item got outside earns them as usual. An advancement of
 * our own mods, should there be one, is earned in the arena too.
 */
@Mixin(PlayerAdvancements.class)
public abstract class ArenaProgresMixin
{
    @Unique
    private static final Set<String> INTERREGNE$NOTRES = Set.of(InterregneMod.MODID, "donjon");

    @Shadow
    private ServerPlayer player;

    @Inject(method = "award", at = @At("HEAD"), cancellable = true)
    private void interregne$notInTheArena(final AdvancementHolder advancement, final String criterion, final CallbackInfoReturnable<Boolean> cir)
    {
        if (ArenaCamps.hasSession(player)
              && (!INTERREGNE$NOTRES.contains(advancement.id().getNamespace()) || !advancement.value().rewards().recipes().isEmpty()))
        {
            cir.setReturnValue(false);
        }
    }
}
