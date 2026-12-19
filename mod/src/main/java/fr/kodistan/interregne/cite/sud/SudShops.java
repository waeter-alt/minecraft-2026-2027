package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.services.Appraisal;
import fr.kodistan.interregne.cite.services.Robes;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * What the south's two service vendors do beyond selling their catalogue: the smith repairs (paid in Couronnes, by the
 * missing durability), the stable-master (the city's only horse vendor) sells horses that come out of the stable tamed,
 * saddled and named after their buyer. The other shops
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
     * per eight missing points of durability, a quarter more when it is enchanted (the work is finer). Never less than
     * what the repair adds to the Empire's buyback price, plus one: otherwise repairing then selling would print money.
     */
    public static long repairPrice(final ItemStack stack)
    {
        if (stack.isEmpty() || !stack.isDamageableItem() || !stack.isDamaged())
        {
            return 0;
        }
        final long base = 3 + (stack.getDamageValue() + 7) / 8;
        final long byDamage = stack.isEnchanted() ? base + (base + 3) / 4 : base;
        final ItemStack whole = stack.copy();
        whole.setDamageValue(0);
        final long gained = Appraisal.unit(whole) - Appraisal.unit(stack);
        return Math.max(byDamage, gained > 0 ? gained + 1 : 0);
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

        /** What the repair line would mend on this player, with how worn each piece is and its share of the price. */
        @Override
        public String detail(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            return switch (offer.index())
            {
                case REPAIR_HAND -> repairPrice(player.getMainHandItem()) == 0 ? "Rien à réparer dans votre main." : wear(player.getMainHandItem());
                case REPAIR_ALL -> {
                    final List<ItemStack> worn = repairable(player);
                    yield worn.isEmpty() ? "Rien à réparer sur vous." : String.join(" · ", worn.stream().map(SudShops::wear).toList());
                }
                default -> "";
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

    /** « Pioche en fer, usée à 63 % (12) » : the item, its wear and what the smith asks to mend it. */
    static String wear(final ItemStack stack)
    {
        final int percent = (int) Math.round(100.0 * stack.getDamageValue() / Math.max(1, stack.getMaxDamage()));
        return stack.getHoverName().getString() + ", usée à " + percent + " % (" + fr.kodistan.interregne.economy.Wallet.format(repairPrice(stack)) + ")";
    }

    // ---------------------------------------------------------------- Horses

    /** The only horse vendor of the city: the stable-master's shop window, with what the old palefrenier service did on top. */
    private static final class Stable implements ShopBehaviour
    {
        /** One horse per click: the limit of {@link #MAX_HORSES} is checked per horse, and a batch would spawn them all at once. */
        @Override
        public int maxCount(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            return offer.index() >= 0 && offer.index() < HORSES.size() ? 1 : ShopBehaviour.super.maxCount(player, vendor, offer);
        }

        @Nullable
        @Override
        public String refuse(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            if (offer.index() < 0 || offer.index() >= HORSES.size())
            {
                return null;
            }
            // ShopService checks the reach before calling in, but buy() is public: a far buyer gets nothing either way
            if (player.distanceToSqr(vendor) > ShopService.REACH_SQ)
            {
                return "Approchez-vous du palefrenier.";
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
            ride(player, vendor, spawn(player, HORSES.get(offer.index())));
            return ItemStack.EMPTY;
        }
    }

    /** The last line of the stables, the only one that comes in golden armour. */
    public static boolean parade(final HorseSpec spec)
    {
        return HORSES.indexOf(spec) == HORSES.size() - 1;
    }

    /**
     * A horse beside the player: tamed to them, saddled, named "&lt;horse&gt; de &lt;player&gt;", with the stats of its line in
     * the catalogue, the stables' coat of the same rank and, for the parade stallion, its golden armour.
     */
    public static Horse spawn(final ServerPlayer player, final HorseSpec spec)
    {
        final Horse horse = EntityType.HORSE.create(player.serverLevel());
        if (horse == null)
        {
            throw new IllegalStateException("no horse entity type");
        }
        place(player, horse);
        horse.setTamed(true);
        horse.setOwnerUUID(player.getUUID());
        horse.setVariant(spec.coat());
        horse.getAttribute(Attributes.MAX_HEALTH).setBaseValue(spec.health());
        horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(spec.speed());
        horse.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(spec.jump());
        horse.setHealth(horse.getMaxHealth());
        horse.setCustomName(Component.literal(spec.name() + " de " + player.getGameProfile().getName()));
        horse.setPersistenceRequired();
        horse.equipSaddle(new ItemStack(Items.SADDLE), SoundSource.NEUTRAL);
        if (parade(spec))
        {
            horse.setBodyArmorItem(new ItemStack(Items.GOLDEN_HORSE_ARMOR));
        }
        final int line = HORSES.indexOf(spec);
        if (line >= 0 && line < Robes.COATS.size())
        {
            // The stables' coat replaces the vanilla markings too (Robes.dress takes them off, they would show through)
            Robes.dress(horse, Robes.COATS.get(line));
        }
        player.serverLevel().addFreshEntity(horse);
        return horse;
    }

    /**
     * The buyer leaves in the saddle: horse and rider go to the street in front of the stables, facing it. Only for the
     * city's stable-master; with no safe spot there, the horse simply stays beside the buyer.
     */
    private static void ride(final ServerPlayer player, final ShopkeeperEntity vendor, final Horse horse)
    {
        final CitePlan plan = CitePlan.load();
        final String[] key = vendor.citeKey().split("/");
        final CitePlan.Element stables = key.length == 3 ? plan.element(key[1]) : null;
        if (stables == null)
        {
            return;
        }
        // The stable-master's marker cell is the landmark (the NPC editor may have moved him, a world older than the
        // editor keeps him on it); seen from it, the street is 14 blocks ahead and the wicket's lane 4 to the side
        final Direction street = Site.entrance(plan, stables);
        final Vec3 marker = vendor.citeBase() != null ? vendor.citeBase() : vendor.position();
        final BlockPos front = BlockPos.containing(marker).relative(street.getCounterClockWise(), 4).relative(street, 14);
        final Vec3 spot = freeSpot(player, horse, front, street);
        if (spot == null)
        {
            return;
        }
        final float yaw = street.toYRot();
        player.stopRiding();
        horse.moveTo(spot.x, spot.y, spot.z, yaw, 0);
        horse.setYHeadRot(yaw);
        horse.setYBodyRot(yaw);
        player.teleportTo(player.serverLevel(), spot.x, spot.y, spot.z, yaw, 0);
        if (player.startRiding(horse, true))
        {
            horse.positionRider(player);
        }
    }

    /** The free spot nearest {@code front} where a horse and its rider stand on dry, solid ground; null if there is none. */
    @Nullable
    private static Vec3 freeSpot(final ServerPlayer player, final Horse horse, final BlockPos front, final Direction street)
    {
        final List<int[]> offsets = new ArrayList<>();
        for (int ahead = -1; ahead <= 4; ahead++)
        {
            for (int side = -6; side <= 6; side++)
            {
                offsets.add(new int[] {ahead, side});
            }
        }
        offsets.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
        final ServerLevel level = player.serverLevel();
        for (final int[] o : offsets)
        {
            final BlockPos column = front.relative(street, o[0]).relative(street.getClockWise(), o[1]);
            // The highest block within a few steps of the marker is the ground: under a canopy or in a wall, it is refused
            for (int dy = 2; dy >= -3; dy--)
            {
                final BlockPos floor = column.offset(0, dy, 0);
                final VoxelShape shape = level.getBlockState(floor).getCollisionShape(level, floor);
                if (shape.isEmpty())
                {
                    continue;
                }
                final Vec3 spot = new Vec3(floor.getX() + 0.5, floor.getY() + shape.max(Direction.Axis.Y), floor.getZ() + 0.5);
                final AABB room = horse.getDimensions(horse.getPose()).makeBoundingBox(spot).expandTowards(0, 1.5, 0);
                if (dy < 2 && level.noCollision(horse, room) && !level.containsAnyLiquid(room.expandTowards(0, -1, 0))
                      && level.getEntitiesOfClass(LivingEntity.class, room, e -> e != horse && e != player && e != player.getVehicle()).isEmpty())
                {
                    return spot;
                }
                break;
            }
        }
        return null;
    }

    /**
     * Puts the horse on a free spot over solid ground around the buyer, so it never lands in a counter or a stall; where
     * there is none within four blocks, on the buyer's own spot, which is free since they stand there.
     */
    private static void place(final ServerPlayer player, final Horse horse)
    {
        final ServerLevel level = player.serverLevel();
        for (int radius = 2; radius <= 4; radius++)
        {
            for (int step = 0; step < 8; step++)
            {
                final double angle = (player.getYRot() + 45 * step) * Math.PI / 180;
                horse.moveTo(player.getX() - Math.sin(angle) * radius, player.getY(), player.getZ() + Math.cos(angle) * radius, player.getYRot() + 90, 0);
                if (level.noCollision(horse) && level.getBlockState(horse.blockPosition().below()).isSolid())
                {
                    return;
                }
            }
        }
        horse.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
    }
}
