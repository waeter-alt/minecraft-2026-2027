package fr.kodistan.interregne.client.tutorial.conseils;

import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Conseil;
import fr.kodistan.interregne.client.tutorial.Contexte;
import fr.kodistan.interregne.tutorial.Parcours;
import org.jetbrains.annotations.Nullable;

/**
 * The tips of the town hall and of the buildings' windows (conception tuto-refonte 4, moments 9, 11, 14, 16, 17, 19; 8.7,
 * 8.11, 8.12), then their first openings ({@link Premieres}). Pure.
 * <p>
 * Facts read: {@code hutte} (building type of the window), {@code loin} (opened from more than 24 blocks: the warehouse's
 * « Un » / « Un stack » are refused from afar), {@code niveau} (its level), {@code peutAmeliorer} (the town hall's level 2
 * can be bought now), {@code chantier} (a site is under way on it).
 */
public final class Batiments
{
    public static final String BUT       = "Ton grand but : le niveau 2. Loge et nourris tes habitants : chacun te rapporte une caisse.";
    public static final String ENTREPOT  = "Voici tout ce que ta ville possède. Prends ce qu'il te faut.";
    public static final String BANQUE_DABORD = "Construis d'abord la banque.";
    /** Before the nuggets' game, on « Ramasser » (hesitation 5: « Clique les pépites » was read before any nugget showed). */
    public static final String JOUER     = "Joue : plus tu touches de pépites, plus tu gagnes.";
    /** The binôme's bubble on « Inviter un joueur » (mock-up {@code bulleTuto}). */
    public static final String INVITER   = "Invite ici ton binôme. Tu pourras aussi le faire plus tard.";
    public static final String ID_INVITER = "membres.inviter";
    /** What the bubble's link and button do (registered by Contenu). */
    public static final String ACTION_SEUL = "binome.seul";
    public static final String ACTION_INVITER = "binome.inviter";
    public static final String MEMBRES_ICI = "Invite ton binôme ici.";
    public static final String RECOLTE   = "Attrape ce qui tombe : plus tu en attrapes, plus tu gagnes.";
    /** The Dépôt's two other buttons, in a word each (naif-2). */
    public static final String RECOLTE_AUTRES = "Encaisser : sans jouer. Prendre : dans ton sac.";
    public static final String SOLDAT    = "Ton premier soldat. Il rejoint la garnison.";

    public static final String ID_BUT = "hub.but";
    public static final String ID_ENTREPOT = "entrepot.liste";
    /** The hub's page holding « Améliorer ». */
    static final String PAGE_AMELIORER = Anchors.hubPage("OVERVIEW");
    static final String PAGE_INTENDANCE = Anchors.hubPage("INTENDANCE");
    public static final String PAYER     = "Payer dépanne. À la longue, le bon bâtiment revient moins cher.";

    private Batiments()
    {
    }

    /**
     * The town hall's window (the hub).
     */
    @Nullable
    public static Conseil hub(final Contexte ctx)
    {
        // Opened from the end card, which names « hôtel de ville › Tutoriel »: its tool, nameless when the column is short (hesitation 6)
        if (ctx.oui("finIci") && ctx.visible(Anchors.HUB_TOOL_TUTORIAL))
        {
            return Conseil.cadre("hub.tutoriel", Anchors.HUB_TOOL_TUTORIAL);
        }
        final boolean niveau1 = ctx.etat().niveau("townhall") == 1 && !ctx.oui("chantier");
        final boolean ameliorer = niveau1 && !ctx.fait(Parcours.NIVEAU2) && (ctx.suit(Parcours.NIVEAU2) || ctx.oui("peutAmeliorer"));
        if (ameliorer && ctx.visible(Anchors.HUB_UPGRADE_BUTTON))
        {
            // Moment 17: the first upgrade, accompanied
            return Conseil.cadre("hub.ameliorer", Anchors.HUB_UPGRADE_BUTTON);
        }
        if (ameliorer && !ctx.visible(Anchors.HUB_UPGRADE) && ctx.visible(PAGE_AMELIORER))
        {
            // Opened on another page (the G key remembers the last one): its tab first, then the button (tour 1, T1)
            return Conseil.cadre("hub.page.ameliorer", PAGE_AMELIORER);
        }
        if (action(ctx.tache(), Parcours.INVITATION) && ctx.visible(Anchors.HUB_TOOL_MEMBERS))
        {
            // The card says « Hôtel de ville › Membres »: the tool, accompanied; with its sentence once stuck
            return ctx.cale() ? Conseil.sur("hub.membres", Anchors.HUB_TOOL_MEMBERS, MEMBRES_ICI) : Conseil.cadre("hub.membres", Anchors.HUB_TOOL_MEMBERS);
        }
        if (action(ctx.tache(), Parcours.SOIN))
        {
            if (ctx.visible(Anchors.HUB_GRIEVANCES_PAY))
            {
                return Conseil.sur("hub.doleance", Anchors.HUB_GRIEVANCES_PAY, PAYER);
            }
            return ctx.visible(PAGE_INTENDANCE) ? Conseil.cadre("hub.page.intendance", PAGE_INTENDANCE) : null;
        }
        if (niveau1 && !ctx.fait(Parcours.NIVEAU2) && !ctx.vu(ID_BUT))
        {
            // Moment 9 (8.7): the big goal, once
            return new Conseil(ID_BUT, Conseil.Zone.ancre(Anchors.HUB_UPGRADE), BUT, null, true, true);
        }
        return null;
    }

