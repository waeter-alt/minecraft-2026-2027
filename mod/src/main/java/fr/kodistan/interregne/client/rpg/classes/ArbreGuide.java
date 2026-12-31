package fr.kodistan.interregne.client.rpg.classes;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.Conseils;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.ArbreRemiseAZeroPayload;
import fr.kodistan.interregne.network.ClasseGuideVuPayload;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import fr.kodistan.interregne.rpg.classes.RemiseAZero;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import net.puffish.skillsmod.api.Skill;
import net.puffish.skillsmod.client.SkillsClientMod;
import net.puffish.skillsmod.client.config.ClientCategoryConfig;
import net.puffish.skillsmod.client.config.skill.ClientSkillConfig;
import net.puffish.skillsmod.client.config.skill.ClientSkillDefinitionConfig;
import net.puffish.skillsmod.client.data.ClientCategoryData;
import net.puffish.skillsmod.client.data.ClientSkillScreenData;
import net.puffish.skillsmod.client.gui.SkillsScreen;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Drawn over Puffish Skills' tree (docs: maquette des classes, states « arbre » and « tard »), and the « K » reminder
 * once back in game (state « jeu »).
 * <ul>
 * <li>Outfit received, no point in a root yet: gold frame on the root of the player's path, and a bubble « Clique sur ce
 * livre… ». The bubble never covers that root, and lets its click through.</li>
 * <li>The root just taken on this screen: « Il te reste N points… » and « Compris »: the bubble goes, the tree stays (the
 * player has some seven points to place; Duncan, tuto-interface retour 3). It covers no skill. Once; nothing when no
 * point is left. The « K » reminder leaves when the tree is really closed.</li>
 * <li>No outfit: a pulsing green « Équipement offert » button at the top right, back to the gallery; after « Plus
 * tard », its bubble « Ton équipement de classe t'attend… » until « Compris ».</li>
 * <li>Outfit received: a quiet « Les classes » button at the same place, back to the gallery (not in the mock-up).</li>
 * </ul>
 * <p>
 * On both trees, left of that button: « Rembourser les points investis » (grey while nothing is spent), then a confirmation that
 * takes every click until answered. The server does the reset ({@code RemiseAZero}).
 * <p>
 * The root's place follows the tree's drag and zoom: Puffish puts a skill at {@code width/2 + cat.x + skill.x * scale}
 * (its {@code getTransformedMousePos}), the category being its private {@code optActiveCategoryData}. Frame and bubbles
 * only on the class category. Never two bubbles: while the tutorial's own bubble shows on this screen, ours waits.
 */
public final class ArbreGuide
{
    public static final String OFFERT = "Équipement offert";
    public static final String CLASSES = "Les classes";
    public static final String CLIQUE = "Clique sur ce livre pour y placer ton premier point. Tu pourras aussi en placer dans les autres voies.";
    public static final String RECUPERER = "Rembourser les points investis";
    public static final String TARD_TITRE = "Arbre de compétences";
    public static final String TARD = "Ton équipement de classe t'attend. Prends-le quand tu veux, avec ce bouton.";
    public static final String RAPPEL = "pour ouvrir ton arbre";

    /** The bubble once the path is open: what is left to place, read from Puffish ({@code getPointsLeft}). */
    public static String ouverte(final int reste)
    {
        return (reste == 1 ? "Il te reste 1 point. Place-le où tu veux" : "Il te reste " + reste + " points. Place-les où tu veux")
               + ", même dans une autre voie. « " + RECUPERER + " » les rend tous.";
    }

    private static final String COMPRIS = "Compris";

    private static final int GOLD = Dessin.GOLD;
    private static final int GOLD_DARK = Dessin.GOLD_DARK;
    private static final long RAPPEL_MS = 8000;
    /** Under the button, as the mock-up's {@code by + 26}. */
    private static final int BOUTON_H = 22;

    /** What UiShot freezes: the class state and the tree's look, whatever the server says. */
    public enum Fige
    {
        ARBRE, OUVERTE, TARD
    }

    private record Box(int x, int y, int w, int h)
    {
        boolean contains(final double mx, final double my)
        {
            return mx >= x && my >= y && mx < x + w && my < y + h;
        }

        boolean touche(final Box o)
        {
            return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h;
        }
    }

    private record Zone(Box box, Runnable action)
    {
    }

