package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.network.AttaquerPayload;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.DiplomacySyncPayload;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Each colony's view of the others (alliances, proposals, wars) as the server last told this client, and what the diplomacy screens read from it. */
@net.neoforged.fml.common.EventBusSubscriber(modid = fr.kodistan.interregne.InterregneMod.MODID, value = net.neoforged.api.distmarker.Dist.CLIENT)
public final class ClientDiplomacy
{
    private static final Map<Integer, DiplomacySyncPayload> BY_COLONY = new HashMap<>();
    private static final Map<Integer, Long> RECEIVED_AT = new HashMap<>();
    /** The other towns' banners, from their last sync: this client's own view of a town far away is missing, or old. */
    private static final Map<Integer, BannerPatternLayers> DRAPEAUX = new HashMap<>();
    private static final int RAFRAICHIR_SECONDES = 5;

    private ClientDiplomacy()
    {
    }

    /** Another world numbers its towns from 1 again: kept, its first town showed the previous world's. */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onLogout(final net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event)
    {
        BY_COLONY.clear();
        RECEIVED_AT.clear();
        DRAPEAUX.clear();
    }

    public static void put(final DiplomacySyncPayload payload)
    {
        BY_COLONY.put(payload.colony(), payload);
        payload.entries().forEach(ville -> DRAPEAUX.put(ville.id(), ville.banniere()));
        RECEIVED_AT.put(payload.colony(), net.minecraft.Util.getMillis());
    }

    @Nullable
    public static DiplomacySyncPayload of(final int colony)
    {
        return BY_COLONY.get(colony);
    }

    /** Seconds since the colony's last sync arrived, to run a march's countdown between two syncs. */
    public static int secondsSince(final int colony)
    {
        return (int) ((net.minecraft.Util.getMillis() - RECEIVED_AT.getOrDefault(colony, net.minecraft.Util.getMillis())) / 1000);
    }

    /** The line of {@code autre} on the page of {@code colony}, or null. */
    @Nullable
    public static DiplomacySyncPayload.Entry entree(final int colony, final int autre)
    {
        final DiplomacySyncPayload sync = of(colony);
        return sync == null ? null : sync.entries().stream().filter(e -> e.id() == autre).findFirst().orElse(null);
    }

    /** The only war of this town, or null with none or several. */
    @Nullable
    public static DiplomacySyncPayload.Entry seuleGuerre(final int colony)
    {
        final DiplomacySyncPayload sync = of(colony);
        final List<DiplomacySyncPayload.Entry> guerres = sync == null ? List.of() : sync.entries().stream().filter(e -> e.etat().guerre()).toList();
        return guerres.size() == 1 ? guerres.getFirst() : null;
    }

    /** Seconds before the troops arrive, 0 once the hour has passed: the clock then stays at 0:00 until the battle starts. */
    public static int avantArrivee(final int colony, final DiplomacySyncPayload.Entry entree)
    {
        return Math.max(0, entree.arrivee() - secondsSince(colony));
    }

    public static int bouclier(final int colony, final DiplomacySyncPayload.Entry entree)
    {
        return Math.max(0, entree.bouclierSecondes() - secondsSince(colony));
    }

    /** Seconds left to attack this town without paying the Influence, for a caravan it plundered. */
    public static int revanche(final int colony, final DiplomacySyncPayload.Entry entree)
    {
        return Math.max(0, entree.revancheSecondes() - secondsSince(colony));
    }

    /** Asks the server again once a shield or a right to strike back has run out: what an attack costs has changed. */
    public static void rafraichirSiEcheance(final int colony)
    {
        final DiplomacySyncPayload sync = of(colony);
        if (sync != null && secondsSince(colony) >= RAFRAICHIR_SECONDES && net.minecraft.Util.getMillis() - demandeA > RAFRAICHIR_SECONDES * 1000L
              && sync.entries().stream().anyMatch(e -> e.bouclierSecondes() > 0 && bouclier(colony, e) == 0 || e.revancheSecondes() > 0 && revanche(colony, e) == 0))
        {
            demandeA = net.minecraft.Util.getMillis();
            refresh(colony);
        }
    }

    private static long demandeA;

    /** What the server lets this player spend for the town: its treasury, then the coins they carry ({@code TreasuryPayment}). */
    public static long argent(final DiplomacySyncPayload sync)
    {
        return sync.treasury() + InterregneHud.carried();
    }

    /** The HUD's live value for the player's own town, the sync's for another one; the server checks again. */
    public static long influence(final DiplomacySyncPayload sync)
    {
        return InterregneHud.influenceColony() == sync.colony() ? InterregneHud.influence() : sync.influence();
    }

    /** « 1 h 20 », « 42 min », « 45 s ». */
    public static String duree(final int secondes)
    {
        final int minutes = (secondes + 59) / 60;
        return secondes < 60 ? secondes + " s" : minutes < 60 ? minutes + " min" : minutes / 60 + " h" + (minutes % 60 == 0 ? "" : String.format(" %02d", minutes % 60));
    }

    /** A town's banner: for the player's own town the one this client sees, always up to date; the last one synced for the others. */
    public static BannerPatternLayers drapeau(final int colony)
    {
        final net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
        final IColonyView vue = minecraft.level == null ? null : IColonyManager.getInstance().getColonyView(colony, minecraft.level.dimension());
        final BannerPatternLayers vu = vue == null || vue.getColonyFlag() == null ? BannerPatternLayers.EMPTY : vue.getColonyFlag();
        return vue != null && minecraft.player != null && vue.getPermissions().isColonyMember(minecraft.player) ? vu : DRAPEAUX.getOrDefault(colony, vu);
    }

    public static void refresh(final int colony)
    {
        PacketDistributor.sendToServer(new DiplomacyActionPayload(colony, DiplomacyActionPayload.REFRESH, 0));
    }

    public static void act(final int colony, final int action, final int target)
    {
        PacketDistributor.sendToServer(new DiplomacyActionPayload(colony, action, target));
    }

    /** Attacks at the prices this entry shows: the server refuses if they have risen since. */
    public static void attaquer(final int colony, final DiplomacySyncPayload.Entry cible, final int legionnaires, final int archeres)
    {
        PacketDistributor.sendToServer(new AttaquerPayload(colony, cible.id(), legionnaires, archeres, cible.prixInfluence(), cible.prixRoute()));
    }
}
