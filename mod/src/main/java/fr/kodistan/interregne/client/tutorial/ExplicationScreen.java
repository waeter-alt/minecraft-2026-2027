package fr.kodistan.interregne.client.tutorial;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.kodistan.interregne.client.dev.PlayDriver;
import fr.kodistan.interregne.client.dev.TutoShots;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.tutorial.BubblePlacement.Box;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.mine.MineTuning;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A pause of the tutorial that explains ({@link Explication}): a drawing and a sentence or two at the middle of the screen,
 * the rest darkened. As for the counters' visit ({@link VisiteScreen}), the game goes on behind: a blow closes it, and it
 * comes back at the same bubble.
 */
public final class ExplicationScreen extends Screen
{
    private static final int VOILE = 0xB0000000;
    private static final long SOURD_MS = 350;
    private static final String PASSER = "Passer";
    private static final String SUIVANT = "Suivant";
    private static final int LARGEUR = 236;
    private static final int MARGE = 8;
    private static final int LIGNE = 10;
    private static final int BOUTON_H = 14;
    /** The drawing's top, under the title. */
    private static final int DESSIN_Y = 21;

    private static final int BRUN = 0xFF5B3820;
    private static final int BRUN_CLAIR = 0xFF8A5A24;
    private static final int BRUN_SOMBRE = 0xFF3A2412;
    private static final int OR = 0xFFF2B430;
    private static final int OR_CLAIR = 0xFFFFDD80;

    private static final Map<Explication, Visite> POSITIONS = new EnumMap<>(Explication.class);

    private final Explication quoi;
    /** What to go back to: the hub's « Tutoriel » page, or the game. */
    @Nullable
    private final Screen parent;
    private final long ouverte = net.minecraft.Util.getMillis();
    private long depuis = ouverte;
    @Nullable
    private Box bouton;
    @Nullable
    private Box lien;
    @Nullable
    private Box croix;

    private ExplicationScreen(final Explication quoi, @Nullable final Screen parent)
    {
        super(Component.literal(quoi.titre()));
        this.quoi = quoi;
        this.parent = parent;
    }

    static Visite position(final Explication quoi)
    {
        return POSITIONS.computeIfAbsent(quoi, each -> new Visite(each.nombre()));
    }

    /** From the town hall's « Tutoriel » page. */
    static void revoir(final Explication quoi, @Nullable final Screen parent)
    {
        position(quoi).recommencer();
        Minecraft.getInstance().setScreen(new ExplicationScreen(quoi, parent));
    }

    /** UiShot: this bubble, from 0, its drawing at rest. */
    public static void montrer(final Explication quoi, final int etape)
    {
        position(quoi).recommencer();
        for (int i = 0; i < etape; i++)
        {
            position(quoi).suivant();
        }
        final ExplicationScreen screen = new ExplicationScreen(quoi, null);
        screen.depuis -= Explication.TOUR_MS;
        Minecraft.getInstance().setScreen(screen);
    }

    /** UiShot: the light starts turning again. */
    public static void rejouer()
    {
        if (Minecraft.getInstance().screen instanceof ExplicationScreen screen)
        {
            screen.depuis = net.minecraft.Util.getMillis();
        }
    }

    /** One tick of the clock shared with the visit of the counters ({@link VisiteScreen.Horloge}). */
    static void tick(final Minecraft mc, final LocalPlayer player)
    {
        if (mc.screen instanceof ExplicationScreen screen)
        {
            if (!TutoShots.enCours() && VisiteScreen.moment(mc, player, screen.quoi.id(), true, true, false).danger())
            {
                Explication.fermee(screen.quoi.id(), net.minecraft.Util.getMillis());
                mc.setScreen(null);
            }
            return;
        }
        for (final Explication each : Explication.values())
        {
            // The card's task does not hold it back, as it does the counters' visit: it tells what he has just done. Each one
            // counts its own quiet; the gap between two makes the others wait
            if (position(each).tick(VisiteScreen.moment(mc, player, each.id(), each.due(), true, false)))
            {
                mc.setScreen(new ExplicationScreen(each, null));
                return;
            }
        }
    }

    // --- Drawing ---

