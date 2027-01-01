package fr.kodistan.interregne.client.arena.match;

import fr.kodistan.interregne.arena.match.MatchKeys;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.HudPart;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The one panel of the match (docs/oneshot/arenes-combat-conception.md, 8.2), top centre: what to do about the
 * objective now, what it gives or how far the capture is, the Influence it pays; the clock of the events at its right.
 * <p>
 * It is as wide as its text needs. Where the screen has no such room, the line under the order goes first, then the
 * whole gets smaller: a text is never cut.
 */
public final class PanneauObjectif implements HudPart
{
    private static final int LARGEUR = 440;
    private static final int HAUTEUR = 82;
    private static final int ECART = 8;
    private static final int TEXTE = 84;
    private static final int GAIN = 80;
    /** From one vanilla effect icon to the next, GUI pixels. */
    private static final int EFFET = 25;
    private static final int CLIGNOTE = 0xFFFFD08A;
    private static final int ICONE_GRISE = 0xFF9A9184;

    private static final BarreLissee BARRE = new BarreLissee();
    private static int suivi = -1;

    /** The panel as it reads now. */
    private record Contenu(String id, EtatObjectif etat, Component consigne, Component precision, float barre, int gain)
    {
    }

    @Override
    public Anchor anchor()
    {
        return Anchor.TOP_CENTER;
    }

