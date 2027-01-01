package fr.kodistan.interregne.admin;

import fr.kodistan.interregne.admin.net.AdminActionPayload;
import fr.kodistan.interregne.admin.net.AdminArenePayload;
import fr.kodistan.interregne.admin.net.AdminChantiersPayload;
import fr.kodistan.interregne.admin.net.AdminDonjonsPayload;
import fr.kodistan.interregne.admin.net.AdminGuerresPayload;
import fr.kodistan.interregne.admin.net.AdminJoueursPayload;
import fr.kodistan.interregne.admin.net.AdminJournalPayload;
import fr.kodistan.interregne.admin.net.AdminOpenPayload;
import fr.kodistan.interregne.admin.net.AdminRequestPayload;
import fr.kodistan.interregne.admin.net.AdminResultPayload;
import fr.kodistan.interregne.admin.net.AdminVillesPayload;
import fr.kodistan.interregne.admin.net.PauseSyncPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every admin payload goes and comes back whole at its largest, and a forged one too long is refused by the codec. */
class AdminPayloadCodecTest
{
    private static final int PACKET_MAX = 1_048_576;

    private static String s(final int n)
    {
        return "é".repeat(n);
    }

    private static <T> T roundTrip(final StreamCodec<FriendlyByteBuf, T> codec, final T sent)
    {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        codec.encode(buf, sent);
        assertTrue(buf.readableBytes() < PACKET_MAX, "payload too big: " + buf.readableBytes());
        final T got = codec.decode(buf);
        assertEquals(0, buf.readableBytes());
        return got;
    }

    private static <E> List<E> times(final int n, final java.util.function.IntFunction<E> make)
    {
        final List<E> out = new ArrayList<>();
        for (int i = 0; i < n; i++)
        {
            out.add(make.apply(i));
        }
        return out;
    }

