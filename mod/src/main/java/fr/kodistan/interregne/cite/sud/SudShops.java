package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What the south's two service vendors do beyond selling their catalogue: the smith repairs (paid in Couronnes, by the
 * missing durability), the stable-master sells horses that come out of the stable tamed, saddled and named. The other shops
 * of the class quarter only sell, buy back and have their catalogue in data/interregne/cite_shops.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class SudShops
{
    public static final String SMITH  = "forgeron";
    public static final String STABLE = "palefrenier";

    /** The smith's two service lines, always the first two of his catalogue. */
    public static final int REPAIR_HAND = 0;
    public static final int REPAIR_ALL  = 1;

    /** The five horses on sale, in the order of the stable-master's catalogue. */
    public record HorseSpec(String name, double speed, double jump, double health, Variant coat)
    {
    }

    public static final List<HorseSpec> HORSES = List.of(
      new HorseSpec("Bai", 0.20, 0.55, 20, Variant.BROWN),
      new HorseSpec("Alezan", 0.24, 0.65, 24, Variant.CHESTNUT),
      new HorseSpec("Pie", 0.27, 0.75, 26, Variant.WHITE),
      new HorseSpec("Noir de jais", 0.30, 0.85, 28, Variant.BLACK),
      new HorseSpec("Étalon de parade", 0.3375, 1.0, 30, Variant.GRAY));

    /** Horses a player may own near the stable before the stable-master refuses to sell another. */
    public static final int MAX_HORSES = 3;

    private SudShops()
    {
    }

    @SubscribeEvent
    public static void onCommonSetup(final FMLCommonSetupEvent event)
    {
        event.enqueueWork(() -> {
            ShopBehaviour.register(SMITH, new Smith());
            ShopBehaviour.register(STABLE, new Stable());
        });
    }

    // ---------------------------------------------------------------- Repairs

    /**
     * What the smith asks to make this item whole: nothing for an item that is not damaged, else a few Couronnes plus one
     * per eight missing points of durability, a quarter more when it is enchanted (the work is finer).
     */
    public static long repairPrice(final ItemStack stack)
    {
        if (stack.isEmpty() || !stack.isDamageableItem() || !stack.isDamaged())
        {
            return 0;
        }
        final long base = 3 + (stack.getDamageValue() + 7) / 8;
        return stack.isEnchanted() ? base + (base + 3) / 4 : base;
    }

    /** Everything a player wears or holds that the smith can repair. */
    public static List<ItemStack> repairable(final ServerPlayer player)
    {
        final List<ItemStack> list = new ArrayList<>();
        for (final EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
          EquipmentSlot.FEET})
        {
            final ItemStack stack = player.getItemBySlot(slot);
            if (repairPrice(stack) > 0)
            {
                list.add(stack);
            }
        }
        return list;
    }

    private static final class Smith implements ShopBehaviour
    {
        @Override
        public long price(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            return switch (offer.index())
            {
                case REPAIR_HAND -> repairPrice(player.getMainHandItem());
                case REPAIR_ALL -> repairable(player).stream().mapToLong(SudShops::repairPrice).sum();
                default -> offer.price();
            };
        }

        @Nullable
        @Override
        public String refuse(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            return switch (offer.index())
            {
                case REPAIR_HAND -> repairPrice(player.getMainHandItem()) == 0 ? "Rien à réparer dans votre main." : null;
                case REPAIR_ALL -> repairable(player).isEmpty() ? "Rien à réparer sur vous." : null;
                default -> null;
            };
        }

        @Override
        public ItemStack deliver(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            switch (offer.index())
            {
                case REPAIR_HAND -> player.getMainHandItem().setDamageValue(0);
                case REPAIR_ALL -> repairable(player).forEach(stack -> stack.setDamageValue(0));
                default -> {
                    return offer.item().copy();
                }
            }
            return ItemStack.EMPTY;
        }
    }

    // ---------------------------------------------------------------- Horses

    private static final class Stable implements ShopBehaviour
    {
        @Nullable
        @Override
        public String refuse(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            if (offer.index() < 0 || offer.index() >= HORSES.size())
            {
                return null;
            }
            final long owned = player.serverLevel().getEntitiesOfClass(AbstractHorse.class, player.getBoundingBox().inflate(96),
              horse -> player.getUUID().equals(horse.getOwnerUUID())).size();
            return owned >= MAX_HORSES ? "Vous avez déjà " + owned + " chevaux près d'ici : rentrez-en un avant d'en acheter un autre." : null;
        }

        @Override
        public ItemStack deliver(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            if (offer.index() < 0 || offer.index() >= HORSES.size())
            {
                return offer.item().copy();
            }
            spawn(player, HORSES.get(offer.index()));
            return ItemStack.EMPTY;
        }
    }

    /** A horse beside the player: tamed to them, saddled, named, with the stats of its line in the catalogue. */
    public static Horse spawn(final ServerPlayer player, final HorseSpec spec)
    {
        final Horse horse = EntityType.HORSE.create(player.serverLevel());
        if (horse == null)
        {
            throw new IllegalStateException("no horse entity type");
        }
        horse.moveTo(player.getX() + 1.5, player.getY(), player.getZ(), player.getYRot(), 0);
        horse.setTamed(true);
        horse.setOwnerUUID(player.getUUID());
        horse.setVariant(spec.coat());
        horse.getAttribute(Attributes.MAX_HEALTH).setBaseValue(spec.health());
        horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(spec.speed());
        horse.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(spec.jump());
        horse.setHealth(horse.getMaxHealth());
        horse.setCustomName(Component.literal(spec.name()));
        horse.setPersistenceRequired();
        horse.equipSaddle(new ItemStack(Items.SADDLE), SoundSource.NEUTRAL);
        final int line = HORSES.indexOf(spec);
        if (line >= 0 && line < fr.kodistan.interregne.cite.services.Robes.COATS.size())
        {
            fr.kodistan.interregne.cite.services.Robes.dress(horse, fr.kodistan.interregne.cite.services.Robes.COATS.get(line));
        }
        player.serverLevel().addFreshEntity(horse);
        return horse;
    }
}
