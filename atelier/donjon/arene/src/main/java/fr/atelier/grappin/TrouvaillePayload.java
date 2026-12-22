// [claude-build] Trouvaille, serveur -> joueurs proches : tel joueur commence une trouvaille (avec l'objet qu'il montrera), leve l'objet, ou a fini.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record TrouvaillePayload(int idEntite, BlockPos coffre, ItemStack objet, int etape) implements CustomPacketPayload {
    public static final int DEBUT = 0, LEVER = 1, FIN = 2;
    public static final Type<TrouvaillePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "trouvaille"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrouvaillePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TrouvaillePayload::idEntite,
            BlockPos.STREAM_CODEC, TrouvaillePayload::coffre,
            ItemStack.OPTIONAL_STREAM_CODEC, TrouvaillePayload::objet,
            ByteBufCodecs.VAR_INT, TrouvaillePayload::etape,
            TrouvaillePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void traiter(TrouvaillePayload message, IPayloadContext contexte) {
        if (FMLEnvironment.dist.isClient()) {
            contexte.enqueueWork(() -> TrouvailleClient.recevoir(message));
        }
    }
}
