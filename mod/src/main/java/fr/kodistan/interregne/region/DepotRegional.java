package fr.kodistan.interregne.region;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.permissions.Action;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.OpenComptoirPayload;
import fr.kodistan.interregne.network.RegionActionPayload;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * What the Dépôt Régional does once built: one per colony, it produces the colony's crate on its own into its reserve,
 * which members cash into the warehouse ({@link DepotCollect}) or take into their inventory. Its level is the
 * building's, raised by a builder.
 */
public final class DepotRegional
{
    public static final int MAX_LEVEL = BuildingDepotRegional.MAX_LEVEL;

    private static final double REACH_SQ = 8 * 8;

    /**
     * The fiche shows the warehouse's room up to this; beyond, it changes nothing to what a cash sends.
     */
    private static final int MAX_ROOM = 9_999;

    private DepotRegional()
    {
    }

    /**
     * The colony's built Dépôt (the highest, should a second one exist), or null while there is none.
     */
    @Nullable
    public static BuildingDepotRegional of(final IColony colony)
    {
        BuildingDepotRegional best = null;
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building instanceof BuildingDepotRegional depot && depot.getBuildingLevel() > 0
                  && (best == null || depot.getBuildingLevel() > best.getBuildingLevel()))
            {
                best = depot;
            }
        }
        return best;
    }

    /**
     * The colony whose Dépôt stands here.
     */
    @Nullable
    public static IColony ownerOf(final ServerLevel level, final BlockPos pos)
    {
        for (final IColony colony : IColonyManager.getInstance().getColonies(level))
        {
            final BuildingDepotRegional depot = of(colony);
            if (depot != null && pos.equals(depot.getPosition()))
            {
                return colony;
            }
        }
        return null;
    }

    /**
     * Opens the window of the Dépôt at this position, for a player allowed to use the colony's huts.
     */
    public static void open(final ServerPlayer player, final BlockPos pos)
    {
        final ServerLevel level = player.serverLevel();
        final IColony colony = ownerOf(level, pos);
        if (colony == null)
        {
            // A colony has one depot, the highest: another one standing here is a duplicate, not an unbuilt depot
            final IColony here = com.minecolonies.api.colony.IColonyManager.getInstance().getIColony(level, pos);
            final BuildingDepotRegional active = here == null ? null : of(here);
            player.sendSystemMessage(Component.literal(active == null
              ? "Ce dépôt n'est pas encore construit : il produira dès que le bâtisseur aura fini."
              : "Une colonie n'a qu'un dépôt : celui de " + here.getName() + " est en " + active.getPosition().toShortString() + ". Celui-ci est en trop, tu peux le démolir.")
                                       .withStyle(ChatFormatting.GRAY));
        }
        else if (!colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS))
        {
            final Crate crate = RegionData.get(player.server).regionOf(colony);
            player.sendSystemMessage(Component.literal("Dépôt de " + colony.getName() + (crate == null ? "." : ", " + crate.regionName() + "."))
                                       .withStyle(ChatFormatting.GRAY));
        }
        else
        {
            sendWindow(player, colony, pos);
            level.playSound(null, pos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.5F, 1.1F);
        }
    }

    public static void onAction(final RegionActionPayload payload, final ServerPlayer player)
    {
        final ServerLevel level = player.serverLevel();
        // The hut sheet opens from anywhere (hub, citizen sheet); open() checks the permission
        if (payload.action() == RegionActionPayload.COMPTOIR_OPEN)
        {
            open(player, payload.block());
            return;
        }
        if (player.distanceToSqr(payload.block().getCenter()) > REACH_SQ)
        {
            return;
        }
        final IColony colony = ownerOf(level, payload.block());
        if (colony == null || !colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS))
        {
            return;
        }
        final RegionData data = RegionData.get(player.server);
        final RegionData.Comptoir comptoir = data.comptoir(colony);
        final IItemHandler purse = new PlayerMainInvWrapper(player.getInventory());

        if (payload.action() == RegionActionPayload.COMPTOIR_TAKE && comptoir.stock + comptoir.spoilTotal() > 0)
        {
            final Crate crate = data.regionOf(colony);
            final boolean assault = !DepotTuning.CASH_DURING_ASSAULT && WarAssaults.hasAssault(colony);
            final int given = take(comptoir, crate, purse, assault);
            if (assault)
            {
                player.sendSystemMessage(Component.literal(DepotCollect.ASSAULT).withStyle(ChatFormatting.RED));
            }
            else if (given > 0)
            {
                data.touch();
            }
            else if (crate != null || comptoir.spoilTotal() > 0)
            {
                player.sendSystemMessage(Component.literal("Ton inventaire est plein.").withStyle(ChatFormatting.RED));
            }
        }
        sendWindow(player, colony, payload.block());
    }

    /**
     * What {@link #take} answers when an assault forbids it.
     */
    public static final int TAKE_REFUSED = -1;

    /**
     * « Prendre »: the reserve, then the pillaged spoils, into the inventory until it is full. Refused during an assault
     * on the colony, as cashing is ({@link DepotTuning#CASH_DURING_ASSAULT}): otherwise a defender would empty the
     * reserve the moment the assault is announced and leave nothing to pillage.
     *
     * @return how many crates were placed, or {@link #TAKE_REFUSED}.
     */
    public static int take(final RegionData.Comptoir comptoir, @Nullable final Crate crate, final IItemHandler purse, final boolean assault)
    {
        if (assault && !DepotTuning.CASH_DURING_ASSAULT)
        {
            return TAKE_REFUSED;
        }
        int given = 0;
        boolean full = false;
        if (crate != null && comptoir.stock > 0)
        {
            final int placed = give(purse, crate, comptoir.stock);
            comptoir.stock -= placed;
            given += placed;
            full = comptoir.stock > 0;
        }
        // Then the pillaged spoils, which have no other way out but cashing
        final Crate[] types = Crate.values();
        for (int i = 0; i < comptoir.spoils.length && i < types.length && !full; i++)
        {
            if (comptoir.spoils[i] > 0)
            {
                final int placed = give(purse, types[i], comptoir.spoils[i]);
                comptoir.spoils[i] -= placed;
                given += placed;
                full = comptoir.spoils[i] > 0;
            }
        }
        return given;
    }

    /**
     * Put up to {@code count} crates into the inventory, stack by stack, until it is full.
     *
     * @return how many were placed.
     */
    private static int give(final IItemHandler purse, final Crate crate, final int count)
    {
        int given = 0;
        while (given < count)
        {
            final ItemStack stack = crate.stack(Math.min(Crates.STACK_SIZE, count - given));
            final int offered = stack.getCount();
            final int placed = offered - ItemHandlerHelper.insertItemStacked(purse, stack, false).getCount();
            given += placed;
            if (placed < offered)
            {
                break;
            }
        }
        return given;
    }

    /**
     * Sends (or refreshes) the Dépôt's window: the reserve and its cap, the warehouse's reach and room, the carry, the
     * spoils and the assault, everything the fiche and La récolte's result need.
     */
    static void sendWindow(final ServerPlayer player, final IColony colony, final BlockPos pos)
    {
        final RegionData data = RegionData.get(player.server);
        final RegionData.Comptoir comptoir = data.comptoir(colony);
        final Crate crate = data.regionOf(colony);
        final boolean top = comptoir.level >= MAX_LEVEL;
        final int interval = Regions.ticksPerCrate(comptoir.level);
        final int secondsLeft = (int) Math.max(0, (interval - Math.min(comptoir.progress, interval)) / 20);
        final CrateSink sink = CrateStores.sink(colony);
        final byte warehouse = switch (sink.reach())
        {
            case NONE -> OpenComptoirPayload.WAREHOUSE_NONE;
            case UNLOADED -> OpenComptoirPayload.WAREHOUSE_UNLOADED;
            case READY -> OpenComptoirPayload.WAREHOUSE_READY;
        };
        final int room = warehouse == OpenComptoirPayload.WAREHOUSE_READY && crate != null ? Math.min(MAX_ROOM, sink.room(crate)) : 0;
        PacketDistributor.sendToPlayer(player, new OpenComptoirPayload(pos, colony.getName(), crate == null ? "" : crate.id(), comptoir.level,
          Regions.secondsPerCrate(comptoir.level), top ? 0 : Regions.secondsPerCrate(comptoir.level + 1), top ? -1 : -2,
          comptoir.stock, Regions.reserveCap(comptoir.level), top ? -1 : Regions.reserveCap(comptoir.level + 1), warehouse, room, comptoir.carryMilli,
          comptoir.spoils.clone(), WarAssaults.hasAssault(colony), secondsLeft, Wallet.value(new PlayerMainInvWrapper(player.getInventory()))));
    }
}
