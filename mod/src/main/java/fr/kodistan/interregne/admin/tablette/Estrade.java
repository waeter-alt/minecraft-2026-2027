package fr.kodistan.interregne.admin.tablette;

import fr.kodistan.interregne.cite.kit.KitFacingBlock;
import fr.kodistan.interregne.cite.kit.KitSeatBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The stands of « Public assis »: a box set from the tablet by two corners where the admin stood. Every seat in it is a
 * kit bench ({@link KitSeatBlock}) or a bottom stair with room above, filled from the lowest row up.
 */
public final class Estrade extends SavedData
{
    private static final String NAME = "interregne_estrade";
    /** Widest box, in blocks, on each horizontal side, and highest: one scan stays cheap. */
    public static final int MAX_LARGEUR = 64;
    public static final int MAX_HAUTEUR = 24;

    /** A seat, and the side its spectator faces (null when the block does not say). */
    public record Seat(BlockPos pos, @Nullable Direction front)
    {
    }

    @Nullable
    private ResourceKey<Level> dimension;
    @Nullable
    private BlockPos a;
    @Nullable
    private BlockPos b;
    /** Seats found when the box was last set or used, -1 without a whole box. */
    private int seatCount = -1;

    public static Estrade get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Estrade::new, Estrade::load, null), NAME);
    }

    /**
     * Sets corner 0 or 1 where the admin stands. Corner 0 starts a new box (corner 1 forgotten).
     *
     * @return null when the box is fine (or not whole yet), else why it is refused
     */
    @Nullable
    public String setCorner(final ServerLevel level, final int corner, final BlockPos at)
    {
        if (corner == 0 || dimension == null || !dimension.equals(level.dimension()))
        {
            dimension = level.dimension();
            a = at.immutable();
            b = null;
            seatCount = -1;
            setDirty();
            return null;
        }
        if (a == null)
        {
            a = at.immutable();
            setDirty();
            return null;
        }
        if (Math.abs(a.getX() - at.getX()) + 1 > MAX_LARGEUR || Math.abs(a.getZ() - at.getZ()) + 1 > MAX_LARGEUR
            || Math.abs(a.getY() - at.getY()) + 1 > MAX_HAUTEUR)
        {
            return "Estrade trop grande : " + MAX_LARGEUR + " × " + MAX_LARGEUR + " blocs au sol et " + MAX_HAUTEUR + " de haut au plus.";
        }
        b = at.immutable();
        seatCount = seats(level).size();
        setDirty();
        return null;
    }

    public boolean whole()
    {
        return dimension != null && a != null && b != null;
    }

    @Nullable
    public ResourceKey<Level> dimension()
    {
        return dimension;
    }

    public int seatCount()
    {
        return seatCount;
    }

    /** Every seat of the box, lowest row first. Empty without a whole box. */
    public List<Seat> seats(final ServerLevel level)
    {
        final List<Seat> seats = new ArrayList<>();
        if (!whole() || !level.dimension().equals(dimension))
        {
            return seats;
        }
        // The admin stood on the step (inside the stair block) or on top of a full block: one block of margin each way
        final BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()) - 1, Math.min(a.getZ(), b.getZ()));
        final BlockPos max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()) + 1, Math.max(a.getZ(), b.getZ()));
        for (final BlockPos pos : BlockPos.betweenClosed(min, max))
        {
            final Seat seat = seatAt(level, pos);
            if (seat != null)
            {
                seats.add(seat);
            }
        }
        seats.sort(Comparator.comparingInt((Seat s) -> s.pos().getY()).thenComparingInt(s -> s.pos().getZ()).thenComparingInt(s -> s.pos().getX()));
        if (seatCount != seats.size())
        {
            seatCount = seats.size();
            setDirty();
        }
        return seats;
    }

    @Nullable
    public static Seat seatAt(final ServerLevel level, final BlockPos pos)
    {
        final BlockState state = level.getBlockState(pos);
        final Direction front;
        if (state.getBlock() instanceof KitSeatBlock)
        {
            front = state.getValue(KitFacingBlock.FACING);
        }
        else if (state.getBlock() instanceof StairBlock && state.getValue(StairBlock.HALF) == Half.BOTTOM)
        {
            front = state.getValue(StairBlock.FACING).getOpposite();
        }
        else
        {
            return null;
        }
        final BlockPos above = pos.above();
        if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty())
        {
            return null;
        }
        return new Seat(pos.immutable(), front);
    }

    private static Estrade load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final Estrade estrade = new Estrade();
        if (tag.contains("dim"))
        {
            estrade.dimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("dim")));
            estrade.a = NbtUtils.readBlockPos(tag, "a").orElse(null);
            estrade.b = NbtUtils.readBlockPos(tag, "b").orElse(null);
            estrade.seatCount = tag.getInt("seats");
        }
        return estrade;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        if (dimension != null)
        {
            tag.putString("dim", dimension.location().toString());
            if (a != null)
            {
                tag.put("a", NbtUtils.writeBlockPos(a));
            }
            if (b != null)
            {
                tag.put("b", NbtUtils.writeBlockPos(b));
            }
            tag.putInt("seats", seatCount);
        }
        return tag;
    }
}
