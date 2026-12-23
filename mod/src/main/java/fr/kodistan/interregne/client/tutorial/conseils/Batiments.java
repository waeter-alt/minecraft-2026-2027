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
 * can be bought now), {@code chantier} (a site is under way on it), {@code envoyee} (the town has an invitation waiting).
 * <p>
 * A window that stays open once its step is done says the NEXT thing to do ({@link #suite}): the HUD is not drawn under a
 * screen, and the only words read there used to be the far goal (critique B3: 7 players out of 9 remembered « niveau 2 »
 * while the warehouse was asked).
 */
public final class Batiments
{
    /** The hub once « diriger » is done by opening it: « Ferme, puis construis un entrepôt. ». */
    public static final String FERME_PUIS = "Ferme, puis ";
    /** A window left open after its step: « Ensuite : construis 5 habitations. ». */
    public static final String ENSUITE   = "Ensuite : ";
    public static final String ENVOYEE   = "Invitation envoyée. ";
    public static final String ENTREPOT  = "Voici tout ce que ta ville possède. Prends ce qu'il te faut.";
    /** The warehouse's search field (HutScreen « Rechercher… » filters the racks by name): Duncan's point 21 of 2026-12-12. */
    public static final String RECHERCHE = "« Rechercher… » retrouve un objet par son nom.";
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
    public static final String ID_ENTREPOT_SUITE = "entrepot.suite";
    public static final String ID_MEMBRES_SUITE = "membres.suite";
    /** The hub's page holding « Améliorer ». */
    static final String PAGE_AMELIORER = Anchors.hubPage("OVERVIEW");
    static final String PAGE_INTENDANCE = Anchors.hubPage("INTENDANCE");
    static final String PAGE_DIPLOMATIE = Anchors.hubPage("DIPLOMACY");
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
        final Conseil guerre = guerre(ctx);
        if (guerre != null)
        {
            return guerre;
        }
        if (niveau1 && !ctx.fait(Parcours.NIVEAU2) && ctx.fait(Parcours.DIRIGER) && !ctx.vu(ID_BUT) && !dansLeHub(ctx.tache()))
        {
            // Opening the hub was the step, and it stays open: what comes next, once. It points at nothing: lit, « Passer
            // au niveau 2 » was what the player kept in mind
            final String suite = suite(ctx);
            return suite == null ? null : new Conseil(ID_BUT, null, FERME_PUIS + minuscule(suite) + ".", null, true, false);
        }
        return null;
    }

    /**
     * The war act in the hub (tuto n°2): « Tout reconstruire » after a lost defence, then the rival's line of the Diplomatie
     * page, its war button and its « Lancer l'assaut » (again, its troops fallen). Frames only: each button says what it does,
     * and the line says who joins the assault. Its tab first when the hub is on another page.
     */
    @Nullable
    static Conseil guerre(final Contexte ctx)
    {
        final Parcours.Tache tache = ctx.tache();
        if (action(tache, Parcours.REPOUSSE) && ctx.nombre(Cartes.RIVALE_PHASE) == fr.kodistan.interregne.network.RivaleSyncPayload.RECONSTRUIRE)
        {
            if (ctx.visible(Anchors.HUB_REBUILD))
            {
                return Conseil.cadre("hub.reconstruire", Anchors.HUB_REBUILD);
            }
            return ctx.visible(PAGE_AMELIORER) && !"OVERVIEW".equals(ctx.fait("page", "")) ? Conseil.cadre("hub.page.reconstruire", PAGE_AMELIORER) : null;
        }
        final String bouton = action(tache, Parcours.GUERRE) ? Anchors.DIPLO_WAR
          : action(tache, Parcours.ASSAUT) || action(tache, Parcours.CONQUETE) && ctx.oui(Cartes.RELANCER) ? Anchors.DIPLO_ASSAULT : null;
        if (bouton == null)
        {
            return null;
        }
        if (ctx.visible(bouton))
        {
            return Conseil.cadre(bouton.equals(Anchors.DIPLO_WAR) ? "diplomatie.guerre" : "diplomatie.assaut", bouton);
        }
        return ctx.visible(PAGE_DIPLOMATIE) && !"DIPLOMACY".equals(ctx.fait("page", "")) ? Conseil.cadre("hub.page.diplomatie", PAGE_DIPLOMATIE) : null;
    }

    /** A task done in the hub itself: its own frame leads there, « Ferme » would send the player away. */
    private static boolean dansLeHub(@Nullable final Parcours.Tache tache)
    {
        return action(tache, Parcours.INVITATION) || action(tache, Parcours.SOIN) || action(tache, Parcours.GUERRE) || action(tache, Parcours.ASSAUT)
          || tache != null && tache.type() == Parcours.Tache.Type.BATIR && tache.cle().equals("townhall");
    }

    /**
     * What the player does next, in the course's own words (the HUD's line once the window closes): the first task of the
     * followed objective that can be acted on now. Null when there is only a site to wait for, or the end card to read.
     */
    @Nullable
    static String suite(final Contexte ctx)
    {
        final Parcours.Objectif objectif = ctx.suivi();
        if (objectif == null || objectif.id().equals(Parcours.FIN))
        {
            return null;
        }
        boolean chantier = false;
        for (final Parcours.Tache tache : objectif.taches())
        {
            if (Parcours.tacheFaite(tache, ctx.etat()))
            {
                continue;
            }
            if (tache.type() == Parcours.Tache.Type.BATIR && tache.niveau() <= 1 && ctx.etat().poses(tache.cle()) >= tache.nombre())
            {
                // Placed, its site rises: another placement may come meanwhile, opening or using it waits
                chantier = true;
                continue;
            }
            return chantier && tache.type() != Parcours.Tache.Type.BATIR ? null : tache.texte();
        }
        return null;
    }

    /** A task inside a sentence: « Construis un entrepôt » → « construis un entrepôt ». */
    static String minuscule(final String texte)
    {
        return texte.isEmpty() ? texte : Character.toLowerCase(texte.charAt(0)) + texte.substring(1);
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
                    return Conseil.premiere(ID_ENTREPOT, Anchors.WAREHOUSE_LIST, ENTREPOT).avecPetit(RECHERCHE);
                }
                // Opened, the step is done and the window stays: what comes next, once, while the town heads for level 2
                if (!ctx.vu(ID_ENTREPOT_SUITE) && ctx.etat().ouverts().contains("warehouse") && ctx.suivi() != null
                      && ctx.suivi().acte() == Parcours.Acte.NIVEAU_2)
                {
                    final String suite = suite(ctx);
                    return suite == null ? null : Conseil.lecture(ID_ENTREPOT_SUITE, ENSUITE + minuscule(suite) + ".");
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
     * beside « Inviter » (mock-up {@code bulleTuto}). Followed or not: the page is where the choice is made. An invitation
     * sent, the page stays open on « Envoyée » (the mock-up; « Je joue seul » closes it): the bubble says what comes next.
     */
    @Nullable
    public static Conseil membres(final Contexte ctx)
    {
        if (ctx.fait(Parcours.BINOME))
        {
            if (!ctx.oui("envoyee") || ctx.vu(ID_MEMBRES_SUITE))
            {
                return null;
            }
            final String suite = suite(ctx);
            return suite == null ? null : Conseil.lecture(ID_MEMBRES_SUITE, ENVOYEE + ENSUITE + minuscule(suite) + ".");
        }
        if (!ctx.ouvert(Parcours.BINOME) || !ctx.visible(Anchors.MEMBERS_INVITE))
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