    @Test
    void everyPayloadRoundTripsAtItsLargest()
    {
        final AdminOpenPayload open = new AdminOpenPayload(true, s(16), s(32), AdminArenePayload.MODE_FORCEE, 99, 300, true, true, true, true, 12, true, 40, -1);
        assertEquals(open, roundTrip(AdminOpenPayload.STREAM_CODEC, open));
        final AdminRequestPayload req = new AdminRequestPayload(AdminRequestPayload.JOURNAL, s(64), 24, AdminJournalPayload.FILTRE_MORTS);
        assertEquals(req, roundTrip(AdminRequestPayload.STREAM_CODEC, req));
        final AdminActionPayload act = new AdminActionPayload(AdminAction.ANNONCE.id(), s(64), s(240), Long.MIN_VALUE);
        assertEquals(act, roundTrip(AdminActionPayload.STREAM_CODEC, act));
        final AdminResultPayload res = new AdminResultPayload(3, false, s(200));
        assertEquals(res, roundTrip(AdminResultPayload.STREAM_CODEC, res));
        final AdminVillesPayload villes = new AdminVillesPayload(times(AdminVillesPayload.MAX,
          i -> new AdminVillesPayload.VilleRow(i, s(40), s(16), 5, Long.MAX_VALUE, 1_000_000_000L, 2_000_000_000L, 40, 300, true, 604800, 64, 8, 300, 300,
            times(AdminVillesPayload.VilleRow.MAX_GENS, j -> new AdminVillesPayload.Membre(UUID.randomUUID(), s(16))))));
        assertEquals(villes, roundTrip(AdminVillesPayload.STREAM_CODEC, villes));
        final AdminJoueursPayload joueurs = new AdminJoueursPayload(times(AdminJoueursPayload.MAX,
          i -> new AdminJoueursPayload.JoueurRow(UUID.randomUUID(), s(16), s(40), i % 2 == 0, -1, 99_999_999L, true, s(24), 86_400)));
        assertEquals(joueurs, roundTrip(AdminJoueursPayload.STREAM_CODEC, joueurs));
        final AdminGuerresPayload guerres = new AdminGuerresPayload(
          times(AdminGuerresPayload.MAX_GUERRES, i -> new AdminGuerresPayload.GuerreRow(i, i + 1, s(40), s(40), i % 2 == 0 ? AdminGuerresPayload.ATTEND : 3600, true, 900, 100)),
          times(AdminGuerresPayload.MAX_BOUCLIERS, i -> new AdminGuerresPayload.BouclierRow(i, s(40), 604800)),
          times(AdminGuerresPayload.MAX_ALLIANCES, i -> new AdminGuerresPayload.AllianceRow(i, i + 1, s(40), s(40))));
        assertEquals(guerres, roundTrip(AdminGuerresPayload.STREAM_CODEC, guerres));
        final AdminArenePayload arene = new AdminArenePayload(AdminArenePayload.MODE_AUTO, s(32), s(32), AdminArenePayload.STATUT_POSE, true,
          times(AdminArenePayload.MAX, i -> new AdminArenePayload.ArenaRow(s(32), s(40), true, 64)),
          times(AdminArenePayload.MAX, i -> new AdminArenePayload.EventRow(s(32), s(40), "WARNING")));
        assertEquals(arene, roundTrip(AdminArenePayload.STREAM_CODEC, arene));
        final AdminDonjonsPayload donjons = new AdminDonjonsPayload(times(AdminDonjonsPayload.MAX,
          i -> new AdminDonjonsPayload.DonjonRow(s(16), s(40), s(60), true, times(AdminDonjonsPayload.MAX_NOMS, j -> new AdminDonjonsPayload.FileRow(s(16), 1800)),
            times(AdminDonjonsPayload.MAX_NOMS, j -> s(16)))));
        assertEquals(donjons, roundTrip(AdminDonjonsPayload.STREAM_CODEC, donjons));
        final AdminChantiersPayload chantiers = new AdminChantiersPayload(7, times(AdminChantiersPayload.MAX,
          i -> new AdminChantiersPayload.ChantierRow(Long.MAX_VALUE - i, AdminChantiersPayload.MURAILLE, s(40), 5, 100, true)));
        assertEquals(chantiers, roundTrip(AdminChantiersPayload.STREAM_CODEC, chantiers));
        final AdminJournalPayload journal = new AdminJournalPayload(24, 1000, AdminJournalPayload.FILTRE_TOUT, times(AdminJournalPayload.PAR_PAGE,
          i -> new AdminJournalPayload.Entry(System.currentTimeMillis(), 120, AdminJournalPayload.ADMIN, s(120))));
        assertEquals(journal, roundTrip(AdminJournalPayload.STREAM_CODEC, journal));
        assertEquals(new PauseSyncPayload(true), roundTrip(PauseSyncPayload.STREAM_CODEC, new PauseSyncPayload(true)));
    }

    @Test
    void recordsClipWhatTheyAreGiven()
    {
        assertEquals(AdminActionPayload.ARG_MAX, new AdminActionPayload(0, "", "x".repeat(1000), 0).arg().length());
        assertEquals(AdminVillesPayload.MAX, new AdminVillesPayload(times(AdminVillesPayload.MAX + 10,
          i -> new AdminVillesPayload.VilleRow(i, "v", "o", 0, 0, 0, 0, 0, 0, false, 0, 0, 2, 0, 0, java.util.List.of()))).villes().size());
    }

    @Test
    void aForgedStringTooLongIsRefusedByTheCodec()
    {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(AdminAction.ANNONCE.id());
        buf.writeUtf("x".repeat(AdminActionPayload.CIBLE_MAX + 1), 32767);
        buf.writeUtf("", 32767);
        buf.writeVarLong(0);
        assertThrows(RuntimeException.class, () -> AdminActionPayload.STREAM_CODEC.decode(buf));
        final FriendlyByteBuf list = new FriendlyByteBuf(Unpooled.buffer());
        list.writeVarInt(AdminVillesPayload.MAX + 1);
        assertThrows(RuntimeException.class, () -> AdminVillesPayload.STREAM_CODEC.decode(list), "a forged list longer than its bound");
    }
}