    @Nullable
    private static Field categorieField;
    @Nullable
    private static Field[] padding;
    @Nullable
    private static Field petitField;
    private static boolean echec;

    /** The « Clique » bubble was shown: the root taken next is the moment for « Ta voie est ouverte ». */
    private static boolean attenteOuverture;
    /** The bubble of the open path was closed: never again. */
    private static boolean ouverteVue;
    /** The path was opened on the screen open now: closing it any way counts as seen, and starts the « K » reminder. */
    private static boolean ouverteMontree;
    /** « Compris » on the « Plus tard » bubble: never again (this session; the server keeps it across logins, {@link #dejaCompris}). */
    private static boolean tardCompris;

    /** What the last frame drew on that screen, for the clicks. */
    private static final List<Zone> zones = new ArrayList<>();
    @Nullable
    private static Box bulle;
    @Nullable
    private static Box racine;
    @Nullable
    private static Screen dessine;
    private static boolean avale;

    private static long rappelDebut;
    private static boolean rappelFige;

    @Nullable
    private static Fige fige;
    @Nullable
    private static ClasseRpg figeClasse;
    private static int figePoints;
    private static float figeEchelle;

    /** The confirmation is up. */
    private static boolean confirmation;
    @Nullable
    private static Field donneesField;

    private ArbreGuide()
    {
    }

