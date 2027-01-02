package fr.kodistan.interregne.politics;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Pause;
import fr.kodistan.interregne.commerce.Pillages;
import fr.kodistan.interregne.pvp.SafeZones;
import fr.kodistan.interregne.economy.PaiementVille;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.network.AttaquerPayload;
import fr.kodistan.interregne.network.WarRecapPayload;
import fr.kodistan.interregne.politics.membres.Membres;
import fr.kodistan.interregne.routes.WarRoad;
import fr.kodistan.interregne.tutorial.Rivale;
import fr.kodistan.interregne.war.AssaultRespawn;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import fr.kodistan.interregne.war.ZoneDeBataille;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A war from end to end: a town attacks, its troops march, fight once, and the war is over. Three ways in (a player's
 * attack, the Intendance's, the tutorial's rival), and only two ways out: {@link Diplomacy#settle} with a loser,
 * {@link #annuler} without. {@link Wars} only keeps the state.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Guerres
{
    private static final int CHECK_EVERY = 20;

    private Guerres()
    {
    }

    // --- In ---

    public static void onAttaquer(final AttaquerPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final IColony ville = IColonyManager.getInstance().getColonyByWorld(payload.ville(), player.serverLevel());
        final IColony cible = IColonyManager.getInstance().getColonyByWorld(payload.cible(), player.serverLevel());
        if (ville == null)
        {
            return;
        }
        // Same guard as Alliances.onAction: wars are kept by Overworld ids
        final String refus = ville.getDimension() != Level.OVERWORLD ? Alliances.REFUSED_OUTSIDE_OVERWORLD
          : cible == null ? "Cette ville n'existe plus."
          : attaquer(player, ville, cible, payload.legionnaires(), payload.archeres(), payload.influenceVue(), payload.routeVue());
        if (refus != null)
        {
            player.sendSystemMessage(Component.literal(refus).withStyle(ChatFormatting.RED));
        }
        if (ville.getDimension() == Level.OVERWORLD && ville.getPermissions().isColonyMember(player))
        {
            // Whatever the answer: a refusal often means the page is out of date
            PacketDistributor.sendToPlayer(player, Alliances.syncOf(player.server, ville, player.serverLevel()));
        }
    }

    /**
     * {@code player} sends these soldiers of his town on another one. Everything is checked first, then the price is taken,
     * the soldiers leave and the march begins at once: a refusal costs nothing.
     *
     * @param influenceVue the Influence his page showed; {@code routeVue}: the couronnes of the road
     * @return the refusal, or null when they are on their way
     */
    @Nullable
    public static String attaquer(final ServerPlayer player, final IColony ville, final IColony cible, final int legionnaires, final int archeres,
      final long influenceVue, final long routeVue)
    {
        final MinecraftServer server = player.server;
        final int me = ville.getID();
        final int you = cible.getID();
        if (!Membership.isMember(ville, player))
        {
            return Membership.REFUSED_WAR;
        }
        if (Pause.active())
        {
            return Pause.REFUS;
        }
        if (me == you)
        {
            return "Choisis une autre ville que la tienne.";
        }
        if (Membres.abandonnee(cible) || Membres.abandonnee(ville))
        {
            return (Membres.abandonnee(cible) ? cible : ville).getName() + " est abandonnée : personne ne la dirige.";
        }
        final boolean tuto = Rivale.estRivaleDe(server, me, you);
        final long bouclier = tuto ? 0L : Wars.get(server).shieldLeft(you, server.overworld().getGameTime());
        if (bouclier > 0)
        {
            return cible.getName() + " est protégée encore " + (int) Math.ceil(bouclier / 1200.0) + " min.";
        }
        if (!tuto && Rivale.estRivale(server, you))
        {
            return "Cette ville ne peut pas être attaquée.";
        }
        final String tropTot = tuto ? Rivale.refusDeclaration(server, me) : null;
        if (tropTot != null)
        {
            return tropTot;
        }
        if (Alliances.get(server).areAllied(me, you))
        {
            return cible.getName() + " est ton alliée : romps d'abord l'alliance.";
        }
        final String refus = empechement(server, ville, cible);
        if (refus != null)
        {
            return refus;
        }
        // Against the rival, offered troops join: he may send none of his own
        if (legionnaires < 0 || archeres < 0 || legionnaires + archeres == 0 && !tuto)
        {
            return "Choisis au moins un soldat.";
        }
        if (Garrison.available(server, ville, Garrison.LEGIONNAIRE) < legionnaires || Garrison.available(server, ville, Garrison.ARCHERE) < archeres)
        {
            return "Pas assez de soldats dans la garnison.";
        }
        final PrixAttaque prix = PrixAttaque.pour(server, me, you);
        if (prix.influence() > influenceVue || prix.route() > routeVue)
        {
            return "Le prix de l'attaque vient de changer : vérifie-le avant d'attaquer.";
        }
        final PaiementVille[] route = new PaiementVille[1];
        final String impaye = Diplomacy.payDeclaration(server, player, ville, prix.influence(), prix.route(), paye -> route[0] = paye);
        if (impaye != null)
        {
            return impaye;
        }
        partir(server, ville, cible, legionnaires, archeres, prix.influence(), prix.revanche(), prix.route() > 0 ? route[0] : null);
        if (tuto)
        {
            Rivale.onAttaque(server, ville, cible, player);
        }
        return null;
    }

    /** /admin: {@code attaquante} attacks with every soldier at home, for free, shield or alliance notwithstanding. */
    @Nullable
    public static String attaquerGratuitement(final MinecraftServer server, final IColony attaquante, final IColony cible)
    {
        final String refus = empechement(server, attaquante, cible);
        if (refus != null)
        {
            return refus;
        }
        final int legionnaires = Garrison.available(server, attaquante, Garrison.LEGIONNAIRE);
        final int archeres = Garrison.available(server, attaquante, Garrison.ARCHERE);
        final boolean tuto = Rivale.estRivaleDe(server, attaquante.getID(), cible.getID());
        if (legionnaires + archeres == 0 && !tuto)
        {
            return attaquante.getName() + " n'a aucun soldat dans sa garnison.";
        }
        partir(server, attaquante, cible, legionnaires, archeres, 0, 0, null);
        if (tuto)
        {
            Rivale.onAttaque(server, attaquante, cible, null);
        }
        return null;
    }

    /** What forbids this battle whoever asks for it, or null. */
    @Nullable
    public static String empechement(final MinecraftServer server, final IColony attaquante, final IColony cible)
    {
        final int a = attaquante.getID();
        final int d = cible.getID();
        final Wars wars = Wars.get(server);
        if (a == d)
        {
            return "Choisis deux villes différentes.";
        }
        if (wars.between(a, d))
        {
            return "Il y a déjà une guerre entre " + attaquante.getName() + " et " + cible.getName() + ".";
        }
        if (wars.defending(d) || WarAssaults.hasAssault(cible))
        {
            return cible.getName() + " est déjà attaquée.";
        }
        if (wars.attacking(a))
        {
            return "Les troupes de " + attaquante.getName() + " attaquent déjà une ville.";
        }
        if (SafeZones.get(server).at(Level.OVERWORLD, cible.getCenter()) != null)
        {
            return cible.getName() + " est en zone sûre.";
        }
        return cible.getBuildingManager().getBuildings().isEmpty() ? cible.getName() + " n'a aucun bâtiment." : null;
    }

    /**
     * Everything is checked and paid: the soldiers leave, the war is on.
     *
     * @param revanche ticks left on the revenge right this attack uses up, 0 when it uses none
     */
    private static void partir(final MinecraftServer server, final IColony attaquante, final IColony cible, final int legionnaires, final int archeres,
      final long influence, final long revanche, @Nullable final PaiementVille route)
    {
        final int a = attaquante.getID();
        final int d = cible.getID();
        if (revanche > 0)
        {
            Pillages.get(server).consommer(a, d);
        }
        final boolean alliees = Alliances.get(server).areAllied(a, d);
        final boolean tuto = Rivale.estRivaleDe(server, a, d);
        final boolean tracer = PrixAttaque.routeManque(server, a, d);
        Diplomacy.cutTies(server, a, d);
        if (alliees)
        {
            fr.kodistan.interregne.admin.AdminJournal.alliance(attaquante, cible, false);
        }
        final long now = server.overworld().getGameTime();
        final List<Integer> legion = Garrison.depart(server, attaquante, Garrison.LEGIONNAIRE, legionnaires);
        final List<Integer> arcs = Garrison.depart(server, attaquante, Garrison.ARCHERE, archeres);
        // The tutorial's assault waits for the player: fought without him, he would win a war he never saw
        Wars.get(server).ouvrir(a, d, now, tuto ? Wars.SANS_ARRIVEE : now + marche(), influence, revanche);
        WarMarches.partir(a, d, legion, arcs);
        if (tracer)
        {
            WarRoad.start(server.overworld(), attaquante, cible, route);
        }
        if (tuto)
        {
            Diplomacy.notifyMembers(server, attaquante, "⚔ Tes troupes t'attendent devant " + cible.getName() + ".");
        }
        else
        {
            final String delai = duree(marche());
            Diplomacy.notifyMembers(server, attaquante, "⚔ " + legion.size() + (legion.size() > 1 ? " légionnaires et " : " légionnaire et ") + arcs.size()
              + (arcs.size() > 1 ? " archères" : " archère") + " marchent sur " + cible.getName() + " : arrivée dans " + delai + ".");
            Diplomacy.notifyMembers(server, cible, "§c⚔ " + attaquante.getName() + " t'attaque§r : ses troupes arrivent dans " + delai
              + ". Te rendre : Diplomatie (touche G par défaut).");
        }
        Alliances.broadcast(server, attaquante, cible);
    }

    /** Ticks from the departure to the battle. */
    public static long marche()
    {
        return Config.WAR_MARCH_SECONDS.get() * 20L;
    }

    /** « 1 h 55 », « 42 min », « 45 s ». */
    public static String duree(final long ticks)
    {
        final int minutes = (int) Math.ceil(ticks / 1200.0);
        return ticks < 1200 ? ticks / 20 + " s" : minutes < 60 ? minutes + " min" : minutes / 60 + " h" + (minutes % 60 == 0 ? "" : String.format(" %02d", minutes % 60));
    }

    /** /admin: the troops of this war are before the defender now, as soon as the ground there is loaded. */
    @Nullable
    public static String faireArriver(final MinecraftServer server, final IColony attaquante, final IColony cible)
    {
        final Wars.War war = Wars.get(server).war(attaquante.getID(), cible.getID());
        if (war == null || war.etat() != Wars.Etat.MARCHE)
        {
            return "Aucune troupe de " + attaquante.getName() + " en marche vers " + cible.getName() + ".";
        }
        Wars.get(server).arriver(war.attacker(), war.defender(), server.overworld().getGameTime());
        Alliances.broadcast(server, attaquante, cible);
        return null;
    }

    // --- Out ---

    /**
     * {@code ville} gives up the war with {@code autre}, whichever of the two attacks, on the road as in battle: it loses.
     *
     * @return the refusal, or null once the war is over
     */
    @Nullable
    public static String seRendre(final MinecraftServer server, final IColony ville, final IColony autre)
    {
        final Wars.War war = Wars.get(server).entre(ville.getID(), autre.getID());
        if (war == null)
        {
            return "Aucune guerre avec " + autre.getName() + ".";
        }
        final boolean attaque = war.attacker() == ville.getID();
        if (!attaque && Rivale.estRivaleDe(server, ville.getID(), autre.getID()))
        {
            // It would come back at once: the act only ends with an assault repelled
            return autre.getName() + " refuse ta reddition : repousse son attaque.";
        }
        final IColony attaquante = attaque ? ville : autre;
        final IColony defenseure = attaque ? autre : ville;
        // Read before the troops go: the assault takes it away with it
        final boolean engage = WarAssaults.engaged(defenseure);
        rappeler(server, attaquante, defenseure.getID());
        final long tribut = WarRules.takeTribute(RegionalTreasury.get(server), ville, autre, WarRules.tributSiPerdu(server, ville, autre));
        Diplomacy.settle(server, attaquante, defenseure, attaque ? WarRecapPayload.REDDITION_ATTAQUANTE : WarRecapPayload.REDDITION_DEFENSEURE,
          "§e" + ville.getName() + " se rend§r à " + autre.getName() + (tribut > 0 ? " et lui verse " + tribut + " couronnes." : "."), tribut, engage);
        return null;
    }

    /** The troops of this war go home, from the road or from the battle. */
    static void rappeler(final MinecraftServer server, final IColony attaquante, final int defenseure)
    {
        WarMarches.recall(server, attaquante, defenseure);
        if (WarAssaults.assaulting(attaquante.getID(), defenseure))
        {
            WarAssaults.recall(attaquante, defenseure);
        }
    }

    /**
     * The war never was: no winner, shield nor tribute, the Influence really paid is given back, or the revenge right with the
     * time it had left, the troops go home and the ground is let go. A road already paid stays.
     *
     * @param raison a whole sentence, told to both towns
     * @return whether there was such a war
     */
    public static boolean annuler(final MinecraftServer server, final Wars.War war, final String raison)
    {
        final int a = war.attacker();
        final int d = war.defender();
        final IColony attaquante = colonie(server, a);
        final IColony defenseure = colonie(server, d);
        // First: what follows would otherwise still see a war, and end it with a loser
        if (!Wars.get(server).end(a, d))
        {
            return false;
        }
        InterregneMod.LOGGER.info("[war] guerre de {} contre {} annulée : {} (Influence rendue : {}, revanche rendue : {} ticks)", a, d, raison, war.influence(), war.revanche());
        if (attaquante != null)
        {
            if (war.influence() > 0)
            {
                Influence.add(server, a, war.influence(), "guerre annulée");
            }
            rappeler(server, attaquante, d);
        }
        ZoneDeBataille.fermer(a, d);
        oublierReapparitions(server, a, d);
        if (attaquante == null || defenseure == null)
        {
            return true;
        }
        if (war.revanche() > 0)
        {
            Pillages.get(server).accorder(a, d, server.overworld().getGameTime() + war.revanche());
        }
        final String nouvelle = "La guerre contre " + defenseure.getName() + " est annulée. " + raison
          + (war.influence() > 0 ? " " + war.influence() + " d'Influence rendus à ta ville." : "");
        Diplomacy.prevenir(server, attaquante, nouvelle
          + (war.influence() <= 0 && war.revanche() > 0 ? " Tu peux encore l'attaquer sans Influence pendant " + duree(war.revanche()) + "." : ""), nouvelle);
        final String chezElle = "La guerre contre " + attaquante.getName() + " est annulée. " + raison;
        Diplomacy.prevenir(server, defenseure, chezElle, chezElle);
        Rivale.onVengeanceManquee(server, attaquante, defenseure);
        Alliances.broadcast(server, attaquante, defenseure);
        return true;
    }

    /** Calls every war off (the admin pause, {@code /war stop}). */
    public static int annulerTout(final MinecraftServer server, final String raison)
    {
        int annulees = 0;
        for (final Wars.War war : Wars.get(server).all())
        {
            annulees += annuler(server, war, raison) ? 1 : 0;
        }
        return annulees;
    }

    /** Nobody of the two towns comes back to life in a battle that is over, nor the allies who came to help. */
    static void oublierReapparitions(final MinecraftServer server, final int a, final int d)
    {
        final Set<UUID> players = new HashSet<>();
        final Set<Integer> villes = new HashSet<>(List.of(a, d));
        for (final int[] pair : Alliances.get(server).alliedPairs())
        {
            if (pair[0] == a || pair[0] == d || pair[1] == a || pair[1] == d)
            {
                villes.add(pair[0]);
                villes.add(pair[1]);
            }
        }
        for (final int id : villes)
        {
            final IColony ville = colonie(server, id);
            if (ville != null)
            {
                players.addAll(ville.getPermissions().getPlayers().keySet());
            }
        }
        AssaultRespawn.forget(players);
    }

    /** Marches and battles live in memory only: a war read back from the save has lost its troops, already home. */
    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        annulerTout(event.getServer(), event.getServer().isDedicatedServer() ? "Le serveur a redémarré." : "La partie a été relancée.");
    }

    /** A war with neither march nor battle would last for ever: nothing else ends it. */
    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK_EVERY != 0 || Pause.active())
        {
            return;
        }
        final Wars wars = Wars.get(server);
        for (final Wars.War war : wars.all())
        {
            if (!wars.essai(war) && !WarMarches.marching(war.attacker(), war.defender()) && !WarAssaults.assaulting(war.attacker(), war.defender()))
            {
                annuler(server, war, "Les troupes ne sont plus là.");
            }
        }
    }

    @Nullable
    private static IColony colonie(final MinecraftServer server, final int id)
    {
        return IColonyManager.getInstance().getColonyByWorld(id, server.overworld());
    }
}
