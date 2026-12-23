package fr.kodistan.interregne.client.hut.membres;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hut.ModuleScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.ui.FermetureEtape;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.MembresActionPayload;
import fr.kodistan.interregne.network.MembresEtatPayload;
import fr.kodistan.interregne.network.MembresJoueursPayload;
import fr.kodistan.interregne.network.MembresReponsePayload;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The town hall's « Membres » tool, in the hub's frame: the town's two members (leave, send away), the free place and
 * its « Inviter un joueur », and the « choose a player » list behind it. Everything shown comes from
 * {@link ClientMembres}, as the server last sent it; a move goes to the server and the page changes only when its
 * answer or a new state comes back. Texts and layout: the validated mock-up {@code docs/maquette-invitation.html}.
 */
public final class MembresScreen extends ModuleScreen
{
    public static final String TITRE = "Membres";
    private static final ResourceLocation COIN = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_coin.png");
    private static final ResourceLocation INFLUENCE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_influence.png");
    private static final int PRIS = 0xFF9A8258;
    private static final int INDICE = 0xFFA58A5C;

    /**
     * True while the tutorial's bubble over « Inviter un joueur » shows (block B sets it): the page then leaves out
     * « Vous partagez tout », as the mock-up does, to keep the room for the bubble.
     */
    public static BooleanSupplier bulleTuto = () -> false;
    /** UiShot: the state was set by hand, nothing is asked of the server. */
    static boolean factice;

    private enum Vue
    {
        MEMBRES, LISTE
    }

    private Vue vue = Vue.MEMBRES;
    private String cherche = "";
    @Nullable
    private Confirmation modale;
    @Nullable
    private String refus;
    private long refusJusqua;
    private final Consumer<MembresReponsePayload> surReponse = this::reponse;

    private MembresScreen(final IBuildingView townHall, @Nullable final Screen parent)
    {
        super(TITRE, townHall, parent, 400);
        ClientMembres.surReponse(surReponse);
    }

    public static void open(final IBuildingView townHall, @Nullable final Screen parent)
    {
        factice = false;
        Minecraft.getInstance().setScreen(new MembresScreen(townHall, parent));
    }

    /** UiShot: opens on the members' page or on the list, with this confirmation over it (or none). */
    static void openDev(final IBuildingView townHall, final Screen parent, final boolean liste, @Nullable final Confirmation modale)
    {
        factice = true;
        final MembresScreen screen = new MembresScreen(townHall, parent);
        screen.vue = liste ? Vue.LISTE : Vue.MEMBRES;
        screen.modale = modale;
        Minecraft.getInstance().setScreen(screen);
    }

    /** « n/2 » beside the tool in the hub's column: the number of members of this town, -1 when it is not the player's. */
    public static int compte(final int colonyId)
    {
        final MembresEtatPayload etat = ClientMembres.etat();
        return ClientMembres.connu() && etat.villeId() == colonyId ? etat.membres().size() : -1;
    }

    @Override
    public void removed()
    {
        ClientMembres.retirer(surReponse);
        super.removed();
    }

    /**
     * « Je joue seul » is the link of the tutorial's bubble, which takes the click before this page: once the server ticks
     * the binôme, the page closes, there is nothing left to do here. An invitation never closes it (the list must show
     * « Envoyée », as the mock-up does): {@link #versListe} and {@link #envoyer} drop the closing.
     */
    @Override
    public void tick()
    {
        super.tick();
        // Not « while the bubble shows »: the server's answer may come before this tick, the bubble is then gone and the
        // page stayed open (naif-1b, 033-034). Only a click the bubble took arms anything
        if (!factice && vue == Vue.MEMBRES && modale == null)
        {
            FermetureEtape.armerDuClicAvale(Parcours.BINOME);
        }
    }