    @Override
    public int render(final GuiGraphics graphics, final DeltaTracker delta, final int y)
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        if (state == null)
        {
            return 0;
        }
        final Font font = Minecraft.getInstance().font;
        final long now = System.currentTimeMillis();
        final Contenu contenu = contenu(state, now);
        final Objectifs.Evenement evenement = Objectifs.evenement(state);
        if (contenu == null && evenement == null)
        {
            return 0;
        }
        final float unite = Toile.unite();
        final int horloge = evenement == null ? 0 : HorlogeEvenement.largeur(font, evenement);
        final float min = PlaqueInfluence.droite() + 2 * ECART * unite;
        final int effets = effets();
        final float max = effets == 0 ? graphics.guiWidth() - min : Math.max(min + 1, graphics.guiWidth() - effets * EFFET - ECART * unite);
        final float place = (max - min) / unite;
        int panneau = 0;
        boolean precise = false;
        if (contenu != null)
        {
            final float titre = TEXTE + Toile.largeur(font, contenu.consigne(), 3) + (contenu.gain() > 0 ? GAIN : 14);
            final float sous = TEXTE + Toile.largeur(font, contenu.precision(), 2) + 14;
            final int seul = Math.round(Math.max(LARGEUR, titre));
            final int avec = Math.round(Math.max(seul, sous));
            precise = avec == seul || avec + ecart(horloge) + horloge <= place;
            panneau = precise ? avec : seul;
        }
        final int total = panneau + (panneau > 0 ? ecart(horloge) : 0) + horloge;
        final float u = unite * Math.min(1F, place / total);
        final int haut = Math.round((HAUTEUR + ECART) * u);
        if (GimmickHudLayer.measuring())
        {
            return haut;
        }
        final float gauche = Math.max(min, Math.min(graphics.guiWidth() / 2F - total * u / 2, max - total * u));
        Toile.ouvrir(graphics, gauche, y, u);
        if (contenu != null)
        {
            panneau(graphics, font, contenu, panneau, precise, now);
        }
        if (evenement != null)
        {
            HorlogeEvenement.dessiner(graphics, font, evenement, total - horloge, horloge, HAUTEUR, now);
        }
        Toile.fermer(graphics);
        GimmickHudLayer.span(gauche, gauche + total * u);
        return haut;
    }

    /** How many effect icons Minecraft shows in its longer row, top right: the panel moves left of them on a small screen. */
    private static int effets()
    {
        final var joueur = Minecraft.getInstance().player;
        int bons = 0;
        int mauvais = 0;
        for (final MobEffectInstance effet : joueur == null ? List.<MobEffectInstance>of() : joueur.getActiveEffects())
        {
            if (effet.showIcon() && IClientMobEffectExtensions.of(effet).isVisibleInGui(effet))
            {
                if (effet.getEffect().value().isBeneficial())
                {
                    bons++;
                }
                else
                {
                    mauvais++;
                }
            }
        }
        return Math.max(bons, mauvais);
    }

    private static int ecart(final int horloge)
    {
        return horloge > 0 ? ECART : 0;
    }

    private static void panneau(final GuiGraphics graphics, final Font font, final Contenu c, final int w, final boolean precise, final long now)
    {
        final EtatObjectif etat = c.etat();
        final boolean conteste = etat == EtatObjectif.CONTESTE_DEDANS || etat == EtatObjectif.CONTESTE_DEHORS;
        final int couleur = conteste && now / 333 % 2 != 0 ? CLIGNOTE : etat.couleur();
        Toile.plaque(graphics, 0, 0, w, HAUTEUR, etat.gris() ? Toile.NEUTRE : couleur);
        if (!etat.gris())
        {
            graphics.fill(3, 3, 72, HAUTEUR - 3, Toile.alpha(couleur, 0.22F));
        }
        IconesMatch.dessiner(graphics, c.id(), 14, 17, 4, etat.gris() ? ICONE_GRISE : couleur);
        final boolean blanc = etat.gris() || etat == EtatObjectif.LIBRE || etat == EtatObjectif.PORTE_OUVERTE;
        Toile.texte(graphics, font, c.consigne(), TEXTE, precise || etat.barre() ? 13 : 30, 3, blanc ? Toile.BLANC : couleur);
        if (etat.barre())
        {
            final int dedans = w - 102;
            graphics.fill(TEXTE, 62, w - 14, 72, 0xFF000000);
            graphics.fill(TEXTE + 2, 64, TEXTE + 2 + Math.round(dedans * c.barre()), 70, couleur);
        }
        if (precise)
        {
            Toile.texte(graphics, font, c.precision(), TEXTE, etat.barre() ? 40 : 48, 2, Toile.GRIS);
        }
        if (c.gain() > 0)
        {
            final Component gain = EtatObjectif.texte("gain", c.gain());
            final float large = Toile.largeur(font, Toile.gras(gain), 2);
            Toile.etoile(graphics, w - 14 - large - 28, 13, 24, 1F);
            Toile.texte(graphics, font, Toile.gras(gain), w - 14 - large, 15, 2, Toile.VIOLET);
        }
    }

    @Nullable
    private static Contenu contenu(final ArenaGimmickPayload state, final long now)
    {
        final List<Objectifs.Vu> vus = Objectifs.lire(state);
        final Minecraft mc = Minecraft.getInstance();
        if (vus.isEmpty())
        {
            suivi = -1;
            final EtatObjectif attente = EtatObjectif.enAttente(state.arena(), false);
            return attente == null ? null : new Contenu("flamme", attente, attente.consigne("flamme"),
              attente.precision("flamme", Objectifs.secondes(Objectifs.avantPanne(Objectifs.evenement(state))), "", false), 0, 0);
        }
        suivi = EtatObjectif.suivi(vus.stream().map(vu -> new EtatObjectif.Candidat(vu.dedans() || vu.etat() == EtatObjectif.PORTEUR_MOI,
          vu.etat().gris(), mc.player == null ? 0 : vu.objectif().pos().distanceTo(mc.player.position()))).toList(), suivi);
        final Objectifs.Vu vu = vus.get(suivi);
        final ArenaGimmickPayload.Objective objectif = vu.objectif();
        final EtatObjectif etat = vu.etat();
        final float barre;
        if (!etat.barre())
        {
            barre = 0;
        }
        else if (ArenaObjectives.CARRIER.equals(objectif.type()))
        {
            barre = porteur(objectif, state, vu.ticks());
        }
        else
        {
            barre = BARRE.valeur(suivi + objectif.id(), state, objectif.progress(), objectif.contested(), now);
        }
        final boolean libre = etat == EtatObjectif.LIBRE || etat == EtatObjectif.PORTE_OUVERTE;
        return new Contenu(objectif.id(), etat, etat.consigne(objectif.id(), vu.rang().menace()),
          etat.precision(objectif.id(), Objectifs.secondes(vu.ticks()), objectif.holderName(), objectif.unpaid()), barre,
          libre && !objectif.unpaid() ? state.extra().getInt(MatchKeys.GAIN_OBJECTIF) : 0);
    }

    /** How long the carrier has held it: run on from the countdown, the server sends no packet while nothing else changes. */
    private static float porteur(final ArenaGimmickPayload.Objective objectif, final ArenaGimmickPayload state, final int reste)
    {
        final int envoye = Math.max(1, reste(state, objectif));
        return Math.clamp(1F - (1F - objectif.progress()) * reste / envoye, 0F, 1F);
    }

    /** The countdown as it was sent, in the details of the same objective. */
    private static int reste(final ArenaGimmickPayload state, final ArenaGimmickPayload.Objective objectif)
    {
        final var details = state.extra().getList(ArenaObjectives.EXTRA_LIST, net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < details.size(); i++)
        {
            if (details.getCompound(i).getInt("i") == state.objectives().indexOf(objectif))
            {
                return details.getCompound(i).getInt("reste");
            }
        }
        return 0;
    }
}
