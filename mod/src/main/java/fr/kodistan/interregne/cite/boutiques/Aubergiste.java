package fr.kodistan.interregne.cite.boutiques;

import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;

/**
 * The innkeeper's dishes are plain food items with their effects in the item itself (see the catalogue); only the
 * night's rest is a service: it sets the player's respawn point at the inn, heals, feeds, clears bad effects and
 * leaves a short regeneration and a long absorption.
 */
final class Aubergiste implements ShopBehaviour
{
    static final String SERVICE = "service";
    static final String NUITEE = "nuitee";

    static boolean isNight(final ItemStack stack)
    {
        final CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && NUITEE.equals(data.copyTag().getString(SERVICE));
    }

    @Override
    public ItemStack deliver(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
    {
        if (!isNight(offer.item()))
        {
            return offer.item().copy();
        }
        rest(player, vendor);
        return ItemStack.EMPTY;
    }

    static void rest(final ServerPlayer player, final ShopkeeperEntity vendor)
    {
        // Whoever has a town comes back to life there (RetourEnVille): the inn promises its bed only to the others
        final boolean sansVille = fr.kodistan.interregne.politics.Membership.colonyOf(player.server, player.getUUID()) == null;
        if (sansVille)
        {
            player.setRespawnPosition(player.level().dimension(), vendor.blockPosition(), vendor.getYRot(), true, false);
        }
        for (final MobEffectInstance effect : new ArrayList<>(player.getActiveEffects()))
        {
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
            {
                player.removeEffect(effect.getEffect());
            }
        }
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(10.0F);
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 20, 1));
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 10 * 60 * 20, 1));
        player.sendSystemMessage(Component.literal(sansVille ? "L'aubergiste : « Bonne nuit ! Ta chambre t'attend, et tu te réveilleras ici si le sort t'est contraire. »"
                                                   : "L'aubergiste : « Bonne nuit ! Ta chambre t'attend. »")
                                   .withStyle(ChatFormatting.GOLD));
    }
}