    private void reponse(final MembresReponsePayload p)
    {
        if (!p.ok())
        {
            refus = p.refus().isEmpty() ? null : p.refus();
            refusJusqua = Util.getMillis() + 6000;
            return;
        }
        switch (p.action())
        {
            // The list says « Envoyée » once the server's new list says so
            case INVITER -> ClientMembres.demanderJoueurs();
            // No longer in this town: its hall is not ours to look at any more
            case QUITTER -> minecraft.setScreen(null);
            default ->
            {
            }
        }
    }

    // --- Durations ---

    /** « 23 h 59 », « 42 min »: what is left, rounded down to the minute. */
    static String duree(final long ms)
    {
        final long minutes = Math.max(0, ms) / 60_000;
        if (minutes >= 60)
        {
            final long m = minutes % 60;
            return minutes / 60 + " h " + (m < 10 ? "0" + m : String.valueOf(m));
        }
        return Math.max(1, minutes) + " min";
    }

    private static String preavisReste(final MembresEtatPayload e)
    {
        // At war the notice waits for peace: it does not run down meanwhile
        return duree(e.guerre() ? e.preavisResteMs() : ClientMembres.resteEtat(e.preavisResteMs()));
    }

    // --- Drawing ---

    private UUID moi()
    {
        return minecraft.player != null ? minecraft.player.getUUID() : new UUID(0, 0);
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        if (modale != null && modale.fermee())
        {
            modale = null;
        }
        if (modale == null)
        {
            super.render(graphics, mouseX, mouseY, partialTick);
            return;
        }
        // Under the confirmation nothing reacts to the mouse
        super.render(graphics, -999, -999, partialTick);
        modale.render(graphics, font, width, height, mouseX, mouseY);
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        int top = y;
        if (refus != null && Util.getMillis() < refusJusqua)
        {
            top += Ui.banner(graphics, font, x, top, width, Ui.State.BAD, "Refusé", refus) + 18;
        }
        if (vue == Vue.MEMBRES)
        {
            return top;
        }
        // « ‹ Membres » back, and the search on the right
        final String retour = "‹ Membres";
        final boolean surRetour = Ui.inside(mouseX, mouseY, x - 2, top - 2, font.width(retour) + 6, 13);
        graphics.drawString(font, retour, x, top, surRetour ? Palette.INK : Palette.MUTED, false);
        addHit(x - 2, top - 2, font.width(retour) + 6, 13, this::versMembres);
        final int sw = Math.min(130, width - font.width(retour) - 12);
        final int sx = x + width - sw;
        Ui.plate(graphics, sx, top - 3, sx + sw, top + 12, Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
        if (cherche.isEmpty())
        {
            graphics.drawString(font, Ui.fit(font, "Cherche un joueur", sw - 10), sx + 5, top + 1, INDICE, false);
        }
        else
        {
            String shown = cherche;
            while (font.width(shown) > sw - 14 && shown.length() > 1)
            {
                shown = shown.substring(1);
            }
            graphics.drawString(font, shown, sx + 5, top + 1, Palette.INK, false);
            if (Util.getMillis() % 1000 < 500)
            {
                final int cx = sx + 6 + font.width(shown);
                graphics.fill(cx, top, cx + 1, top + 9, Palette.INK);
            }
        }
        return top + 16;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        return vue == Vue.MEMBRES ? membres(graphics, mouseX, mouseY, x, y, width) : liste(graphics, mouseX, mouseY, x, y, width);
    }

    private Component gras(final String s)
    {
        return Component.literal(s).withStyle(ChatFormatting.BOLD);
    }

    private int bouton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int w, final String label,
      final Ui.ButtonStyle style, final boolean on, @Nullable final String pourquoi, final Runnable action)
    {
        final boolean sur = Ui.inside(mouseX, mouseY, x, y, w, Ui.BUTTON_H);
        Ui.button(graphics, font, x, y, w, Ui.BUTTON_H, label, style, on, sur && on);
        if (on)
        {
            addHit(x, y, w, Ui.BUTTON_H, action);
        }
        else if (sur && pourquoi != null)
        {
            hint = pourquoi;
        }
        return w;
    }

