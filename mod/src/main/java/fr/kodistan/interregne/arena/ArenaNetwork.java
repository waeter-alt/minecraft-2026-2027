package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.arena.build.ArenaBuildActions;
import fr.kodistan.interregne.arena.giant.ArenaGiantParts;
import fr.kodistan.interregne.network.ArenaAccueilPayload;
import fr.kodistan.interregne.network.ArenaAccueilVuPayload;
import fr.kodistan.interregne.network.ArenaActivityPayload;
import fr.kodistan.interregne.network.ArenaBatHitPayload;
import fr.kodistan.interregne.network.ArenaBuildActionPayload;
import fr.kodistan.interregne.network.ArenaBuildStatePayload;
import fr.kodistan.interregne.network.ArenaBuildsPayload;
import fr.kodistan.interregne.network.ArenaCampsPayload;
import fr.kodistan.interregne.network.ArenaCrateOpenedPayload;
import fr.kodistan.interregne.network.ArenaDeathPayload;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGiantDevPayload;
import fr.kodistan.interregne.network.ArenaGiantInputPayload;
import fr.kodistan.interregne.network.ArenaGiantPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaHitPayload;
import fr.kodistan.interregne.network.ArenaIncognitoPayload;
import fr.kodistan.interregne.network.ArenaKitChoicePayload;
import fr.kodistan.interregne.network.ArenaLeavePayload;
import fr.kodistan.interregne.network.ArenaKitsPayload;
import fr.kodistan.interregne.network.ArenaShakePayload;
import fr.kodistan.interregne.network.ArenaSpawnChoicePayload;
import fr.kodistan.interregne.network.ArenaStillDeadPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import fr.kodistan.interregne.network.ArenaStunPayload;
import fr.kodistan.interregne.network.Net;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Every arena payload. The handlers of the lot 2-4 payloads call static methods of each feature's parts, so that the
 * features never edit this list (docs/oneshot/mode-pvp-conception.md, 16).
 */
public final class ArenaNetwork
{
    public static void register(final PayloadRegistrar r)
    {
        Net.toClient(r, ArenaDeathPayload.TYPE, ArenaDeathPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.ClientArena.onDeathState(p));
        Net.toClient(r, ArenaCampsPayload.TYPE, ArenaCampsPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.ClientArena.setCamps(p.camps()));
        Net.toClient(r, ArenaEventPayload.TYPE, ArenaEventPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.ClientArena.onEvent(p));
        Net.toClient(r, ArenaEnterPayload.TYPE, ArenaEnterPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.ClientArena.onEnter(p));
        Net.toClient(r, ArenaIncognitoPayload.TYPE, ArenaIncognitoPayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.arena.ClientArena.onIncognito(p.hidden()));
        Net.toClient(r, ArenaStatePayload.TYPE, ArenaStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.ClientArena.onState(p));
        Net.toClient(r, ArenaKitsPayload.TYPE, ArenaKitsPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.parts.KitClientParts.onKits(p));
        Net.toClient(r, ArenaBuildsPayload.TYPE, ArenaBuildsPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.parts.BuildClientParts.onBuilds(p));
        Net.toClient(r, ArenaBuildStatePayload.TYPE, ArenaBuildStatePayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.arena.parts.BuildClientParts.onState(p));
        Net.toClient(r, ArenaBatHitPayload.TYPE, ArenaBatHitPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.parts.BatClientParts.onBatHit(p));
        Net.toClient(r, ArenaCrateOpenedPayload.TYPE, ArenaCrateOpenedPayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.arena.parts.AirdropClientParts.onOpened(p));
        Net.toClient(r, ArenaShakePayload.TYPE, ArenaShakePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.parts.PickupClientParts.onShake(p));
        // Lots 5 to 8 (mod/docs/arenes-gameplay.md, 2.5): the only payloads of the gimmicks, never one per arena
        Net.toClient(r, ArenaGimmickPayload.TYPE, ArenaGimmickPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.GimmickHudLayer.onState(p));
        Net.toClient(r, ArenaHitPayload.TYPE, ArenaHitPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.GimmickHudLayer.onHit(p));
        Net.toClient(r, ArenaFxPayload.TYPE, ArenaFxPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.GimmickFx.handle(p));
        // The Rage's giant (docs/oneshot/arenes-geant-conception.md, 3)
        Net.toClient(r, ArenaGiantPayload.TYPE, ArenaGiantPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.giant.GiantClientParts.onGiant(p));
        Net.toClient(r, ArenaStunPayload.TYPE, ArenaStunPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.giant.StunClient.onStun(p));
        Net.toClient(r, ArenaGiantDevPayload.TYPE, ArenaGiantDevPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.giant.GiantPuppet.onDev(p));
        Net.toClient(r, ArenaAccueilPayload.TYPE, ArenaAccueilPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.accueil.Accueil.onDemande(p));
        r.playToServer(ArenaAccueilVuPayload.TYPE, ArenaAccueilVuPayload.STREAM_CODEC, ArenaAccueil::onVu);
        r.playToServer(ArenaGiantInputPayload.TYPE, ArenaGiantInputPayload.STREAM_CODEC, ArenaGiantParts::onInput);
        r.playToServer(ArenaSpawnChoicePayload.TYPE, ArenaSpawnChoicePayload.STREAM_CODEC, ArenaDeath::onChoice);
        r.playToServer(ArenaStillDeadPayload.TYPE, ArenaStillDeadPayload.STREAM_CODEC, ArenaDeath::onStillDead);
        r.playToServer(ArenaActivityPayload.TYPE, ArenaActivityPayload.STREAM_CODEC, ArenaScoring::onClientActivity);
        r.playToServer(ArenaKitChoicePayload.TYPE, ArenaKitChoicePayload.STREAM_CODEC, ArenaKitParts::onChoice);
        r.playToServer(ArenaBuildActionPayload.TYPE, ArenaBuildActionPayload.STREAM_CODEC, ArenaBuildActions::onAction);
        r.playToServer(ArenaLeavePayload.TYPE, ArenaLeavePayload.STREAM_CODEC, ArenaKitParts::onLeave);
    }

    private ArenaNetwork()
    {
    }
}
