package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.network.ColonyColorsPayload;
import fr.kodistan.interregne.network.MagicTransferPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dev-only, for {@link ReseauBanc}'s pictures: cities that do not exist, told to one player only, to see the circles in
 * every city color, or two cities side by side. Nothing is saved, no goods move.
 */
final class PlancheCouleurs
{
    private static final int FIRST = 900_000;

    private PlancheCouleurs()
    {
    }

    /** @return the huts left to the real city. */
    static List<IBuilding> run(final int mode, final long ticks, final ServerPlayer player, final IColony colony, final BlockPos warehouse, final List<IBuilding> huts)
    {
        if (mode == 0)
        {
            return huts;
        }
        if (ticks % 100 == 1)
        {
            final Map<Integer, Integer> colors = new HashMap<>(Map.of(colony.getID(), ColonyColors.rgb(colony)));
            for (int i = 0; i < ColonyColors.PALETTE.length; i++)
            {
                colors.put(FIRST + i, ColonyColors.PALETTE[i]);
            }
            PacketDistributor.sendToPlayer(player, new ColonyColorsPayload(colors, Map.of()));
        }
        if (mode == 1)
        {
            for (int i = 0; i < ColonyColors.PALETTE.length && ticks % 60 == 2; i++)
            {
                // Four rows of five, the first color top left; without a building the circle opens 9 blocks over the position
                final BlockPos pos = warehouse.offset(65 - (i % 5 - 2) * 8, 2 + 25 - i / 5 * 6 - 9, 112 + 24);
                PacketDistributor.sendToPlayer(player, new MagicTransferPayload(FIRST + i, pos, pos, MagicTransferPayload.NONE, 0, List.of(new ItemStack(Items.BREAD, 2))));
            }
            return List.of();
        }
        final List<IBuilding> sorted = huts.stream().sorted(Comparator.comparingDouble((IBuilding hut) -> hut.getPosition().getX())).toList();
        final List<IBuilding> other = sorted.subList(sorted.size() / 2, sorted.size());
        if (ticks % 40 == 2 && other.size() > 1)
        {
            final BlockPos heart = other.get(other.size() / 2).getPosition();
            final BlockPos hut = other.get((int) (ticks / 40 * 4 % other.size())).getPosition();
            if (!hut.equals(heart))
            {
                PacketDistributor.sendToPlayer(player, new MagicTransferPayload(FIRST + opposite(ColonyColors.rgb(colony)), hut, heart, MagicTransferPayload.TO, 0,
                  List.of(new ItemStack(Items.OAK_LOG, 12), new ItemStack(Items.BREAD, 3))));
            }
        }
        return sorted.subList(0, sorted.size() / 2);
    }

    private static int opposite(final int rgb)
    {
        int best = 0;
        int far = -1;
        for (int i = 0; i < ColonyColors.PALETTE.length; i++)
        {
            int distance = 0;
            for (int shift = 0; shift <= 16; shift += 8)
            {
                distance += Math.abs((ColonyColors.PALETTE[i] >> shift & 0xFF) - (rgb >> shift & 0xFF));
            }
            if (distance > far)
            {
                far = distance;
                best = i;
            }
        }
        return best;
    }
}
