package fr.kodistan.interregne.politics;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.economy.PaiementVille;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.DiplomacySyncPayload.Etat;
import fr.kodistan.interregne.network.WarRecapPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * The rules between colonies: what one may do to another (ally, break, give up a war), and what follows the end of a war.
 * {@link Guerres} starts and runs the wars; {@link Alliances} and {@link Wars} only keep the state.
 * <p>
 * An alliance and a war exclude each other: an ally cannot be attacked (break first), and no alliance is
 * proposed or accepted while at war. Breaking an alliance lets the road between the two decay.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Diplomacy
{
    private Diplomacy()
    {
    }

    /** What stands between {@code me} and {@code you}, as the page of {@code me} shows it. */
    public static Etat etat(final MinecraftServer server, final int me, final int you)
    {
        final Wars wars = Wars.get(server);
        final Wars.War war = wars.entre(me, you);
        if (war != null)
        {
            return war.etat() == Wars.Etat.MARCHE ? Etat.MARCHE : Etat.BATAILLE;
        }
        return switch (Alliances.get(server).status(me, you))
        {
            case Alliances.ALLIED -> Etat.ALLIEE;
            case Alliances.SENT -> Etat.PROPOSEE;
            case Alliances.RECEIVED -> Etat.RECUE;
            default -> wars.shieldLeft(you, server.overworld().getGameTime()) > 0 ? Etat.PROTEGEE : Etat.NEUTRE;
        };
    }

    /**
     * Whether {@code attacker} is at war with {@code defender} as the one that attacks, on the road or in battle.
     */
    public static boolean mayAssault(final MinecraftServer server, final int attacker, final int defender)
    {
        return Wars.get(server).declaredBy(attacker, defender);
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
        final Etat before = etat(server, me, you);
        if (action == DiplomacyActionPayload.SE_RENDRE)
        {
            return Guerres.seRendre(server, colony, other);
        }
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
                    return "Pas d'alliance pendant une guerre.";
                }
                alliances.doPropose(me, you);
                rewardIfAllied(server, alliances, colony, other);
            }
            case DiplomacyActionPayload.ACCEPT ->
            {
                if (wars.between(me, you))
                {
                    return "Pas d'alliance pendant une guerre.";
                }
                alliances.doAccept(me, you);
                rewardIfAllied(server, alliances, colony, other);
            }
            case DiplomacyActionPayload.REFUSE ->
            {
                if (before == Etat.RECUE)
                {
                    alliances.doWithdraw(me, you);
                }
            }
            // Les routes restent après une rupture (décision 19/11) : le lien est gardé pour une réalliance.
            case DiplomacyActionPayload.BREAK ->
            {
                if (alliances.doBreak(me, you))
                {
                    AllyAid.get(server).forget(me, you);
                    sendRecap(server, colony, other, WarRecapPayload.BREAK, new long[Wars.STAT_COUNT], 0, 0, 0, 0, new int[2]);
                }
            }
            default ->
            {
            }
        }
        final Etat after = etat(server, me, you);
        if (after != before && (after == Etat.ALLIEE || before == Etat.ALLIEE))
        {
            fr.kodistan.interregne.admin.AdminJournal.alliance(colony, other, after == Etat.ALLIEE);
        }
        if (after != before)
        {
            tell(server, colony, other, after);
            Alliances.broadcast(server, colony, other);
        }
        return null;
    }

    /**
     * Pays an attack from the attacking colony: its Influence is checked before anything is taken, then the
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
        final String lacking = "Attaquer coûte " + cost + " d'Influence de ta ville : il lui en manque.";
        if (Influence.get(server, colony.getID()) < cost)
        {
            return lacking;
        }
        final PaiementVille paid = PaiementVille.payer(server, player, colony, roadCost);
        if (paid == null)
        {
            return PaiementVille.manque(server, player, colony, roadCost, "la route de guerre");
        }
        if (!Influence.trySpend(server, colony.getID(), cost, "attaque"))
        {
            paid.rendre(server);
            return lacking;
        }
        route.accept(paid);
        return null;
    }

    /**
     * What an attack cuts between the two colonies: alliance and proposals, clan-aid reserves, and the trade
     * contracts, which end like those of a broken alliance (the buyer is refunded, the caravans are taken off the road).
     * Attacking an ally is refused, so this only finds a contract left by an admin shortcut; the contracts would
     * go anyway on the next tick, this just does not wait.
     */
    public static void cutTies(final MinecraftServer server, final int me, final int you)
    {
        Alliances.get(server).clearBetween(me, you);
        AllyAid.get(server).forget(me, you);
        Contracts.get(server).cancelBetween(server, me, you);
    }

    /**
     * {@code WarAssaults.end}: the assault of this war was repelled (troops all fallen, or time out): the attacker loses the
     * war. Nothing when the war is already over (the tutorial rival closes its own).
     */
    public static void assaultRepelled(final MinecraftServer server, final IColony attacker, final IColony defender, final boolean engaged)
    {
        if (!Wars.get(server).declaredBy(attacker.getID(), defender.getID()))
        {
            return;
        }
        final long tribute = WarRules.takeTribute(RegionalTreasury.get(server), attacker, defender, WarRules.tributSiPerdu(server, attacker, defender));
        settle(server, attacker, defender, WarRecapPayload.REPOUSSEE,
          defender.getName() + " repousse l'attaque de " + attacker.getName() + " et gagne la guerre"
            + (tribute > 0 ? " : " + tribute + " couronnes de tribut." : "."), tribute, engaged);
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
        tell(server, a, b, Etat.ALLIEE);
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
        tell(server, a, b, Etat.NEUTRE);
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
     * The Intendance ends a war (/admin): called off without a winner ({@link Guerres#annuler}), or with one, as {@link #settle}
     * does but with no tribute. The troops and the assault respawns go first: an assault does not check its war again, it
     * would go on with loot and ruins and no outcome.
     *
     * @return null when done, or why not
     */
    @Nullable
    public static String forceEnd(final MinecraftServer server, final IColony attacker, final IColony defender, final Issue issue)
    {
        final int a = attacker.getID();
        final int d = defender.getID();
        final Wars.War war = Wars.get(server).war(a, d);
        if (war == null)
        {
            return "Aucune guerre de " + attacker.getName() + " contre " + defender.getName() + ".";
        }
        if (issue == Issue.SANS_VAINQUEUR)
        {
            Guerres.annuler(server, war, "L'Intendance l'a arrêtée.");
            return null;
        }
        Guerres.rappeler(server, attacker, d);
        Guerres.oublierReapparitions(server, a, d);
        final String close = " : la guerre est close par l'Intendance.";
        if (issue == Issue.VICTOIRE_ATTAQUANT)
        {
            // All that a taken town hall gives: without it, the tutorial's rival would stand, to be beaten and paid for again
            victory(server, attacker, defender, "§c" + attacker.getName() + " l'emporte§r sur " + defender.getName() + close);
        }
        else if (fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(server, d, a))
        {
            // As when its assault is repelled: otherwise it would attack again
            notifyMembers(server, defender, "§a" + defender.getName() + " l'emporte§r sur " + attacker.getName() + close);
            fr.kodistan.interregne.tutorial.Rivale.repousse(server, attacker, defender);
        }
        else
        {
            settle(server, attacker, defender, WarRecapPayload.REDDITION_ATTAQUANTE, "§a" + defender.getName() + " l'emporte§r sur " + attacker.getName() + close, 0, true);
        }
        return null;
    }

    /**
     * The attacker won by force: called when the defender's town hall falls.
     */
    public static void victory(final MinecraftServer server, final IColony winner, final IColony loser)
    {
        victory(server, winner, loser, loser.getName() + " est tombée : " + winner.getName() + " a pris son hôtel de ville.");
    }

    private static void victory(final MinecraftServer server, final IColony winner, final IColony loser, final String news)
    {
        fr.kodistan.interregne.tutorial.Butin.solder(server, winner, loser);
        settle(server, winner, loser, WarRecapPayload.CONQUETE, news, 0, true);
        fr.kodistan.interregne.tutorial.Rivale.onVictoire(server, winner, loser);
    }

    /**
     * Ends a war with a winner: {@link WarRules} says who, and who gets the Influence and the shield. The tribute is already paid.
     *
     * @param engaged whether a blow was struck
     */
    static void settle(final MinecraftServer server, final IColony attacker, final IColony defender, final int outcome, final String news,
                       final long tribute, final boolean engaged)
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
        final int abri = WarRules.shielded(outcome, attacker.getID(), defender.getID(), engaged);
        final boolean protege = abri != WarRules.PERSONNE && !rivaleGagne && !rivalePerd;
        if (protege)
        {
            wars.shield(abri, server.overworld().getGameTime() + shieldTicks);
        }
        // Nothing for the rival: its victory costs the player nothing, and gives it nothing
        final long influence = WarRules.influence(outcome, engaged) && !rivaleGagne ? Config.WAR_VICTORY_INFLUENCE.get() : 0L;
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
        if (rivaleGagne)
        {
            notifyMembers(server, loser, loser == defender ? "Tes bâtiments se relèvent sans frais. Reparle au messager pour réessayer."
                                           : "Tes couronnes et ta ville sont intactes : attaque-la de nouveau quand tu veux.");
        }
        else if (protege)
        {
            notifyMembers(server, loser, "Personne ne peut t'attaquer pendant " + (int) Math.ceil(shieldTicks / 1200.0) + " min.");
        }
        if (outcome != WarRecapPayload.CONQUETE)
        {
            fr.kodistan.interregne.tutorial.Rivale.onVengeanceManquee(server, attacker, defender);
        }
        Alliances.broadcast(server, attacker, defender);
        final long now = server.overworld().getGameTime();
        // No shield line against the tutorial's rival: it comes back, or it is about to disappear
        sendRecap(server, winner, loser, outcome, tally, declaredAt < 0 ? 0 : now - declaredAt, tribute, influence,
          rivaleGagne ? WarRecapPayload.TUTO : protege ? shieldTicks : 0L, aid);
    }

    /** Every member of this town, here or not; nobody for the tutorial's rival, whose owner is a stand-in. */
    private static java.util.Set<java.util.UUID> membres(final MinecraftServer server, final IColony colony)
    {
        return fr.kodistan.interregne.tutorial.Rivale.estRivale(server, colony.getID()) ? java.util.Set.of()
                 : colony.getPermissions().getPlayers().keySet().stream().filter(id -> Membership.isMember(colony, id)).collect(java.util.stream.Collectors.toSet());
    }

    /**
     * Opens the recap screen for both colonies' online members (victory side for the winner's, defeat side for the
     * loser's; for a break, "winner" is the colony that broke). Those who are away read a war's when they come back.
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
              (int) tally[Wars.SENT], (int) tally[Wars.LOST], (int) tally[Wars.DESTROYED], tally[Wars.LOOT],
              (int) tally[Wars.FALLEN], tribute, influence, shieldTicks, aid[0], aid[1], (int) tally[Wars.CRATES]);
            if (outcome == WarRecapPayload.CONQUETE && fr.kodistan.interregne.tutorial.Rivale.estRivale(server, loser.getID()))
            {
                // The rival's town falls to ruins now: the screen would hide it
                fr.kodistan.interregne.tutorial.Effondrement.bilanApres(server, player, recap);
            }
            else
            {
                PacketDistributor.sendToPlayer(player, recap);
            }
        }
        if (outcome == WarRecapPayload.BREAK)
        {
            return;
        }
        final java.util.Set<java.util.UUID> gagnants = membres(server, winner);
        final java.util.Set<java.util.UUID> absents = new java.util.HashSet<>(gagnants);
        absents.addAll(membres(server, loser));
        absents.removeIf(id -> server.getPlayerList().getPlayer(id) != null);
        for (final java.util.UUID absent : absents)
        {
            final WarRecapPayload recap = new WarRecapPayload(gagnants.contains(absent), outcome, winner.getName(), loser.getName(), winnerFlag, loserFlag, duration,
              (int) tally[Wars.SENT], (int) tally[Wars.LOST], (int) tally[Wars.DESTROYED], tally[Wars.LOOT],
              (int) tally[Wars.FALLEN], tribute, influence, shieldTicks, aid[0], aid[1], (int) tally[Wars.CRATES]);
            fr.kodistan.interregne.tutorial.Effondrement.bilanAuRetour(server, absent, recap, shieldTicks > 0 ? loser.getID() : WarRules.PERSONNE);
        }
    }

    /**
     * Tells both colonies' online members what just changed.
     */
    private static void tell(final MinecraftServer server, final IColony colony, final IColony other, final Etat etat)
    {
        final Component toOther;
        final String toMe;
        switch (etat)
        {
            case PROPOSEE ->
            {
                // The key as the reader has set it: his client writes it
                toOther = Component.literal(colony.getName() + " te propose une alliance. Réponds-lui depuis la Diplomatie (touche ")
                            .append(Component.keybind("key.interregne.diplomatie")).append(").");
                toMe = null;
            }
            case ALLIEE ->
            {
                toMe = "Alliance conclue entre " + colony.getName() + " et " + other.getName() + ".";
                toOther = Component.literal(toMe);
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

    /**
     * {@link #notifyMembers} for news nobody may miss: the members who are away read {@code absent} when they come back.
     *
     * @param absent a sentence beginning with an article, true whenever it is read (no time left in it)
     */
    public static void prevenir(final MinecraftServer server, final IColony colony, final String text, final String absent)
    {
        notifyMembers(server, colony, text);
        absents(server, colony, absent);
    }

    /** {@link #prevenir} for the members who are away only: those here have seen it. */
    public static void absents(final MinecraftServer server, final IColony colony, final String absent)
    {
        for (final java.util.UUID id : membres(server, colony))
        {
            if (server.getPlayerList().getPlayer(id) == null)
            {
                Absents.get(server).garder(id, absent);
            }
        }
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
     * Test and admin shortcuts, bypassing rank and cost:
     * {@code /diplomatie allier|rompre|arreter|etat <ville> <ville>}. A war is started by {@code /war assaut-de}.
     */
    @SubscribeEvent
    public static void onCommands(final RegisterCommandsEvent event)
    {
        final var root = literal("diplomatie").requires(source -> source.hasPermission(2));
        for (final String verb : new String[] {"allier", "rompre", "arreter", "etat"})
        {
            root.then(literal(verb)
              .then(argument("a", IntegerArgumentType.integer(1))
                .then(argument("b", IntegerArgumentType.integer(1))
                  .executes(ctx -> admin(ctx, verb)))));
        }
        event.getDispatcher().register(root);
    }

    private static void arreterGuerre(final MinecraftServer server, final int a, final int b)
    {
        final Wars.War war = Wars.get(server).entre(a, b);
        if (war != null)
        {
            Guerres.annuler(server, war, "L'Intendance l'a arrêtée.");
        }
    }

    private static int admin(final CommandContext<CommandSourceStack> ctx, final String verb)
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
        final int me = a.getID();
        final int you = b.getID();
        switch (verb)
        {
            case "allier" ->
            {
                arreterGuerre(server, me, you);
                alliances.doPropose(me, you);
                alliances.doAccept(you, me);
                fr.kodistan.interregne.routes.AllianceRoad.start(server, a, b);
            }
            case "rompre" ->
            {
                alliances.doBreak(me, you);
                AllyAid.get(server).forget(me, you);
            }
            case "arreter" -> arreterGuerre(server, me, you);
            default ->
            {
            }
        }
        Alliances.broadcast(server, a, b);
        final Etat etat = etat(server, me, you);
        final String nom = switch (etat)
        {
            case NEUTRE -> "aucun lien";
            case PROPOSEE -> "proposition envoyée";
            case RECUE -> "proposition reçue";
            case ALLIEE -> "alliés";
            case PROTEGEE -> "sous bouclier";
            case MARCHE -> "troupes en marche";
            case BATAILLE -> "bataille";
        };
        final String cote = !etat.guerre() ? "" : Wars.get(server).declaredBy(me, you) ? " (attaquant)" : " (défenseur)";
        ctx.getSource().sendSuccess(() -> Component.literal(a.getName() + " → " + b.getName() + " : " + nom + cote).withStyle(ChatFormatting.GOLD), false);
        return 1;
    }
}
