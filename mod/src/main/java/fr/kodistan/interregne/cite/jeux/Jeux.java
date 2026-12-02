package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.network.Net;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The games of the imperial city: the casino (n° 24, the croupier's slot machine and roulette) and the archery range
 * (n° 25, the master archer's timed game). Work site "jeux": its buildings and its games live in this package.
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
        r.playToServer(CasinoActionPayload.TYPE, CasinoActionPayload.STREAM_CODEC, CasinoService::onAction);
        Net.toClient(r, CasinoStatePayload.TYPE, CasinoStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.cite.CasinoScreen.receive(p));
        r.playToServer(ArcheryActionPayload.TYPE, ArcheryActionPayload.STREAM_CODEC, ArcheryService::onAction);
        Net.toClient(r, ArcheryStatePayload.TYPE, ArcheryStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.cite.ArcheryScreen.receive(p));
        ShopBehaviour.register(CasinoService.VENDOR, new CroupierBehaviour());
        ShopBehaviour.register(ArcheryService.VENDOR, new ShopBehaviour()
        {
            @Override
            public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
            {
                ArcheryService.open(player, vendor, null, true);
                return true;
            }
        });
    }
}
