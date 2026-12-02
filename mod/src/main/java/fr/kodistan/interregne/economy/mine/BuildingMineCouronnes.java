package fr.kodistan.interregne.economy.mine;

import com.ldtteam.blockui.views.BOWindow;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.core.client.gui.huts.WindowHutWorkerModulePlaceholder;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import com.minecolonies.core.colony.buildings.views.AbstractBuildingView;
import fr.kodistan.interregne.economy.RegionalBank;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.production.HutProduction;
import fr.kodistan.interregne.production.Huts;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.NotNull;

/**
 * The Mine à couronnes: a hut with one miner that piles up Couronnes on its own, like a Clash of Clans gold mine. The
 * gold stays in the mine (saved with the building, capped by its level) until a member collects it into the colony
 * treasury from the hut window; meanwhile heaps of gold grow in its ore bin ({@link MinePiles}).
 */
public class BuildingMineCouronnes extends AbstractBuilding
{
    public static final String SCHEMATIC = "mine";

    private static final String TAG_STOCK = "interregneStock";

    /**
     * Thousandths of a Couronne.
     */
    private long stockMilli;

    /**
     * What the gold heaps show now, to lay them again only when it changes (-1: not laid since the server started).
     */
    int shownHeaps = -1;
    int shownLevel = -1;

    /**
     * Whether the hut window last heard of an assault on the colony, to send it again when that changes.
     */
    boolean shownAssault;

    public BuildingMineCouronnes(@NotNull final IColony colony, final BlockPos pos)
    {
        super(colony, pos);
    }

    @NotNull
    @Override
    public String getSchematicName()
    {
        return SCHEMATIC;
    }

    @Override
    public int getMaxBuildingLevel()
    {
        return MineTuning.MAX_LEVEL;
    }

    public long stockMilli()
    {
        return stockMilli;
    }

    /**
     * Whole Couronnes in the mine.
     */
    public long stock()
    {
        return stockMilli / MineTuning.MILLI;
    }

    public long cap()
    {
        return MineTuning.stockCap(getBuildingLevel());
    }

    public void setStockMilli(final long value)
    {
        final long before = stock();
        stockMilli = Math.max(0, value);
        if (stock() != before)
        {
            markDirty();
        }
    }

    /**
     * Built, staffed and standing: an assault's ruin produces nothing until it is rebuilt.
     */
    public boolean producing()
    {
        return Huts.staffed(this) && !ruined();
    }

    public boolean ruined()
    {
        return getColony().getWorld() instanceof ServerLevel level && WarAssaults.isRuined(level, getPosition());
    }

    @Override
    public void deserializeNBT(@NotNull final HolderLookup.Provider provider, final CompoundTag compound)
    {
        super.deserializeNBT(provider, compound);
        stockMilli = Math.max(0, compound.getLong(TAG_STOCK));
    }

    @Override
    public CompoundTag serializeNBT(@NotNull final HolderLookup.Provider provider)
    {
        final CompoundTag compound = super.serializeNBT(provider);
        compound.putLong(TAG_STOCK, stockMilli);
        return compound;
    }

    @Override
    public void onUpgradeComplete(final int newLevel)
    {
        super.onUpgradeComplete(newLevel);
        // The builder lays the new level over the bin: lay the heaps again
        shownHeaps = -1;
    }

    @Override
    public void onDestroyed()
    {
        if (getColony().getWorld() instanceof ServerLevel level)
        {
            MinePiles.clear(level, this);
        }
        super.onDestroyed();
    }

    /**
     * After MineColonies' own data: the stock, what the mine makes now and what the treasury can take, for the hut window.
     */
    @Override
    public void serializeToView(@NotNull final RegistryFriendlyByteBuf buf, final boolean fullSync)
    {
        super.serializeToView(buf, fullSync);
        buf.writeLong(stockMilli);
        buf.writeLong(cap());
        buf.writeInt(MineTuning.ratePerHour(getBuildingLevel()));
        buf.writeDouble(HutProduction.slowdown(this));
        buf.writeBoolean(Huts.staffed(this));
        buf.writeBoolean(ruined());
        final boolean bank = RegionalBank.of(getColony()) != null;
        buf.writeBoolean(bank);
        buf.writeLong(getColony().getWorld() != null && getColony().getWorld().getServer() != null
                        ? RegionalTreasury.get(getColony().getWorld().getServer()).capacity(getColony()) : 0);
        buf.writeBoolean(WarAssaults.hasAssault(getColony()));
    }

    public static class View extends AbstractBuildingView
    {
        private long stockMilli;
        private long cap;
        private int ratePerHour;
        private double slowdown = 1.0;
        private boolean staffed;
        private boolean ruined;
        private boolean bank;
        private long treasuryCapacity;
        private boolean assault;

        public View(final IColonyView colony, final BlockPos pos)
        {
            super(colony, pos);
        }

        @Override
        public void deserialize(@NotNull final RegistryFriendlyByteBuf buf)
        {
            super.deserialize(buf);
            stockMilli = buf.readLong();
            cap = buf.readLong();
            ratePerHour = buf.readInt();
            slowdown = buf.readDouble();
            staffed = buf.readBoolean();
            ruined = buf.readBoolean();
            bank = buf.readBoolean();
            treasuryCapacity = buf.readLong();
            assault = buf.readBoolean();
        }

        public long stock()
        {
            return stockMilli / MineTuning.MILLI;
        }

        public long cap()
        {
            return cap;
        }

        public int ratePerHour()
        {
            return ratePerHour;
        }

        public double slowdown()
        {
            return slowdown;
        }

        public boolean staffed()
        {
            return staffed;
        }

        public boolean ruined()
        {
            return ruined;
        }

        public boolean bank()
        {
            return bank;
        }

        public long treasuryCapacity()
        {
            return treasuryCapacity;
        }

        /**
         * An assault runs on the colony: the gold cannot be collected until it ends (MineTuning.COLLECT_DURING_ASSAULT).
         */
        public boolean assault()
        {
            return assault;
        }

        /**
         * Fake figures for UiShot, never refreshed.
         */
        public void preview(final long stock, final long cap, final int rate, final double slowdown, final boolean staffed, final boolean bank,
          final long treasuryCapacity)
        {
            this.stockMilli = stock * MineTuning.MILLI;
            this.cap = cap;
            this.ratePerHour = rate;
            this.slowdown = slowdown;
            this.staffed = staffed;
            this.bank = bank;
            this.treasuryCapacity = treasuryCapacity;
        }

        @NotNull
        @Override
        public BOWindow getWindow()
        {
            // Replaced by our hut window (BOWindowMixin): a worker placeholder, the miner is hired there
            return new WindowHutWorkerModulePlaceholder<>(this);
        }
    }
}
