package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server to client: opens the builds' screen at the counter, with every build's sheet and the player's state. The
 * client has the texts (language keys with tokens), the server the figures.
 *
 * @param builds in the order of the screen: by class, then by rank
 */
public record ArenaBuildsPayload(List<Build> builds, ArenaBuildStatePayload etat) implements CustomPacketPayload
{
    /**
     * @param id      the build's id: its texts are {@code interregne.arena.build.<id>.*}
     * @param classe  the class id ({@code ClasseRpg.id}): the outfit, the name and the colour come from it
     * @param rang    0 or 1
     * @param entrees the spells, then the bonuses, in the order of the sheet
     */
    public record Build(String id, String classe, int rang, List<Entree> entrees)
    {
        static final StreamCodec<RegistryFriendlyByteBuf, Build> STREAM_CODEC = StreamCodec.of((buf, b) -> {
            ByteBufCodecs.STRING_UTF8.encode(buf, b.id());
            ByteBufCodecs.STRING_UTF8.encode(buf, b.classe());
            ByteBufCodecs.VAR_INT.encode(buf, b.rang());
            Entree.STREAM_CODEC.apply(ByteBufCodecs.list(16)).encode(buf, b.entrees());
        }, buf -> new Build(ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
          Entree.STREAM_CODEC.apply(ByteBufCodecs.list(16)).decode(buf)));

        public Build
        {
            entrees = List.copyOf(entrees);
        }
    }

    public enum Genre
    {
        SORT, BONUS,
        /** The third bonus, grey before level 2. */
        BONUS_AJOUTE
    }

    /**
     * One line of a sheet.
     *
     * @param sort     the spell's or the bonus's id, as in the build file: its icon and its texts come from it
     * @param ameliore level 2 changes it (a modifier, or a stronger copy)
     * @param valeurs  the value of each token of its text and of its header
     */
    public record Entree(String sort, Genre genre, boolean ameliore, List<Valeur> valeurs)
    {
        static final StreamCodec<RegistryFriendlyByteBuf, Entree> STREAM_CODEC = StreamCodec.of((buf, e) -> {
            ByteBufCodecs.STRING_UTF8.encode(buf, e.sort());
            ByteBufCodecs.VAR_INT.encode(buf, e.genre().ordinal());
            ByteBufCodecs.BOOL.encode(buf, e.ameliore());
            Valeur.STREAM_CODEC.apply(ByteBufCodecs.list(64)).encode(buf, e.valeurs());
        }, buf -> new Entree(ByteBufCodecs.STRING_UTF8.decode(buf),
          Genre.values()[Math.floorMod(ByteBufCodecs.VAR_INT.decode(buf), Genre.values().length)], ByteBufCodecs.BOOL.decode(buf),
          Valeur.STREAM_CODEC.apply(ByteBufCodecs.list(64)).decode(buf)));

        public Entree
        {
            valeurs = List.copyOf(valeurs);
        }
    }

    /**
     * @param jeton   the token as written in the text, without its braces ({@code d:0}, {@code n:area.radius}…), or one of
     *                {@link #RECHARGE}, {@link #PORTEE}, {@link #INCANTATION}
     * @param niveau1 its value at level 1
     * @param niveau2 its value at level 2, the same when it does not change
     */
    public record Valeur(String jeton, double niveau1, double niveau2)
    {
        static final StreamCodec<RegistryFriendlyByteBuf, Valeur> STREAM_CODEC = StreamCodec.of((buf, v) -> {
            ByteBufCodecs.STRING_UTF8.encode(buf, v.jeton());
            ByteBufCodecs.DOUBLE.encode(buf, v.niveau1());
            ByteBufCodecs.DOUBLE.encode(buf, v.niveau2());
        }, buf -> new Valeur(ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.DOUBLE.decode(buf), ByteBufCodecs.DOUBLE.decode(buf)));

        public double a(final int niveau)
        {
            return niveau >= 2 ? niveau2 : niveau1;
        }
    }

    /** Header of a sheet: seconds, blocks, seconds. */
    public static final String RECHARGE = "recharge";
    public static final String PORTEE = "portee";
    public static final String INCANTATION = "incantation";

    public static final Type<ArenaBuildsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_builds"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ArenaBuildsPayload> STREAM_CODEC = StreamCodec.composite(
      Build.STREAM_CODEC.apply(ByteBufCodecs.list(64)), ArenaBuildsPayload::builds,
      ArenaBuildStatePayload.STREAM_CODEC, ArenaBuildsPayload::etat,
      ArenaBuildsPayload::new);

    public ArenaBuildsPayload
    {
        builds = List.copyOf(builds);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
