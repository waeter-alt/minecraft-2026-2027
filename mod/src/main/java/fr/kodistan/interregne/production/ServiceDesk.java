package fr.kodistan.interregne.production;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.items.ModItems;
import com.minecolonies.api.util.InventoryUtils;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.economy.TreasuryPayment;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.Net;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.tutorial.Tutorial;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The service huts' windows: what each does now, and the hospital's paid « Tout soigner ».
 */
public final class ServiceDesk
{
    private ServiceDesk()
    {
    }

    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(ServiceActionPayload.TYPE, ServiceActionPayload.STREAM_CODEC, ServiceDesk::onAction);
        Net.toClient(r, ServiceStatePayload.TYPE, ServiceStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.hut.HutBodies.receive(p));
    }

    public static void onAction(final ServiceActionPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(payload.colony(), player.level());
        if (colony == null || !colony.getPermissions().isColonyMember(player))
        {
            return;
        }
        final IBuilding building = colony.getBuildingManager().getBuilding(payload.hut());
        if (building == null || !ServiceHuts.isService(Huts.id(building)))
        {
            return;
        }
        String notice = null;
        if (payload.action() == ServiceActionPayload.CURE_ALL && ServiceHuts.HOSPITAL.equals(Huts.id(building)))
        {
            notice = cureAll(player, colony, building);
        }
        PacketDistributor.sendToPlayer(player, new ServiceStatePayload(state(player, building, notice)));
    }

    /**
     * Cures every sick citizen of the town at the hospital's price, from the treasury then the player's purse.
     *
     * @return why it was refused, or null.
     */
    @Nullable
    static String cureAll(final ServerPlayer player, final IColony colony, final IBuilding hospital)
    {
        if (!Membership.isMember(colony, player))
        {
            return "Seuls les membres de la ville peuvent payer les soins.";
        }
        if (hospital.getBuildingLevel() < 1)
        {
            return "L'hôpital doit être construit.";
        }
        final List<ICitizenData> sick = ServiceHuts.sick(colony);
        if (sick.isEmpty())
        {
            return "Personne n'est malade.";
        }
        final long cost = cureAllCost(sick.size());
        if (TreasuryPayment.pay(player, colony, cost) == null)
        {
            return "Trésor et bourse réunis n'y suffisent pas : il faut " + Wallet.format(cost) + " Couronnes.";
        }
        sick.forEach(citizen -> citizen.getCitizenDiseaseHandler().cure());
        colony.getCitizenManager().markDirty();
        Tutorial.onSoin(colony, player);
        final Component line = Component.literal("✚ Hôpital : " + sick.size() + (sick.size() == 1 ? " malade soigné" : " malades soignés") + " pour "
                                                   + Wallet.format(cost) + " Couronnes, réglés par " + player.getName().getString() + ".").withStyle(ChatFormatting.GOLD);
        colony.getMessagePlayerEntities().forEach(member -> member.sendSystemMessage(line));
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 0.5F, 0.8F);
        return null;
    }

    public static long cureAllCost(final int sick)
    {
        return (long) Math.max(0, sick) * Config.HOSPITAL_CURE_COST.get();
    }

    /**
     * The window's state. Keys: {@code pos}, {@code hut}, {@code level}, {@code notice}, then by hut:
     * <ul>
     * <li>composter: {@code taken}, {@code made} (last cycle), {@code users} (name, stock), {@code warehouse} (compost there);</li>
     * <li>hospital: {@code sick}, {@code remedies} (sick whose remedy the warehouse has in surplus), {@code byCare},
     * {@code byRemedy}, {@code cost} (to cure all), {@code money} (treasury and purse);</li>
     * <li>school, library: {@code percent} (its own bonus), {@code fed}, {@code spare} (paper or books in surplus),
     * {@code town} (the town's whole bonus).</li>
     * </ul>
     */
    public static CompoundTag state(final ServerPlayer player, final IBuilding building, @Nullable final String notice)
    {
        final IColony colony = building.getColony();
        final String hut = Huts.id(building);
        final CompoundTag tag = new CompoundTag();
        tag.putLong("pos", building.getPosition().asLong());
        tag.putString("hut", hut);
        tag.putInt("level", building.getBuildingLevel());
        tag.putString("notice", notice == null ? "" : notice);
        tag.putBoolean("staffed", Huts.staffed(building));
        tag.putInt("cycle", Config.PRODUCTION_SECONDS.get());
        tag.putInt("intake", Config.CRAFT_SURPLUS_PER_LEVEL.get());
        final IItemHandler racks = CrateStores.warehouseRacks(colony);
        switch (hut)
        {
            case ServiceHuts.COMPOSTER -> {
                final int[] last = ServiceHuts.lastCompost(building);
                tag.putInt("taken", last[0]);
                tag.putInt("made", last[1]);
                final ListTag users = new ListTag();
                for (final IBuilding user : ServiceHuts.compostUsers(colony))
                {
                    final CompoundTag row = new CompoundTag();
                    row.putBoolean("farm", Huts.FARMER.equals(Huts.id(user)));
                    row.putInt("stock", ServiceHuts.compostOf(user));
                    users.add(row);
                }
                tag.put("users", users);
                tag.putInt("warehouse", racks == null ? 0 : InventoryUtils.getItemCountInItemHandler(racks, ModItems.compost));
            }
            case ServiceHuts.HOSPITAL -> {
                final List<ICitizenData> sick = ServiceHuts.sick(colony);
                tag.putInt("sick", sick.size());
                tag.putInt("remedies", racks == null ? 0
                  : (int) sick.stream().filter(citizen -> ServiceHuts.remedyInSurplus(racks, citizen.getCitizenDiseaseHandler().getDisease())).count());
                final int[] cured = ServiceHuts.cured(building);
                tag.putInt("byCare", cured[0]);
                tag.putInt("byRemedy", cured[1]);
                tag.putLong("cost", cureAllCost(sick.size()));
                tag.putLong("money", TreasuryPayment.available(player, colony));
            }
            default -> {
                tag.putInt("percent", ServiceHuts.xpPercent(building));
                tag.putBoolean("fed", ServiceHuts.fed(building));
                tag.putInt("spare", racks == null ? 0 : ServiceHuts.spare(racks, ServiceHuts.SCHOOL.equals(hut) ? Items.PAPER : Items.BOOK));
                tag.putInt("town", ServiceHuts.xpPercent(colony));
            }
        }
        return tag;
    }
}
