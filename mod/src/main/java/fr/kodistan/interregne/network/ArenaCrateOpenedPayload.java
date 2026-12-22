package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Server to the player who just opened an airdrop crate: the item is already in their inventory, this only plays the
 * one-second reveal (mod/docs/mode-pvp.md, 5.7).
 *
 * @param reward what they got
 * @param decoys what passes on the wheel before it, drawn from the crates' real rewards
 */
public record ArenaCrateOpenedPayload(ItemStack reward, List<ItemStack> decoys) implements CustomPacketPayload
{
    public static final Type<ArenaCrateOpenedPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_crate_opened"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ArenaCrateOpenedPayload> STREAM_CODEC = StreamCodec.composite(
      ItemStack.STREAM_CODEC, ArenaCrateOpenedPayload::reward,
      ItemStack.OPTIONAL_LIST_STREAM_CODEC, ArenaCrateOpenedPayload::decoys,
      ArenaCrateOpenedPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
