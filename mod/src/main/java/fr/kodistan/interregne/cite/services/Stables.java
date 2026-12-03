package fr.kodistan.interregne.cite.services;

import fr.kodistan.interregne.cite.services.ServiceStatePayload.Row;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Les écuries: five horses to buy, each with its own speed, jump, health and coat; the parade horse is the strongest.
 * A bought horse appears next to the buyer already tamed, saddled and named after them. Its coat is the stables' own
 * (textures/entity/cheval/&lt;id&gt;.png, see {@link Robes}); the vanilla coat of chevaux.json stays underneath, for a
 * client without the mod's resources and for the colour swatch of the window.
 */
final class Stables implements Services.Service
{
    /** A blocks-per-second figure from the speed attribute (the game's own conversion: attribute times about 43). */
    static double blocksPerSecond(final double speed)
    {
        return speed * 43.17;
    }

    /** The height of a jump in blocks, from the jump attribute (the game's own curve, close enough to display). */
    static double jumpHeight(final double jump)
    {
        return -0.1817584952 * Math.pow(jump, 3) + 3.689713992 * Math.pow(jump, 2) + 2.128599134 * jump - 0.343930367;
    }

    private static int coatColor(final Variant coat)
    {
        return switch (coat)
        {
            case WHITE -> 0xFFF2EFE6;
            case CREAMY -> 0xFFE3CFA0;
            case CHESTNUT -> 0xFF9A5A2E;
            case BROWN -> 0xFF6B4423;
            case BLACK -> 0xFF2B2624;
            case GRAY -> 0xFF8E9096;
            case DARK_BROWN -> 0xFF47301E;
        };
    }

    /** A bar from 0 to 100 between the weakest and the strongest a vanilla horse can be. */
    private static int bar(final double value, final double low, final double high)
    {
        return (int) Math.max(0, Math.min(100, Math.round(100 * (value - low) / (high - low))));
    }

    @Override
    public ServiceStatePayload state(final ServerPlayer player, final ShopkeeperEntity vendor, final String name, @Nullable final String notice, final boolean ok)
    {
        final List<Row> rows = new ArrayList<>();
        final List<ServiceData.Horse> horses = ServiceData.horses();
        for (int i = 0; i < horses.size(); i++)
        {
            final ServiceData.Horse h = horses.get(i);
            final String figures = String.format(java.util.Locale.FRANCE, "%.1f blocs/s · saut %.1f · %d PV", blocksPerSecond(h.speed()), jumpHeight(h.jump()), Math.round(h.health()));
            rows.add(new Row(i, new ItemStack(h.parade() ? Items.GOLDEN_HORSE_ARMOR : Items.SADDLE), h.name(), figures, h.price(), true, "",
              List.of(bar(h.speed(), 0.1125, 0.3375), bar(h.jump(), 0.4, 1.0), bar(h.health(), 15, 30)), coatColor(h.coat())));
        }
        return new ServiceStatePayload(vendor.getId(), vendor.vendor(), name, rows, List.of(), notice == null ? "" : notice, ok);
    }

    @Override
    public Services.Result act(final ServerPlayer player, final ShopkeeperEntity vendor, final ServiceActionPayload action)
    {
        final List<ServiceData.Horse> horses = ServiceData.horses();
        if (action.action() != ServiceActionPayload.BUY_HORSE || action.index() < 0 || action.index() >= horses.size())
        {
            return new Services.Result(null, true);
        }
        final ServiceData.Horse data = horses.get(action.index());
        if (data.price() != action.quote())
        {
            return new Services.Result("Le prix vient de changer.", false);
        }
        final ServerLevel level = player.serverLevel();
        final Horse horse = EntityType.HORSE.create(level);
        if (horse == null || !place(level, player, horse))
        {
            return new Services.Result("Il n'y a pas la place pour un cheval ici : reculez un peu.", false);
        }
        final PlayerMainInvWrapper purse = new PlayerMainInvWrapper(player.getInventory());
        final long have = Wallet.value(purse);
        if (!Wallet.pay(purse, data.price(), change -> player.drop(change, false)))
        {
            return new Services.Result("Il vous manque " + Wallet.format(data.price() - have) + " Couronnes.", false);
        }
        dress(horse, data, player);
        level.addFreshEntity(horse);
        return new Services.Result(data.name() + " vous attend, sellé et à votre nom.", true);
    }

    /**
     * Puts the horse on a free spot around the buyer, true when there is one.
     */
    private static boolean place(final ServerLevel level, final ServerPlayer player, final Horse horse)
    {
        for (int radius = 2; radius <= 4; radius++)
        {
            for (int step = 0; step < 8; step++)
            {
                final double angle = (player.getYRot() + 45 * step) * Math.PI / 180;
                final double x = player.getX() - Math.sin(angle) * radius;
                final double z = player.getZ() + Math.cos(angle) * radius;
                horse.moveTo(x, player.getY(), z, player.getYRot() + 90, 0);
                if (level.noCollision(horse) && level.getBlockState(horse.blockPosition().below()).isSolid())
                {
                    return true;
                }
            }
        }
        return false;
    }

    private static void dress(final Horse horse, final ServiceData.Horse data, final ServerPlayer owner)
    {
        // setVariantAndMarkings is private: the saved form carries the same two numbers
        final CompoundTag look = new CompoundTag();
        look.putInt("Variant", data.coat().getId() & 255 | data.marks().getId() << 8);
        horse.readAdditionalSaveData(look);
        horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(data.speed());
        horse.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(data.jump());
        horse.getAttribute(Attributes.MAX_HEALTH).setBaseValue(data.health());
        horse.setHealth(horse.getMaxHealth());
        horse.setTamed(true);
        horse.setOwnerUUID(owner.getUUID());
        horse.setCustomName(Component.literal(data.name() + " de " + owner.getGameProfile().getName()));
        horse.setPersistenceRequired();
        horse.equipSaddle(new ItemStack(Items.SADDLE), null);
        if (data.parade())
        {
            horse.setBodyArmorItem(new ItemStack(Items.GOLDEN_HORSE_ARMOR));
        }
        Robes.dress(horse, data.id());
    }
}
