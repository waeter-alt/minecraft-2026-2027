package fr.kodistan.interregne.mines;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.util.EntityUtils;
import fr.kodistan.interregne.colony.Yields;
import fr.kodistan.interregne.region.CrateStores;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The Nether mine's expeditions, in place of MineColonies' own trips: the player picks a destination and presses
 * « Partir »; the kit (food, armour) is taken from the warehouse, the worker leaves through the portal and comes back
 * when the trip is over, with the place's loot multiplied by the hut's level like the other raw producers ({@link Yields}),
 * less when wounded. The Nether's rock is thrown away unless the hut keeps it.
 */
public final class NetherExpeditions
{
    public static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** Share of the loot kept when the worker comes back wounded. */
    static final double WOUNDED_SHARE = 0.6;
    private static final Set<Item> BAD_FOOD = Set.of(Items.ROTTEN_FLESH, Items.SPIDER_EYE, Items.POISONOUS_POTATO, Items.PUFFERFISH, Items.SUSPICIOUS_STEW,
      Items.CHORUS_FRUIT);

    /** One armour piece of the kit: worn already, waiting in the warehouse, or missing. */
    public enum Piece
    {
        MISSING, WORN, IN_WAREHOUSE
    }

    /**
     * What the trip needs and what there is: food in the warehouse, and each armour piece.
     */
    public record Kit(int food, int foodNeeded, Piece[] armor, int armorPoints)
    {
        public boolean complete()
        {
            if (food < foodNeeded)
            {
                return false;
            }
            for (final Piece piece : armor)
            {
                if (piece == Piece.MISSING)
                {
                    return false;
                }
            }
            return true;
        }
    }

    private NetherExpeditions()
    {
    }

    public static boolean goodFood(final ItemStack stack)
    {
        if (stack.isEmpty() || BAD_FOOD.contains(stack.getItem()))
        {
            return false;
        }
        final FoodProperties food = stack.get(DataComponents.FOOD);
        return food != null && food.nutrition() >= 2;
    }

    @Nullable
    public static ICitizenData worker(final IBuilding building)
    {
        for (final ICitizenData citizen : building.getAllAssignedCitizen())
        {
            return citizen;
        }
        return null;
    }

    public static Kit kit(final IBuilding building, final NetherDestination destination)
    {
        final IItemHandler racks = CrateStores.warehouseRacks(building.getColony());
        int food = 0;
        final Piece[] armor = new Piece[ARMOR.length];
        int points = 0;
        final ICitizenData worker = worker(building);
        for (int i = 0; i < ARMOR.length; i++)
        {
            final ItemStack worn = worker == null ? ItemStack.EMPTY : worker.getInventory().getArmorInSlot(ARMOR[i]);
            if (!worn.isEmpty())
            {
                armor[i] = Piece.WORN;
                points += defense(worn);
                continue;
            }
            final int slot = racks == null ? -1 : bestArmor(racks, ARMOR[i]);
            armor[i] = slot < 0 ? Piece.MISSING : Piece.IN_WAREHOUSE;
            if (slot >= 0)
            {
                points += defense(racks.getStackInSlot(slot));
            }
        }
        if (racks != null)
        {
            for (int slot = 0; slot < racks.getSlots(); slot++)
            {
                final ItemStack stack = racks.getStackInSlot(slot);
                if (goodFood(stack))
                {
                    food += stack.getCount();
                }
            }
        }
        return new Kit(food, destination.food, armor, points);
    }

    private static int defense(final ItemStack stack)
    {
        return stack.getItem() instanceof ArmorItem armor ? armor.getDefense() : 0;
    }

    private static int bestArmor(final IItemHandler racks, final EquipmentSlot slot)
    {
        int best = -1;
        int bestDefense = -1;
        for (int i = 0; i < racks.getSlots(); i++)
        {
            final ItemStack stack = racks.getStackInSlot(i);
            if (stack.getItem() instanceof ArmorItem armor && armor.getEquipmentSlot() == slot && armor.getDefense() > bestDefense)
            {
                best = i;
                bestDefense = armor.getDefense();
            }
        }
        return best;
    }

    /**
     * Why the worker cannot leave now, or null when they can.
     */
    @Nullable
    public static String refusal(final IBuilding building, final MinesData.HutSettings settings, final NetherDestination destination)
    {
        if (building.getBuildingLevel() < 1)
        {
            return "La mine du Nether n'est pas construite.";
        }
        if (worker(building) == null)
        {
            return "Embauche d'abord un mineur du Nether.";
        }
        if (settings.returnAt > 0)
        {
            return "Une expédition est déjà en cours.";
        }
        if (building.getBuildingLevel() < destination.level)
        {
            return destination.label + " : mine du Nether niveau " + destination.level + ".";
        }
        if (building.getColony().getWorld() instanceof ServerLevel level && building.getPosition() != null && !level.isLoaded(building.getPosition()))
        {
            return "La mine est trop loin.";
        }
        return null;
    }

