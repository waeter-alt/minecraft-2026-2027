package fr.kodistan.interregne.mixin;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.interactionhandling.InteractionValidatorRegistry;
import com.minecolonies.apiimp.initializer.InteractionValidatorInitializer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Set;
import java.util.function.Predicate;

/**
 * The "I want a job / a bigger house" complaints belong to the two happiness factors that
 * {@link CitizenHappinessHandlerMixin} removes. Their validators read those factors without a null check, so a
 * complaint still pending in an older save would crash; they now always answer "no longer valid", which also clears
 * those pending complaints.
 */
@Mixin(value = InteractionValidatorInitializer.class, remap = false)
public abstract class InteractionValidatorInitializerMixin
{
    private static final Set<String> REMOVED_COMPLAINTS = Set.of(
      "com.minecolonies.coremod.entity.citizen.demands.unemployment",
      "com.minecolonies.coremod.entity.citizen.no.unemployment",
      "com.minecolonies.coremod.entity.citizen.demands.homelessness",
      "com.minecolonies.coremod.entity.citizen.no.homelessness");

    @Redirect(method = "init", at = @At(value = "INVOKE",
      target = "Lcom/minecolonies/api/colony/interactionhandling/InteractionValidatorRegistry;registerStandardPredicate(Lnet/minecraft/network/chat/Component;Ljava/util/function/Predicate;)V"))
    private static void interregne$muteRemovedComplaints(final Component key, final Predicate<ICitizenData> predicate)
    {
        final boolean removed = key.getContents() instanceof TranslatableContents contents && REMOVED_COMPLAINTS.contains(contents.getKey());
        InteractionValidatorRegistry.registerStandardPredicate(key, removed ? citizen -> false : predicate);
    }
}
