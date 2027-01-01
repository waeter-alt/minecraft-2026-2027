package fr.kodistan.interregne.client.touches;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.Map;

/** The tooltips of the dungeon's gear name the player's own keys (our {@code assets/donjon} text); the dungeon mod writes fixed ones. */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class InfobullesDonjon
{
    /** Tooltip line → the action whose key it names. */
    private static final Map<String, String> LIGNES = Map.of(
      "item.donjon.cape_lestee.aide3", "key.donjon.lest",
      "item.donjon.grappin.aide3", "key.donjon.lacher",
      "item.donjon.paravoile.aide1", "key.donjon.paravoile",
      "item.donjon.paravoile.aide2", "key.donjon.paravoile");

    private InfobullesDonjon()
    {
    }

    @SubscribeEvent
    public static void onTooltip(final ItemTooltipEvent event)
    {
        event.getToolTip().replaceAll(ligne -> ligne.getContents() instanceof TranslatableContents texte && LIGNES.containsKey(texte.getKey())
          ? Component.translatable(texte.getKey(), touche(LIGNES.get(texte.getKey()))).withStyle(ligne.getStyle()) : ligne);
    }

    private static String touche(final String action)
    {
        final String nom = Touches.nom(action);
        return nom.isEmpty() ? "touche à régler" : nom;
    }
}