    public static void register(final IEventBus modBus)
    {
        modBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAbove(VanillaGuiLayers.HOTBAR,
          ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "rappel_arbre"), ArbreGuide::rappel));
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, ArbreGuide::rendu);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, false, ScreenEvent.MouseButtonPressed.Pre.class, ArbreGuide::appui);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, false, ScreenEvent.MouseButtonReleased.Pre.class, ArbreGuide::relache);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Closing.class, event -> {
            if (event.getScreen() instanceof SkillsScreen && ouverteMontree)
            {
                if (!dejaVue())
                {
                    marquerOuverteVue();
                }
                attenteOuverture = false;
                if (fige == null)
                {
                    // Back in game for good: only now, « Compris » left the tree open
                    rappelK();
                }
            }
            ouverteMontree = false;
            confirmation = false;
        });
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> {
            attenteOuverture = false;
            rappelDebut = 0;
            rappelFige = false;
            fige = null;
            // Another world asks its server again: a new player there must see both bubbles
            ouverteVue = false;
            tardCompris = false;
            // The tree still open when the server cuts closes after this: it must not mark the bubble seen for the next world
            ouverteMontree = false;
        });
    }

    // --- The K reminder ---

    /**
     * Back in game after the outfit (« Jouer » of the gallery, or the tree closed after the first point): « [K] pour ouvrir
     * ton arbre » over the hotbar, gone after a few seconds or at the first K.
     */
    public static void rappelK()
    {
        rappelDebut = Util.getMillis();
        rappelFige = false;
    }

    static void effacerRappel()
    {
        rappelDebut = 0;
        rappelFige = false;
    }

    private static void rappel(final GuiGraphics g, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (rappelDebut == 0 || mc.options.hideGui || mc.screen != null)
        {
            return;
        }
        if (!rappelFige && Util.getMillis() - rappelDebut > RAPPEL_MS)
        {
            rappelDebut = 0;
            return;
        }
        if (SkillsClientMod.OPEN_KEY_BINDING.isUnbound())
        {
            return;
        }
        final Font font = mc.font;
        String touche = SkillsClientMod.OPEN_KEY_BINDING.getTranslatedKeyMessage().getString();
        if (touche.length() > 6)
        {
            touche = touche.substring(0, 6);
        }
        final int tw = Dessin.largeurTouche(font, touche);
        final int gw = g.guiWidth();
        final int w = 6 + tw + 5 + font.width(RAPPEL) + 6;
        final int x = (gw - w) / 2;
        // Above the held item's name, which the game writes at height - 59 (naif-3, 204: « Baguette de givre » over it), and
        // above the spell bar
        final int[] barre = fr.kodistan.interregne.client.rpg.barre.BoiteSorts.lire();
        final int dessus = barre == null ? g.guiHeight() - 84 : barre[1] - 21;
        // On a low screen the crosshair is right over the bar: over it then
        final int y = dessus < g.guiHeight() / 2 + 14 ? g.guiHeight() / 2 - 33 : dessus;
        Dessin.parchemin(g, x, y, x + w, y + 19, false);
        Dessin.touche(g, font, x + 6, y + 3, touche, true);
        g.drawString(font, RAPPEL, x + 6 + tw + 5, y + 6, Palette.INK, false);
    }

    // --- Over the tree ---

    private static void rendu(final ScreenEvent.Render.Post event)
    {
        if (!(event.getScreen() instanceof SkillsScreen screen))
        {
            return;
        }
        zones.clear();
        bulle = null;
        racine = null;
        dessine = screen;
        if (echec || fige == null && !ClientClasses.connu())
        {
            return;
        }
        final GuiGraphics g = event.getGuiGraphics();
        final Font font = Minecraft.getInstance().font;
        final long now = Util.getMillis();
        final int mx = event.getMouseX();
        final int my = event.getMouseY();
        final ClasseRpg recue = fige == null ? ClientClasses.recue() : fige == Fige.TARD ? null : figeClasse;
        final boolean tard = fige == null ? ClientClasses.plusTard() : fige == Fige.TARD;
        final ClientCategoryData data = categorie(screen);
        final boolean classes = data != null && ClassesTouche.CLASSES.equals(data.getConfig().id());
        if (figeEchelle > 0 && data != null)
        {
            // Every frame: Puffish only has the category, and sets its own view, after the screen opened
            data.setScale(figeEchelle);
            data.setX(0);
            data.setY(0);
        }
        // Never two bubbles: the tutorial's one, drawn after ours, came first
        final boolean tutoParle = Conseils.dernier(screen) != null;

        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        // The button at the top right, in the tab row
        final String libelle = recue == null ? OFFERT : CLASSES;
        final int bw = recue == null ? font.width(OFFERT) + 30 : font.width(CLASSES) + 12;
        final int bh = recue == null ? BOUTON_H : 16;
        final int bx = screen.width - 8 - bw;
        final int by = recue == null ? 8 : 11;
        final Box bouton = new Box(bx, by, bw, bh);
        final boolean survol = bouton.contains(mx, my);
        if (recue == null)
        {
            final float pulse = 0.5f + 0.5f * Mth.sin(now / 260f);
            halo(g, bx + bw / 2f, by + 11, bw * 0.62f, 0.25f + 0.25f * pulse);
            Ui.plate(g, bx, by, bx + bw, by + bh, survol ? Palette.GREEN_HOVER : Palette.GREEN, Dessin.mix(GOLD_DARK, GOLD, pulse), Palette.GREEN_LIGHT);
            g.renderItem(arme(), bx + 4, by + 3);
            g.drawString(font, OFFERT, bx + 24, by + 7, Palette.GREEN_TEXT, true);
        }
        else
        {
            Ui.button(g, font, bx, by, bw, bh, libelle, Ui.ButtonStyle.SECONDARY, true, survol);
        }
        zones.add(new Zone(bouton, () -> {
            clic(SoundEvents.UI_BUTTON_CLICK.value());
            EcranClasses.ouvrir(EcranClasses.Depart.GALERIE);
        }));

        // « Rembourser les points investis », left of it
        final int points = fige == null ? investis(screen) : figePoints;
        final int rw = font.width(RECUPERER) + 12;
        final Box recuperer = new Box(bx - 4 - rw, 11, rw, 16);
        Ui.button(g, font, recuperer.x, recuperer.y, recuperer.w, recuperer.h, RECUPERER, Ui.ButtonStyle.SECONDARY, points > 0,
          recuperer.contains(mx, my));
        zones.add(new Zone(recuperer, () -> {
            if (points > 0)
            {
                clic(SoundEvents.UI_BUTTON_CLICK.value());
                confirmation = true;
            }
        }));
        confirmation &= points > 0;
        if (confirmation)
        {
            dessinerConfirmation(g, font, screen, points, mx, my);
            g.pose().popPose();
            return;
        }

        if (classes)
        {
            final int left = pad(screen, 1);
            final int top = pad(screen, 0);
            final int right = screen.width - pad(screen, 2);
            final int bottom = screen.height - pad(screen, 3);
            final int cx = (left + right) / 2;
            final int cy = (top + bottom) / 2;
            if (recue == null)
            {
                if (tard && !dejaCompris() && !tutoParle)
                {
                    // Under the points and the XP bar rather than on them (the mock-up hangs it at by + 26, over « Points »)
                    dessinerBulle(g, font, screen.width, TARD_TITRE, TARD, bx + bw / 2, petit(screen) ? 62 : 54, true, COMPRIS, mx, my, List.of(), null,
                      false, ArbreGuide::marquerCompris);
                }
            }
            else
            {
                final ClientCategoryConfig config = data.getConfig();
                ClientSkillConfig prise = null;
                ClasseRpg voie = recue;
                for (final ClasseRpg c : ClasseRpg.values())
                {
                    final ClientSkillConfig s = config.skills().get(c.racine);
                    if (s != null && (data.getSkillState(s) == Skill.State.UNLOCKED || fige == Fige.OUVERTE && c == recue))
                    {
                        // The path taken may not be the outfit's: the bubble names the one taken
                        prise = s;
                        voie = c;
                        break;
                    }
                }
                final ClientSkillConfig cible = prise != null ? prise : config.skills().get(recue.racine);
                final boolean montrer = prise == null || (attenteOuverture || fige == Fige.OUVERTE) && !dejaVue();
                if (cible != null && montrer)
                {
                    final ClientSkillDefinitionConfig def = config.definitions().get(cible.definitionId());
                    final float z = data.getScale() * (def == null ? 1f : def.size());
                    final float px = screen.width / 2f + data.getX() + cible.x() * data.getScale();
                    final float py = screen.height / 2f + data.getY() + cible.y() * data.getScale();
                    final int r = Math.round(13 * z);
                    final Box rb = new Box(Math.round(px) - r, Math.round(py) - r, 2 * r, 2 * r);
                    racine = rb;
                    // Every root: the « Clique » bubble covers none of them, its own first of all
                    final List<Box> racines = new ArrayList<>();
                    racines.add(rb);
                    for (final ClasseRpg c : ClasseRpg.values())
                    {
                        final ClientSkillConfig s = config.skills().get(c.racine);
                        if (s != null && s != cible)
                        {
                            racines.add(new Box(Math.round(screen.width / 2f + data.getX() + s.x() * data.getScale()) - r,
                              Math.round(screen.height / 2f + data.getY() + s.y() * data.getScale()) - r, 2 * r, 2 * r));
                        }
                    }
                    final Box zone = new Box(left, top, right - left, bottom - top);
                    g.enableScissor(left, top, right, bottom);
                    Dessin.cadre(g, rb.x - 2, rb.y - 2, rb.x + rb.w + 2, rb.y + rb.h + 2, now, 1f);
                    g.disableScissor();
                    if (!tutoParle)
                    {
                        if (prise == null)
                        {
                            attenteOuverture = true;
                            dessinerBulle(g, font, screen.width, recue.voie, CLIQUE, cx, cy, false, null, mx, my, racines, zone, false, null);
                        }
                        else
                        {
                            ouverteMontree = true;
                            // UiShot: the capture shows the bubble even on a player without points
                            final int reste = fige == Fige.OUVERTE && data.getPointsLeft() <= 0 ? 6 : data.getPointsLeft();
                            if (reste <= 0)
                            {
                                // Nothing left to place: nothing to say
                                marquerOuverteVue();
                                attenteOuverture = false;
                            }
                            else
                            {
                                // Every skill stays clickable: the bubble looks for a place that covers none
                                final List<Box> noeuds = new ArrayList<>(racines);
                                for (final ClientSkillConfig s : config.skills().values())
                                {
                                    final ClientSkillDefinitionConfig d = config.definitions().get(s.definitionId());
                                    final int rs = Math.round(13 * data.getScale() * (d == null ? 1f : d.size()));
                                    noeuds.add(new Box(Math.round(screen.width / 2f + data.getX() + s.x() * data.getScale()) - rs,
                                      Math.round(screen.height / 2f + data.getY() + s.y() * data.getScale()) - rs, 2 * rs, 2 * rs));
                                }
                                dessinerBulle(g, font, screen.width, voie.voie, ouverte(reste), cx, cy, false, COMPRIS, mx, my, noeuds, zone, true, () -> {
                                    marquerOuverteVue();
                                    attenteOuverture = false;
                                });
                            }
                        }
                    }
                }
            }
        }
        g.pose().popPose();
    }

    /** Over the whole screen: only its two buttons answer. */
    private static void dessinerConfirmation(final GuiGraphics g, final Font font, final SkillsScreen screen, final int points, final int mx, final int my)
    {
        zones.clear();
        final String question = points == 1 ? "Récupérer ton point ?" : "Récupérer tes " + points + " points ?";
        final String oui = "Récupérer";
        final String non = "Annuler";
        final int ow = font.width(oui) + 16;
        final int nw = font.width(non) + 16;
        final int w = Math.max(font.width(question), ow + 6 + nw) + 20;
        final int h = 46;
        final int x = (screen.width - w) / 2;
        final int y = (screen.height - h) / 2;
        g.pose().translate(0, 0, 50);
        g.fill(0, 0, screen.width, screen.height, 0xA0000000);
        Dessin.parchemin(g, x, y, x + w, y + h, false);
        g.drawString(font, question, x + (w - font.width(question)) / 2, y + 9, Palette.INK, false);
        final Box bo = new Box(x + (w - ow - 6 - nw) / 2, y + h - 23, ow, 16);
        final Box bn = new Box(bo.x + ow + 6, bo.y, nw, 16);
        Ui.button(g, font, bo.x, bo.y, bo.w, bo.h, oui, Ui.ButtonStyle.PRIMARY, true, bo.contains(mx, my));
        Ui.button(g, font, bn.x, bn.y, bn.w, bn.h, non, Ui.ButtonStyle.SECONDARY, true, bn.contains(mx, my));
        zones.add(new Zone(bo, () -> {
            clic(SoundEvents.UI_BUTTON_CLICK.value());
            confirmation = false;
            if (fige == null)
            {
                PacketDistributor.sendToServer(new ArbreRemiseAZeroPayload());
            }
        }));
        zones.add(new Zone(bn, () -> {
            clic(SoundEvents.UI_BUTTON_CLICK.value());
            confirmation = false;
        }));
        bulle = new Box(0, 0, screen.width, screen.height);
    }

    /**
     * The mock-up's {@code bulle}: 172 wide at most, title in brown, then the text, then its button at the bottom
     * right. Hanging from py when {@code enHaut}; otherwise centred on (px, py), or the nearest place up or down inside
     * {@code zone} that covers none of {@code eviter} (the roots), narrowing a little before going further; with
     * {@code partout}, also left and right across the zone. If none, only the first of {@code eviter} (the root pointed
     * at) is avoided.
     */
    private static void dessinerBulle(final GuiGraphics g, final Font font, final int gw, final String titre, final String texte, final int px, final int py,
      final boolean enHaut, @Nullable final String bouton, final int mx, final int my, final List<Box> eviter, @Nullable final Box zone,
      final boolean partout, @Nullable final Runnable action)
    {
        final int large = Math.min(172, gw - 20);
        int w = large;
        List<FormattedCharSequence> lignes = lignes(font, texte, w);
        int h = hauteur(lignes, bouton);
        int x = Mth.clamp(px - w / 2, 10, Math.max(10, gw - w - 10));
        int y = enHaut ? py : py - h / 2;
        if (!enHaut && !eviter.isEmpty() && zone != null)
        {
            boolean trouve = false;
            final java.util.Map<Integer, List<FormattedCharSequence>> coupes = new java.util.HashMap<>();
            cherche:
            for (int cote = 0; cote <= (partout ? zone.w / 2 : 0); cote += 16)
            {
                for (final int sens : cote == 0 ? new int[] {1} : new int[] {1, -1})
                {
                    for (int essai = large; essai >= Math.min(large, 124); essai -= 12)
                    {
                        final List<FormattedCharSequence> l = coupes.computeIfAbsent(essai, e -> lignes(font, texte, e));
                        final int he = hauteur(l, bouton);
                        final int xe = Mth.clamp(px - essai / 2 + sens * cote, Math.max(10, partout ? zone.x + 2 : 10),
                          Math.max(10, Math.min(gw - 10, partout ? zone.x + zone.w - 2 : gw - 10) - essai));
                        for (int d = 0; d <= zone.h; d += partout ? 8 : 4)
                        {
                            for (final int signe : new int[] {1, -1})
                            {
                                final int ye = py - he / 2 + signe * d;
                                if (ye >= zone.y + 2 && ye + he <= zone.y + zone.h - 2 && libre(new Box(xe, ye, essai, he), eviter))
                                {
                                    w = essai;
                                    lignes = l;
                                    h = he;
                                    x = xe;
                                    y = ye;
                                    trouve = true;
                                    break cherche;
                                }
                            }
                        }
                    }
                }
            }
            if (!trouve)
            {
                final Box cible = eviter.get(0);
                final Box marge = new Box(cible.x - 6, cible.y - 6, cible.w + 12, cible.h + 12);
                if (new Box(x, y, w, h).touche(marge))
                {
                    y = cible.y + cible.h / 2 < py ? marge.y + marge.h : marge.y - h;
                }
            }
        }
        final Box b = new Box(x, y, w, h);
        bulle = b;
        Dessin.parchemin(g, x, y, x + w, y + h, false);
        g.drawString(font, titre, x + 7, y + 6, Palette.MUTED, false);
        for (int i = 0; i < lignes.size(); i++)
        {
            g.drawString(font, lignes.get(i), x + 7, y + 16 + i * 10, Palette.INK, false);
        }
        if (bouton != null && action != null)
        {
            final int bw = font.width(bouton) + 12;
            final Box bb = new Box(x + w - 7 - bw, y + h - 19, bw, 14);
            Ui.button(g, font, bb.x, bb.y, bb.w, bb.h, bouton, Ui.ButtonStyle.PRIMARY, true, bb.contains(mx, my));
            zones.add(new Zone(bb, () -> {
                clic(SoundEvents.UI_BUTTON_CLICK.value());
                action.run();
            }));
        }
    }

    private static List<FormattedCharSequence> lignes(final Font font, final String texte, final int w)
    {
        return font.split(net.minecraft.network.chat.Component.literal(Dessin.insecables(texte)), w - 14);
    }

    private static int hauteur(final List<FormattedCharSequence> lignes, @Nullable final String bouton)
    {
        return 6 + 10 + lignes.size() * 10 + (bouton != null ? 18 : 2) + 4;
    }

    private static boolean libre(final Box b, final List<Box> eviter)
    {
        for (final Box e : eviter)
        {
            if (b.x < e.x + e.w + 3 && e.x - 3 < b.x + b.w && b.y < e.y + e.h + 3 && e.y - 3 < b.y + b.h)
            {
                return false;
            }
        }
        return true;
    }

    /** The mock-up's {@code halo}: a soft gold disc, rings of growing alpha towards the centre. */
    private static void halo(final GuiGraphics g, final float cx, final float cy, final float r, final float a)
    {
        final int anneaux = 6;
        for (int k = anneaux; k >= 1; k--)
        {
            final float rk = r * k / anneaux;
            final int couleur = Dessin.alpha(GOLD, a / anneaux * 1.6f);
            for (int dy = (int) -rk; dy <= rk; dy += 2)
            {
                final int dx = (int) Math.sqrt(rk * rk - dy * dy);
                g.fill(Math.round(cx) - dx, Math.round(cy) + dy, Math.round(cx) + dx, Math.round(cy) + dy + 2, couleur);
            }
        }
    }

    private static ItemStack arme()
    {
        final var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("paladins", "iron_claymore"));
        return new ItemStack(item == Items.AIR ? Items.IRON_SWORD : item);
    }

    private static void clic(final net.minecraft.sounds.SoundEvent son)
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(son, 1f));
    }

    // --- Clicks ---

    private static void appui(final ScreenEvent.MouseButtonPressed.Pre event)
    {
        if (event.getScreen() != dessine || !(event.getScreen() instanceof SkillsScreen) || event.getButton() != 0)
        {
            return;
        }
        final double mx = event.getMouseX();
        final double my = event.getMouseY();
        for (final Zone zone : List.copyOf(zones))
        {
            if (zone.box.contains(mx, my))
            {
                avale = true;
                event.setCanceled(true);
                zone.action.run();
                return;
            }
        }
        // The bubble's paper takes the click (no drag, no skill behind it), never over the root it points at
        final Box b = bulle;
        final Box r = racine;
        if (b != null && b.contains(mx, my) && (r == null || !r.contains(mx, my)))
        {
            avale = true;
            event.setCanceled(true);
        }
    }

    // Puffish unlocks a skill on release: a press we took must not end on a skill behind our paper
    private static void relache(final ScreenEvent.MouseButtonReleased.Pre event)
    {
        if (avale)
        {
            avale = false;
            if (event.getScreen() instanceof SkillsScreen)
            {
                event.setCanceled(true);
            }
        }
    }

    // --- Puffish's private state ---

    @Nullable
    private static ClientCategoryData categorie(final SkillsScreen screen)
    {
        try
        {
            if (categorieField == null)
            {
                categorieField = ouvrir(SkillsScreen.class.getDeclaredField("optActiveCategoryData"));
                padding = new Field[] {ouvrir(SkillsScreen.class.getDeclaredField("contentPaddingTop")),
                  ouvrir(SkillsScreen.class.getDeclaredField("contentPaddingLeft")),
                  ouvrir(SkillsScreen.class.getDeclaredField("contentPaddingRight")),
                  ouvrir(SkillsScreen.class.getDeclaredField("contentPaddingBottom"))};
            }
            final Object value = categorieField.get(screen);
            return value instanceof Optional<?> o && o.isPresent() && o.get() instanceof ClientCategoryData d ? d : null;
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            echouer(e);
            return null;
        }
    }

    /** Points spent in both trees, as Puffish last told this client. */
    private static int investis(final SkillsScreen screen)
    {
        try
        {
            if (donneesField == null)
            {
                donneesField = ouvrir(SkillsScreen.class.getDeclaredField("data"));
            }
            final ClientSkillScreenData donnees = (ClientSkillScreenData) donneesField.get(screen);
            return RemiseAZero.CATEGORIES.stream()
              .mapToInt(id -> donnees.getCategory(id).map(ClientCategoryData::getSpentPoints).orElse(0))
              .sum();
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            echouer(e);
            return 0;
        }
    }

    /** Puffish's small layout: points and XP bar on two lines at the right. */
    private static boolean petit(final SkillsScreen screen)
    {
        try
        {
            if (petitField == null)
            {
                petitField = ouvrir(SkillsScreen.class.getDeclaredField("small"));
            }
            return petitField.getBoolean(screen);
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            echouer(e);
            return true;
        }
    }

    /** Puffish's content padding: 0 top, 1 left, 2 right, 3 bottom. */
    private static int pad(final SkillsScreen screen, final int i)
    {
        try
        {
            return padding == null ? 0 : padding[i].getInt(screen);
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            echouer(e);
            return 0;
        }
    }

    private static Field ouvrir(final Field field)
    {
        field.setAccessible(true);
        return field;
    }

    private static void echouer(final Throwable e)
    {
        if (!echec)
        {
            echec = true;
            InterregneMod.LOGGER.warn("Classes : arbre de Puffish Skills illisible (version changée ?), guide de l'arbre coupé : {}", e.toString());
        }
    }

    /** « Compris » given on the « Plus tard » bubble: this session, or kept by the server (not while UiShot freezes the state). */
    private static boolean dejaCompris()
    {
        return tardCompris || fige == null && ClientClasses.tardCompris();
    }

    /** The bubble of the open path already seen, same sources as {@link #dejaCompris}. */
    private static boolean dejaVue()
    {
        return ouverteVue || fige == null && ClientClasses.ouverteVue();
    }

    private static void marquerCompris()
    {
        tardCompris = true;
        if (fige == null)
        {
            ClientClasses.guideVu(ClasseGuideVuPayload.TARD_COMPRIS);
        }
    }

    private static void marquerOuverteVue()
    {
        ouverteVue = true;
        if (fige == null)
        {
            ClientClasses.guideVu(ClasseGuideVuPayload.OUVERTE_VUE);
        }
    }

    // --- UiShot ---

    /**
     * Freezes the guide on a state (null to stop), and the K reminder on when {@code rappel}: whatever the server said.
     */
    public static void figer(@Nullable final Fige etat, @Nullable final ClasseRpg classe, final boolean rappel)
    {
        fige = etat;
        figeClasse = classe;
        figePoints = 0;
        figeEchelle = 0;
        confirmation = false;
        ouverteVue = false;
        tardCompris = false;
        if (rappel)
        {
            rappelDebut = Util.getMillis();
            rappelFige = true;
        }
        else
        {
            effacerRappel();
        }
    }

    /** After {@link #figer}: the tree centred at that zoom, and the bubble of the open path out of the way. */
    static void cadrer(final float echelle)
    {
        figeEchelle = echelle;
        ouverteVue = true;
    }

    /** After {@link #figer}: the points the button pretends are spent, and whether its confirmation is up. */
    public static void figerPoints(final int points, final boolean confirme)
    {
        figePoints = points;
        confirmation = confirme;
    }
}
