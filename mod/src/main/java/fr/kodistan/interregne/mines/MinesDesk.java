package fr.kodistan.interregne.mines;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.production.Huts;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

/**
 * The server side of the mines' hut windows: their choices, the Nether departure, and the state sent back.
 */
public final class MinesDesk
{
    private MinesDesk()
    {
    }

    public static void onAction(final MineActionPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(payload.colony(), player.server.overworld());
        if (colony == null || !colony.getPermissions().isColonyMember(player))
        {
            return;
        }
        final IBuilding building = colony.getBuildingManager().getBuilding(payload.hut());
        if (building == null)
        {
            return;
        }
        final String id = Huts.id(building);
        if (!MineWaste.isMine(id) && !MineWaste.isQuarry(id) && !MineWaste.NETHER.equals(id))
        {
            return;
        }
        String notice = null;
        if (payload.action() != MineActionPayload.OPEN)
        {
            final MinesData.HutSettings settings = MinesData.get(building);
            switch (payload.action())
            {
                case MineActionPayload.ORE -> settings.ore = OreTarget.of(payload.value());
                case MineActionPayload.KEEP -> settings.keepWaste = payload.value() == 1;
                case MineActionPayload.QUARRY_ITEM -> {
                    if (MineWaste.STONE.stream().anyMatch(item -> MineWaste.key(item).equals(payload.item())))
                    {
                        if (payload.value() == 1)
                        {
                            settings.discarded.remove(payload.item());
                        }
                        else
                        {
                            settings.discarded.add(payload.item());
                        }
                    }
                }
                case MineActionPayload.DESTINATION -> settings.destination = NetherDestination.of(payload.value());
                case MineActionPayload.DEPART -> notice = NetherExpeditions.depart(building, settings.destination);
                default -> {
                }
            }
            MinesData.changed();
        }
        PacketDistributor.sendToPlayer(player, new MineStatePayload(state(player, building, notice)));
    }

    /**
     * What the hut window shows. Read on the client by {@code client/hut/MinesBody}.
     */
    public static CompoundTag state(final ServerPlayer player, final IBuilding building, @Nullable final String notice)
    {
        final MinesData.HutSettings settings = MinesData.peek(building) == null ? new MinesData.HutSettings() : MinesData.get(building);
        final String id = Huts.id(building);
        final CompoundTag tag = new CompoundTag();
        tag.putInt("colony", building.getColony().getID());
        tag.putLong("pos", building.getPosition().asLong());
        tag.putString("hut", id);
        tag.putInt("level", building.getBuildingLevel());
        tag.putInt("ore", settings.ore.ordinal());
        tag.putBoolean("keep", settings.keepWaste);
        final ListTag discarded = new ListTag();
        settings.discarded.forEach(item -> discarded.add(StringTag.valueOf(item)));
        tag.put("discarded", discarded);
        tag.putInt("pending", settings.pendingCount());
        if (MineWaste.isMine(id))
        {
            final Integer depth = MinerSimulation.workingDepth(building);
            if (depth != null)
            {
                tag.putInt("depth", depth);
            }
        }
        if (MineWaste.NETHER.equals(id))
        {
            tag.putInt("destination", settings.destination.ordinal());
            final long now = player.server.overworld().getGameTime();
            if (settings.returnAt > 0)
            {
                tag.putInt("away", settings.away.ordinal());
                tag.putInt("remaining", (int) Math.max(0, (settings.returnAt - now) / 20));
                tag.putInt("total", (int) Math.max(1, (settings.returnAt - settings.departedAt) / 20));
            }
            final NetherExpeditions.Kit kit = NetherExpeditions.kit(building, settings.destination);
            tag.putInt("food", kit.food());
            tag.putInt("foodNeeded", kit.foodNeeded());
            final int[] armor = new int[kit.armor().length];
            for (int i = 0; i < armor.length; i++)
            {
                armor[i] = kit.armor()[i].ordinal();
            }
            tag.putIntArray("armor", armor);
            tag.putInt("risk", (int) Math.round(settings.destination.riskWith(kit.armorPoints()) * 100));
            final String refusal = NetherExpeditions.refusal(building, settings, settings.destination);
            if (refusal != null)
            {
                tag.putString("refusal", refusal);
            }
            if (settings.lastDestination != null)
            {
                tag.putInt("lastDestination", settings.lastDestination.ordinal());
                tag.putBoolean("lastWounded", settings.lastWounded);
                final ListTag loot = new ListTag();
                for (final ItemStack stack : settings.lastLoot)
                {
                    loot.add(stack.save(player.registryAccess()));
                }
                tag.put("lastLoot", loot);
            }
        }
        if (notice != null)
        {
            tag.putString("notice", notice);
        }
        return tag;
    }
}
