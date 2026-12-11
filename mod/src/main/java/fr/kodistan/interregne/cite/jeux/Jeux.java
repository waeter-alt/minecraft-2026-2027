package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.network.Net;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The games of the imperial city: the casino (n° 24, whose games are Kirri's Casino's and whose croupier changes coins) and
 * the archery range (n° 25, the shooting master's timed game). Work site "jeux": its buildings and its games live in this package.
 */
public final class Jeux
{
    private Jeux()
    {
    }

    /**
     * The two buildings, tied to their plots of plan.json.
     */
    public static void register(final CiteRegistry r)
    {
        r.structure(CasinoImperial.ID, CiteRegistry.BATIMENTS, new CasinoImperial());
        r.element("casino", CasinoImperial.ID);
        r.structure(StandDeTir.ID, CiteRegistry.BATIMENTS, new StandDeTir());
        r.element("stand_de_tir_a_l_arc", StandDeTir.ID);
    }

    /**
     * Payloads and vendor behaviours: called while the mod starts, on both sides.
     */
    public static void registerPayloads(final PayloadRegistrar r)
    {
        r.playToServer(ArcheryActionPayload.TYPE, ArcheryActionPayload.STREAM_CODEC, ArcheryService::onAction);
        Net.toClient(r, ArcheryStatePayload.TYPE, ArcheryStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.cite.ArcheryScreen.receive(p));
        Net.toClient(r, ArcheryLockPayload.TYPE, ArcheryLockPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.cite.ArcheryClient.receive(p));
        ShopBehaviour.register(ChangeurBehaviour.VENDOR, new ChangeurBehaviour());
        // The shooting master runs the games; the master archer keeps the same window (his "Jouer" button) until Duncan decides
        final ShopBehaviour range = new ShopBehaviour()
        {
            @Override
            public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
            {
                ArcheryService.open(player, vendor, null, true);
                return true;
            }
        };
        ShopBehaviour.register(ArcheryService.MASTER, range);
        ShopBehaviour.register(ArcheryService.VENDOR, range);
    }
}
