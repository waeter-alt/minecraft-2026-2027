package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Server to client: the casino's window, opened by a right-click on the croupier ({@code game} 0, with the prizes to show)
 * or answering a spin ({@code game} 1 or 2: the three reels, or the pocket the ball stopped in, what was staked and what
 * came back, the jackpot item if one fell). {@code ok} is false for a refusal, with the reason in {@code notice}.
 */
public record CasinoStatePayload(int entity, String name, int game, int[] reels, int number, long stake, long payout, String notice, boolean ok,
                                 ItemStack jackpot, List<ItemStack> prizes) implements CustomPacketPayload
{
    public static final Type<CasinoStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_casino_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CasinoStatePayload> STREAM_CODEC = StreamCodec.of(CasinoStatePayload::write, CasinoStatePayload::read);

    private static void write(final RegistryFriendlyByteBuf buf, final CasinoStatePayload p)
    {
        buf.writeVarInt(p.entity);
        buf.writeUtf(p.name);
        buf.writeVarInt(p.game);
        buf.writeVarIntArray(p.reels);
        buf.writeVarInt(p.number);
        buf.writeVarLong(p.stake);
        buf.writeVarLong(p.payout);
        buf.writeUtf(p.notice);
        buf.writeBoolean(p.ok);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.jackpot);
        ItemStack.OPTIONAL_LIST_STREAM_CODEC.encode(buf, p.prizes);
    }

    private static CasinoStatePayload read(final RegistryFriendlyByteBuf buf)
    {
        final int entity = buf.readVarInt();
        final String name = buf.readUtf();
        final int game = buf.readVarInt();
        final int[] reels = buf.readVarIntArray();
        final int number = buf.readVarInt();
        final long stake = buf.readVarLong();
        final long payout = buf.readVarLong();
        final String notice = buf.readUtf();
        final boolean ok = buf.readBoolean();
        final ItemStack jackpot = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
        final List<ItemStack> prizes = ItemStack.OPTIONAL_LIST_STREAM_CODEC.decode(buf);
        return new CasinoStatePayload(entity, name, game, reels, number, stake, payout, notice, ok, jackpot, prizes);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
