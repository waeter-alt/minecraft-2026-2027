package fr.kodistan.interregne.commerce;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Relais' two packets survive the trip: a field read in another order than written breaks the whole window. */
class RelaisPayloadTest
{
    @BeforeAll
    static void bootstrap()
    {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static RelaisStatePayload.Row row(final long id, final ItemStack goods, final int phase, final boolean offerte)
    {
        return new RelaisStatePayload.Row(id, 11, "Vendeur", 12, "Acheteur", 3, 14, 15, 1, 16, 2, 17, goods, 18, phase, 19.5, 20, true, offerte);
    }

    private static RelaisStatePayload state(final List<RelaisStatePayload.Row> rows, final int capacity, final boolean offre)
    {
        return new RelaisStatePayload(7, "Vielle Ville", 2, capacity, 900, "refus", List.of(new RelaisStatePayload.Partner(8, "Alliée", true)), rows,
          List.of(new RelaisStatePayload.Tier(150, 2, 1)),
          new RelaisStatePayload.Imperial(400, 64, new int[] {1, 2, 3, 4, 5}, new double[] {1, 2, 3, 4, 5}, new double[] {1, 2, 3, 4, 5, 6}, 3.5, 200,
            List.of(new RelaisStatePayload.Dock(21, 22, RelaisStatePayload.Dock.BUILDING, 23, true, 24, 25, 26, 27, 28),
              new RelaisStatePayload.Dock(31, 32, RelaisStatePayload.Dock.CLOSED, 33, false, 34, 35)),
            List.of(new RelaisStatePayload.Good(new ItemStack(Items.DIAMOND), 23, 20)), offre));
    }

    @Test
    void theStateComesBackAsSent()
    {
        for (final boolean vrai : new boolean[] {true, false})
        {
            final RelaisStatePayload sent = state(List.of(row(1, ItemStack.EMPTY, 0, vrai), row(2, new ItemStack(Items.EMERALD, 5), 1, !vrai)), 4, vrai);
            final RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
            RelaisStatePayload.STREAM_CODEC.encode(buf, sent);
            final RelaisStatePayload got = RelaisStatePayload.STREAM_CODEC.decode(buf);
            assertEquals(0, buf.readableBytes(), "tout est lu");

            assertEquals(sent.colony(), got.colony());
            assertEquals(sent.colonyName(), got.colonyName());
            assertEquals(sent.level(), got.level());
            assertEquals(sent.capacity(), got.capacity());
            assertEquals(sent.available(), got.available());
            assertEquals(sent.notice(), got.notice());
            assertEquals(sent.partners(), got.partners());
            assertEquals(sent.tiers(), got.tiers());
            assertEquals(2, got.contracts().size());
            for (int i = 0; i < 2; i++)
            {
                // An ItemStack has no equals: compared apart, then the whole row with the same one
                final RelaisStatePayload.Row a = sent.contracts().get(i);
                final RelaisStatePayload.Row b = got.contracts().get(i);
                assertTrue(ItemStack.matches(a.goods(), b.goods()));
                assertEquals(a, new RelaisStatePayload.Row(b.id(), b.seller(), b.sellerName(), b.buyer(), b.buyerName(), b.crate(), b.quantity(), b.unitPrice(),
                  b.state(), b.percent(), b.escort(), b.soldiers(), a.goods(), b.total(), b.phase(), b.progress(), b.length(), b.engaged(), b.offerte()));
            }
            assertEquals(vrai, got.contracts().get(0).offerte());

            final RelaisStatePayload.Imperial empire = got.imperial();
            assertEquals(400, empire.routeCost());
            assertEquals(64, empire.maxCrates());
            assertArrayEquals(sent.imperial().stock(), empire.stock());
            assertArrayEquals(sent.imperial().curve(), empire.curve());
            assertArrayEquals(sent.imperial().buyCurve(), empire.buyCurve());
            assertEquals(3.5, empire.vitesse());
            assertEquals(200, empire.joinRefund());
            assertEquals(sent.imperial().docks(), empire.docks());
            assertEquals(26, empire.docks().get(0).poses());
            assertEquals(27, empire.docks().get(0).total());
            assertEquals(28, empire.docks().get(0).secondesRestantes());
            assertEquals(1, empire.goods().size());
            assertTrue(ItemStack.matches(sent.imperial().goods().get(0).item(), empire.goods().get(0).item()));
            assertEquals(23, empire.goods().get(0).count());
            assertEquals(20, empire.goods().get(0).unit());
            assertEquals(vrai, empire.offre());
        }
    }

    @Test
    void theActionComesBackAsSent()
    {
        for (final boolean offre : new boolean[] {true, false})
        {
            final RelaisActionPayload sent = new RelaisActionPayload(RelaisActionPayload.BUY_IMPERIAL, 7, 8, -9_000_000_000L, 3, 1, 55, 2, offre);
            final ByteBuf buf = Unpooled.buffer();
            RelaisActionPayload.STREAM_CODEC.encode(buf, sent);
            assertEquals(sent, RelaisActionPayload.STREAM_CODEC.decode(buf));
            assertEquals(0, buf.readableBytes(), "tout est lu");
        }
        assertFalse(new RelaisActionPayload(RelaisActionPayload.OPEN, 1, 0, 0, 0, 0, 0, 0).offre());
    }

    /** The offered crate is outside the limit: it neither counts nor fills the Relais. */
    @Test
    void theOfferedCrateTakesNoPlace()
    {
        final RelaisStatePayload avec = state(List.of(row(1, ItemStack.EMPTY, 0, true), row(2, ItemStack.EMPTY, 0, false)), 2, false);
        assertEquals(List.of(2L), avec.enCours().stream().map(RelaisStatePayload.Row::id).toList());
        assertFalse(avec.complet());
        assertTrue(state(List.of(row(1, ItemStack.EMPTY, 0, false), row(2, ItemStack.EMPTY, 0, false)), 2, false).complet());
    }

    /** A player whose only caravan is the offered one still sees it in the list; a cart walking home empty is not listed. */
    @Test
    void theOfferedCrateIsListed()
    {
        final RelaisStatePayload seule = state(List.of(row(1, ItemStack.EMPTY, 0, true)), 2, false);
        assertEquals(0, seule.enCours().size());
        assertEquals(List.of(1L), seule.affichees().stream().map(RelaisStatePayload.Row::id).toList());

        final RelaisStatePayload.Row vide = new RelaisStatePayload.Row(3, 11, "Vendeur", Contract.IMPERIAL, "Empire", 3, 14, 15, 1, 16, 2, 17, ItemStack.EMPTY, 18,
          Contract.RETOUR, 19.5, 20, false);
        assertEquals(List.of(1L, 2L), state(List.of(row(1, ItemStack.EMPTY, 0, true), row(2, ItemStack.EMPTY, 0, false), vide), 2, false).affichees().stream()
          .map(RelaisStatePayload.Row::id).toList());
    }
}