    private int membres(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int w)
    {
        final MembresEtatPayload e = ClientMembres.etat();
        final UUID moi = moi();
        final int n = e.membres().size();
        graphics.drawString(font, n + " / 2 MEMBRES", x, y, Palette.MUTED, false);
        int cy = y + 12;
        if (e.guerre())
        {
            cy += 14 + Ui.banner(graphics, font, x, cy, w, Ui.State.BAD, "Ville en guerre", "personne ne part avant la paix.") + 4;
        }
        if (e.preavis() != null)
        {
            final String qui = e.membres().stream().filter(m -> m.uuid().equals(e.preavis())).map(MembresEtatPayload.Membre::nom).findFirst().orElse("");
            final String texte = moi.equals(e.preavis()) ? "tu pars dans " + preavisReste(e) + "." : qui + " a reçu la notification.";
            cy += 14 + Ui.banner(graphics, font, x, cy, w, Ui.State.WAIT, "Préavis en cours", texte) + 4;
        }

        final List<MembresEtatPayload.Membre> ordre = new ArrayList<>(e.membres());
        ordre.sort(Comparator.comparing(m -> !m.uuid().equals(moi)));
        for (final MembresEtatPayload.Membre m : ordre)
        {
            cy = ligneMembre(graphics, mouseX, mouseY, x, cy, w, e, m, moi.equals(m.uuid()), n);
        }

        final String inviter = "Inviter un joueur";
        final int bw = font.width(inviter) + 14;
        if (n < 2)
        {
            final List<String> noms = e.sorties().stream().map(MembresEtatPayload.Sortie::nom).toList();
            final String sous = noms.isEmpty() ? "Pour ton binôme" : "Invitation envoyée : " + String.join(", ", noms);
            final List<FormattedCharSequence> lignes = font.split(Component.literal(sous), w - 40 - bw - 10);
            final int hh = Math.max(34, 18 + lignes.size() * 10 + 4);
            Ui.plate(graphics, x, cy, x + w, cy + hh, Palette.PANEL, Palette.RULE, Palette.PANEL);
            final int gx = x + 7;
            final int gy = cy + (hh - 24) / 2;
            for (int i = 0; i < 24; i += 4)
            {
                graphics.fill(gx + i, gy, gx + i + 2, gy + 1, Palette.MUTED);
                graphics.fill(gx + i, gy + 23, gx + i + 2, gy + 24, Palette.MUTED);
                graphics.fill(gx, gy + i, gx + 1, gy + i + 2, Palette.MUTED);
                graphics.fill(gx + 23, gy + i, gx + 24, gy + i + 2, Palette.MUTED);
            }
            graphics.drawString(font, "+", x + 16, cy + (hh - 8) / 2, Palette.MUTED, false);
            graphics.drawString(font, gras("Place libre"), x + 38, cy + 7, Palette.INK, false);
            int ty = cy + 18;
            for (final FormattedCharSequence l : lignes)
            {
                graphics.drawString(font, l, x + 38, ty, noms.isEmpty() ? Palette.MUTED : Palette.AMBER_TEXT, false);
                ty += 10;
            }
            final int bx = x + w - bw - 7;
            final int by = cy + (hh - 18) / 2;
            Anchors.mark(Anchors.MEMBERS_INVITE, bx, by, bw, Ui.BUTTON_H);
            bouton(graphics, mouseX, mouseY, bx, by, bw, inviter, Ui.ButtonStyle.PRIMARY, true, null, this::versListe);
            cy += hh + 4;
        }
        else
        {
            bouton(graphics, mouseX, mouseY, x, cy, Math.min(w, bw + 20), inviter, Ui.ButtonStyle.PRIMARY, false,
              "Ta ville est complète : deux membres au maximum.", () -> {
              });
            final String complet = "Ville complète";
            if (w > bw + 20 + 8 + font.width(complet))
            {
                graphics.drawString(font, complet, x + bw + 28, cy + 5, Palette.MUTED, false);
            }
            else
            {
                graphics.drawString(font, complet, x, cy + 22, Palette.MUTED, false);
                cy += 10;
            }
            cy += 24;
        }

        // What the pair shares, when the window leaves the room for it
        final int bas = y0 + h - 5;
        if (bas - cy >= 36 && !bulleTuto.getAsBoolean())
        {
            final Icon[] icones = {Icon.of(Items.BRICKS), Icon.texture(COIN, 16), Icon.texture(INFLUENCE, 16), Icon.of(Items.WRITABLE_BOOK)};
            final String[] noms = {"Bâtiments", "Trésor", "Influence", "Diplomatie"};
            final int q = w >= 4 * 66 ? 4 : 2;
            final int rangs = 4 / q;
            if (bas - cy >= 12 + rangs * 16)
            {
                graphics.drawString(font, "VOUS PARTAGEZ TOUT", x, cy + 2, Palette.MUTED, false);
                for (int k = 0; k < 4; k++)
                {
                    final int px = x + (k % q) * (w / q);
                    final int py = cy + 14 + (k / q) * 16;
                    icones[k].draw(graphics, px, py, 12);
                    graphics.drawString(font, noms[k], px + 16, py + 2, Palette.INK, false);
                }
                cy += 14 + rangs * 16;
            }
        }
        return cy;
    }