    @Override
    public void renderBackground(final GuiGraphics g, final int mouseX, final int mouseY, final float delta)
    {
        // The game stays sharp under the veil
    }

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float delta)
    {
        final long now = net.minecraft.Util.getMillis();
        final int etape = position(quoi).etape();
        final List<String> textes = quoi.textes(ClientTutorial.region());
        final int w = Math.min(LARGEUR, width - 8);
        final int dedans = w - 2 * MARGE;
        // As tall as the tallest of its bubbles: « Suivant » stays under the pointer
        int lignes = 0;
        for (int i = 0; i < textes.size(); i++)
        {
            lignes = Math.max(lignes, font.split(texte(textes.get(i), i), dedans).size());
        }
        final int dessinH = switch (quoi)
        {
            case MINE -> 42;
            case CAISSES -> 44;
            case AMELIORER -> 70;
        };
        final int h = DESSIN_Y + dessinH + 8 + lignes * LIGNE + 5 + BOUTON_H + 6;
        final int x = (width - w) / 2;
        final int y = Math.max(2, (height - h) / 2);
        g.fill(0, 0, width, height, Dessin.alpha(VOILE, Dessin.doux((now - ouverte) / 250f)));

        Dessin.parchemin(g, x, y, x + w, y + h, false);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, Dessin.alpha(Dessin.GOLD_DARK, 0.55f));
        g.drawString(font, quoi.titre() + " · " + (etape + 1) + "/" + textes.size(), x + MARGE, y + 8, Palette.MUTED, false);
        croix = new Box(x + w - MARGE - 7, y + 8, 7, 7).grow(3);
        for (int i = 0; i < 7; i++)
        {
            g.fill(x + w - MARGE - 7 + i, y + 8 + i, x + w - MARGE - 6 + i, y + 9 + i, Palette.MUTED);
            g.fill(x + w - MARGE - 1 - i, y + 8 + i, x + w - MARGE - i, y + 9 + i, Palette.MUTED);
        }

        final int dx = x + MARGE;
        final int dy = y + DESSIN_Y;
        InterregneHud.roundedPlate(g, dx, dy, dx + dedans, dy + dessinH, BRUN, Palette.EDGE, BRUN);
        switch (quoi)
        {
            case MINE -> mine(g, etape, dx, dy, dedans, dessinH);
            case CAISSES -> caisses(g, etape, now - depuis, dx, dy, dedans, dessinH);
            case AMELIORER ->
            {
                if (etape == 0)
                {
                    maisons(g, dx, dy, dedans, dessinH);
                }
                else
                {
                    niveaux(g, dx, dy, dedans);
                }
            }
        }

        int ty = dy + dessinH + 8;
        if (!tourne(now))
        {
            for (final FormattedCharSequence ligne : font.split(texte(textes.get(etape), etape), dedans))
            {
                g.drawString(font, ligne, annonce(etape) ? x + (w - font.width(ligne)) / 2 : dx, ty, Palette.INK, false);
                ty += LIGNE;
            }
        }

        final boolean derniere = etape == textes.size() - 1;
        final int by = y + h - 6 - BOUTON_H;
        final String label = derniere ? Bulle.COMPRIS : SUIVANT;
        final int bw = font.width(label) + 12;
        bouton = new Box(dx + dedans - bw, by, bw, BOUTON_H);
        InterregneHud.roundedPlate(g, bouton.x(), by, bouton.right(), bouton.bottom(), Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
        g.drawString(font, label, bouton.x() + 6, by + 3, Palette.GREEN_TEXT, false);
        vu(label, bouton);
        lien = null;
        if (!derniere)
        {
            final int lw = font.width(PASSER);
            lien = new Box(dx - 2, by, lw + 4, BOUTON_H);
            g.drawString(font, PASSER, dx, by + 3, Palette.MUTED, false);
            g.fill(dx, by + 12, dx + lw, by + 13, Palette.MUTED);
            vu(PASSER, lien);
        }
    }

    /** The town's crate is announced: bold, centred. */
    private boolean annonce(final int etape)
    {
        return quoi == Explication.CAISSES && etape == 0;
    }

    /** The light still turns over the crates: what it will stop on is not said yet. */
    private boolean tourne(final long now)
    {
        return annonce(position(quoi).etape()) && now - depuis < Explication.TOUR_MS;
    }

    private Component texte(final String texte, final int etape)
    {
        final Component c = Component.literal(Dessin.insecables(texte));
        return annonce(etape) ? c.copy().withStyle(ChatFormatting.BOLD) : c;
    }

    private static void vu(final String label, final Box b)
    {
        PlayDriver.seen(label, b.x(), b.y(), b.width(), b.height(), true);
    }

    // --- The mine ---

    private void mine(final GuiGraphics g, final int etape, final int x, final int y, final int w, final int h)
    {
        if (etape == 0)
        {
            final long plein = MineTuning.stockCap(Math.max(1, ClientTutorial.etat().niveau("mine_couronnes")));
            piece(g, x + 7, y + (h - 28) / 2, 28, 1);
            final int gx = x + 46;
            final int droite = x + w - 10;
            g.drawString(font, Component.literal("Mine pleine").withStyle(ChatFormatting.BOLD), gx, y + 8, Palette.GOLD_TEXT, false);
            final String compte = plein + " / " + plein;
            g.drawString(font, compte, droite - font.width(compte), y + 8, Palette.GOLD_TEXT, false);
            g.fill(gx - 1, y + 22, droite + 1, y + 33, BRUN_SOMBRE);
            g.fill(gx, y + 23, droite, y + 32, OR);
            g.fill(gx, y + 23, droite, y + 24, OR_CLAIR);
            return;
        }
        tas(g, "Ta mine", x + 30, y, 0.3f);
        tas(g, "L'attaquant", x + w - 40, y, 1);
        fleche(g, x + 67, x + 134, y + 25);
    }

    private void tas(final GuiGraphics g, final String nom, final int cx, final int y, final float alpha)
    {
        g.drawString(font, nom, cx - font.width(nom) / 2, y + 4, Palette.GOLD_TEXT, false);
        for (int i = 0; i < 6; i++)
        {
            piece(g, cx - 15 + i % 3 * 10, y + 14 + i / 3 * 10, 11, alpha);
        }
    }

    private static void piece(final GuiGraphics g, final int x, final int y, final int taille, final float alpha)
    {
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, alpha);
        g.blit(Ui.COIN, x, y, taille, taille, 0, 0, 16, 16, 16, 16);
        g.setColor(1, 1, 1, 1);
    }

    private static void fleche(final GuiGraphics g, final int x0, final int x1, final int cy)
    {
        g.fill(x0, cy - 2, x1 - 7, cy + 2, OR);
        for (int i = 0; i < 7; i++)
        {
            g.fill(x1 - 7 + i, cy - 7 + i, x1 - 6 + i, cy + 7 - i, OR);
        }
    }

    // --- The crates ---

    private void caisses(final GuiGraphics g, final int etape, final long t, final int x, final int y, final int w, final int h)
    {
        final Crate[] toutes = Crate.values();
        final Crate region = ClientTutorial.region();
        final int cible = region == null ? 0 : region.ordinal();
        final boolean arretee = etape > 0 || t >= Explication.TOUR_MS;
        final int allumee = arretee ? cible : Explication.allumee(t, cible, toutes.length);
        final int pas = (w - 8) / toutes.length;
        for (int i = 0; i < toutes.length; i++)
        {
            final int cx = x + w / 2 + (i - toutes.length / 2) * pas;
            final int cy = y + h / 2;
            final boolean claire = etape == 1 ? i != cible : i == allumee;
            if (etape != 1 && arretee && i == cible)
            {
                g.fill(cx - 20, cy - 19, cx + 20, cy + 19, OR);
                g.fill(cx - 19, cy - 18, cx + 19, cy + 18, BRUN_CLAIR);
            }
            g.pose().pushPose();
            g.pose().translate(cx - 14, cy - 14, 0);
            g.pose().scale(28 / 16f, 28 / 16f, 1);
            g.renderItem(toutes[i].stack(1), 0, 0);
            g.pose().popPose();
            if (!claire)
            {
                // An item drawn as a block takes no transparency: the box's own colour over it
                g.pose().pushPose();
                g.pose().translate(0, 0, 300);
                g.fill(cx - 15, cy - 15, cx + 15, cy + 15, Dessin.alpha(BRUN, 0.78f));
                g.pose().popPose();
            }
        }
    }

    // --- Upgrading ---

    private void maisons(final GuiGraphics g, final int x, final int y, final int w, final int h)
    {
        final int sol = y + 51;
        final int gauche = x + 46;
        final int droite = x + w - 46;
        maison(g, gauche, sol, 15, 1);
        maison(g, droite, sol, 18, 2);
        lits(g, "1 lit", gauche, y + 57);
        lits(g, "2 lits", droite, y + 57);
        fleche(g, x + 90, x + 129, y + 31);
    }

    private void lits(final GuiGraphics g, final String texte, final int cx, final int y)
    {
        final Component c = Component.literal(texte).withStyle(ChatFormatting.BOLD);
        g.drawString(font, c, cx - font.width(c) / 2, y, Palette.GOLD_TEXT, false);
    }

    private static void maison(final GuiGraphics g, final int cx, final int sol, final int demi, final int etages)
    {
        final int etage = 14;
        final int haut = sol - 2 - etages * etage;
        g.fill(cx - demi, haut, cx + demi, sol, Palette.LEATHER_LIGHT);
        for (int i = 0; i < etages; i++)
        {
            final int ey = haut + i * etage;
            g.fill(cx - demi + 2, ey + (i == 0 ? 0 : 1), cx + demi - 2, ey + etage - (i == etages - 1 ? 0 : 1), 0xFFEADBB4);
            for (final int fx : new int[] {cx - demi + 6, cx + demi - 12})
            {
                g.fill(fx, ey + 4, fx + 6, ey + 10, 0xFFF9CF5A);
                g.fill(fx + 2, ey + 4, fx + 4, ey + 10, 0xFFB87A20);
            }
        }
        g.fill(cx - 3, sol - 10, cx + 4, sol, BRUN_SOMBRE);
        final int toit = demi / 2 + 3;
        for (int i = 0; i < toit; i++)
        {
            // From the eaves up
            final int l = demi + 3 - i * (demi - 2) / toit;
            g.fill(cx - l, haut - i - 1, cx + l, haut - i, i % 3 == 0 ? 0xFF7E2A22 : 0xFFA8412F);
        }
    }

    private void niveaux(final GuiGraphics g, final int x, final int y, final int w)
    {
        final String[] noms = {"Hôtel", "Habitation", "Mine", "Banque"};
        final String[] types = {"townhall", "residence", "mine_couronnes", "banque_regionale"};
        final int hotel = Math.max(1, ClientTutorial.etat().niveau("townhall"));
        final int bas = Explication.premierNiveau(hotel);
        final int pas = 52;
        final int premier = x + w / 2 - pas * 3 / 2;
        for (int i = 0; i < noms.length; i++)
        {
            final int cx = premier + i * pas;
            final int niveau = ClientTutorial.etat().niveau(types[i]);
            for (int k = 0; k < 3; k++)
            {
                final int n = bas + k;
                final int ty = y + 39 - k * 14;
                final boolean atteint = n <= niveau;
                final int fond = !atteint ? BRUN_SOMBRE : i == 0 ? OR : Palette.GREEN;
                g.fill(cx - 13, ty - 1, cx + 13, ty + 12, Palette.EDGE);
                g.fill(cx - 12, ty, cx + 12, ty + 11, fond);
                if (atteint)
                {
                    g.fill(cx - 12, ty, cx + 12, ty + 1, i == 0 ? OR_CLAIR : Palette.GREEN_LIGHT);
                }
                if (i > 0 && n > hotel)
                {
                    cadenas(g, cx, ty + 1);
                }
                else
                {
                    final String texte = String.valueOf(n);
                    g.drawString(font, texte, cx - font.width(texte) / 2, ty + 2, !atteint ? Palette.LEATHER_LIGHT : i == 0 ? Palette.INK : Palette.GREEN_TEXT, false);
                }
            }
            g.drawString(font, noms[i], cx - font.width(noms[i]) / 2, y + 57, Palette.GOLD_TEXT, false);
        }
        // The town hall's level: nothing goes above
        final int ly = y + 39 - (hotel - bas) * 14 - 2;
        for (int px = x + 4; px < x + w - 6; px += 6)
        {
            g.fill(px, ly, px + 4, ly + 1, OR);
        }
    }

    private static void cadenas(final GuiGraphics g, final int cx, final int y)
    {
        g.fill(cx - 5, y + 4, cx + 5, y + 9, Palette.LEATHER_LIGHT);
        g.fill(cx - 3, y, cx + 3, y + 1, Palette.LEATHER_LIGHT);
        g.fill(cx - 4, y + 1, cx - 2, y + 4, Palette.LEATHER_LIGHT);
        g.fill(cx + 2, y + 1, cx + 4, y + 4, Palette.LEATHER_LIGHT);
    }

    // --- Answers ---

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button != 0 || net.minecraft.Util.getMillis() - ouverte < SOURD_MS)
        {
            return true;
        }
        if (dans(bouton, mouseX, mouseY))
        {
            avancer();
        }
        else if (dans(croix, mouseX, mouseY) || dans(lien, mouseX, mouseY))
        {
            finir();
        }
        return true;
    }

    private static boolean dans(@Nullable final Box b, final double x, final double y)
    {
        return b != null && x >= b.x() && x < b.right() && y >= b.y() && y < b.bottom();
    }

    @Override
    public boolean keyPressed(final int key, final int scan, final int modifiers)
    {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)
        {
            avancer();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private void avancer()
    {
        final long now = net.minecraft.Util.getMillis();
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1));
        if (tourne(now))
        {
            // In a hurry: the light stops at once, the town's crate is not skipped unseen
            depuis = now - Explication.TOUR_MS;
        }
        else if (position(quoi).suivant())
        {
            depuis = now;
        }
        else
        {
            finir();
        }
    }

    /** Read to the end or passed: it never comes by itself again. */
    private void finir()
    {
        ClientTutorial.marquerVu(quoi.id());
        position(quoi).recommencer();
        Explication.fermee(quoi.id(), net.minecraft.Util.getMillis());
        minecraft.setScreen(parent);
    }

    /** Escape passes it. */
    @Override
    public void onClose()
    {
        finir();
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
