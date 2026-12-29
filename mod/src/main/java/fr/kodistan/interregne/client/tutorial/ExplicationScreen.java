package fr.kodistan.interregne.client.tutorial;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.kodistan.interregne.InterregneMod;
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
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A pause of the tutorial that explains ({@link Explication}), at the middle of the screen, the rest darkened: a drawing and a
 * sentence or two per bubble, or one page of its own for the depot and the war (mock-ups of 2026-12-28). As for the counters'
 * visit ({@link VisiteScreen}), the game goes on behind: a blow closes it, and it comes back at the same bubble.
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

    // The pages: the mock-ups' measures, three pixels of theirs to one of the interface
    private static final int PAGE_W = 271;
    private static final int PAGE_MARGE = 13;
    private static final int PAGE_DEDANS = PAGE_W - 2 * PAGE_MARGE;
    private static final int DEPOT_H = 223;
    private static final int GUERRE_H = 201;
    /** Between two lines of the bold announce. */
    private static final int ANNONCE_LIGNE = 11;
    private static final int BLEU_ENCRE = 0xFF1C54AA;
    private static final int ROUGE_ENCRE = 0xFFAA1E1A;
    private static final ResourceLocation IMAGE_DEPOT = image("depot");
    private static final ResourceLocation IMAGE_ALLIES = image("guerre_allies");
    private static final ResourceLocation IMAGE_ENNEMIS = image("guerre_ennemis");
    private static final ResourceLocation IMAGE_ETENDARD = image("guerre_etendard");
    private static final ResourceLocation STEVE = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final ResourceLocation ALEX = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/alex.png");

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

    private static ResourceLocation image(final String nom)
    {
        return ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/tutoriel/" + nom + ".png");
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
            if (!TutoShots.enCours() && moment(mc, player, screen.quoi).danger())
            {
                Explication.fermee(screen.quoi.id(), net.minecraft.Util.getMillis());
                mc.setScreen(null);
            }
            return;
        }
        for (final Explication each : Explication.values())
        {
            // Each one counts its own quiet
            if (position(each).tick(moment(mc, player, each)))
            {
                mc.setScreen(new ExplicationScreen(each, null));
                return;
            }
        }
    }

    private static Visite.Moment moment(final Minecraft mc, final LocalPlayer player, final Explication quoi)
    {
        // The assault on the rival does not hold back the war's page as long as he is not in the fight himself: it is about it
        return VisiteScreen.moment(mc, player, quoi.id(), quoi.due(), true, VisiteScreen.assaut(mc, quoi == Explication.GUERRE ? ClientTutorial.nomRivale() : ""),
          quoi.retenue(ClientTutorial.suivi(), net.minecraft.Util.getMillis()));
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
        g.fill(0, 0, width, height, Dessin.alpha(VOILE, Dessin.doux((now - ouverte) / 250f)));
        if (quoi.page())
        {
            page(g, now);
            return;
        }
        final int etape = position(quoi).etape();
        final List<String> textes = quoi.textes();
        final int w = Math.min(LARGEUR, width - 8);
        final int dedans = w - 2 * MARGE;
        // As tall as the tallest of its bubbles: « Suivant » stays under the pointer
        int lignes = 0;
        for (final String texte : textes)
        {
            lignes = Math.max(lignes, font.split(texte(texte), dedans).size());
        }
        final int dessinH = quoi == Explication.MINE ? 42 : 70;
        final int h = DESSIN_Y + dessinH + 8 + lignes * LIGNE + 5 + BOUTON_H + 6;
        final int x = (width - w) / 2;
        final int y = Math.max(2, (height - h) / 2);

        Dessin.parchemin(g, x, y, x + w, y + h, false);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, Dessin.alpha(Dessin.GOLD_DARK, 0.55f));
        g.drawString(font, quoi.titre() + " · " + (etape + 1) + "/" + textes.size(), x + MARGE, y + 8, Palette.MUTED, false);
        croix = croix(g, x + w - MARGE - 7, y + 8);

        final int dx = x + MARGE;
        final int dy = y + DESSIN_Y;
        InterregneHud.roundedPlate(g, dx, dy, dx + dedans, dy + dessinH, BRUN, Palette.EDGE, BRUN);
        if (quoi == Explication.MINE)
        {
            mine(g, etape, dx, dy, dedans, dessinH);
        }
        else if (etape == 0)
        {
            maisons(g, dx, dy, dedans, dessinH);
        }
        else
        {
            niveaux(g, dx, dy, dedans);
        }

        int ty = dy + dessinH + 8;
        for (final FormattedCharSequence ligne : font.split(texte(textes.get(etape)), dedans))
        {
            g.drawString(font, ligne, dx, ty, Palette.INK, false);
            ty += LIGNE;
        }

        final boolean derniere = etape == textes.size() - 1;
        final int by = y + h - 6 - BOUTON_H;
        final String label = derniere ? Bulle.COMPRIS : SUIVANT;
        bouton = bouton(g, label, dx + dedans, by);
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

    private static Component texte(final String texte)
    {
        return Component.literal(Dessin.insecables(texte));
    }

    private static Component gras(final String texte)
    {
        return Component.literal(texte).withStyle(ChatFormatting.BOLD);
    }

    /** The cross, 7 by 7, and where it answers. */
    private static Box croix(final GuiGraphics g, final int x, final int y)
    {
        for (int i = 0; i < 7; i++)
        {
            g.fill(x + i, y + i, x + 1 + i, y + 1 + i, Palette.MUTED);
            g.fill(x + 6 - i, y + i, x + 7 - i, y + 1 + i, Palette.MUTED);
        }
        return new Box(x, y, 7, 7).grow(3);
    }

    /** The green button, its right side at {@code droite}. */
    private Box bouton(final GuiGraphics g, final String label, final int droite, final int y)
    {
        final Box b = new Box(droite - font.width(label) - 12, y, font.width(label) + 12, BOUTON_H);
        InterregneHud.roundedPlate(g, b.x(), y, b.right(), b.bottom(), Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
        g.drawString(font, label, b.x() + 6, y + 3, Palette.GREEN_TEXT, false);
        return b;
    }

    // --- The pages: the depot and the war ---

    /** Laid out from its own corner; made smaller as a whole when the window is too small for it, never cut. */
    private void page(final GuiGraphics g, final long now)
    {
        final List<FormattedCharSequence> annonce = new ArrayList<>();
        for (final String ligne : quoi.annonce(ClientTutorial.region(), ClientTutorial.nomRivale()))
        {
            // Two lines, more only for a town's name too long for one
            annonce.addAll(font.split(gras(ligne.replace(" !", "\u00A0!")), PAGE_DEDANS));
        }
        final boolean depot = quoi == Explication.DEPOT;
        final int plus = (annonce.size() - 2) * ANNONCE_LIGNE;
        final int h = (depot ? DEPOT_H : GUERRE_H) + plus;
        final float k = Math.min(1, Math.min((width - 6) / (float) PAGE_W, (height - 6) / (float) h));
        final int ox = Math.round((width - PAGE_W * k) / 2);
        final int oy = Math.round((height - h * k) / 2);
        g.pose().pushPose();
        g.pose().translate(ox, oy, 0);
        g.pose().scale(k, k, 1);

        Dessin.parchemin(g, 0, 0, PAGE_W, h, false);
        g.fill(2, 1, PAGE_W - 2, 2, Dessin.alpha(Dessin.GOLD_DARK, 0.55f));
        g.drawString(font, quoi.titre(), PAGE_MARGE, 9, Palette.MUTED, false);
        croix = ecran(croix(g, PAGE_W - PAGE_MARGE - 8, 9), ox, oy, k);
        int ty = depot ? 79 : 26;
        for (final FormattedCharSequence ligne : annonce)
        {
            g.drawString(font, ligne, (PAGE_W - font.width(ligne)) / 2, ty, Palette.INK, false);
            ty += ANNONCE_LIGNE;
        }
        if (depot)
        {
            depot(g, now - depuis, plus);
        }
        else
        {
            guerre(g, plus);
        }
        bouton = ecran(bouton(g, Bulle.COMPRIS, PAGE_W - PAGE_MARGE, (depot ? 197 : 177) + plus), ox, oy, k);
        lien = null;
        g.pose().popPose();
        vu(Bulle.COMPRIS, bouton);
    }

    /** A box of the page, where it is on the screen. */
    private static Box ecran(final Box b, final int ox, final int oy, final float k)
    {
        final int x = ox + (int) Math.floor(b.x() * k);
        final int y = oy + (int) Math.floor(b.y() * k);
        return new Box(x, y, ox + (int) Math.ceil(b.right() * k) - x, oy + (int) Math.ceil(b.bottom() * k) - y);
    }

    private void depot(final GuiGraphics g, final long t, final int plus)
    {
        final int x = PAGE_MARGE;
        InterregneHud.roundedPlate(g, x - 1, 24, x + PAGE_DEDANS + 1, 70, BRUN, Palette.EDGE, BRUN);
        g.blit(IMAGE_DEPOT, x + 2, 27, 48, 40, 0, 0, 144, 120, 144, 120);
        // The small arrow to the crates
        g.fill(x + 55, 46, x + 59, 48, OR);
        for (int i = 0; i < 4; i++)
        {
            g.fill(x + 59 + i, 43 + i, x + 60 + i, 51 - i, OR);
        }
        caisses(g, t, x + 65, 47);

        int y = 109 + plus;
        g.drawString(font, "Il t'en faut d'autres pour améliorer", x, y, Palette.INK, false);
        g.drawString(font, "tes bâtiments au niveau 2 :", x, y + 12, Palette.INK, false);

        final int tx = x + 39;
        y = 138 + plus;
        tete(g, STEVE, x + 2, y + 1);
        tete(g, ALEX, x + 18, y + 1);
        ligne(g, "Échange-les ", "avec des joueurs.", tx, y + 4);

        y = 163 + plus;
        g.blit(Ui.COIN, x + 9, y + 2, 16, 16, 0, 0, 16, 16, 16, 16);
        ligne(g, "Achète-les ", "au prix fort à l'Empire,", tx, y);
        g.drawString(font, "par une route commerciale.", tx, y + 12, Palette.INK, false);

        y = 194 + plus;
        g.fill(x, y - 6, x + PAGE_DEDANS, y - 5, Dessin.mix(Palette.PAPER, Palette.MUTED, 0.5f));
        g.renderItem(new ItemStack(Items.IRON_SWORD), x + 9, y + 2);
        g.drawString(font, "En guerre, l'ennemi", tx, y + 1, Palette.INK, false);
        g.drawString(font, "peut piller ta réserve.", tx, y + 12, Palette.INK, false);
    }

    /** The verb in bold, what goes with it plain. */
    private void ligne(final GuiGraphics g, final String verbe, final String suite, final int x, final int y)
    {
        g.drawString(font, Component.empty().append(gras(verbe)).append(Component.literal(suite)), x, y, Palette.INK, false);
    }

    /** A player's face, 13 pixels and a third: each of its texels keeps the same size at the interface scale of the mock-up. */
    private static void tete(final GuiGraphics g, final ResourceLocation peau, final int x, final int y)
    {
        g.pose().pushPose();
        g.pose().translate(x, y + 1 / 3f, 0);
        g.pose().scale(5 / 3f, 5 / 3f, 1);
        PlayerFaceRenderer.draw(g, peau, 0, 0, 8);
        g.pose().popPose();
    }

    /** The five crates: the light turns, slows down and stops on the town's. */
    private static void caisses(final GuiGraphics g, final long t, final int x, final int cy)
    {
        final Crate[] toutes = Crate.values();
        final Crate region = ClientTutorial.region();
        final int allumee = Explication.allumee(t, region == null ? 0 : region.ordinal(), toutes.length);
        for (int i = 0; i < toutes.length; i++)
        {
            final int cx = x + 17 + i * 106 / 3;
            if (i == allumee)
            {
                g.fill(cx - 16, cy - 19, cx + 16, cy + 19, OR);
                g.fill(cx - 15, cy - 18, cx + 15, cy + 18, BRUN_CLAIR);
            }
            g.pose().pushPose();
            g.pose().translate(cx - 14, cy - 14, 0);
            g.pose().scale(28 / 16f, 28 / 16f, 1);
            g.renderItem(toutes[i].stack(1), 0, 0);
            g.pose().popPose();
            if (i != allumee)
            {
                // An item drawn as a block takes no transparency: the box's own colour over it
                g.pose().pushPose();
                g.pose().translate(0, 0, 300);
                g.fill(cx - 15, cy - 15, cx + 15, cy + 15, Dessin.alpha(BRUN, 0.78f));
                g.pose().popPose();
            }
        }
    }

    private void guerre(final GuiGraphics g, final int plus)
    {
        carte(g, IMAGE_ALLIES, "Alliés", BLEU_ENCRE, "toujours", "en bleu", PAGE_MARGE, 57 + plus);
        carte(g, IMAGE_ENNEMIS, "Ennemis", ROUGE_ENCRE, "toujours", "en rouge", PAGE_MARGE + 84, 57 + plus);
        carte(g, IMAGE_ETENDARD, "Étendard", Palette.INK, "Si tu meurs,", "tu reviens ici.", PAGE_MARGE + 168, 57 + plus);
    }

    private void carte(final GuiGraphics g, final ResourceLocation image, final String nom, final int couleur, final String un, final String deux, final int x, final int y)
    {
        g.blit(image, x, y, 77, 72, 0, 0, 231, 216, 231, 216);
        final Component titre = gras(nom);
        final int cx = x + 39;
        g.drawString(font, titre, cx - font.width(titre) / 2, y + 78, couleur, false);
        g.drawString(font, un, cx - font.width(un) / 2, y + 90, Palette.INK, false);
        g.drawString(font, deux, cx - font.width(deux) / 2, y + 100, Palette.INK, false);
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
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1));
        if (!position(quoi).suivant())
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