    /**
     * A building's window.
     */
    @Nullable
    public static Conseil hutte(final Contexte ctx)
    {
        final String type = ctx.fait("hutte", "");
        final Parcours.Tache tache = ctx.tache();
        switch (type)
        {
            case "warehouse" ->
            {
                if (!ctx.oui("loin") && !ctx.vu(ID_ENTREPOT) && ctx.visible(Anchors.WAREHOUSE_LIST))
                {
                    return Conseil.premiere(ID_ENTREPOT, Anchors.WAREHOUSE_LIST, ENTREPOT);
                }
                return null;
            }
            case "mine_couronnes" ->
            {
                if (ctx.ouvert(Parcours.OR) && ctx.etat().niveau("banque_regionale") < 1 && ctx.visible(Anchors.MINE_PLAY))
                {
                    // 8.12: « Ramasser » is greyed « Banque requise »
                    return Conseil.sur("mine.banque", Anchors.MINE_PLAY, BANQUE_DABORD).enAlerte();
                }
                if (action(tache, Parcours.FILONS))
                {
                    if (ctx.visible(Anchors.MINE_CASH))
                    {
                        return Conseil.cadre("mine.encaisser", Anchors.MINE_CASH);
                    }
                    if (ctx.visible(Anchors.MINE_PLAY))
                    {
                        return Conseil.sur("mine.jouer", Anchors.MINE_PLAY, JOUER);
                    }
                    // In the game itself: no first-opening bubble over the nuggets (integ-2)
                    return null;
                }
                return Premieres.batiment(ctx, type);
            }
            case "depot_regional" ->
            {
                if (action(tache, Parcours.RECOLTE))
                {
                    if (ctx.visible(Anchors.DEPOT_BONUS))
                    {
                        return Conseil.cadre("depot.encaisser", Anchors.DEPOT_BONUS);
                    }
                    if (ctx.visible(Anchors.DEPOT_HARVEST))
                    {
                        return new Conseil("depot.recolter", Conseil.Zone.ancre(Anchors.DEPOT_HARVEST), RECOLTE, RECOLTE_AUTRES, false, false);
                    }
                    return null;
                }
                return Premieres.batiment(ctx, type);
            }
            case "combatacademy" ->
            {
                if (action(tache, Parcours.RECRUTEMENT) && ctx.visible(Anchors.GARRISON_RECRUIT))
                {
                    return Conseil.sur("academie.recruter", Anchors.GARRISON_RECRUIT, SOLDAT);
                }
                // The course just had him recruit there: its first-opening sentence would repeat it, after the fact (integ-1)
                return ctx.etat().actions().contains(Parcours.RECRUTEMENT) ? null : Premieres.batiment(ctx, type);
            }
            default ->
            {
                return type.isEmpty() ? null : Premieres.batiment(ctx, type);
            }
        }
    }

    /**
     * The town's Membres page: while the binôme is still to do, the bubble on « Inviter un joueur », with « Je joue seul »
     * beside « Inviter » (mock-up {@code bulleTuto}). Followed or not: the page is where the choice is made.
     */
    @Nullable
    public static Conseil membres(final Contexte ctx)
    {
        if (!ctx.ouvert(Parcours.BINOME) || ctx.fait(Parcours.BINOME) || !ctx.visible(Anchors.MEMBERS_INVITE))
        {
            return null;
        }
        return Conseil.sur(ID_INVITER, Anchors.MEMBERS_INVITE, INVITER)
          .avecChoix(new Conseil.Choix("Ta ville", "Je joue seul", ACTION_SEUL, "Inviter", ACTION_INVITER));
    }

    private static boolean action(@Nullable final Parcours.Tache tache, final String id)
    {
        return tache != null && tache.type() == Parcours.Tache.Type.ACTION && tache.cle().equals(id);
    }
}
