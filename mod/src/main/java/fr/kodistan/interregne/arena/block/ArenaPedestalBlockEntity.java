package fr.kodistan.interregne.arena.block;

import fr.kodistan.interregne.arena.ArenaPickupParts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a pedestal shows (mod/docs/mode-pvp.md, 5.1): nothing more. The server's state ({@code ArenaPickups}) sets it
 * on each change (a pickup, a return, a golden pedestal), never every tick; the client counts the ring down from the
 * moment it received it.
 */
public final class ArenaPedestalBlockEntity extends BlockEntity
{
    /** An item id, {@code bonus:<type>} for a bonus, empty for nothing at all. */
    private String display = "";
    /** RGB of the rarity: the beam and the ring. */
    private int color = 0xFFFFFF;
    /** Ticks before it comes back, 0 when it is there. */
    private int remaining;
    private int total;
    private boolean golden;
    /** Client only: the client's game time when {@link #remaining} arrived. */
    private long receivedAt;

    public ArenaPedestalBlockEntity(final BlockPos pos, final BlockState state)
    {
        super(ArenaPickupParts.PEDESTAL_ENTITY.get(), pos, state);
    }

    public String display()
    {
        return display;
    }

    public int color()
    {
        return color;
    }

    public int remaining()
    {
        return remaining;
    }

    public int total()
    {
        return total;
    }

    public boolean golden()
    {
        return golden;
    }

    public long receivedAt()
    {
        return receivedAt;
    }

    /** Whether something waits on it now. */
    public boolean full()
    {
        return remaining <= 0 && !display.isEmpty();
    }

    /**
     * Server: what it shows now; sent to the players around when it changed.
     *
     * @return whether it changed
     */
    public boolean show(final String display, final int color, final int remaining, final int total, final boolean golden)
    {
        if (this.display.equals(display) && this.color == color && this.remaining == remaining && this.total == total && this.golden == golden)
        {
            return false;
        }
        this.display = display;
        this.color = color;
        this.remaining = remaining;
        this.total = total;
        this.golden = golden;
        setChanged();
        if (level != null && !level.isClientSide)
        {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
        return true;
    }

    @Override
    protected void saveAdditional(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        super.saveAdditional(tag, registries);
        tag.putString("display", display);
        tag.putInt("color", color);
        tag.putInt("remaining", remaining);
        tag.putInt("total", total);
        tag.putBoolean("golden", golden);
    }

    @Override
    protected void loadAdditional(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        super.loadAdditional(tag, registries);
        display = tag.getString("display");
        color = tag.contains("color") ? tag.getInt("color") : 0xFFFFFF;
        remaining = tag.getInt("remaining");
        total = tag.getInt("total");
        golden = tag.getBoolean("golden");
        if (level != null && level.isClientSide)
        {
            receivedAt = level.getGameTime();
        }
    }

    @Override
    public CompoundTag getUpdateTag(final HolderLookup.Provider registries)
    {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket()
    {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
