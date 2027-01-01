package fr.kodistan.interregne.admin;

import org.jetbrains.annotations.Nullable;

/**
 * Every admin action, with its stable network id (never renumber, never reuse: a client of another version must not
 * trigger something else) and the bounds of its {@code n}. What each one reads from
 * {@link fr.kodistan.interregne.admin.net.AdminActionPayload}: {@code cible}, {@code arg}, {@code n}.
 */
public enum AdminAction
{
    /** n = game mode: 0 survie, 1 créatif, 2 aventure, 3 spectateur. On oneself only. */
    MODE(0, 0, 3, false),
    TP_CITE(1, 0, 0, false),
    /** cible = town id. */
    TP_VILLE(2, 0, 0, true),
    /** cible = arena id. The admin enters it in creative, unseen ({@link fr.kodistan.interregne.arena.ArenaIncognito}). */
    TP_ARENE(3, 0, 0, false),
    /** cible = donjon_1…donjon_3. */
    TP_DONJON(4, 0, 0, false),
    /** cible = UUID of a player online. */
    TP_JOUEUR(5, 0, 0, false),
    JOUR_SUIVANT(6, 0, 0, false),
    DIME(7, 0, 0, false),
    /** cible = town id, n = {@code BlockPos.asLong()} of the site (a {@code ChantierRow.pos}). */
    FINIR_CHANTIER(8, Long.MIN_VALUE, Long.MAX_VALUE, true),
    /** cible = town id, n = Couronnes. */
    DON_COURONNES(9, 1, 1_000_000, true),
    /** cible = town id, n = Influence. */
    DON_INFLUENCE(10, 1, 10_000, true),
    /** cible = town id, arg = crate id (bois, brique, ble, pierre, minerai), n = crates. */
    DON_CAISSES(11, 1, 4096, true),
    /** cible = town id. Replays the tutorial without paying its rewards again. */
    TUTO_REJOUER(12, 0, 0, true),
    /** cible = town id. */
    TUTO_PASSER(13, 0, 0, true),
    /** n = 0 a target dummy, 1 a hostile one. In front of the admin. */
    MANNEQUIN(14, 0, 1, false),
    /** cible = arena id: forces it open (the church portal leads there). */
    ARENE_OUVRIR(15, 0, 0, false),
    ARENE_FERMER(16, 0, 0, false),
    /** Back to the calendar. */
    ARENE_AUTO(17, 0, 0, false),
    /** cible = event id of the open arena's gimmick, arg = WARNING or ACTIVE (or END). */
    ARENE_EVENEMENT(18, 0, 0, false),
    /** cible = attacker town id, arg = defender town id, n = 0 no winner, 1 attacker wins, 2 defender wins. */
    GUERRE_FIN(19, 0, 2, true),
    /** cible = town id, n = seconds (1 min to 7 days). */
    BOUCLIER_POSER(20, 60, 7 * 24 * 3600, true),
    /** cible = town id. */
    BOUCLIER_RETIRER(21, 0, 0, true),
    /** cible = donjon_1…donjon_3. */
    DONJON_VIDER_FILE(22, 0, 0, false),
    /** cible = donjon_1…donjon_3. */
    DONJON_RAMENER(23, 0, 0, false),
    /** cible = title (1 to 60 characters), arg = text (0 to 180). Sent as a banner to every player. */
    ANNONCE(24, 0, 0, false),
    PAUSE(25, 0, 0, false),
    REPRISE(26, 0, 0, false),
    JOUEUR_TEST(27, 0, 0, false),
    REDEVENIR_INTENDANT(28, 0, 0, false),
    /** The city arrival point becomes where the admin stands. */
    ARRIVEE_CITE(29, 0, 0, false),
    /** The admin gives his tablet back (/admin hands it again). */
    RANGER_TABLETTE(30, 0, 0, false),
    /** n = 0 first corner of the stands where the admin stands (a new box), 1 the opposite corner. */
    ESTRADE_COIN(31, 0, 1, false),
    /** Every player who is not an operator taken to a seat of the stands, unable to stand up. */
    PUBLIC_ASSIS(32, 0, 0, false),
    PUBLIC_LIBERER(33, 0, 0, false),
    /** cible = town id, n = -1 one player place fewer, 1 one more. Fewer than its members sends nobody off. */
    PLACES(34, -1, 1, true),
    /** cible = attacker town id, arg = defender town id, who attacks it with its whole garrison, for free. */
    GUERRE_DECLARER(35, 0, 0, true),
    /** cible = attacker town id, arg = defender town id: the troops on the road are there now. */
    GUERRE_OUVRIR(36, 0, 0, true),
    /** cible = attacker town id, arg = defender town id: a war and its battle at once, with fresh troops at the defender's gates. */
    ASSAUT_LANCER(37, 0, 0, true),
    /** cible = attacker town id, arg = defender town id: the assault's chrono runs out now. */
    ASSAUT_FINIR(38, 0, 0, true),
    /** cible = town id, arg = the other town id: allied at once, as a real signing. */
    ALLIANCE_POSER(39, 0, 0, true),
    /** cible = town id, arg = the other town id. */
    ALLIANCE_ROMPRE(40, 0, 0, true),
    /** cible = town id, n = Influence taken away (never below 0). */
    RETRAIT_INFLUENCE(41, 1, 10_000, true),
    /** cible = UUID of a player online, brought next to the admin. */
    JOUEUR_FAIRE_VENIR(42, 0, 0, false),
    /** cible = UUID of a player online: the starter kit again. */
    JOUEUR_KIT(43, 0, 0, false),
    /** cible = UUID: out of his town at once, with no notice and no wait. */
    JOUEUR_RETIRER(44, 0, 0, false),
    /** cible = UUID: the 24 h wait after leaving a town is over. */
    JOUEUR_ATTENTE(45, 0, 0, false),
    /** cible = town id, arg = UUID of a player without a town, who joins it. */
    JOUEUR_AJOUTER(46, 0, 0, true),
    /** cible = town id, n = the town hall's level. */
    NIVEAU_HDV(47, 1, 5, true),
    /** n = how many times faster the server runs, 1 for the normal speed. */
    VITESSE(48, 1, 10, false),
    /** Out of the arena the admin visits: his own things back, where he came from. */
    ARENE_SORTIR(49, 0, 0, false);

    private final int id;
    private final long min;
    private final long max;
    private final boolean needsTown;

    AdminAction(final int id, final long min, final long max, final boolean needsTown)
    {
        this.id = id;
        this.min = min;
        this.max = max;
        this.needsTown = needsTown;
    }

    public int id()
    {
        return id;
    }

    public long min()
    {
        return min;
    }

    public long max()
    {
        return max;
    }

    /** {@code cible} must be the id of an existing town of the Overworld. */
    public boolean needsTown()
    {
        return needsTown;
    }

    public boolean accepts(final long n)
    {
        return n >= min && n <= max;
    }

    @Nullable
    public static AdminAction byId(final int id)
    {
        for (final AdminAction a : values())
        {
            if (a.id == id)
            {
                return a;
            }
        }
        return null;
    }
}