    private int ligneMembre(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int cy, final int w, final MembresEtatPayload e,
      final MembresEtatPayload.Membre m, final boolean a, final int n)
    {
        final String btn = a ? "Quitter" : "Renvoyer";
        final boolean attente = m.uuid().equals(e.preavis());
        final int bw = font.width(btn) + 14;
        final String sous = attente ? "Part dans " + preavisReste(e) : "Dirige la ville · " + (m.enLigne() ? "en ligne" : "hors ligne");
        final List<FormattedCharSequence> lignes = font.split(Component.literal(sous), w - 40 - bw - 10);
        final int hh = Math.max(34, 18 + lignes.size() * 10 + 4);
        Ui.card(graphics, x, cy, w, hh, false, false, false);
        Tetes.dessine(graphics, m.uuid(), m.nom(), m.texValeur(), m.texSignature(), x + 7, cy + (hh - 24) / 2, 24, false);
        final Component nom = gras(m.nom());
        graphics.drawString(font, nom, x + 38, cy + 7, Palette.INK, false);
        if (a)
        {
            Ui.chip(graphics, font, x + 42 + font.width(nom), cy + 5, "Toi", Ui.State.OK);
        }
        int ty = cy + 18;
        for (final FormattedCharSequence l : lignes)
        {
            graphics.drawString(font, l, x + 38, ty, attente ? Palette.AMBER_TEXT : Palette.MUTED, false);
            ty += 10;
        }
        if (!attente || a)
        {
            final boolean seul = a && n < 2 && !e.abandonActif();
            final boolean on = !e.guerre() && !attente && !seul;
            final String pourquoi = e.guerre() ? "Impossible pendant une guerre."
                                    : attente ? "Ton départ est déjà prévu."
                                      : "Tu es le dernier membre : ta ville ne peut pas rester sans personne.";
            bouton(graphics, mouseX, mouseY, x + w - bw - 7, cy + (hh - 18) / 2, bw, btn, Ui.ButtonStyle.DANGER, on, pourquoi,
              () -> confirmer(e, m, a, n));
        }
        else
        {
            Ui.chip(graphics, font, x + w - 7 - font.width("Préavis") - 8, cy + (hh - 11) / 2, "Préavis", Ui.State.WAIT);
        }
        return cy + hh + 4;
    }

    private ItemStack banniere()
    {
        final ItemStack banner = new ItemStack(Items.WHITE_BANNER);
        if (building.getColony().getColonyFlag() != null)
        {
            banner.set(DataComponents.BANNER_PATTERNS, building.getColony().getColonyFlag());
        }
        return banner;
    }

