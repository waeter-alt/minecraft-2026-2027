package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Server to client: where this player stands with the builds. Sent after each request, at the entry, at each
 * appearance and at the exit; the sheets only come with {@link ArenaBuildsPayload}. The screen guesses nothing: the
 * « DÉBLOQUÉ » burst plays on {@link Resultat#DEBLOQUE}, not on the click.
 *
 * @param niveaux       build id to its level, 1 or 2; a locked build is not in it
 * @param porte         id of the build worn, empty for the player's own equipment and out of the arena
 * @param classe        the player's class id, empty when not chosen
 * @param ville         whether the player has a town to pay with
 * @param influence     that town's Influence
 * @param prixDebloquer what unlocking costs this player now (0 when free)
 * @param prixAmeliorer what the second level costs this player now
 * @param sortieTicks   ticks before « Quitter l'arène » is allowed (after a hit), 0 when it is
 * @param perso         the player's own equipment: head, chest, legs, feet, main hand, off hand; empty when the player
 *                      wears it already, or has none
 * @param resultat      what the request did, {@code AUCUN} when nothing was asked
 * @param build         the build {@code resultat} is about, empty without one
 * @param refus         why, for {@code REFUS}
 */
public record ArenaBuildStatePayload(Map<String, Integer> niveaux, String porte, String classe, boolean ville, long influence, int prixDebloquer,
  int prixAmeliorer, int sortieTicks, List<ItemStack> perso, Resultat resultat, String build, Optional<Component> refus) implements CustomPacketPayload
{
    public enum Resultat
    {
        AUCUN, DEBLOQUE, AMELIORE, EQUIPE, RETIRE, REFUS
    }

    /** Nothing lent and nothing owned: out of the arena. */
    public static final ArenaBuildStatePayload VIDE =
      new ArenaBuildStatePayload(Map.of(), "", "", false, 0, 0, 0, 0, List.of(), Resultat.AUCUN, "", Optional.empty());

    private static final StreamCodec<RegistryFriendlyByteBuf, Map<String, Integer>> NIVEAUX =
      ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT, 64);
    private static final StreamCodec<RegistryFriendlyByteBuf, List<ItemStack>> PERSO = ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(6));
    private static final StreamCodec<RegistryFriendlyByteBuf, Optional<Component>> REFUS = ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs::optional);

    public static final Type<ArenaBuildStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_build_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ArenaBuildStatePayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        NIVEAUX.encode(buf, p.niveaux());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.porte());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.classe());
        ByteBufCodecs.BOOL.encode(buf, p.ville());
        ByteBufCodecs.VAR_LONG.encode(buf, p.influence());
        ByteBufCodecs.VAR_INT.encode(buf, p.prixDebloquer());
        ByteBufCodecs.VAR_INT.encode(buf, p.prixAmeliorer());
        ByteBufCodecs.VAR_INT.encode(buf, p.sortieTicks());
        PERSO.encode(buf, p.perso());
        ByteBufCodecs.VAR_INT.encode(buf, p.resultat().ordinal());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.build());
        REFUS.encode(buf, p.refus());
    }, buf -> new ArenaBuildStatePayload(NIVEAUX.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
      ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
      ByteBufCodecs.VAR_INT.decode(buf), PERSO.decode(buf),
      Resultat.values()[Math.floorMod(ByteBufCodecs.VAR_INT.decode(buf), Resultat.values().length)], ByteBufCodecs.STRING_UTF8.decode(buf),
      REFUS.decode(buf)));

    public ArenaBuildStatePayload
    {
        niveaux = Map.copyOf(niveaux);
        perso = List.copyOf(perso);
    }

    /** 0 when locked, else 1 or 2. */
    public int niveau(final String id)
    {
        return niveaux.getOrDefault(id, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
