package fr.kodistan.interregne.tutorial;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.network.MessagerPayload;
import fr.kodistan.interregne.politics.Membership;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * The messenger of the tutorial's rival (Duncan, 2026-12-24): he comes to the player, says who attacks, and the assault
 * starts once a member of the town, with a soldier alive, tells him « Je suis prêt ».
 */
public final class Messager implements ShopBehaviour
{
    public static final String VENDOR = "messager";
    private static final String EQUIPE = "interregne_messager_equipe";

    @Override
    public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
    {
        final RivaleData.Entree e = de(player.serverLevel(), vendor);
        final IColony ville = e == null ? null : IColonyManager.getInstance().getColonyByWorld(e.ville, player.serverLevel());
        if (ville != null && Membership.isMember(ville, player.getUUID()))
        {
            PacketDistributor.sendToPlayer(player, new MessagerPayload(e.nom, Rivale.soldats(ville), equiper(player)));
        }
        return true;
    }

    /**
     * Hands the player an iron sword and armour, once in his life: his starter kit has a stone sword and no armour, and no
     * step of the tutorial makes him any. What he already wears stays on him.
     *
     * @return whether he got them now
     */
    public static boolean equiper(final ServerPlayer player)
    {
        final CompoundTag garde = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (garde.getBoolean(EQUIPE))
        {
            return false;
        }
        garde.putBoolean(EQUIPE, true);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, garde);
        for (final Item item : new Item[] {Items.IRON_SWORD, Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS})
        {
            final ItemStack stack = new ItemStack(item);
            final EquipmentSlot place = player.getEquipmentSlotForItem(stack);
            if (place.isArmor() && player.getItemBySlot(place).isEmpty())
            {
                player.setItemSlot(place, stack);
            }
            else if (item == Items.IRON_SWORD)
            {
                epee(player, stack);
            }
            else
            {
                ranger(player, stack);
            }
        }
        return true;
    }

    /** Into the hotbar, in place of what is missed the least there, which goes to the bag. */
    private static void epee(final ServerPlayer player, final ItemStack epee)
    {
        final Inventory sac = player.getInventory();
        final int[] rangs = new int[Inventory.getSelectionSize()];
        for (int i = 0; i < rangs.length; i++)
        {
            rangs[i] = rang(sac.getItem(i));
        }
        final int place = PlaceDansLaBarre.pour(rangs);
        if (place < 0)
        {
            ranger(player, epee);
            return;
        }
        final ItemStack avant = sac.getItem(place);
        sac.setItem(place, epee);
        if (!avant.isEmpty())
        {
            ranger(player, avant);
        }
    }

    private static int rang(final ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return PlaceDansLaBarre.VIDE;
        }
        if (stack.getItem() instanceof SwordItem sword)
        {
            return stack.isEnchanted() || sword.getTier().getAttackDamageBonus() >= Tiers.IRON.getAttackDamageBonus() ? PlaceDansLaBarre.INTOUCHABLE
                     : PlaceDansLaBarre.MOINS_BONNE;
        }
        if (stack.is(Tutorial.baguette()))
        {
            return PlaceDansLaBarre.INTOUCHABLE;
        }
        return stack.isDamageableItem() || stack.has(DataComponents.FOOD) ? PlaceDansLaBarre.UTILE : PlaceDansLaBarre.DIVERS;
    }

    private static void ranger(final ServerPlayer player, final ItemStack stack)
    {
        if (!player.getInventory().add(stack))
        {
            player.drop(stack, false);
        }
    }

    @Nullable
    private static RivaleData.Entree de(final ServerLevel level, final ShopkeeperEntity vendor)
    {
        for (final RivaleData.Entree e : RivaleData.get(level.getServer()).toutes())
        {
            if (vendor.getUUID().equals(e.messager))
            {
                return e;
            }
        }
        return null;
    }

    /** Makes sure he stands in the town: put near this member the first time, and again if he disappeared. */
    static void presenter(final ServerLevel level, final IColony ville, final RivaleData.Entree e, final ServerPlayer pres)
    {
        if (e.messager != null)
        {
            if (!level.areEntitiesLoaded(ChunkPos.asLong(e.messagerPos)) || level.getEntity(e.messager) != null)
            {
                return;
            }
            e.messager = null;
        }
        final BlockPos pos = place(level, ville, pres.blockPosition());
        final ShopkeeperEntity messager = pos == null ? null : ShopEntities.VENDEUR.get().create(level);
        if (messager == null)
        {
            return;
        }
        messager.setVendor(VENDOR);
        final float yaw = (float) (Mth.atan2(pres.getZ() - pos.getZ() - 0.5, pres.getX() - pos.getX() - 0.5) * Mth.RAD_TO_DEG) - 90;
        messager.place(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, false);
        level.addFreshEntity(messager);
        e.messager = messager.getUUID();
        e.messagerPos = pos;
        RivaleData.get(level.getServer()).changer();
    }

    /** He leaves: the assault starts, or the act is over. */
    static void partir(final ServerLevel level, final RivaleData.Entree e)
    {
        if (e.messager == null)
        {
            return;
        }
        // Loads his chunk: left behind there, he would stay for good
        level.getChunk(e.messagerPos);
        if (level.getEntity(e.messager) instanceof ShopkeeperEntity messager)
        {
            messager.discard();
        }
        else if (!level.areEntitiesLoaded(ChunkPos.asLong(e.messagerPos)))
        {
            return;
        }
        e.messager = null;
        RivaleData.get(level.getServer()).changer();
    }

    /** Open, dry ground under the sky a few blocks from the player, else around the town hall, inside the town; null if none. */
    @Nullable
    static BlockPos place(final ServerLevel level, final IColony ville, final BlockPos joueur)
    {
        final BlockPos pres = autour(level, ville, joueur, 3, 10);
        return pres != null ? pres : autour(level, ville, ville.getCenter(), 6, 24);
    }

    @Nullable
    private static BlockPos autour(final ServerLevel level, final IColony ville, final BlockPos centre, final int min, final int max)
    {
        for (int r = min; r <= max; r++)
        {
            for (int k = 0; k < 16; k++)
            {
                final int x = centre.getX() + (int) Math.round(Math.cos(k * Math.PI / 8) * r);
                final int z = centre.getZ() + (int) Math.round(Math.sin(k * Math.PI / 8) * r);
                if (!level.hasChunk(x >> 4, z >> 4))
                {
                    continue;
                }
                final BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
                // Neither a roof nor the bottom of a cliff
                if (Math.abs(pos.getY() - centre.getY()) <= 3 && ville.isCoordInColony(level, pos)
                      && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                      && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty())
                {
                    return pos;
                }
            }
        }
        return null;
    }
}
