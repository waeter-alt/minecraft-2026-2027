// [claude-build] Clic gauche sur une roue a aubes, du client (RoueClic) au serveur, qui reverifie tout (RoueAubes.cliquer).
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record RoueClicPayload(BlockPos pos) implements CustomPacketPayload {
    public static final Type<RoueClicPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "roue_clic"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RoueClicPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, RoueClicPayload::pos,
            RoueClicPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void traiter(RoueClicPayload message, IPayloadContext contexte) {
        contexte.enqueueWork(() -> RoueAubes.cliquer(contexte.player(), message.pos()));
    }
}
