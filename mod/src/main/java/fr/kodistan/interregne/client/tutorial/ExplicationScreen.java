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
import net.minecraft.network.chat.MutableComponent;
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
 * sentence or two per bubble, or one page of its own for the depot, the spoils, the war, the relay, the caravans and the kitchen (mock-ups
 * of 2026-12-28). As for the counters'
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
    private static final int BUTIN_W = 348;
    private static final int BUTIN_H = 194;
    /** Its three cards, wider than the mock-up's for their lines to keep the interface's size. */
    private static final int CARTE_W = 103;
    private static final int CARTE_H = 82;
    private static final int CARTE_PAS = 109;
    private static final int CARTE_Y = 43;
    private static final int RELAIS_H = 205;
    private static final int CARAVANES_H = 227;
    private static final int CUISINE_H = 217;
    /** The relay's rule and last lines, gone once the road is open. */
    private static final int RELAIS_ROUTE = 33;
    /** Between two lines of the bold announce. */
    private static final int ANNONCE_LIGNE = 11;
    private static final int BLEU_ENCRE = 0xFF1C54AA;
    private static final int ROUGE_ENCRE = 0xFFAA1E1A;
    private static final ResourceLocation IMAGE_DEPOT = image("depot");
    private static final ResourceLocation IMAGE_ALLIES = image("guerre_allies");
    private static final ResourceLocation IMAGE_ENNEMIS = image("guerre_ennemis");
    private static final ResourceLocation IMAGE_ETENDARD = image("guerre_etendard");
    private static final ResourceLocation IMAGE_RELAIS = image("relais");
    private static final ResourceLocation IMAGE_CITE = image("cite");
    private static final ResourceLocation IMAGE_CARAVANES = image("caravanes");
    private static final ResourceLocation CHARRETTE = ResourceLocation.fromNamespaceAndPath("icys-better-horses", "textures/item/horse_cart_gear.png");
    private static final ResourceLocation FOUR = ResourceLocation.withDefaultNamespace("textures/block/smoker_front_on.png");
    private static final ResourceLocation COEUR = ResourceLocation.withDefaultNamespace("textures/particle/heart.png");
    private static final ResourceLocation PIZZA = plat("cheese_pizza");
    private static final List<ResourceLocation> INGREDIENTS = java.util.stream.Stream.of("carrot", "beef", "potato", "egg", "wheat", "chicken")
      .map(nom -> ResourceLocation.withDefaultNamespace("textures/item/" + nom + ".png")).toList();
    private static final List<ResourceLocation> PLATS = java.util.stream.Stream.of("steak_dinner", "cheese_pizza", "apple_pie", "kebab", "sushi_roll", "lamb_stew")
      .map(ExplicationScreen::plat).toList();
    private static final ResourceLocation STEVE = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final ResourceLocation ALEX = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/alex.png");

    private static final int BRUN = 0xFF5B3820;
    private static final int BRUN_CLAIR = 0xFF8A5A24;
    private static final int BRUN_SOMBRE = 0xFF3A2412;
    /** The dashes of the road, the kitchen's belt. */
    private static final int TIRET = 0xFF966C3E;
    private static final int FUMEE = 0xFFD8CFC0;
    private static final int OR = 0xFFF2B430;
    private static final int OR_CLAIR = 0xFFFFDD80;
    private static final int RAYON = 0x21FFCD5A;

    private static final Map<Explication, Visite> POSITIONS = new EnumMap<>(Explication.class);

    private final Explication quoi;
    /** What to go back to: the hub's « Tutoriel » page, or the game. */
    @Nullable
    private final Screen parent;
    /** Opened by itself over the relay's window: a danger gives that window back, not the game. */
    private final boolean surLeRelais;
    /** Read once: the page does not change size under his eyes. */
    private final boolean routeOuverte = ClientTutorial.etat().actions().contains(fr.kodistan.interregne.tutorial.Parcours.ROUTE);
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
        this(quoi, parent, false);
    }

    private ExplicationScreen(final Explication quoi, @Nullable final Screen parent, final boolean surLeRelais)
    {
        super(Component.literal(quoi.titre()));
        this.quoi = quoi;
        this.parent = parent;
        this.surLeRelais = surLeRelais;
    }

    private static ResourceLocation plat(final String nom)
    {
        return ResourceLocation.fromNamespaceAndPath("minecolonies", "textures/item/food/" + nom + ".png");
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

    /** UiShot: this page, its drawing going on from this moment of its turn, ms. */
    public static void montrerA(final Explication quoi, final long avance)
    {
        position(quoi).recommencer();
        final ExplicationScreen screen = new ExplicationScreen(quoi, null);
        screen.depuis -= avance;
        Minecraft.getInstance().setScreen(screen);
    }

    /** Over the relay's window, for the one who has just sent the caravan; the window comes back once it is closed. */
    private static void parDessus(final Minecraft mc)
    {
        position(Explication.CARAVANES).recommencer();
        // This click is answered: cut by a danger, the page waits for the quiet like the others
        ClientTutorial.caravaneEnvoyeeA = 0;
        ouvrir(mc, new ExplicationScreen(Explication.CARAVANES, mc.screen, true));
    }

    private static void ouvrir(final Minecraft mc, final ExplicationScreen screen)
    {
        POSITIONS.values().forEach(Visite::deranger);
        mc.setScreen(screen);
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
                mc.setScreen(screen.surLeRelais ? screen.parent : null);
            }
            return;
        }
        if (ClientTutorial.caravaneEnvoyeeA > 0 && Explication.surLeRelais(moment(mc, player, Explication.CARAVANES), ClientTutorial.caravaneEnvoyeeA,
          net.minecraft.Util.getMillis(), mc.screen instanceof fr.kodistan.interregne.client.hut.HutScreen && "relais_commercial".equals(ClientTutorial.hutType(mc.screen))))
        {
            parDessus(mc);
            return;
        }
        for (final Explication each : Explication.values())
        {
            // Each one counts its own quiet
            if (position(each).tick(moment(mc, player, each)))
            {
                ouvrir(mc, new ExplicationScreen(each, null));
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

    // --- The pages ---

    /** Laid out from its own corner; made smaller as a whole when the window is too small for it, never cut. */
    private void page(final GuiGraphics g, final long now)
    {
        final int pw = quoi == Explication.BUTIN ? BUTIN_W : PAGE_W;
        final List<FormattedCharSequence> annonce = new ArrayList<>();
        for (final String ligne : quoi.annonce(ClientTutorial.region(), ClientTutorial.nomRivale()))
        {
            // Two lines, more only for a town's name too long for one
            annonce.addAll(font.split(gras(ligne.replace(" !", "\u00A0!")), PAGE_DEDANS));
        }
        final int plus = (annonce.size() - (quoi == Explication.BUTIN || quoi == Explication.CARAVANES || quoi == Explication.CUISINE ? 1 : 2)) * ANNONCE_LIGNE;
        final int sansRoute = routeOuverte ? RELAIS_ROUTE : 0;
        final int h = plus + switch (quoi)
        {
            case DEPOT -> DEPOT_H;
            case BUTIN -> BUTIN_H;
            case RELAIS -> RELAIS_H - sansRoute;
            case CARAVANES -> CARAVANES_H;
            case CUISINE -> CUISINE_H;
            default -> GUERRE_H;
        };
        final float k = Math.min(1, Math.min((width - 6) / (float) pw, (height - 6) / (float) h));
        final int ox = Math.round((width - pw * k) / 2);
        final int oy = Math.round((height - h * k) / 2);
        g.pose().pushPose();
        g.pose().translate(ox, oy, 0);
        g.pose().scale(k, k, 1);

        Dessin.parchemin(g, 0, 0, pw, h, false);
        g.fill(2, 1, pw - 2, 2, Dessin.alpha(Dessin.GOLD_DARK, 0.55f));
        g.drawString(font, quoi.titre(), PAGE_MARGE, 9, Palette.MUTED, false);
        croix = ecran(croix(g, pw - PAGE_MARGE - 8, 9), ox, oy, k);
        int ty = switch (quoi)
        {
            case DEPOT -> 79;
            case RELAIS, CUISINE -> 80;
            case CARAVANES -> 111;
            default -> 26;
        };
        for (final FormattedCharSequence ligne : quoi == Explication.BUTIN ? List.<FormattedCharSequence>of() : annonce)
        {
            g.drawString(font, ligne, (PAGE_W - font.width(ligne)) / 2, ty, Palette.INK, false);
            ty += ANNONCE_LIGNE;
        }
        switch (quoi)
        {
            case DEPOT -> depot(g, now - depuis, plus);
            case BUTIN -> butin(g, annonce.getFirst(), (now - depuis) / 1000.0, ox, oy, k);
            case RELAIS -> relais(g, now - depuis, plus, ox, oy, k);
            case CARAVANES -> caravanes(g, plus);
            case CUISINE -> cuisine(g, now - depuis, plus, ox, oy, k);
            default -> guerre(g, plus);
        }
        final String label = quoi.bouton();
        final int milieu = (PAGE_W + font.width(label) + 12) / 2;
        final Box b = switch (quoi)
        {
            case DEPOT -> bouton(g, label, PAGE_W - PAGE_MARGE, 197 + plus);
            case BUTIN -> bouton(g, label, BUTIN_W - PAGE_MARGE, 173);
            case RELAIS -> bouton(g, label, PAGE_W - PAGE_MARGE, 180 + plus - sansRoute);
            case CARAVANES -> bouton(g, label, milieu, 200 + plus);
            case CUISINE -> bouton(g, label, milieu, 192 + plus);
            default -> bouton(g, label, PAGE_W - PAGE_MARGE, 177 + plus);
        };
        bouton = ecran(b, ox, oy, k);
        lien = null;
        g.pose().popPose();
        vu(label, bouton);
    }

    /** {@code **bold**} pieces and plain ones on one line. */
    private static Component riche(final String texte)
    {
        final MutableComponent ligne = Component.empty();
        final String[] morceaux = texte.replace(" !", "\u00A0!").split("\\*\\*");
        for (int i = 0; i < morceaux.length; i++)
        {
            ligne.append(i % 2 == 1 ? gras(morceaux[i]) : Component.literal(morceaux[i]));
        }
        return ligne;
    }

    /** One of the page's {@link Explication#blocs}, its lines from this height. */
    private void bloc(final GuiGraphics g, final int lequel, final int x, final int y)
    {
        int ly = y;
        for (final String ligne : quoi.blocs(routeOuverte).get(lequel))
        {
            g.drawString(font, riche(ligne), x, ly, Palette.INK, false);
            ly += 12;
        }
    }

    // --- The drawings animated: in the mock-ups' own pixels, three to one of the interface, from the band's corner ---

    private static final int BANDE_W = 736;
    private static final int BANDE_H = 136;
    /** The band's corner in the page, in those pixels. */
    private static final int BANDE_X = 38;
    private static final int BANDE_Y = 74;

    /** The brown band and its edge, then what moves in it, cut to its inside. */
    private static void bande(final GuiGraphics g, final int ox, final int oy, final float k, final Runnable dessin)
    {
        g.pose().pushPose();
        g.pose().scale(1 / 3f, 1 / 3f, 1);
        g.pose().translate(BANDE_X, BANDE_Y, 0);
        g.fill(0, 0, BANDE_W, BANDE_H, Palette.INK);
        g.fill(3, 3, BANDE_W - 3, BANDE_H - 3, BRUN);
        final float p = k / 3;
        g.enableScissor(ox + (int) Math.ceil((BANDE_X + 3) * p), oy + (int) Math.ceil((BANDE_Y + 3) * p),
          ox + (int) Math.floor((BANDE_X + BANDE_W - 3) * p), oy + (int) Math.floor((BANDE_Y + BANDE_H - 3) * p));
        dessin.run();
        g.disableScissor();
        g.pose().popPose();
    }

    /** A square drawing by its middle, as seen through as told. */
    private static void sprite(final GuiGraphics g, final ResourceLocation image, final int pixels, final int hauteur, final double cx, final double cy, final int taille,
      final double alpha, final boolean miroir)
    {
        if (alpha <= 0)
        {
            return;
        }
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, (float) Math.min(1, alpha));
        g.blit(image, (int) Math.round(cx - taille / 2.0), (int) Math.round(cy - taille / 2.0), taille, taille, miroir ? pixels : 0, 0, miroir ? -pixels : pixels, pixels,
          pixels, hauteur);
        g.setColor(1, 1, 1, 1);
    }

    private void relais(final GuiGraphics g, final long t, final int plus, final int ox, final int oy, final float k)
    {
        bande(g, ox, oy, k, () -> {
            g.blit(IMAGE_RELAIS, 6, 6, 134, 124, 0, 0, 134, 124, 134, 124);
            g.blit(IMAGE_CITE, 596, 6, 134, 124, 0, 0, 134, 124, 134, 124);
            for (int x = 158; x < 570; x += 24)
            {
                g.fill(x, 84, x + 14, 89, TIRET);
            }
            // The cart goes from the relay to the city in five seconds, and starts again after a short rest
            final double s = t / 1000.0;
            final double c = s / 5 % 1.12;
            if (c < 1)
            {
                sprite(g, CHARRETTE, 16, 16, 158 + 372 * c + 24, 64 + Math.sin(s * 12) * 1.5, 48, Math.min(c * 8, (1 - c) * 8), true);
            }
        });
        final int x = PAGE_MARGE;
        final int tx = x + 39;
        tete(g, STEVE, x + 2, 115 + plus);
        tete(g, ALEX, x + 18, 115 + plus);
        bloc(g, 0, tx, 112 + plus);
        g.blit(Ui.COIN, x + 9, 144 + plus, 16, 16, 0, 0, 16, 16, 16, 16);
        bloc(g, 1, tx, 142 + plus);
        if (!routeOuverte)
        {
            g.fill(x, 168 + plus, x + PAGE_DEDANS, 169 + plus, Dessin.mix(Palette.PAPER, Palette.MUTED, 0.5f));
            g.renderItem(new ItemStack(Items.IRON_SHOVEL), x + 9, 177 + plus);
            bloc(g, 2, tx, 176 + plus);
        }
    }

    private void caravanes(final GuiGraphics g, final int plus)
    {
        g.pose().pushPose();
        g.pose().scale(1 / 3f, 1 / 3f, 1);
        g.pose().translate(BANDE_X, BANDE_Y, 0);
        g.fill(0, 0, BANDE_W, 230, Palette.INK);
        g.blit(IMAGE_CARAVANES, 3, 3, 730, 224, 0, 0, 730, 224, 730, 224);
        g.pose().popPose();
        final int x = PAGE_MARGE + 7;
        final int tx = PAGE_MARGE + 32;
        g.renderItem(new ItemStack(Items.IRON_SWORD), x, 131 + plus);
        bloc(g, 0, tx, 129 + plus);
        g.renderItem(new ItemStack(Items.SADDLE), x, 156 + plus);
        bloc(g, 1, tx, 160 + plus);
        g.blit(Ui.COIN, x, 175 + plus, 16, 16, 0, 0, 16, 16, 16, 16);
        bloc(g, 2, tx, 179 + plus);
    }

    private void cuisine(final GuiGraphics g, final long t, final int plus, final int ox, final int oy, final float k)
    {
        bande(g, ox, oy, k, () -> chaine(g, t / 1000.0));
        final int x = PAGE_MARGE;
        final int tx = x + 39;
        g.blit(PIZZA, x + 9, 102 + plus, 16, 16, 0, 0, 16, 16, 16, 16);
        bloc(g, 0, tx, 100 + plus);
        g.renderItem(new ItemStack(Items.WRITABLE_BOOK), x + 9, 132 + plus);
        bloc(g, 1, tx, 130 + plus);
        PlayerFaceRenderer.draw(g, ALEX, x + 9, 162 + plus, 16);
        bloc(g, 2, tx, 160 + plus);
    }

    /** The belt: an ingredient in every second and a half, a dish out, two inhabitants who jump for it. */
    private static void chaine(final GuiGraphics g, final double s)
    {
        final int milieu = BANDE_W / 2;
        final int my = BANDE_H / 2;
        for (int x = 20; x < BANDE_W - 150; x += 24)
        {
            g.fill(x, my + 32, x + 14, my + 37, TIRET);
        }
        final double pas = 1.5;
        final int n = (int) Math.floor(s / pas);
        final double r = s % pas / pas;
        for (int i = 0; i < 3; i++)
        {
            final double a = (i + r) / 3;
            final int lequel = Math.floorMod(n - i, 6);
            final double y = my + Math.sin((s + i) * 6) * 2;
            sprite(g, INGREDIENTS.get(lequel), 16, 16, 40 + (milieu - 40) * a, y, 42, Math.min(a * 6, (1 - a) * 5), false);
            sprite(g, PLATS.get(lequel), 16, 16, milieu + (BANDE_W - 120 - milieu) * a, y, 48, Math.min(a * 5, (1 - a) * 6), false);
        }
        sprite(g, FOUR, 16, 48, milieu, my - 2, (int) Math.round(84 * (1 + Math.max(0, 0.12 - r * 0.4))), 1, false);
        for (int i = 0; i < 3; i++)
        {
            final double a = (s * 0.7 + i / 3.0) % 1;
            final int x = (int) Math.round(milieu - 6 + Math.sin(i * 3 + a * 4) * 12);
            final int y = (int) Math.round(my - 46 - a * 26);
            g.fill(x, y, x + 10, y + 10, Dessin.alpha(FUMEE, (float) ((1 - a) * 0.5)));
        }
        final double saut = Math.abs(Math.sin(s * 4.2)) * 5;
        PlayerFaceRenderer.draw(g, STEVE, BANDE_W - 86 - 24, (int) Math.round(my + 6 - saut) - 24, 48);
        PlayerFaceRenderer.draw(g, ALEX, BANDE_W - 36 - 24, (int) Math.round(my + 1 + saut) - 24, 48);
        for (int i = 0; i < 2; i++)
        {
            final double a = (s / pas + i * 0.5) % 1;
            sprite(g, COEUR, 8, 8, BANDE_W - 86 + i * 50, my - 26 - a * 26, 20, (1 - a) * 1.5, false);
        }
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

    // --- The spoils ---

    private void butin(final GuiGraphics g, final FormattedCharSequence annonce, final double t, final int ox, final int oy, final float k)
    {
        g.pose().pushPose();
        g.pose().translate(BUTIN_W / 2f, 23, 0);
        g.pose().scale(1.5f, 1.5f, 1);
        g.drawString(font, annonce, -font.width(annonce) / 2, 0, Palette.INK, false);
        g.pose().popPose();

        final String[] noms = {"Couronnes", "Caisses", "Influence"};
        final var rivale = fr.kodistan.interregne.network.RivaleSyncPayload.lastReceived;
        final List<List<String>> gains = Explication.gains(rivale.depot(), rivale.couronnes(), rivale.caisses());
        for (int i = 0; i < noms.length; i++)
        {
            // One after the other, a little too large before they settle
            final double v = Math.min(1, (t - 0.2 - i * 0.18) / 0.35);
            if (v <= 0)
            {
                continue;
            }
            final float a = (float) rebond(v);
            final float cx = PAGE_MARGE + 1 + i * CARTE_PAS + CARTE_W / 2f;
            final float cy = CARTE_Y + CARTE_H / 2f;
            g.pose().pushPose();
            g.pose().translate(cx, cy, 0);
            g.pose().scale(a, a, 1);
            g.pose().translate(-CARTE_W / 2f, -CARTE_H / 2f, 0);
            g.fill(0, 0, CARTE_W, CARTE_H, Palette.EDGE);
            g.fill(1, 1, CARTE_W - 1, CARTE_H - 1, BRUN);
            final float demiW = (CARTE_W / 2f - 1) * a;
            final float demiH = (CARTE_H / 2f - 1) * a;
            g.enableScissor(ox + (int) Math.ceil((cx - demiW) * k), oy + (int) Math.ceil((cy - demiH) * k), ox + (int) Math.floor((cx + demiW) * k),
              oy + (int) Math.floor((cy + demiH) * k));
            // From here in the mock-up's pixels, from the card's middle
            g.pose().translate(CARTE_W / 2f, CARTE_H / 2f, 0);
            g.pose().scale(1 / 3f, 1 / 3f, 1);
            rayons(g, t * 0.3);
            switch (i)
            {
                case 0 -> fontaine(g, t);
                case 1 -> pile(g, (t + 0.7) % 3);
                default -> ronde(g, t);
            }
            g.disableScissor();
            g.pose().popPose();

            g.pose().pushPose();
            g.pose().translate(cx, 0, 0);
            final Component nom = gras(noms[i]);
            g.drawString(font, nom, -font.width(nom) / 2, CARTE_Y + CARTE_H + 6, Palette.INK, false);
            for (int l = 0; l < gains.get(i).size(); l++)
            {
                final String ligne = gains.get(i).get(l);
                g.drawString(font, ligne, -font.width(ligne) / 2, CARTE_Y + CARTE_H + 20 + l * 11, Palette.INK, false);
            }
            g.pose().popPose();
        }
    }

    /** From 0 to 1, a little past it on the way. */
    private static double rebond(final double v)
    {
        return 1 + 2.2 * Math.pow(v - 1, 3) + 1.2 * Math.pow(v - 1, 2);
    }

    /** Ten beams of light turning behind a card's drawing. */
    private static void rayons(final GuiGraphics g, final double angle)
    {
        g.flush();
        final org.joml.Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        final com.mojang.blaze3d.vertex.BufferBuilder buffer = com.mojang.blaze3d.vertex.Tesselator.getInstance()
          .begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLES, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < 10; i++)
        {
            final double a = i / 10.0 * 2 * Math.PI + angle;
            buffer.addVertex(m, 0, 0, 0).setColor(RAYON);
            buffer.addVertex(m, (float) Math.cos(a) * 220, (float) Math.sin(a) * 220, 0).setColor(RAYON);
            buffer.addVertex(m, (float) Math.cos(a + 0.3) * 220, (float) Math.sin(a + 0.3) * 220, 0).setColor(RAYON);
        }
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.enableCull();
    }

    private static double tirage(final int n)
    {
        final double v = Math.sin(n * 127.1 + 311.7) * 43758.5;
        return v - Math.floor(v);
    }

    /** A large Couronne, small ones spouting from behind it. */
    private static void fontaine(final GuiGraphics g, final double t)
    {
        for (int i = 0; i < 22; i++)
        {
            final double q = (t * 0.55 + tirage(i)) % 1;
            final double a = -Math.PI / 2 + (tirage(i + 40) - 0.5) * 2.2;
            final double r = q * 150;
            sprite(g, Ui.COIN, 16, 16, Math.cos(a) * r, 42 + Math.sin(a) * r * 1.15 + q * q * 110, 24, 3 - q * 3, false);
        }
        sprite(g, Ui.COIN, 16, 16, 0, 8 + Math.sin(t * 3) * 5, 104, 1, false);
    }

    /** Three crates fall one on the others, and start again. */
    private static void pile(final GuiGraphics g, final double t)
    {
        final Crate[] sortes = Crate.values();
        final int[] lesquelles = {0, 3, 1};
        final int[][] places = {{-44, 46}, {44, 46}, {0, -26}};
        // An item drawn as a block takes no transparency: they shrink instead of fading
        final float taille = (float) Math.min(1, (3 - t) * 6) * 88 / 16;
        for (int i = 0; i < lesquelles.length && t > i * 0.22; i++)
        {
            final double chute = (1 - rebond(Math.min(1, (t - i * 0.22) / 0.4))) * 170;
            g.pose().pushPose();
            g.pose().translate(places[i][0], places[i][1] - chute, i * 20);
            g.pose().scale(taille, taille, 1);
            g.renderItem(sortes[lesquelles[i]].stack(1), -8, -8);
            g.pose().popPose();
        }
    }

    /** The star of Influence beating, twelve small ones around it. */
    private static void ronde(final GuiGraphics g, final double t)
    {
        for (int i = 0; i < 12; i++)
        {
            final double a = i / 12.0 * 2 * Math.PI + t * 0.8;
            final double r = 74 + Math.sin(t * 3 + i) * 9;
            sprite(g, Ui.INFLUENCE, 16, 16, Math.cos(a) * r, Math.sin(a) * r, 18, 0.75, false);
        }
        sprite(g, Ui.INFLUENCE, 16, 16, 0, 0, (int) Math.round(96 + Math.sin(t * 3.4) * 9), 1, false);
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
            if (quoi == Explication.CUISINE)
            {
                choisirPlat();
            }
        }
    }

    /** The recipes of the newest kitchen; nothing more than closing when the client does not know it yet. */
    private static void choisirPlat()
    {
        final com.minecolonies.api.colony.buildings.views.IBuildingView cuisine = ClientTutorial.cuisine();
        if (cuisine != null)
        {
            fr.kodistan.interregne.client.hut.ArtisanRecipesScreen.open(cuisine, "crafting", null);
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
