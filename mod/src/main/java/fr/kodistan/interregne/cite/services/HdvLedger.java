package fr.kodistan.interregne.cite.services;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.time.LocalDate;

/**
 * The Hôtel des Ventes' book for the Intendants' /admin: what the Empire bought (at the counter and by caravan) and
 * resold today, real calendar day, and the margin the resales brought to the imperial Treasury. A new day starts from zero.
 */
public final class HdvLedger extends SavedData
{
    private static final String NAME = "interregne_hdv_registre";

    /** Today's figures. */
    public record Day(String date, long boughtUnits, long boughtPaid, long soldUnits, long soldTaken, long margin)
    {
    }

    private String date = "";
    private long boughtUnits;
    private long boughtPaid;
    private long soldUnits;
    private long soldTaken;
    private long margin;

    public static HdvLedger get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(HdvLedger::new, HdvLedger::load, null), NAME);
    }

    private void roll()
    {
        final String today = LocalDate.now().toString();
        if (!today.equals(date))
        {
            date = today;
            boughtUnits = 0;
            boughtPaid = 0;
            soldUnits = 0;
            soldTaken = 0;
            margin = 0;
            setDirty();
        }
    }

    /** The Empire bought {@code units} objects for {@code paid} Couronnes. */
    public void bought(final long units, final long paid)
    {
        roll();
        boughtUnits += units;
        boughtPaid += paid;
        setDirty();
    }

    /** The Empire resold one object for {@code price}, {@code margin} of it above what it had paid. */
    public void sold(final long price, final long margin)
    {
        roll();
        soldUnits++;
        soldTaken += price;
        this.margin += margin;
        setDirty();
    }

    public Day today()
    {
        roll();
        return new Day(date, boughtUnits, boughtPaid, soldUnits, soldTaken, margin);
    }

    public static HdvLedger load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final HdvLedger ledger = new HdvLedger();
        ledger.date = tag.getString("date");
        ledger.boughtUnits = tag.getLong("boughtUnits");
        ledger.boughtPaid = tag.getLong("boughtPaid");
        ledger.soldUnits = tag.getLong("soldUnits");
        ledger.soldTaken = tag.getLong("soldTaken");
        ledger.margin = tag.getLong("margin");
        return ledger;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        tag.putString("date", date);
        tag.putLong("boughtUnits", boughtUnits);
        tag.putLong("boughtPaid", boughtPaid);
        tag.putLong("soldUnits", soldUnits);
        tag.putLong("soldTaken", soldTaken);
        tag.putLong("margin", margin);
        return tag;
    }
}
