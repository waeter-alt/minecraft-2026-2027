package fr.kodistan.interregne.politics;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.economy.PaiementVille;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.WarRecapPayload;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.WarRoad;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * The rules between colonies: what one may do to another (ally, break, declare war, make peace), what it costs, and
 * what follows. {@link Alliances} and {@link Wars} only keep the state.
 * <p>
 * An alliance and a war exclude each other: war cannot be declared on an ally (break first), and no alliance is
 * proposed or accepted while at war. Breaking an alliance lets the road between the two decay.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Diplomacy
{
    private static final int CHECK_EVERY = 20;

    private Diplomacy()
    {
    }

    public static long noticeTicks()
    {
        return Config.WAR_NOTICE_SECONDS.get() * 20L;
    }

    /**
     * The tie from {@code me} to {@code you} as {status, seconds of notice left} ({@link Alliances} constants).
     */
    public static int[] relation(final MinecraftServer server, final Alliances alliances, final int me, final int you)
    {
        final int status = alliances.status(me, you);
        if (status != Alliances.NONE)
        {
            return new int[] {status, 0};
        }
        final Wars wars = Wars.get(server);
        final long now = server.overworld().getGameTime();
        final boolean out = wars.declaredBy(me, you);
        if (out || wars.declaredBy(you, me))
        {
            final long left = out ? wars.noticeLeft(me, you, now, noticeTicks()) : wars.noticeLeft(you, me, now, noticeTicks());
            final int seconds = (int) ((left + 19) / 20);
            final int base = out ? Alliances.WAR_OUT : Alliances.WAR_IN;
            return new int[] {left > 0 ? base - 1 : base, seconds};
        }
        return new int[] {Alliances.NONE, 0};
    }

    /**
     * Whether {@code attacker} may assault {@code defender}: a war it declared, its notice over.
     */
    public static boolean mayAssault(final MinecraftServer server, final int attacker, final int defender)
    {
        return Wars.get(server).isOpen(attacker, defender, server.overworld().getGameTime(), noticeTicks());
    }

    /**
     * Applies an action of the player's colony toward another.
     *
     * @return a refusal for the player, or null when it went through (or changed nothing)
     */
    @Nullable
    public static String apply(final ServerPlayer player, final IColony colony, final IColony other, final int action)
    {
        final MinecraftServer server = player.server;
        final Alliances alliances = Alliances.get(server);
        final Wars wars = Wars.get(server);
        final int me = colony.getID();
        final int you = other.getID();
        final int before = relation(server, alliances, me, you)[0];
        // An abandoned town has no relation left to keep and no one to answer: no war, alliance nor treaty with it
        if (fr.kodistan.interregne.politics.membres.Membres.abandonnee(other) || fr.kodistan.interregne.politics.membres.Membres.abandonnee(colony))
        {
            return other.getName() + " est abandonnée : personne ne la dirige.";
        }
        switch (action)
        {
            case DiplomacyActionPayload.PROPOSE ->
            {
                if (wars.between(me, you))
                {
                    return "Pas d'alliance en temps de guerre : fais d'abord la paix.";
                }
                alliances.doPropose(me, you);
                rewardIfAllied(server, alliances, colony, other);
            }
            case DiplomacyActionPayload.ACCEPT ->
            {
                if (wars.between(me, you))
                {
                    return "Pas d'alliance en temps de guerre : fais d'abord la paix.";
                }
                alliances.doAccept(me, you);
                rewardIfAllied(server, alliances, colony, other);
            }
            case DiplomacyActionPayload.WITHDRAW -> alliances.doWithdraw(me, you);
            // Les routes restent après une rupture (décision 19/11) : le lien est gardé pour une réalliance.
            case DiplomacyActionPayload.BREAK ->
            {
                if (alliances.doBreak(me, you))
                {
                    AllyAid.get(server).forget(me, you);
                    sendRecap(server, colony, other, WarRecapPayload.BREAK, new long[Wars.STAT_COUNT], 0, 0, 0, 0, new int[2]);
                }
            }
            case DiplomacyActionPayload.DECLARE_WAR ->
            {
                final String refusal = declareWar(player, wars, alliances, colony, other);
                if (refusal != null)
                {
                    return refusal;
                }
            }
            case DiplomacyActionPayload.MAKE_PEACE ->
            {
                if (!wars.declaredBy(me, you))
                {
                    return wars.declaredBy(you, me) ? "Seul celui qui a déclaré la guerre peut y mettre fin." : null;
                }
                abandon(server, colony, other);
            }
            case DiplomacyActionPayload.CAPITULATE ->
            {
                return capitulate(server, wars, colony, other);
            }
            case DiplomacyActionPayload.DEMAND_SURRENDER ->
            {
                return demandSurrender(server, wars, colony, other);
            }
            default ->
            {
            }
        }
        final int after = relation(server, alliances, me, you)[0];
        if (after != before && (after == Alliances.ALLIED || before == Alliances.ALLIED))
        {
            fr.kodistan.interregne.admin.AdminJournal.alliance(colony, other, after == Alliances.ALLIED);
        }
        if (after != before)
        {
            tell(server, colony, other, after);
            Alliances.broadcast(server, colony, other);
        }
        return null;
    }

    @Nullable
    private static String declareWar(final ServerPlayer player, final Wars wars, final Alliances alliances, final IColony colony, final IColony other)
    {
        final int me = colony.getID();
        final int you = other.getID();
        if (fr.kodistan.interregne.admin.Pause.active())
        {
            return fr.kodistan.interregne.admin.Pause.REFUS;
        }
        if (alliances.areAllied(me, you))
        {
            return "Ville alliée : romps l'alliance avant de déclarer la guerre.";
        }
        if (wars.between(me, you))
        {
            return "Il y a déjà une guerre entre ces deux villes.";
        }
        // The tutorial's rival (tutorial.Rivale): free, no notice, no shield; the war road is still built and stays
        final boolean tuto = fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(player.server, me, you);
        final String tropTot = tuto ? fr.kodistan.interregne.tutorial.Rivale.refusDeclaration(player.server, me) : null;
        if (tropTot != null)
        {
            return tropTot;
        }
        final long shield = tuto ? 0L : wars.shieldLeft(you, player.server.overworld().getGameTime());
        if (shield > 0)
        {
            return other.getName() + " est sous bouclier encore " + (int) Math.ceil(shield / 1200.0) + " min.";
        }
        // Sans route entre les deux colonies, la déclaration en trace une (payée par le trésor du déclarant).
        final boolean needsRoad = RouteRegistry.get(player.server).roadBetween(me, you) < 0 && !WarRoad.building(me, you);
        final long roadCost = needsRoad && !tuto ? Config.WAR_ROAD_COST.get() : 0L;
        final PaiementVille[] route = new PaiementVille[1];
        final String refusal = tuto ? null : payDeclaration(player.server, player, colony, Config.WAR_DECLARATION_COST.get(), roadCost, paid -> route[0] = paid);
        if (refusal != null)
        {
            return refusal;
        }
        cutTies(player.server, me, you);
        wars.declare(me, you, player.server.overworld().getGameTime() - (tuto ? noticeTicks() + 1 : 0));
        if (needsRoad)
        {
            WarRoad.start(player.serverLevel(), colony, other, route[0]);
        }
        if (tuto)
        {
            fr.kodistan.interregne.tutorial.Rivale.onDeclaration(player.server, colony, other, player);
        }
        return null;
    }

    /**
     * Pays a war declaration from the declaring colony: its Influence is checked before anything is taken, then the
     * treasury and {@code player}'s coins (null for the treasury alone) pay the road ({@code roadCost}, 0 without one), then
     * the Influence is spent. Nothing is ever taken without the rest: a failed Influence spend gives the road's price back.
     *
     * @param route told what was paid for the road, to give it back if none can be traced
     * @return the refusal, or null once everything is paid
     */
    @Nullable
    public static String payDeclaration(final MinecraftServer server, @Nullable final ServerPlayer player, final IColony colony, final long cost, final long roadCost,
      final java.util.function.Consumer<PaiementVille> route)
    {
        final String lacking = "Déclarer la guerre coûte " + cost + " d'Influence de ta ville : il lui en manque.";
        if (Influence.get(server, colony.getID()) < cost)
        {
            return lacking;
        }
        final PaiementVille paid = PaiementVille.payer(server, player, colony, roadCost);
        if (paid == null)
        {
            return PaiementVille.manque(server, player, colony, roadCost, "la route de guerre");
        }
        if (!Influence.trySpend(server, colony.getID(), cost, "déclaration de guerre"))
        {
            paid.rendre(server);
            return lacking;
        }
        route.accept(paid);
        return null;
    }

    /**
     * What a war declaration cuts between the two colonies: alliance and proposals, clan-aid reserves, and the trade
     * contracts, which end like those of a broken alliance (the buyer is refunded, the caravans are taken off the road).
     * Declaring war on an ally is refused, so this only finds a contract left by an admin shortcut; the contracts would
     * go anyway on the next tick, this just does not wait.
     */
    public static void cutTies(final MinecraftServer server, final int me, final int you)
    {
        Alliances.get(server).clearBetween(me, you);
        AllyAid.get(server).forget(me, you);
        Contracts.get(server).cancelBetween(server, me, you);
    }

    /**
     * The defender ends the war it suffers by paying the tribute from its treasury to the attacker's. Counts as a loss:
     * the attacker's troops go home and the defender gets the shield.
     */
    @Nullable
    private static String capitulate(final MinecraftServer server, final Wars wars, final IColony colony, final IColony attacker)
    {
        if (!wars.declaredBy(attacker.getID(), colony.getID()))
        {
            return "Seule la ville attaquée peut capituler.";
        }
        if (fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(server, colony.getID(), attacker.getID()))
        {
            // It would come back 30 s after being paid: the act only ends with an assault repelled
            return attacker.getName() + " refuse ta reddition : repousse son assaut.";
        }
        final long tribute = WarRules.takeTribute(RegionalTreasury.get(server), colony, attacker, Config.WAR_TRIBUTE_PERCENT.get(), 0L);
        if (WarMarches.marching(attacker.getID(), colony.getID()))
        {
            WarMarches.recall(server, attacker, colony.getID());
        }
        if (WarAssaults.assaulting(attacker.getID(), colony.getID()))
        {
            WarAssaults.recall(attacker, colony.getID());
        }
        settle(server, attacker, colony, WarRecapPayload.CAPITULATION,
          "§e" + colony.getName() + " capitule§r devant " + attacker.getName() + " et lui verse " + tribute + " couronnes de tribut.", tribute);
        return null;
    }

    /**
     * The defender ends the war by forcing the attacker to surrender, once it repelled an assault or the attacker has
     * stayed idle long enough ({@link WarRules#surrenderWait}). The attacker loses: a tribute from its treasury to the
     * defender (the capitulation's amount at most, the reserve untouched), the Influence to the defender, the shield to
     * the attacker.
     */
    @Nullable
    private static String demandSurrender(final MinecraftServer server, final Wars wars, final IColony colony, final IColony attacker)
    {
        if (!wars.declaredBy(attacker.getID(), colony.getID()))
        {
            return "Seule la ville attaquée peut exiger la reddition.";
        }
        if (fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(server, colony.getID(), attacker.getID()))
        {
            return attacker.getName() + " refuse de se rendre : repousse son assaut.";
        }
        final long wait = WarRules.surrenderWait(server, attacker.getID(), colony.getID());
        if (wait != 0)
        {
            return wait < 0 ? "Pas pour l'instant : la guerre n'est pas encore ouverte, ou les troupes de " + attacker.getName() + " sont en campagne."
                            : "Attends encore " + (wait / 1200 + 1) + " min d'inaction de " + attacker.getName() + ".";
        }
        if (WarMarches.marching(attacker.getID(), colony.getID()))
        {
            WarMarches.recall(server, attacker, colony.getID());
        }
        if (WarAssaults.assaulting(attacker.getID(), colony.getID()))
        {
            WarAssaults.recall(attacker, colony.getID());
        }
        final long tribute = WarRules.takeTribute(RegionalTreasury.get(server), attacker, colony, Config.WAR_TRIBUTE_PERCENT.get(), Config.WAR_TREASURY_RESERVE.get());
        settle(server, attacker, colony, WarRecapPayload.REDDITION,
          "§a" + colony.getName() + " exige la reddition§r de " + attacker.getName() + (tribute > 0 ? " et reçoit " + tribute + " couronnes de tribut." : "."), tribute);
        return null;
    }

    /**
     * {@code WarAssaults.end}: an assault of this war was repelled (troops all fallen, or time out). The attacker loses
     * the war with the demanded surrender's terms (Duncan, 2026-12-24): tribute, Influence to the defender, shield to
     * the attacker. Nothing when the war is already over (the tutorial rival closes its own). Without a blow struck
     * ({@code engaged} false) the defender gets no Influence, or two complicit towns could farm it (GUE-06).
     */
    public static void assaultRepelled(final MinecraftServer server, final IColony attacker, final IColony defender, final boolean engaged)
    {
        if (!Wars.get(server).declaredBy(attacker.getID(), defender.getID()))
        {
            return;
        }
        if (WarMarches.marching(attacker.getID(), defender.getID()))
        {
            WarMarches.recall(server, attacker, defender.getID());
        }
        // The tutorial's rival takes nothing: the player only tries again
        final long tribute = fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(server, attacker.getID(), defender.getID()) ? 0L
          : WarRules.takeTribute(RegionalTreasury.get(server), attacker, defender, Config.WAR_TRIBUTE_PERCENT.get(), Config.WAR_TREASURY_RESERVE.get());
        settle(server, attacker, defender, WarRecapPayload.REPOUSSE,
          defender.getName() + " repousse l'assaut de " + attacker.getName() + " et gagne la guerre"
            + (tribute > 0 ? " : " + tribute + " couronnes de tribut." : "."), tribute, engaged);
    }

    /**
     * The declarer gives up its war: a defeat. Troops still on the road or on the field go home first (so the last
     * assault counts in the tally), then the defender wins: shield and Influence, no tribute.
     */
    private static void abandon(final MinecraftServer server, final IColony attacker, final IColony defender)
    {
        if (WarMarches.marching(attacker.getID(), defender.getID()))
        {
            WarMarches.recall(server, attacker, defender.getID());
        }
        if (WarAssaults.assaulting(attacker.getID(), defender.getID()))
        {
            WarAssaults.recall(attacker, defender.getID());
        }
        settle(server, attacker, defender, WarRecapPayload.ABANDON,
          "§a" + attacker.getName() + " abandonne§r la guerre contre " + defender.getName() + ".", 0);
    }

    /** An alliance stands between the two (a proposal can complete a crossing one): its signing earns Influence once per pair. */
    private static void rewardIfAllied(final MinecraftServer server, final Alliances alliances, final IColony a, final IColony b)
    {
        if (alliances.areAllied(a.getID(), b.getID()))
        {
            InfluenceSources.allianceSigned(server, alliances, a, b);
            fr.kodistan.interregne.routes.AllianceRoad.start(server, a, b);
        }
    }

    /**
     * /admin: {@code attacker} declares war on {@code defender}, free (no Influence, a war road built for nothing when
     * they have none), with its notice or {@code immediate}ly open. A shield or an alliance does not stop it: the
     * Intendance decides.
     *
     * @return null when done, or why not
     */
    @Nullable
    public static String adminDeclare(final MinecraftServer server, final IColony attacker, final IColony defender, final boolean immediate)
    {
        final int me = attacker.getID();
        final int you = defender.getID();
        if (me == you)
        {
            return "Choisis deux villes différentes.";
        }
        final Wars wars = Wars.get(server);
        if (wars.between(me, you))
        {
            return "Il y a déjà une guerre entre ces deux villes.";
        }
        final boolean wasAllied = Alliances.get(server).areAllied(me, you);
        cutTies(server, me, you);
        final long now = server.overworld().getGameTime();
        wars.declare(me, you, immediate ? now - noticeTicks() - 1 : now);
        if (RouteRegistry.get(server).roadBetween(me, you) < 0 && !WarRoad.building(me, you))
        {
            WarRoad.start(server.overworld(), attacker, defender, null);
        }
        if (wasAllied)
        {
            fr.kodistan.interregne.admin.AdminJournal.alliance(attacker, defender, false);
        }
        if (immediate)
        {
            notifyMembers(server, defender, "§c" + attacker.getName() + " te déclare la guerre§r : les assauts sont possibles dès maintenant.");
            notifyMembers(server, attacker, "Guerre déclarée à " + defender.getName() + " : les assauts sont possibles dès maintenant.");
        }
        else
        {
            tell(server, attacker, defender, Alliances.WAR_OUT_NOTICE);
        }
        Alliances.broadcast(server, attacker, defender);
        return null;
    }

    /** /admin: the notice of the war of {@code attacker} on {@code defender} is over now. */
    @Nullable
    public static String adminOpenNow(final MinecraftServer server, final IColony attacker, final IColony defender)
    {
        final Wars wars = Wars.get(server);
        if (!wars.declaredBy(attacker.getID(), defender.getID()))
        {
            return "Aucune guerre de " + attacker.getName() + " contre " + defender.getName() + ".";
        }
        if (!wars.open(attacker.getID(), defender.getID(), server.overworld().getGameTime(), noticeTicks()))
        {
            return "Cette guerre est déjà ouverte.";
        }
        notifyMembers(server, defender, "§cLe préavis est levé§r : " + attacker.getName() + " peut t'attaquer dès maintenant.");
        notifyMembers(server, attacker, "Le préavis est levé : tu peux attaquer " + defender.getName() + " dès maintenant.");
        Alliances.broadcast(server, attacker, defender);
        return null;
    }

    /**
     * /admin: the two towns are allied at once, as if both had signed: Influence of a first signing and the alliance
     * road, as a real signing gives (the /diplomatie command gives neither the Influence).
     */
    @Nullable
    public static String adminAlly(final MinecraftServer server, final IColony a, final IColony b)
    {
        if (a.getID() == b.getID())
        {
            return "Choisis deux villes différentes.";
        }
        final Alliances alliances = Alliances.get(server);
        if (alliances.areAllied(a.getID(), b.getID()))
        {
            return a.getName() + " et " + b.getName() + " sont déjà alliées.";
        }
        if (Wars.get(server).between(a.getID(), b.getID()))
        {
            return "Elles sont en guerre : finis d'abord la guerre.";
        }
        alliances.doPropose(a.getID(), b.getID());
        alliances.doAccept(b.getID(), a.getID());
        rewardIfAllied(server, alliances, a, b);
        fr.kodistan.interregne.admin.AdminJournal.alliance(a, b, true);
        tell(server, a, b, Alliances.ALLIED);
        Alliances.broadcast(server, a, b);
        return null;
    }

    /** /admin: the alliance of the two towns is broken, as when one of them breaks it (their road stays). */
    @Nullable
    public static String adminBreak(final MinecraftServer server, final IColony a, final IColony b)
    {
        final Alliances alliances = Alliances.get(server);
        if (!alliances.doBreak(a.getID(), b.getID()))
        {
            return a.getName() + " et " + b.getName() + " ne sont pas alliées.";
        }
        AllyAid.get(server).forget(a.getID(), b.getID());
        sendRecap(server, a, b, WarRecapPayload.BREAK, new long[Wars.STAT_COUNT], 0, 0, 0, 0, new int[2]);
        fr.kodistan.interregne.admin.AdminJournal.alliance(a, b, false);
        tell(server, a, b, Alliances.NONE);
        Alliances.broadcast(server, a, b);
        return null;
    }

    /** How the Intendance closes a war from /admin. */
    public enum Issue
    {
        SANS_VAINQUEUR,
        VICTOIRE_ATTAQUANT,
        VICTOIRE_DEFENSEUR
    }

    /**
     * The Intendance ends a war (/admin). The order matters: marches and the assault are called back first (an assault
     * does not check its war again, it would go on with loot and ruins and no outcome), the assault respawns of both
     * towns are forgotten, then the war ends. With a winner it ends as {@link #settle} does: shield to the loser,
     * Influence to the winner, no tribute; without one, nobody gets anything. No crown is created or taken.
     *
     * @return null when done, or why not
     */
    @Nullable
    public static String forceEnd(final MinecraftServer server, final IColony attacker, final IColony defender, final Issue issue)
    {
        final int a = attacker.getID();
        final int d = defender.getID();
        if (!Wars.get(server).declaredBy(a, d))
        {
            return "Aucune guerre de " + attacker.getName() + " contre " + defender.getName() + ".";
        }
        if (WarMarches.marching(a, d))
        {
            WarMarches.recall(server, attacker, d);
        }
        if (WarAssaults.assaulting(a, d))
        {
            WarAssaults.recall(attacker, d);
        }
        final java.util.Set<java.util.UUID> players = new java.util.HashSet<>(attacker.getPermissions().getPlayers().keySet());
        players.addAll(defender.getPermissions().getPlayers().keySet());
        // An ally who died helping would otherwise still come back at the defender's hall (NEU-06)
        for (final int[] pair : Alliances.get(server).alliedPairs())
        {
            final int ally = pair[0] == a || pair[0] == d ? pair[1] : pair[1] == a || pair[1] == d ? pair[0] : -1;
            final IColony allied = ally < 0 ? null : IColonyManager.getInstance().getColonyByWorld(ally, server.overworld());
            if (allied != null)
            {
                players.addAll(allied.getPermissions().getPlayers().keySet());
            }
        }
        fr.kodistan.interregne.war.AssaultRespawn.forget(players);
        switch (issue)
        {
            case VICTOIRE_ATTAQUANT -> settle(server, attacker, defender, WarRecapPayload.CONQUEST,
              "§c" + attacker.getName() + " l'emporte§r sur " + defender.getName() + " : la guerre est close par l'Intendance.", 0);
            case VICTOIRE_DEFENSEUR -> settle(server, attacker, defender, WarRecapPayload.REDDITION,
              "§a" + defender.getName() + " l'emporte§r sur " + attacker.getName() + " : la guerre est close par l'Intendance.", 0);
            case SANS_VAINQUEUR ->
            {
                Wars.get(server).end(a, d);
                fr.kodistan.interregne.tutorial.Rivale.onVengeanceManquee(server, attacker, defender);
                Proclamations.announce(server, "La guerre entre " + attacker.getName() + " et " + defender.getName() + " est close par l'Intendance.");
                Alliances.broadcast(server, attacker, defender);
            }
        }
        return null;
    }

    /**
     * The attacker won by force: called when the defender's town hall falls.
     */
    public static void victory(final MinecraftServer server, final IColony winner, final IColony loser)
    {
        settle(server, winner, loser, WarRecapPayload.CONQUEST, loser.getName() + " est tombée : " + winner.getName() + " a pris son hôtel de ville.", 0);
        fr.kodistan.interregne.tutorial.Rivale.onVictoire(server, winner, loser);
    }

    /**
     * Ends a war with a winner: the attacker after a conquest or a capitulation, the defender after an abandon or a
     * demanded surrender. The defender gets the shield (it is the one a new war would hit), except after a demanded
     * surrender where the attacker, who lost, does ({@link WarRules#shielded}); the winning colony gets the Influence.
     */
    private static void settle(final MinecraftServer server, final IColony attacker, final IColony defender, final int outcome, final String news,
                               final long tribute)
    {
        settle(server, attacker, defender, outcome, news, tribute, true);
    }

    private static void settle(final MinecraftServer server, final IColony attacker, final IColony defender, final int outcome, final String news,
                               final long tribute, final boolean victoryInfluence)
    {
        final Wars wars = Wars.get(server);
        // Read before end(), which forgets the war's tally.
        final long[] tally = wars.stats(attacker.getID(), defender.getID());
        final long declaredAt = wars.declaredAt(attacker.getID(), defender.getID());
        // The contingents go home on AllyAid's next tick, once no war is left on the defender: read their figures now
        final int[] aid = AllyAid.get(server).tally(defender.getID());
        if (!wars.end(attacker.getID(), defender.getID()))
        {
            return;
        }
        final IColony winner = WarRules.defenderWins(outcome) ? defender : attacker;
        final IColony loser = winner == attacker ? defender : attacker;
        final long shieldTicks = Config.WAR_SHIELD_SECONDS.get() * 20L;
        // The tutorial's rival, winner or loser, never waits for a shield: neither the player's next war nor its own
        final boolean rivalePerd = fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(server, winner.getID(), loser.getID());
        final boolean rivaleGagne = fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(server, loser.getID(), winner.getID());
        final int abri = WarRules.shielded(outcome, attacker.getID(), defender.getID());
        if (!rivaleGagne && !fr.kodistan.interregne.tutorial.Rivale.estRivale(server, abri))
        {
            wars.shield(abri, server.overworld().getGameTime() + shieldTicks);
        }
        final long influence = victoryInfluence ? Config.WAR_VICTORY_INFLUENCE.get() : 0L;
        if (influence > 0)
        {
            Influence.add(server, winner.getID(), influence, "victoire sur " + loser.getName());
        }
        if (rivalePerd || rivaleGagne)
        {
            // A town's tutorial is its own business: no horn for everybody else on the server
            notifyMembers(server, winner, news);
            notifyMembers(server, loser, news);
        }
        else
        {
            Proclamations.announce(server, news);
        }
        final int minutes = (int) Math.ceil(shieldTicks / 1200.0);
        // Tutorial n°2: the rival comes back once the town is rebuilt, whatever the shield says
        final boolean tuto = rivaleGagne;
        final String shieldNote = tuto && loser == defender ? "tes bâtiments se relèvent sans frais. Reparle au messager pour réessayer."
                                : tuto ? "déclare-lui à nouveau la guerre."
                                : "personne ne peut te déclarer la guerre pendant " + minutes + " min.";
        final String gain = influence > 0 ? "+" + influence + " d'Influence" : "";
        if (outcome == WarRecapPayload.REDDITION)
        {
            notifyMembers(server, attacker, "Reddition exigée par " + defender.getName() + " : " + (tribute > 0 ? tribute + " couronnes de tribut versées, " : "")
                                              + shieldNote);
        }
        else if (outcome == WarRecapPayload.REPOUSSE)
        {
            notifyMembers(server, attacker, "Assaut repoussé, guerre perdue : " + (tribute > 0 ? tribute + " couronnes de tribut versées, " : "") + shieldNote);
        }
        else if (outcome == WarRecapPayload.ABANDON)
        {
            notifyMembers(server, defender, attacker.getName() + " abandonne la guerre : " + (gain.isEmpty() ? "" : gain + ", et ") + shieldNote);
        }
        else
        {
            notifyMembers(server, defender, "Guerre perdue contre " + attacker.getName() + " : " + shieldNote);
        }
        if (outcome != WarRecapPayload.CONQUEST)
        {
            fr.kodistan.interregne.tutorial.Rivale.onVengeanceManquee(server, attacker, defender);
        }
        Alliances.broadcast(server, attacker, defender);
        final long now = server.overworld().getGameTime();
        // No shield line against the tutorial's rival: it comes back, or it is about to disappear
        sendRecap(server, winner, loser, outcome, tally, declaredAt < 0 ? 0 : now - declaredAt, tribute, influence,
          rivaleGagne ? WarRecapPayload.TUTO : rivalePerd ? 0L : shieldTicks, aid);
    }

    /**
     * Opens the recap screen for both colonies' online members (victory side for the winner's, defeat side for the
     * loser's; for a break, "winner" is the colony that broke).
     */
    private static void sendRecap(final MinecraftServer server, final IColony winner, final IColony loser, final int outcome, final long[] tally,
                                  final long duration, final long tribute, final long influence, final long shieldTicks, final int[] aid)
    {
        final BannerPatternLayers winnerFlag = winner.getColonyFlag() == null ? BannerPatternLayers.EMPTY : winner.getColonyFlag();
        final BannerPatternLayers loserFlag = loser.getColonyFlag() == null ? BannerPatternLayers.EMPTY : loser.getColonyFlag();
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            final boolean won = winner.getPermissions().isColonyMember(player);
            if (!won && !loser.getPermissions().isColonyMember(player))
            {
                continue;
            }
            final WarRecapPayload recap = new WarRecapPayload(won, outcome, winner.getName(), loser.getName(), winnerFlag, loserFlag, duration,
              (int) tally[Wars.ASSAULTS], (int) tally[Wars.SENT], (int) tally[Wars.LOST], (int) tally[Wars.DESTROYED], tally[Wars.LOOT],
              (int) tally[Wars.FALLEN], tribute, influence, shieldTicks, aid[0], aid[1]);
            if (outcome == WarRecapPayload.CONQUEST && fr.kodistan.interregne.tutorial.Rivale.estRivale(server, loser.getID()))
            {
                // The rival's town falls to ruins now: the screen would hide it
                fr.kodistan.interregne.tutorial.Effondrement.bilanApres(server, player, recap);
            }
            else
            {
                PacketDistributor.sendToPlayer(player, recap);
            }
        }
    }

    /**
     * Tells both colonies' online members what just changed.
     */
    private static void tell(final MinecraftServer server, final IColony colony, final IColony other, final int status)
    {
        final Component toOther;
        final String toMe;
        switch (status)
        {
            case Alliances.SENT ->
            {
                // The key as the reader has set it: his client writes it
                toOther = Component.literal(colony.getName() + " te propose une alliance. Réponds-lui depuis la Diplomatie (touche ")
                            .append(Component.keybind("key.interregne.diplomatie")).append(").");
                toMe = null;
            }
            case Alliances.ALLIED ->
            {
                toMe = "Alliance conclue entre " + colony.getName() + " et " + other.getName() + ".";
                toOther = Component.literal(toMe);
            }
            case Alliances.WAR_OUT_NOTICE, Alliances.WAR_OUT ->
            {
                final int minutes = (int) Math.ceil(Config.WAR_NOTICE_SECONDS.get() / 60.0);
                toOther = Component.literal("§c" + colony.getName() + " te déclare la guerre§r : assauts possibles dans " + minutes + " min. Capituler : Diplomatie (touche ")
                            .append(Component.keybind("key.interregne.diplomatie")).append(").");
                // The tutorial's rival is assaulted at once
                toMe = "Guerre déclarée à " + other.getName()
                         + (fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(server, colony.getID(), other.getID()) ? "." : " : assauts possibles dans " + minutes + " min.");
            }
            default ->
            {
                toOther = Component.literal("Plus aucun lien diplomatique avec " + colony.getName() + ".");
                toMe = null;
            }
        }
        notifyMembers(server, other, toOther);
        if (toMe != null)
        {
            notifyMembers(server, colony, toMe);
        }
    }

    public static void notifyMembers(final MinecraftServer server, final IColony colony, final String text)
    {
        notifyMembers(server, colony, Component.literal(text));
    }

    private static void notifyMembers(final MinecraftServer server, final IColony colony, final Component text)
    {
        for (final ServerPlayer member : server.getPlayerList().getPlayers())
        {
            if (colony.getPermissions().isColonyMember(member))
            {
                member.sendSystemMessage(text);
            }
        }
    }

    /**
     * Announces a war when its notice runs out, and refreshes both colonies' pages.
     */
    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK_EVERY != 0 || server.overworld() == null || fr.kodistan.interregne.admin.Pause.active())
        {
            return;
        }
        final Wars wars = Wars.get(server);
        for (final int[] war : wars.takeNewlyOpen(server.overworld().getGameTime(), noticeTicks()))
        {
            final IColony attacker = IColonyManager.getInstance().getColonyByWorld(war[0], server.overworld());
            final IColony defender = IColonyManager.getInstance().getColonyByWorld(war[1], server.overworld());
            if (attacker == null || defender == null)
            {
                continue;
            }
            // The tutorial's cards tell its war: « La guerre est ouverte » just before « Déclare la guerre » reads as a contradiction
            if (fr.kodistan.interregne.tutorial.Rivale.estRivale(server, war[0]) || fr.kodistan.interregne.tutorial.Rivale.estRivale(server, war[1]))
            {
                Alliances.broadcast(server, attacker, defender);
                continue;
            }
            notifyMembers(server, attacker, "§cLa guerre contre " + defender.getName() + " est ouverte§r : tu peux l'assaillir.");
            notifyMembers(server, defender, "§cLa guerre avec " + attacker.getName() + " est ouverte§r.");
            Alliances.broadcast(server, attacker, defender);
        }
    }

    /**
     * Test and admin shortcuts, bypassing rank and cost:
     * {@code /diplomatie allier|rompre|guerre|paix|etat <colonie> <colonie>}; {@code guerre} takes an optional
     * {@code immediat} flag that skips the notice.
     */
    @SubscribeEvent
    public static void onCommands(final RegisterCommandsEvent event)
    {
        final var root = literal("diplomatie").requires(source -> source.hasPermission(2));
        for (final String verb : new String[] {"allier", "rompre", "guerre", "paix", "etat"})
        {
            root.then(literal(verb)
              .then(argument("a", IntegerArgumentType.integer(1))
                .then(argument("b", IntegerArgumentType.integer(1))
                  .executes(ctx -> admin(ctx, verb, false))
                  .then(argument("immediat", BoolArgumentType.bool()).executes(ctx -> admin(ctx, verb, BoolArgumentType.getBool(ctx, "immediat")))))));
        }
        event.getDispatcher().register(root);
    }

    private static int admin(final CommandContext<CommandSourceStack> ctx, final String verb, final boolean immediate)
    {
        final MinecraftServer server = ctx.getSource().getServer();
        final var level = server.overworld();
        final IColony a = IColonyManager.getInstance().getColonyByWorld(IntegerArgumentType.getInteger(ctx, "a"), level);
        final IColony b = IColonyManager.getInstance().getColonyByWorld(IntegerArgumentType.getInteger(ctx, "b"), level);
        if (a == null || b == null || a.getID() == b.getID())
        {
            ctx.getSource().sendFailure(Component.literal("Deux villes différentes de l'overworld sont attendues (numéros)."));
            return 0;
        }
        final Alliances alliances = Alliances.get(server);
        final Wars wars = Wars.get(server);
        final int me = a.getID();
        final int you = b.getID();
        switch (verb)
        {
            case "allier" ->
            {
                wars.end(me, you);
                wars.end(you, me);
                alliances.doPropose(me, you);
                alliances.doAccept(you, me);
                fr.kodistan.interregne.routes.AllianceRoad.start(server, a, b);
            }
            case "rompre" ->
            {
                alliances.doBreak(me, you);
                AllyAid.get(server).forget(me, you);
            }
            case "guerre" ->
            {
                cutTies(server, me, you);
                wars.declare(me, you, immediate ? level.getGameTime() - noticeTicks() : level.getGameTime());
            }
            case "paix" ->
            {
                wars.end(me, you);
                wars.end(you, me);
            }
            default ->
            {
            }
        }
        Alliances.broadcast(server, a, b);
        final int[] relation = relation(server, alliances, me, you);
        final String[] names = {"aucun lien", "alliés", "proposition envoyée", "proposition reçue", "guerre déclarée (préavis)", "en guerre (attaquant)",
          "guerre subie (préavis)", "en guerre (défenseur)"};
        ctx.getSource().sendSuccess(() -> Component.literal(a.getName() + " → " + b.getName() + " : " + names[relation[0]]
                                                              + (relation[1] > 0 ? " (" + relation[1] + " s)" : "")).withStyle(ChatFormatting.GOLD), false);
        return 1;
    }
}