    private void confirmer(final MembresEtatPayload e, final MembresEtatPayload.Membre m, final boolean a, final int n)
    {
        final String ville = e.villeNom().isEmpty() ? building.getColony().getName() : e.villeNom();
        if (!a)
        {
            modale = Confirmation.renvoi(m.nom(), () -> envoyer(MembresActionPayload.Action.RENVOYER, m.uuid()));
        }
        else if (n < 2)
        {
            modale = Confirmation.dernier(ville, banniere(), () -> envoyer(MembresActionPayload.Action.QUITTER, null));
        }
        else
        {
            final String autre = e.membres().stream().filter(o -> !o.uuid().equals(m.uuid())).map(MembresEtatPayload.Membre::nom).findFirst().orElse("");
            modale = Confirmation.quitter(ville, autre, () -> envoyer(MembresActionPayload.Action.QUITTER, null));
        }
    }

    /** UiShot: the confirmation of this kind, as the page would open it. */
    static Confirmation confirmationDev(final IBuildingView townHall, final String quoi)
    {
        final MembresEtatPayload e = ClientMembres.etat();
        final UUID moi = Minecraft.getInstance().player.getUUID();
        final String ville = e.villeNom();
        final String autre = e.membres().stream().filter(o -> !o.uuid().equals(moi)).map(MembresEtatPayload.Membre::nom).findFirst().orElse("");
        final ItemStack banner = new ItemStack(Items.WHITE_BANNER);
        if (townHall.getColony().getColonyFlag() != null)
        {
            banner.set(DataComponents.BANNER_PATTERNS, townHall.getColony().getColonyFlag());
        }
        return switch (quoi)
        {
            case "renvoi" -> Confirmation.renvoi(autre, () -> {
            });
            case "dernier" -> Confirmation.dernier(ville, banner, () -> {
            });
            default -> Confirmation.quitter(ville, autre, () -> {
            });
        };
    }

    private void envoyer(final MembresActionPayload.Action action, @Nullable final UUID cible)
    {
        FermetureEtape.desarmer();
        if (!factice)
        {
            ClientMembres.envoyer(action, cible, 0);
        }
    }

    private void versListe()
    {
        FermetureEtape.desarmer();
        vue = Vue.LISTE;
        cherche = "";
        resetScroll();
        if (!factice)
        {
            ClientMembres.demanderJoueurs();
        }
    }

    private void versMembres()
    {
        vue = Vue.MEMBRES;
        cherche = "";
        resetScroll();
    }

    // --- Choose a player ---

    private int liste(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int w)
    {
        final MembresEtatPayload e = ClientMembres.etat();
        final String filtre = cherche.toLowerCase(Locale.ROOT);
        final List<MembresJoueursPayload.Joueur> tous = new ArrayList<>(ClientMembres.joueurs());
        tous.removeIf(j -> !j.nom().toLowerCase(Locale.ROOT).contains(filtre));
        // Who can be invited first, then by name
        tous.sort(Comparator.comparing((MembresJoueursPayload.Joueur j) -> !j.villeNom().isEmpty()).thenComparing(j -> j.nom().toLowerCase(Locale.ROOT)));
        int yy = y;
        for (final boolean enLigne : new boolean[] {true, false})
        {
            final List<MembresJoueursPayload.Joueur> groupe = tous.stream().filter(j -> j.enLigne() == enLigne).toList();
            if (groupe.isEmpty())
            {
                continue;
            }
            graphics.drawString(font, (enLigne ? "EN LIGNE · " : "HORS LIGNE · ") + groupe.size(), x, yy + 2, Palette.MUTED, false);
            if (!enLigne)
            {
                final String t = "invitation à la prochaine connexion";
                if (w > font.width(t) + 90)
                {
                    graphics.drawString(font, t, x + w - font.width(t), yy + 2, Palette.MUTED, false);
                }
            }
            yy += 12;
            for (final MembresJoueursPayload.Joueur j : groupe)
            {
                ligneJoueur(graphics, mouseX, mouseY, x, yy, w, e, j);
                yy += 23;
            }
            yy += 2;
        }
        if (tous.isEmpty())
        {
            final String vide = cherche.isEmpty() ? "Aucun autre joueur connu du serveur." : "Aucun joueur de ce nom.";
            graphics.drawString(font, vide, x + (w - font.width(vide)) / 2, y + 20, Palette.MUTED, false);
            return y + 30;
        }
        return yy;
    }

