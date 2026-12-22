package fr.kodistan.interregne.client.hut.membres;

import fr.kodistan.interregne.client.rpg.classes.Effets;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.MembresActionPayload;
import fr.kodistan.interregne.network.MembresInvitationsPayload;
import fr.kodistan.interregne.network.MembresJoueursPayload;
import fr.kodistan.interregne.network.MembresReponsePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The invitation, at the invited player's (mock-up {@code lettreEcran}): a sealed letter falls, shakes, its seal
 * bursts and the parchment unfolds on the one who invites, arm raised beside the town's banner, then the town, the
 * offer, its level and people, Accepter / Décliner and the expiry. Several invitations: « 1 / 2 » with ‹ › and « En
 * accepter une annule l'autre. ». Every answer goes to the server; the celebration starts only on its yes, and its no
 * (town full meanwhile…) shows here. Échap answers later: the letter comes back at the next login.
 */
public final class LettreInvitation extends Screen
{
    /** The red of the burst seal's sparks. */
    private static final int CIRE = 0xFFE0564A;
    private static final int NUIT = 0xFF0B0705;

    private List<MembresInvitationsPayload.Invitation> invitations;
    private int index;
    private long debut;
    /** UiShot: the frozen instant, in seconds; null in play. */
    @Nullable
    private final Double fige;
    @Nullable
    private String refus;
    /** Waiting for the server's answer to this action: no second click meanwhile. */
    @Nullable
    private MembresActionPayload.Action attente;
    private boolean repondu;
    private boolean sceauEntendu;

    private final Consumer<MembresReponsePayload> surReponse = this::reponse;
    private final Consumer<MembresInvitationsPayload> surInvitations = this::misesAJour;

    // Hit boxes of the last frame
    private int[] boutonAccepter = new int[4];
    private int[] boutonDecliner = new int[4];
    @Nullable
    private int[] flecheG;
    @Nullable
    private int[] flecheD;

    private LettreInvitation(final List<MembresInvitationsPayload.Invitation> invitations, @Nullable final Double fige)
    {
        super(Component.literal("Invitation"));
        this.invitations = new ArrayList<>(invitations);
        this.fige = fige;
        this.debut = Util.getMillis();
    }

    /** Opens the letter on the invitations the server sent (safe moment checked by the caller). */
    public static void ouvrir()
    {
        final List<MembresInvitationsPayload.Invitation> list = ClientMembres.invitations();
        if (list.isEmpty())
        {
            return;
        }
        ClientMembres.lettrePrise();
        Minecraft.getInstance().setScreen(new LettreInvitation(list, null));
        jouer(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0f);
        jouer(SoundEvents.NOTE_BLOCK_BELL.value(), 1.5f);
    }

    /** UiShot: the letter frozen at {@code t} seconds on {@code index}, with a server refusal shown when not null. */
    public static LettreInvitation figee(final List<MembresInvitationsPayload.Invitation> invitations, final int index, final double t, @Nullable final String refus)
    {
        final LettreInvitation l = new LettreInvitation(invitations, t);
        l.index = index;
        l.refus = refus;
        return l;
    }

    @Override
    protected void init()
    {
        if (fige == null)
        {
            ClientMembres.surReponse(surReponse);
            ClientMembres.surInvitations(surInvitations);
        }
    }

