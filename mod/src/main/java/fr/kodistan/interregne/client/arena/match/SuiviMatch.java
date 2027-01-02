package fr.kodistan.interregne.client.arena.match;

import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.Announcer;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.EventBannerHud;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.ZoneStyle;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What happens in the match turned into messages for the one place ({@link Annonces}): the events the server sends
 * ({@link #evenement}, from {@link Announcer}) and what changes in the state (an event that starts, a relic dropped, the
 * door open, a bounty put). {@link AnnonceHud} draws it.
 */
public final class SuiviMatch
{
    static final int OR = 0xFF000000 | ZoneStyle.State.FREE.rgb();
    static final int VERT = 0xFF000000 | ZoneStyle.State.MINE.rgb();
    static final int ROUGE = 0xFF000000 | ZoneStyle.State.ENEMY.rgb();
    static final int ORANGE = 0xFF000000 | ZoneStyle.State.CONTESTED.rgb();
    /** The crate: its marker, its column of light, its plume. */
    public static final int BLEU = 0xFF5FD0FF;
    private static final String CLE = "interregne.arena.match.announce.";

    /** These work for the whole side, wherever it stands; the others only for who was in the circle or carried it. */
    private static final Set<String> POUR_LE_CAMP = Set.of("noyau", "feu_tour");
    /** A capture told this long after one left its circle is still one's own: the hill moves in the same packet. */
    private static final long DEDANS_MS = 1500;

    private static final Annonces FILE = new Annonces();
    private static final Map<String, Long> DEDANS = new HashMap<>();
    private static long entree;
    /** Whether a state was already read since the entry: the first one tells nothing new. */
    private static boolean connu;
    private static String evenement = "";
    private static int phase;
    private static int seconde;
    private static int annonceObjectif;
    private static UUID prime = ArenaEventPayload.NOBODY;

    /** UiShot: the message held on screen, and for how long it has been there. */
    @Nullable
    private static Annonce figee;
    private static long ageFige;

    private SuiviMatch()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The messages, pure

    /**
     * The message of a server event, null for none (a plain kill by someone else: the feed shows it).
     *
     * @param moi    this player did it
     * @param mien   this player or their side did it
     * @param dedans this player stood in the circle just taken
     */
    @Nullable
    static Annonce pour(final ArenaEventPayload event, final boolean moi, final boolean mien, final boolean dedans)
    {
        return switch (event.kind())
        {
            case AIRDROP -> Annonce.de(Annonce.Sorte.COFFRE, IconesMatch.COFFRE, BLEU,
              texte(ArenaEventPayload.FROM_GROUND.equals(event.victimName()) ? "crate_rises" : "crate_falls"), texte("crate.under"));
            case MINUIT -> Annonce.de(Annonce.Sorte.MINUIT, "", OR, texte("midnight"), texte("midnight.under", event.secondsToMidnight()));
            case OBJECTIVE -> capture(event, moi, mien, dedans);
            case BOUNTY -> elimination(event, 4, moi, IconesMatch.COURONNE, mien ? OR : ROUGE, Component.translatable("interregne.arena.announce.bounty"),
              Component.translatable("interregne.arena.bounty.claimed", event.killerName(), event.victimName()));
            case KILL, FIRST_BLOOD, SHUTDOWN ->
            {
                final Announcer.Announcement titre = Announcer.of(event, mien);
                final Component victime = texte("kill", event.victimName());
                if (titre == null)
                {
                    yield moi && event.kind() == ArenaEventPayload.Kind.KILL ? elimination(event, 0, true, IconesMatch.CRANE, ROUGE, victime, null) : null;
                }
                final int rang = event.kind() != ArenaEventPayload.Kind.KILL ? 3 : event.multiKill() >= 2 ? 2 : 1;
                final Component serie = titre.streakKey() == null ? null : Component.translatable(titre.streakKey());
                final Component sous = moi ? serie != null ? serie : victime
                  : serie == null ? Component.literal(titre.who()) : Component.translatable("interregne.arena.announce.by", titre.who(), serie);
                yield elimination(event, rang, moi, IconesMatch.CRANE, mien ? OR : ROUGE, Component.translatable(titre.titleKey()), sous);
            }
            case EVENT, TRAP_KILL -> null;
        };
    }

    private static Annonce elimination(final ArenaEventPayload event, final int rang, final boolean moi, final String icone, final int couleur,
      final Component titre, @Nullable final Component sous)
    {
        return new Annonce(Annonce.Sorte.ELIMINATION, event.killer() + ">" + event.victim(), rang, moi, icone, couleur, titre, sous, 0,
          Annonce.duree(sous == null ? Annonce.Sorte.ELIMINATION : Annonce.Sorte.CAPTURE));
    }

    /**
     * Taken by one's side: what it gives, only when it does give it to this player, else who took it. Taken by the
     * enemy: in red, without a gain, what it changes against this player.
     */
    private static Annonce capture(final ArenaEventPayload event, final boolean moi, final boolean mien, final boolean dedans)
    {
        final String id = event.subject();
        if (!mien)
        {
            final Component titre = "porte_doree".equals(id) ? texte("enemy.porte_doree", event.killerName())
              : texte("enemy", event.killerName(), EtatObjectif.nom(id));
            return Annonce.de(Annonce.Sorte.CAPTURE, id, ROUGE, titre, Component.translatableWithFallback("interregne.arena.match.against." + id, ""));
        }
        final boolean paye = moi || dedans;
        final Component sous = paye || POUR_LE_CAMP.contains(id) ? EtatObjectif.effet(id) : Component.literal(event.killerName());
        return new Annonce(Annonce.Sorte.CAPTURE, "", 0, paye, id, VERT, Component.translatableWithFallback(CLE + "taken." + id, id), sous, 0,
          Annonce.duree(Annonce.Sorte.CAPTURE));
    }

    private static Component texte(final String cle, final Object... valeurs)
    {
        return Component.translatable(CLE + cle, valeurs);
    }

    static Component nomEvenement(final String id)
    {
        return Component.translatableWithFallback("interregne.arena.event." + id, id);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // What comes in

    /** A server event, the moment it came. */
    public static void evenement(final ArenaEventPayload event)
    {
        final Minecraft mc = Minecraft.getInstance();
        final long now = System.currentTimeMillis();
        final boolean moi = mc.player != null && mc.player.getUUID().equals(event.killer());
        final Long vu = event.kind() == ArenaEventPayload.Kind.OBJECTIVE ? DEDANS.get(event.subject()) : null;
        final Annonce annonce = pour(event, moi, Announcer.ownSide(event.killer(), event.killerColony()), vu != null && now - vu <= DEDANS_MS);
        if (annonce != null)
        {
            FILE.offrir(annonce, now, preavis());
        }
    }

    /** The Influence just paid to this player ({@code objectif}, or any kind of kill). */
    public static void gain(final String source, final int montant)
    {
        FILE.gain("objectif".equals(source), montant, System.currentTimeMillis());
    }

    /** What the series just gave. */
    public static void recompense(final String quoi, final int serie)
    {
        final Component texte = Component.translatableWithFallback("interregne.arena.streak.reward." + quoi, "", serie);
        final long now = System.currentTimeMillis();
        if (!FILE.recompense(texte, now))
        {
            FILE.offrir(Annonce.de(Annonce.Sorte.ELIMINATION, IconesMatch.CRANE, OR, texte, null), now, preavis());
        }
    }

    public static void objet(final Component nom, final int couleur)
    {
        FILE.offrir(Annonce.de(Annonce.Sorte.OBJET, "", couleur, nom, null), System.currentTimeMillis(), preavis());
    }

    /** An event's notice runs now. */
    static boolean preavis()
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        return state != null && state.eventRunning() && state.phase() == ArenaGimmickPayload.WARNING;
    }

    /** Every client tick ({@link Announcer}). */
    public static void tick()
    {
        final long now = System.currentTimeMillis();
        if (ClientArena.arena() == null)
        {
            FILE.vider();
            DEDANS.clear();
            entree = 0;
            return;
        }
        if (ClientArena.enteredAtMillis() != entree)
        {
            entree = ClientArena.enteredAtMillis();
            FILE.vider();
            DEDANS.clear();
            connu = false;
            final long reste = Annonce.duree(Annonce.Sorte.ARENE) - (now - entree);
            if (reste > 0)
            {
                FILE.offrir(new Annonce(Annonce.Sorte.ARENE, "", 0, false, "", OR, Component.literal(ClientArena.arena().name()), null, 0, reste), now,
                  false);
            }
        }
        FILE.avancer(now);
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        if (state == null || EventBannerHud.frozen())
        {
            return;
        }
        for (final Objectifs.Vu vu : Objectifs.lire(state))
        {
            if (vu.dedans())
            {
                DEDANS.put(vu.objectif().id(), now);
            }
        }
        etat(state, now);
        connu = true;
    }

    /** What the state has new since the last tick; of the first one after the entry, only the event running is told. */
    private static void etat(final ArenaGimmickPayload state, final long now)
    {
        final boolean preavis = preavis();
        final int s = preavis ? Objectifs.secondes(GimmickHudLayer.ticksLeft(state.ticksLeft())) : 0;
        if (preavis && connu && s != seconde && s > 0)
        {
            Announcer.son(ArenaSounds.EVENT_TICK);
        }
        seconde = s;
        if (state.eventRunning() && state.phase() == ArenaGimmickPayload.ACTIVE
              && !(connu && phase == ArenaGimmickPayload.ACTIVE && evenement.equals(state.event())))
        {
            FILE.offrir(debut(state.event()), now, false);
        }
        evenement = state.event();
        phase = state.phase();

        if (state.extra().contains(ArenaObjectives.EXTRA_ANNOUNCE, Tag.TAG_COMPOUND))
        {
            final CompoundTag tag = state.extra().getCompound(ArenaObjectives.EXTRA_ANNOUNCE);
            if (connu && tag.getInt("seq") != annonceObjectif)
            {
                objectif(tag.getString("cle"), tag.getString("obj"), now, preavis);
            }
            annonceObjectif = tag.getInt("seq");
        }

        final UUID tete = state.bounty().present() ? state.bounty().player() : ArenaEventPayload.NOBODY;
        if (!tete.equals(prime) && state.bounty().present())
        {
            final Minecraft mc = Minecraft.getInstance();
            FILE.offrir(mc.player != null && mc.player.getUUID().equals(tete) ? primeSurMoi()
              : Annonce.de(Annonce.Sorte.PRIME, IconesMatch.COURONNE, OR, Component.translatable("interregne.arena.bounty.on", state.bounty().name()), null),
              now, preavis);
        }
        prime = tete;
    }

    private static Annonce debut(final String id)
    {
        return Annonce.de(Annonce.Sorte.EVENEMENT, id, ORANGE, texte("event", nomEvenement(id)),
          Component.translatableWithFallback("interregne.arena.event." + id + ".active", ""));
    }

    static Annonce primeSurMoi()
    {
        return Annonce.de(Annonce.Sorte.PRIME_MOI, IconesMatch.COURONNE, OR, Component.translatable("interregne.arena.bounty.you"), texte("bounty.under"));
    }

    /** The captures come as events; what is carried or back at its base shows on the panel and the marker. */
    private static void objectif(final String cle, final String id, final long now, final boolean preavis)
    {
        if (cle.equals("moved"))
        {
            FILE.offrir(Annonce.de(Annonce.Sorte.OBJECTIF, id, OR, texte("moved", Component.translatable("interregne.arena.objective." + id)), null), now,
              preavis);
            return;
        }
        final String texte = CLE + (cle.equals("dropped") ? "dropped." + id : cle.equals("opened") && id.equals("porte_doree") ? "door_open" : "");
        if (I18n.exists(texte))
        {
            FILE.offrir(Annonce.de(Annonce.Sorte.OBJECTIF, id, OR, Component.translatable(texte), null), now, preavis);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // For AnnonceHud

    @Nullable
    static Annonce courante()
    {
        return figee != null ? figee : FILE.courante();
    }

    static long age()
    {
        return figee != null ? ageFige : FILE.depuis(System.currentTimeMillis());
    }

    /** UiShot: this message held at this age, or null for an empty line, the clock running. */
    public static void demo(@Nullable final Annonce annonce, final long age)
    {
        FILE.vider();
        figee = annonce;
        ageFige = age;
    }

    /** UiShot: this event's message held at this age, with its gain and what its series gave. */
    public static void demo(final ArenaEventPayload event, final boolean moi, final boolean mien, final int gain, @Nullable final String recompense,
      final long age)
    {
        final Annonce annonce = pour(event, moi, mien, moi);
        final Annonce payee = annonce == null ? null : annonce.avecGain(gain);
        demo(payee == null || recompense == null ? payee
          : payee.avecSous(Component.translatable("interregne.arena.streak.reward." + recompense, event.streak())), age);
    }

    /** UiShot: this event's start held at this age. */
    public static void demoDebut(final String id, final long age)
    {
        demo(debut(id), age);
    }

    public static void demoPrime(final long age)
    {
        demo(primeSurMoi(), age);
    }

    /** UiShot: a message of the announcer held at this age. */
    public static void demo(final Announcer.Announcement annonce, final long age)
    {
        final boolean coffre = annonce.titleKey().startsWith(CLE + "crate");
        demo(Annonce.de(coffre ? Annonce.Sorte.COFFRE : Annonce.Sorte.ELIMINATION, coffre ? IconesMatch.COFFRE : IconesMatch.CRANE,
          coffre ? BLEU : annonce.mine() ? OR : ROUGE, Component.translatable(annonce.titleKey()),
          annonce.streakKey() == null ? Component.literal(annonce.who()) : Component.translatable(annonce.streakKey())), age);
    }
}