    private void ligneJoueur(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int yy, final int w,
      final MembresEtatPayload e, final MembresJoueursPayload.Joueur j)
    {
        final boolean pris = !j.villeNom().isEmpty();
        final MembresEtatPayload.Sortie sortie = e.sorties().stream().filter(s -> s.uuid().equals(j.uuid())).findFirst().orElse(null);
        final boolean envoyee = j.invite() || sortie != null;
        final boolean ok = !pris && !envoyee;
        final boolean sur = Ui.inside(mouseX, mouseY, x, yy, w, 22);
        Ui.card(graphics, x, yy, w, 21, envoyee, sur && ok, pris);
        Tetes.dessine(graphics, j.uuid(), j.nom(), j.texValeur(), j.texSignature(), x + 4, yy + 3, 15, pris);
        final Component nom = pris ? Component.literal(j.nom()) : gras(j.nom());
        graphics.drawString(font, nom, x + 25, yy + 7, pris ? PRIS : Palette.INK, false);
        final int reste = w - 25 - font.width(nom) - 12;
        if (pris)
        {
            final String long_ = "Déjà dans une ville : " + j.villeNom();
            final String t = reste > font.width(long_) ? long_ : "Déjà dans une ville";
            graphics.drawString(font, t, x + w - 6 - font.width(t), yy + 7, PRIS, false);
            if (sur && t.length() < 25)
            {
                hint = j.nom() + " vit à " + j.villeNom() + ".";
            }
        }
        else if (envoyee)
        {
            final String d = sortie != null ? duree(ClientMembres.resteEtat(sortie.expireDansMs())) : null;
            final String long_ = d != null ? "Envoyée · expire dans " + d : "Envoyée";
            final String t = d == null || reste > font.width(long_) + 14 ? long_ : "Envoyée · " + d;
            Ui.chip(graphics, font, x + w - 13 - font.width(t), yy + 5, t, Ui.State.WAIT);
        }
        else
        {
            final String b = "Inviter";
            final int bw = font.width(b) + 12;
            Ui.plate(graphics, x + w - bw - 4, yy + 3, x + w - 4, yy + 18, sur ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
            graphics.drawString(font, b, x + w - bw + 2, yy + 7, Palette.GREEN_TEXT, true);
            addHit(x, yy, w, 22, () -> envoyer(MembresActionPayload.Action.INVITER, j.uuid()));
        }
    }

    // --- Input ---

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (modale != null)
        {
            if (button == 0)
            {
                modale.mouseClicked(mouseX, mouseY);
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button)
    {
        if (modale != null)
        {
            modale.mouseReleased();
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        return modale != null || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers)
    {
        if (keyCode == 256)
        {
            if (modale != null)
            {
                modale = null;
                return true;
            }
            if (vue == Vue.LISTE)
            {
                versMembres();
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (modale != null)
        {
            return true;
        }
        if (vue == Vue.LISTE && keyCode == 259)
        {
            if (!cherche.isEmpty())
            {
                cherche = cherche.substring(0, cherche.length() - 1);
                resetScroll();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(final char c, final int modifiers)
    {
        if (modale == null && vue == Vue.LISTE && (Character.isLetterOrDigit(c) || c == '_') && cherche.length() < 16)
        {
            cherche += c;
            resetScroll();
            return true;
        }
        return super.charTyped(c, modifiers);
    }
}
