package fr.kodistan.interregne.cite.services;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.network.Net;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Markings;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * The stables' own coats. A horse of the écuries stays a vanilla horse (nothing new in the save but one string in its
 * NeoForge data): {@link #KEY} names its coat, the client draws textures/entity/cheval/&lt;coat&gt;.png over it. The
 * coats go to the horses of {@code SudShops.HORSES} by rank (the first coat to the first horse on sale). The horses the city generator puts in the boxes and the paddocks get theirs
 * from their marker key when they join the world.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Robes
{
    public static final String KEY = "interregne_robe";

    /** The five coats, one per horse of {@code SudShops.HORSES}, in the same order. */
    public static final List<String> COATS = List.of("roncin", "alezan", "palefroi", "destrier", "parade");

    /** Paddock horses of the écuries (Ecuries: pre-ouest-1, pre-ouest-2, pre-est-1, pre-est-2): the cheaper coats. */
    private static final Map<String, String> PADDOCK = Map.of("pre-ouest-1", "roncin", "pre-ouest-2", "alezan", "pre-est-1", "palefroi", "pre-est-2", "roncin");

    public record RobePayload(int entity, String coat) implements CustomPacketPayload
    {
        public static final Type<RobePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_robe"));

        public static final StreamCodec<RegistryFriendlyByteBuf, RobePayload> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.VAR_INT, RobePayload::entity, ByteBufCodecs.STRING_UTF8, RobePayload::coat, RobePayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    private Robes()
    {
    }

    static void register(final PayloadRegistrar r)
    {
        Net.toClient(r, RobePayload.TYPE, RobePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.cite.RobeLayer.receive(p.entity(), p.coat()));
    }

    /**
     * Gives the horse this coat. The vanilla markings are taken off: they are drawn translucent over everything and would
     * show through the coat. Call before the horse is added to the world (the coat goes out when a player starts seeing it).
     */
    public static void dress(final Horse horse, final String coat)
    {
        horse.getPersistentData().putString(KEY, coat);
        if (horse.getMarkings() != Markings.NONE)
        {
            // No public setter for the markings: round-trip the saved form, so tameness, owner and saddle are kept
            final CompoundTag look = new CompoundTag();
            horse.addAdditionalSaveData(look);
            look.putInt("Variant", horse.getVariant().getId() & 255);
            horse.readAdditionalSaveData(look);
        }
    }

    @Nullable
    public static String coat(final Horse horse)
    {
        final String coat = horse.getPersistentData().getString(KEY);
        return coat.isEmpty() ? null : coat;
    }

    /** The coat a generated écuries horse wears, from its marker key ("&lt;site&gt;/cheval-&lt;z&gt;", "&lt;site&gt;/pre-est-1"), or null. */
    @Nullable
    public static String coatForMarker(final String key)
    {
        final String name = key.substring(key.lastIndexOf('/') + 1);
        if (name.startsWith("cheval-"))
        {
            try
            {
                // The five boxes are at z 4, 8, 12, 16, 20 of the écuries, the horses on sale in their order
                final int index = (Integer.parseInt(name.substring("cheval-".length())) - 4) / 4;
                return index >= 0 && index < COATS.size() ? COATS.get(index) : null;
            }
            catch (final NumberFormatException e)
            {
                return null;
            }
        }
        return PADDOCK.get(name);
    }

    @SubscribeEvent
    public static void onJoin(final EntityJoinLevelEvent event)
    {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Horse horse) || coat(horse) != null)
        {
            return;
        }
        final String marker = horse.getPersistentData().getString(CiteSpawns.TAG);
        final String coat = marker.isEmpty() ? null : coatForMarker(marker);
        if (coat != null)
        {
            dress(horse, coat);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(final PlayerEvent.StartTracking event)
    {
        if (event.getTarget() instanceof Horse horse && event.getEntity() instanceof ServerPlayer player)
        {
            final String coat = coat(horse);
            if (coat != null)
            {
                PacketDistributor.sendToPlayer(player, new RobePayload(horse.getId(), coat));
            }
        }
    }
}
