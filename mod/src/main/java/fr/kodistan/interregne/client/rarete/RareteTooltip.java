package fr.kodistan.interregne.client.rarete;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.gear.DamagedGear;
import fr.kodistan.interregne.rarete.Rarete;
import fr.kodistan.interregne.rarete.Raretes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;

/**
 * Infobulle de toute pile : nom dans la couleur de sa rareté, puis une ligne « Rareté : … », commun compris
 * (spécification des boutiques §4). Priorité LOW : passe après les mods qui renomment et après {@code DamagedGearTooltip}
 * (NORMAL), dont le nom rouge garde la priorité.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class RareteTooltip {
    private RareteTooltip() {
    }

    /** La ligne de rareté, construite ici seulement : la fiche des boutiques la reconnaît par égalité pour l'enlever. */
    public static MutableComponent ligne(Rarete rarete) {
        return Component.literal("Rareté : " + rarete.libelle()).withColor(rarete.nomInfobulle());
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onTooltip(ItemTooltipEvent event) {
        final List<Component> tooltip = event.getToolTip();
        if (tooltip.isEmpty()) return;
        final ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) return;
        final Rarete rarete = Raretes.of(stack);
        final boolean abime = DamagedGear.isDamaged(stack);
        // On recolore la copie de la racine elle-même : envelopper le nom dans un parent coloré ne prendrait pas, la
        // couleur de rareté vanilla de la racine (enchanté, pomme dorée) l'emportant sur celle du parent.
        if (!abime) tooltip.set(0, tooltip.get(0).copy().withColor(rarete.nomInfobulle()));
        // Abîmé : la mention rouge est en ligne 1, la rareté vient dessous.
        tooltip.add(abime ? Math.min(2, tooltip.size()) : 1, ligne(rarete));
    }
}