    /**
     * Prepare the kit from the warehouse and send the worker on the way.
     *
     * @return why it could not, or null when the worker left.
     */
    @Nullable
    public static String depart(final IBuilding building, final NetherDestination destination)
    {
        final MinesData.HutSettings settings = MinesData.get(building);
        final String refusal = refusal(building, settings, destination);
        if (refusal != null)
        {
            return refusal;
        }
        final Kit kit = kit(building, destination);
        if (!kit.complete())
        {
            return "Il manque une partie du kit.";
        }
        final IItemHandler racks = CrateStores.warehouseRacks(building.getColony());
        final ICitizenData worker = worker(building);
        if (racks == null || worker == null)
        {
            return "L'entrepôt est introuvable.";
        }
        // Armour first: a piece in the warehouse is worn from now on
        for (final EquipmentSlot slot : ARMOR)
        {
            if (worker.getInventory().getArmorInSlot(slot).isEmpty())
            {
                final int from = bestArmor(racks, slot);
                if (from >= 0)
                {
                    worker.getInventory().forceArmorStackToSlot(slot, racks.extractItem(from, 1, false));
                }
            }
        }
        int food = destination.food;
        for (int slot = 0; slot < racks.getSlots() && food > 0; slot++)
        {
            if (goodFood(racks.getStackInSlot(slot)))
            {
                food -= racks.extractItem(slot, food, false).getCount();
            }
        }
        final ServerLevel level = (ServerLevel) building.getColony().getWorld();
        final long now = level.getServer().overworld().getGameTime();
        final int ticks = destination.minutes * 60 * 20;
        settings.away = destination;
        settings.departedAt = now;
        settings.returnAt = now + ticks;
        MinesData.changed();
        // The worker goes through the portal: MineColonies brings them back when the trip is over
        building.getColony().getTravelingManager().startTravellingTo(worker, building.getPosition(), ticks);
        worker.getEntity().ifPresent(entity -> entity.remove(Entity.RemovalReason.DISCARDED));
        return null;
    }

    /**
     * Bring back the expeditions whose time is up.
     */
    static void tick(final IColony colony, final IBuilding building, final long now)
    {
        final MinesData.HutSettings settings = MinesData.peek(building);
        if (settings == null || settings.returnAt <= 0 || now < settings.returnAt)
        {
            return;
        }
        final ServerLevel level = (ServerLevel) colony.getWorld();
        final ICitizenData worker = worker(building);
        final RandomSource random = level.random;
        final int armor = worker == null ? 0 : wornDefense(worker);
        final boolean wounded = random.nextDouble() < settings.away.riskWith(armor);
        final List<ItemStack> loot = lootFor(building, settings, settings.away, wounded, random);

        settings.lastLoot.clear();
        settings.lastLoot.addAll(loot);
        settings.lastDestination = settings.away;
        settings.lastWounded = wounded;
        settings.returnAt = 0;
        for (final ItemStack stack : loot)
        {
            MinerSimulation.deliver(building, settings, stack.copy());
        }
        MinesData.changed();

        if (worker != null)
        {
            if (wounded)
            {
                for (final EquipmentSlot slot : ARMOR)
                {
                    final ItemStack piece = worker.getInventory().getArmorInSlot(slot);
                    if (piece.isDamageableItem())
                    {
                        piece.setDamageValue(Math.min(piece.getMaxDamage() - 1, piece.getDamageValue() + piece.getMaxDamage() / 5));
                    }
                }
            }
            colony.getTravelingManager().finishTravellingFor(worker);
            if (level.isLoaded(building.getPosition()))
            {
                worker.setNextRespawnPosition(EntityUtils.getSpawnPoint(level, building.getPosition()));
                worker.updateEntityIfNecessary();
            }
            if (wounded)
            {
                worker.getEntity().ifPresent(entity -> entity.setHealth(Math.max(1f, entity.getMaxHealth() * 0.3f)));
            }
        }
    }

    private static int wornDefense(final ICitizenData worker)
    {
        int points = 0;
        for (final EquipmentSlot slot : ARMOR)
        {
            points += defense(worker.getInventory().getArmorInSlot(slot));
        }
        return points;
    }

    /**
     * The loot of a trip: the place's, multiplied by the hut's level, less when wounded, without the rock thrown away.
     */
    static List<ItemStack> lootFor(final IBuilding building, final MinesData.HutSettings settings, final NetherDestination destination, final boolean wounded,
      final RandomSource random)
    {
        final List<ItemStack> raw = new ArrayList<>();
        for (final ItemStack stack : destination.roll(random))
        {
            if (!MineWaste.discards(MineWaste.NETHER, settings, stack.getItem()))
            {
                raw.add(stack);
            }
        }
        final List<ItemStack> boosted = Yields.boost(building, raw, random);
        if (!wounded)
        {
            return merge(boosted);
        }
        final List<ItemStack> kept = new ArrayList<>();
        for (final ItemStack stack : boosted)
        {
            final int count = (int) Math.floor(stack.getCount() * WOUNDED_SHARE + random.nextDouble());
            if (count > 0)
            {
                kept.add(stack.copyWithCount(count));
            }
        }
        return merge(kept);
    }

    /**
     * Stacks of the same item together (never past a full stack, which a save would refuse), for a readable log.
     */
    static List<ItemStack> merge(final List<ItemStack> stacks)
    {
        final List<ItemStack> out = new ArrayList<>();
        for (final ItemStack stack : stacks)
        {
            final ItemStack left = stack.copy();
            for (final ItemStack held : out)
            {
                if (left.isEmpty())
                {
                    break;
                }
                if (ItemStack.isSameItemSameComponents(held, left) && held.getCount() < held.getMaxStackSize())
                {
                    final int moved = Math.min(left.getCount(), held.getMaxStackSize() - held.getCount());
                    held.grow(moved);
                    left.shrink(moved);
                }
            }
            while (!left.isEmpty())
            {
                out.add(left.split(left.getMaxStackSize()));
            }
        }
        return out;
    }
}