    @Override
    public void removed()
    {
        ClientMembres.retirer(surReponse);
        ClientMembres.retirer(surInvitations);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    private MembresInvitationsPayload.Invitation courante()
    {
        return invitations.get(Math.min(index, invitations.size() - 1));
    }

    private double temps()
    {
        return fige != null ? fige : (Util.getMillis() - debut) / 1000.0;
    }

    // ---- answers ----

    private void repondre(final MembresActionPayload.Action action)
    {
        if (attente != null || fige != null)
        {
            return;
        }
        attente = action;
        refus = null;
        jouer(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f);
        ClientMembres.envoyer(action, null, courante().id());
    }

    private void reponse(final MembresReponsePayload r)
    {
        if (attente == null || r.action() != attente)
        {
            return;
        }
        final MembresInvitationsPayload.Invitation inv = courante();
        attente = null;
        if (!r.ok())
        {
            refus = r.refus().isEmpty() ? "Réponse refusée." : r.refus();
            jouer(SoundEvents.NOTE_BLOCK_BASS.value(), 0.8f);
            return;
        }
        if (r.action() == MembresActionPayload.Action.ACCEPTER)
        {
            repondu = true;
            minecraft.setScreen(new Fete(inv.villeNom(), inv.parNom(), inv.parUuid(), inv.texValeur(), inv.texSignature(), Banniere.de(inv.banniere(), inv.couleur()), null));
            return;
        }
        // Declined (the server sends « Invitation déclinée » once none is left): the other invitation, if any, unfolds at once; otherwise the letter closes
        invitations.removeIf(i -> i.id() == inv.id());
        jouer(SoundEvents.NOTE_BLOCK_BASS.value(), 0.8f);
        if (invitations.isEmpty())
        {
            repondu = true;
            minecraft.setScreen(null);
            return;
        }
        index = 0;
        debut = Util.getMillis() - 1400;
    }

    private void misesAJour(final MembresInvitationsPayload p)
    {
        if (attente != null || repondu)
        {
            return;
        }
        final int id = invitations.isEmpty() ? -1 : courante().id();
        invitations = new ArrayList<>(p.invitations());
        if (invitations.isEmpty())
        {
            // Expired or answered elsewhere: it goes in silence
            repondu = true;
            minecraft.setScreen(null);
            return;
        }
        index = 0;
        for (int i = 0; i < invitations.size(); i++)
        {
            if (invitations.get(i).id() == id)
            {
                index = i;
            }
        }
    }

    /** Échap: answered later; it comes back at the next login, until it expires (the server sends « Invitation gardée »). */
    @Override
    public void onClose()
    {
        if (!repondu && fige == null)
        {
            repondu = true;
            for (final MembresInvitationsPayload.Invitation i : invitations)
            {
                ClientMembres.envoyer(MembresActionPayload.Action.PLUS_TARD, null, i.id());
            }
        }
        super.onClose();
    }

    private void autre(final int pas)
    {
        if (invitations.size() < 2)
        {
            return;
        }
        index = Math.floorMod(index + pas, invitations.size());
        refus = null;
        jouer(SoundEvents.BOOK_PAGE_TURN, 1.0f);
    }

    @Override
    public boolean mouseClicked(final double mx, final double my, final int button)
    {
        if (button != 0 || temps() < 1.3)
        {
            return super.mouseClicked(mx, my, button);
        }
        if (dans(boutonAccepter, mx, my) && accepterPossible())
        {
            repondre(MembresActionPayload.Action.ACCEPTER);
            return true;
        }
        if (dans(boutonDecliner, mx, my) && attente == null)
        {
            repondre(MembresActionPayload.Action.DECLINER);
            return true;
        }
        if (flecheG != null && dans(flecheG, mx, my))
        {
            autre(-1);
            return true;
        }
        if (flecheD != null && dans(flecheD, mx, my))
        {
            autre(1);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(final int key, final int scan, final int mods)
    {
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)
        {
            autre(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private boolean accepterPossible()
    {
        return attente == null && refus == null;
    }

    private static boolean dans(final int[] b, final double mx, final double my)
    {
        return b != null && mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
    }

    // ---- drawing ----

    @Override
    public void renderBackground(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick)
    {
        // The world stays seen under the night veil: no blur, no menu gradient
    }

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick)
    {
        if (invitations.isEmpty())
        {
            return;
        }
        final double t = temps();
        final int gw = width;
        final int gh = height;
        g.fill(0, 0, gw, gh, Effets.alpha(NUIT, 0.72 * Effets.doux(t / 0.4)));
        final double mx = gw / 2.0;
        final double my = gh / 2.0;
        final double o = Effets.doux((t - 0.95) / 0.45);
        Effets.halo(g, mx, my, gh * 0.7, Dessin.GOLD, 0.25 * Effets.doux(t / 0.5));
        if (o > 0)
        {
            Effets.rayons(g, mx, my, gh * 0.75 * o, Dessin.GOLD, t, 0.35);
        }
        Effets.braises(g, t, Dessin.GOLD, mx - 120, mx + 120, my + gh * 0.4, gh * 0.8, 22, 4);
        final MembresInvitationsPayload.Invitation inv = courante();
        if (o <= 0)
        {
            enveloppe(g, t, mx, my, gh, inv);
            return;
        }
        if (!sceauEntendu && fige == null)
        {
            sceauEntendu = true;
            jouer(SoundEvents.BOOK_PAGE_TURN, 0.9f);
        }
        final int w = Math.min(gw - 16, 330);
        final int h = Math.min(gh - 12, 178);
        final int x = (gw - w) / 2;
        final int y = (gh - h) / 2;
        final double hh = h * (0.12 + 0.88 * o);
        final int yo = (int) Math.round(my - hh / 2);
        Avis.parchemin(g, x, yo, x + w, yo + (int) Math.round(hh));
        Effets.gerbe(g, t - 0.95, mx, my, CIRE, 50, 6, 0.7);
        if (o < 0.85)
        {
            return;
        }
        final double a = (o - 0.85) / 0.15 * Effets.doux((t - 1.3) / 0.2 + (fige != null ? 1 : 0));
        Effets.fondu(g, a, () -> contenu(g, inv, x, y, w, h, t, mouseX, mouseY));
    }

    /** The sealed letter falling, then shaking, its wax seal stamped with the town's banner. */
    private void enveloppe(final GuiGraphics g, final double t, final double mx, final double my, final int gh, final MembresInvitationsPayload.Invitation inv)
    {
        final double ch = Effets.rebond(t / 0.5);
        final double ey = my - (1 - ch) * gh * 0.7;
        final int w = 120;
        final int h = 74;
        final double tr = t > 0.62 ? Math.sin(t * 70) * 1.2 : 0;
        final int x = (int) Math.round(mx - w / 2.0);
        final int y = (int) Math.round(ey - h / 2.0);
        g.pose().pushPose();
        g.pose().translate((float) tr, 0, 0);
        Avis.parchemin(g, x, y, x + w, y + h);
        // The flap's two folds, and the lower ones, fainter
        for (int i = 0; i < 56; i++)
        {
            final int d = (int) (i * 0.62);
            g.fill(x + 3 + i, y + 3 + d, x + 5 + i, y + 4 + d, Palette.RULE);
            g.fill(x + w - 5 - i, y + 3 + d, x + w - 3 - i, y + 4 + d, Palette.RULE);
        }
        for (int i = 0; i < 40; i++)
        {
            final int d = (int) (i * 0.62);
            g.fill(x + 3 + i, y + h - 4 - d, x + 5 + i, y + h - 3 - d, 0x66B9976A);
            g.fill(x + w - 5 - i, y + h - 4 - d, x + w - 3 - i, y + h - 3 - d, 0x66B9976A);
        }
        final int cx = (int) Math.round(mx);
        final int cy = (int) Math.round(ey);
        for (int r = -12; r <= 12; r++)
        {
            final int q = (int) Math.round(Math.sqrt(150 - r * r));
            g.fill(cx - q, cy + r, cx + q, cy + r + 1, r < -8 ? 0xFFC94A3E : 0xFFA32D2D);
        }
        for (int r = -8; r <= 8; r++)
        {
            final int q = (int) Math.round(Math.sqrt(70 - r * r));
            g.fill(cx - q, cy + r, cx + q, cy + r + 1, 0xFF8A2020);
        }
        Effets.objet(g, Banniere.de(inv.banniere(), inv.couleur()), cx - 6, cy - 6, 12);
        g.pose().popPose();
    }

    private void contenu(final GuiGraphics g, final MembresInvitationsPayload.Invitation inv, final int x, final int y, final int w, final int h, final double t,
      final int mouseX, final int mouseY)
    {
        // Left: the one who invites, in the dark, beside the town's banner
        final int gaw = Math.min(104, (int) (w * 0.32));
        Ui.plate(g, x + 8, y + 8, x + 8 + gaw, y + h - 8, 0xFF17110D, Palette.EDGE, 0xFF3A2A1E);
        g.enableScissor(x + 10, y + 10, x + 6 + gaw, y + h - 10);
        g.fillGradient(x + 10, y + 10, x + 6 + gaw, y + h - 10, 0xFF2A1D14, 0xFF5C3A21);
        Effets.halo(g, x + 8 + gaw / 2.0, y + h * 0.5, h * 0.55, Dessin.GOLD, 0.35);
        g.disableScissor();
        Effets.objet(g, Banniere.de(inv.banniere(), inv.couleur()), x + 12, y + 14, 24);
        final double dx = fige != null ? 30 : mouseX - (x + gaw / 2.0);
        final double haut = Math.min(h * 0.66, gaw * 1.4);
        g.enableScissor(x + 10, y + 10, x + 6 + gaw, y + h - 10);
        Personnage.dessiner(g, peauInviteur(inv), x + 2 + (gaw + 12) / 2.0, y + h - 22, haut, -Math.atan(dx / 80) * 0.5, 0.08, Personnage.Pose.LEVE, t);
        g.disableScissor();

        // Right: the offer
        final int tx = x + gaw + 16;
        final int tw = w - gaw - 26;
        int cy = y + 11;
        g.drawString(font, "INVITATION", tx, cy, Palette.MUTED, false);
        final boolean multi = invitations.size() > 1;
        flecheG = null;
        flecheD = null;
        if (multi)
        {
            final String s = (index + 1) + " / " + invitations.size();
            final int sx = tx + tw - font.width(s) - 34;
            flecheG = fleche(g, "‹", sx, cy, mouseX, mouseY);
            flecheD = fleche(g, "›", sx + font.width(s) + 20, cy, mouseX, mouseY);
            g.drawString(font, s, sx + 15, cy, Palette.MUTED, false);
        }
        cy += 14;
        cy = para(g, Component.literal(inv.villeNom()).withStyle(ChatFormatting.BOLD), tx, cy, tw, Palette.INK) + 3;
        cy = para(g, Component.literal(Avis.insec(inv.parNom() + " te propose de diriger cette ville à deux.")), tx, cy, tw, Palette.INK) + 5;
        int fx = tx;
        for (final Object[] fait : new Object[][] {{Icon.module("main"), "Niveau " + inv.niveau()}, {Icon.module("workers"), inv.habitants() + " habitants"}})
        {
            final String s = (String) fait[1];
            if (fx + 15 + font.width(s) > tx + tw)
            {
                fx = tx;
                cy += 15;
            }
            ((Icon) fait[0]).draw(g, fx, cy, 12);
            g.drawString(font, s, fx + 15, cy + 2, Palette.INK, false);
            fx += 15 + font.width(s) + 10;
        }
        cy += 18;
        if (multi)
        {
            cy = para(g, Component.literal("En accepter une annule l'autre."), tx, cy, tw, Palette.AMBER_TEXT) + 2;
        }
        final List<FormattedCharSequence> pied = font.split(Component.literal(Avis.insec("Expire dans " + reste(inv) + ". Échap : répondre plus tard.")), tw);
        final int by = y + h - 10 - pied.size() * 10 - 22;
        final int bw = (tw - 4) / 2;
        if (refus != null)
        {
            // The server's no, over the buttons (town full meanwhile, already in a town, still waiting after leaving)
            final boolean uneLigne = 13 + font.width(Component.literal("Impossible").withStyle(ChatFormatting.BOLD)) + font.width(" · " + refus) <= tw - 4;
            final int bh = uneLigne ? 14 : 14 + 10 * font.split(Component.literal(refus), tw - 17).size();
            Ui.banner(g, font, tx, Math.max(cy, by - bh - 4), tw, Ui.State.BAD, "Impossible", refus);
        }
        boutonAccepter = new int[] {tx, by, bw, 18};
        boutonDecliner = new int[] {tx + bw + 4, by, bw, 18};
        Ui.button(g, font, tx, by, bw, 18, attente == MembresActionPayload.Action.ACCEPTER ? "…" : "Accepter", Ui.ButtonStyle.PRIMARY, accepterPossible(),
          fige == null && dans(boutonAccepter, mouseX, mouseY));
        Ui.button(g, font, tx + bw + 4, by, bw, 18, attente == MembresActionPayload.Action.DECLINER ? "…" : "Décliner", Ui.ButtonStyle.SECONDARY, attente == null,
          fige == null && dans(boutonDecliner, mouseX, mouseY));
        for (int i = 0; i < pied.size(); i++)
        {
            g.drawString(font, pied.get(i), tx, by + 23 + i * 10, Palette.MUTED, false);
        }
    }

    private int[] fleche(final GuiGraphics g, final String c, final int x, final int cy, final int mouseX, final int mouseY)
    {
        final int[] b = {x - 3, cy - 3, 14, 14};
        final boolean sur = fige == null && dans(b, mouseX, mouseY);
        Ui.plate(g, b[0], b[1], b[0] + 14, b[1] + 14, sur ? Palette.CARD_HOVER : Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
        g.drawString(font, c, x + 2, cy, Palette.INK, false);
        return b;
    }

    private int para(final GuiGraphics g, final Component text, final int x, int y, final int w, final int color)
    {
        for (final FormattedCharSequence l : font.split(text, w))
        {
            g.drawString(font, l, x, y, color, false);
            y += 10;
        }
        return y;
    }

    private String reste(final MembresInvitationsPayload.Invitation inv)
    {
        return duree(fige != null ? inv.expireDansMs() : ClientMembres.resteInvitation(inv));
    }

    /** « 23 h 59 », « 9 h 05 », « 12 min ». */
    static String duree(final long ms)
    {
        final long minutes = Math.max(1, ms / 60_000);
        final long h = minutes / 60;
        final long m = minutes % 60;
        return h > 0 ? h + " h " + (m < 10 ? "0" : "") + m : m + " min";
    }

    /** The inviter's skin: online, or the textures the server sent with the players' list, else their default one. */
    static PlayerSkin peauInviteur(final MembresInvitationsPayload.Invitation inv)
    {
        for (final MembresJoueursPayload.Joueur j : ClientMembres.joueurs())
        {
            if (j.uuid().equals(inv.parUuid()))
            {
                return Tetes.peau(j.uuid(), j.nom(), j.texValeur(), j.texSignature());
            }
        }
        return Tetes.peau(inv.parUuid(), inv.parNom(), inv.texValeur(), inv.texSignature());
    }

    static void jouer(final SoundEvent son, final float hauteur)
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(son, hauteur, 0.7f));
    }
}
