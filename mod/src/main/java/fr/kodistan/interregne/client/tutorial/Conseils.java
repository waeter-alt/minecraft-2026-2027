package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.dev.LayoutProbe;
import fr.kodistan.interregne.client.tutorial.BubblePlacement.Box;
import fr.kodistan.interregne.client.tutorial.conseils.Contenu;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The tips shown on screens, deduced from the state at each frame (conception tuto-refonte 3): no sequence is kept. After
 * the screen drew (its {@link Anchors} are then up to date), the providers registered for its class are asked in order;
 * the first tip given is drawn by {@link Bulle}.
 * <p>
 * <b>The tutorial never refuses nor swallows a click meant for the game.</b> Only a click on the bubble itself is taken
 * (its ✕, « Compris », its body that sends it elsewhere); every other click reaches the screen untouched. A click away
 * from the target lifts the veil for this screen (the player explores); the frame and the bubble stay. A tip marked
 * {@code unique} or with « Compris » goes at the first click and never comes back for this player.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class Conseils
{
    /**
     * Gives the tip for this screen now, or null.
     */
    @FunctionalInterface
    public interface Fournisseur
    {
        @Nullable
        Conseil conseil(Screen screen, Contexte contexte);
    }

    private record Entree(Class<? extends Screen> type, Fournisseur fournisseur)
    {
    }

    private static final List<Entree> ENTREES = new ArrayList<>();
    private static boolean charge;

    // --- What the last frame showed, on which screen ---
    private static WeakReference<Screen> ecran = new WeakReference<>(null);
    private static int ecranW;
    private static int ecranH;
    @Nullable
    private static Conseil affiche;
    private static Bulle.Rendu rendu = Bulle.Rendu.RIEN;
    private static long apparu;
    private static long afficheDepuis;
    /** The player clicked away from the target on this screen: no more veil here. */
    private static boolean explore;
    /** The ✕ was clicked: the bubble asks « Passer le tutoriel ? ». */
    private static boolean confirmer;
    /** Where the bubble was before a click on its body sent it elsewhere. */
    @Nullable
    private static Box eviter;
    /** Tips closed on this screen (« Compris », first click). */
    private static final Set<String> fermes = new HashSet<>();
    /** Tips this client marked seen, until the server's state has them. */
    private static final Set<String> vusIci = new HashSet<>();
    /** The mouse button whose press the bubble took: its release and drags are taken too. */
    private static int prise = -1;

    private Conseils()
    {
    }

    /**
     * Registers a provider for screens of this class (and its subclasses). Asked in the order of registration.
     */
    public static void enregistrer(final Class<? extends Screen> type, final Fournisseur fournisseur)
    {
        ENTREES.add(new Entree(type, fournisseur));
    }

    /** What a choice bubble's link or main button does ({@link Conseil.Choix}), by action id. */
    private static final Map<String, java.util.function.Consumer<Screen>> ACTIONS = new HashMap<>();

    /**
     * Registers what a choice bubble's link or button does: it runs on the screen of the bubble, on the player's click.
     */
    public static void action(final String id, final java.util.function.Consumer<Screen> quoi)
    {
        ACTIONS.put(id, quoi);
    }

    /** Prefix of a tip's id → a tip it stands for (a guided tip counts as the first opening of its screen). */
    private static final Map<String, String> IMPLIQUE = new HashMap<>();

    /**
     * Once a tip whose id starts with {@code prefixe} has shown, the tip {@code vu} is seen too.
     */
    public static void impliquer(final String prefixe, final String vu)
    {
        IMPLIQUE.put(prefixe, vu);
    }

    private static void charger()
    {
        if (!charge)
        {
            charge = true;
            Contenu.enregistrer();
        }
    }

    // --- Choosing ---

    /**
     * The context of this frame on this screen: the pure state, the anchors shown, whether the player is stuck.
     */
    public static Contexte contexte(final Screen screen)
    {
        final Parcours.Etat etat = ClientTutorial.etat();
        final Set<String> visibles = new HashSet<>();
        Anchors.all().forEach((id, r) -> {
            if (r.hidden() == 0)
            {
                visibles.add(id);
            }
        });
        final Set<String> vus = new HashSet<>(etat.vus());
        vus.addAll(vusIci);
        final Parcours.Objectif suivi = ClientTutorial.suivi();
        final Contexte base = new Contexte(etat, suivi, ClientTutorial.tache(), visibles, Map.of(), false, ClientTutorial.villeFondee(), vus);
        return base.cale(cale(screen));
    }

    private static boolean cale(final Screen screen)
    {
        final long depuis = Secours.depuisEcran();
        if (screen instanceof CatalogueScreen)
        {
            final String choisi = Signals.current(Signals.CATALOGUE_SELECT);
            return Secours.cale(Secours.Ecran.CATALOGUE, depuis, Signals.count(Signals.CATALOGUE_CATEGORY), choisi != null && ClientTutorial.demandes().contains(choisi),
              false);
        }
        if (screen instanceof BuildModeScreen)
        {
            return Secours.cale(Secours.Ecran.CONSTRUCTION, depuis, 0, false, BuildMode.placed());
        }
        return Secours.cale(Secours.Ecran.AUTRE, depuis, 0, false, false);
    }

    /**
     * The tip for this screen now: the first provider registered for its class that gives one, unless the player closed it
     * on this screen.
     */
    @Nullable
    public static Conseil choisir(final Screen screen, final Contexte contexte)
    {
        charger();
        for (final Entree entree : ENTREES)
        {
            if (!entree.type().isInstance(screen))
            {
                continue;
            }
            final Conseil conseil;
            try
            {
                conseil = entree.fournisseur().conseil(screen, contexte);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.warn("Tutoriel : un conseil a échoué sur {}", screen.getClass().getSimpleName(), e);
                continue;
            }
            if (conseil != null && !fermes.contains(conseil.id()))
            {
                return conseil;
            }
        }
        return null;
    }

    // --- Drawing ---

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPost(final ScreenEvent.Render.Post event)
    {
        final Screen screen = event.getScreen();
        if (ecran.get() != screen)
        {
            nouvelEcran(screen);
        }
        ecranW = screen.width;
        ecranH = screen.height;
        if (!ClientTutorial.actif())
        {
            affiche = null;
            rendu = Bulle.Rendu.RIEN;
            return;
        }
        Secours.ecran(screen, ClientTutorial.etat());
        final Conseil conseil = choisir(screen, contexte(screen));
        final long now = Util.getMillis();
        if (conseil == null)
        {
            affiche = null;
            rendu = Bulle.Rendu.RIEN;
            confirmer = false;
            return;
        }
        if (affiche == null || !affiche.id().equals(conseil.id()))
        {
            apparu = now;
            afficheDepuis = now;
            eviter = null;
            confirmer = false;
            if (conseil.texte() != null)
            {
                son();
            }
            IMPLIQUE.forEach((prefixe, vu) -> {
                if (conseil.id().startsWith(prefixe) && vusIci.add(vu))
                {
                    ClientTutorial.marquerVu(vu);
                }
            });
        }
        affiche = conseil;
        final GuiGraphics graphics = event.getGuiGraphics();
        LayoutProbe.layer(2);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 450);
        // The build mode's pieces follow the mouse: while it rests on the bubble, the bubble keeps its place instead of fleeing
        final Box avant = rendu.bulle();
        if (avant == null || !avant.grow(6).contains(event.getMouseX(), event.getMouseY()) || occupeFige == null)
        {
            occupeFige = occupe(screen);
        }
        rendu = Bulle.dessiner(graphics, Minecraft.getInstance().font, screen.width, screen.height, conseil, panel(screen), occupeFige, eviter,
          conseil.voile() && !explore, confirmer, now - apparu, now);
        graphics.pose().popPose();
        LayoutProbe.layer(1);
        if (rendu.surCible())
        {
            InterregneMod.LOGGER.warn("Tutoriel : aucune place pour la bulle « {} » hors de sa cible ({}x{})", conseil.id(), screen.width, screen.height);
        }
    }

    /** What the build mode drew over the world when the mouse last came onto the bubble. */
    @Nullable
    private static List<Box> occupeFige;

    private static void nouvelEcran(final Screen screen)
    {
        occupeFige = null;
        ecran = new WeakReference<>(screen);
        affiche = null;
        rendu = Bulle.Rendu.RIEN;
        explore = false;
        confirmer = false;
        eviter = null;
        fermes.clear();
        prise = -1;
    }

    private static void son()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getSoundManager() != null)
        {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.15f, 0.45f));
        }
    }

    // --- Clicks ---

    private static boolean surCetEcran(@Nullable final Screen screen)
    {
        return screen != null && ecran.get() == screen && affiche != null && screen.width == ecranW && screen.height == ecranH;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMousePressed(final ScreenEvent.MouseButtonPressed.Pre event)
    {
        if (!surCetEcran(event.getScreen()))
        {
            return;
        }
        final double mx = event.getMouseX();
        final double my = event.getMouseY();
        final Conseil conseil = affiche;
        final Bulle.Rendu r = rendu;
        if (r.bulle() != null && r.bulle().contains(mx, my))
        {
            // The bubble's own click: never passed on to what it covers
            event.setCanceled(true);
            prise = event.getButton();
            if (event.getButton() != 0)
            {
                return;
            }
            if (conseil.choix() != null && r.lien() != null && r.lien().contains(mx, my))
            {
                fermes.add(conseil.id());
                agir(conseil.choix().actionLien(), event.getScreen());
            }
            else if (conseil.choix() != null && r.bouton() != null && r.bouton().contains(mx, my))
            {
                fermes.add(conseil.id());
                agir(conseil.choix().actionBouton(), event.getScreen());
            }
            else if (r.passer() != null && r.passer().contains(mx, my))
            {
                ClientTutorial.skip();
                confirmer = false;
            }
            else if (r.continuer() != null && r.continuer().contains(mx, my))
            {
                confirmer = false;
            }
            else if (r.croix() != null && r.croix().contains(mx, my))
            {
                confirmer = true;
            }
            else if (r.compris() != null && r.compris().contains(mx, my))
            {
                fermer(conseil);
            }
            else
            {
                eviter = r.bulle();
            }
            clic();
            return;
        }
        final boolean surCible = r.cible() != null && r.cible().contains(mx, my);
        if (!surCible)
        {
            explore = true;
        }
        if (conseil.unique() || conseil.compris())
        {
            fermer(conseil);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseReleased(final ScreenEvent.MouseButtonReleased.Pre event)
    {
        if (prise >= 0 && event.getButton() == prise)
        {
            prise = -1;
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseDragged(final ScreenEvent.MouseDragged.Pre event)
    {
        if (prise >= 0 && event.getMouseButton() == prise)
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClosing(final ScreenEvent.Closing event)
    {
        final Conseil conseil = affiche;
        if (conseil != null && ecran.get() == event.getScreen() && (conseil.unique() || conseil.compris())
              && Util.getMillis() - afficheDepuis >= 600)
        {
            // Seen long enough to be read: a first opening does not come back
            fermer(conseil);
        }
    }

    private static void agir(final String id, final Screen screen)
    {
        final java.util.function.Consumer<Screen> quoi = ACTIONS.get(id);
        if (quoi == null)
        {
            InterregneMod.LOGGER.warn("Tutoriel : action de bulle inconnue {}", id);
            return;
        }
        try
        {
            quoi.accept(screen);
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.warn("Tutoriel : l'action de bulle {} a échoué", id, e);
        }
    }

    private static void fermer(final Conseil conseil)
    {
        fermes.add(conseil.id());
        if (conseil.unique() || conseil.compris())
        {
            vusIci.add(conseil.id());
            ClientTutorial.marquerVu(conseil.id());
        }
    }

    private static void clic()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getSoundManager() != null)
        {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.3f, 0.3f));
        }
    }

    /**
     * « Revoir les conseils »: what this client remembered is forgotten too.
     */
    public static void oublier()
    {
        vusIci.clear();
        fermes.clear();
    }

    // --- The screen's frame ---

    @Nullable
    private static Field[] panelFields;
    private static boolean panelLooked;

    /**
     * What a screen without window draws over the world (the build mode's pieces), for the bubble to keep off.
     */
    static List<Box> occupe(@Nullable final Screen screen)
    {
        final List<Box> out = new ArrayList<>();
        if (screen instanceof BuildModeScreen build)
        {
            for (final int[] b : build.occupied())
            {
                out.add(Box.of(b));
            }
        }
        final Anchors.Rect prix = screen instanceof fr.kodistan.interregne.client.hut.ColonyHubScreen ? Anchors.all().get(Anchors.HUB_UPGRADE) : null;
        if (prix != null)
        {
            // A bubble landed on the level 2's price (G5)
            out.add(new Box(prix.x(), prix.y(), prix.width(), prix.height()));
        }
        if (screen instanceof fr.kodistan.interregne.client.hut.HutScreen)
        {
            // A sentence without target landed on « Hôtel niv. 2 requis », the column's main button
            for (final String bouton : new String[] {Anchors.HUT_UPGRADE, Anchors.HUT_REPAIR})
            {
                final Anchors.Rect r = Anchors.all().get(bouton);
                if (r != null)
                {
                    out.add(new Box(r.x(), r.y(), r.width(), r.height()));
                }
            }
        }
        if (screen instanceof fr.kodistan.interregne.client.catalogue.StyleScreen styles)
        {
            for (final int[] b : styles.occupied())
            {
                out.add(Box.of(b));
            }
        }
        if (screen instanceof fr.kodistan.interregne.client.walls.WallPlannerScreen planner)
        {
            for (final int[] b : planner.occupied())
            {
                out.add(Box.of(b));
            }
        }
        return out;
    }

    /**
     * The window's sheet of an Interrègne window, or null for another screen. {@code ParchmentScreen}'s fields are
     * protected: read by reflection rather than opening the window's class for the tutorial alone.
     */
    @Nullable
    static Box panel(@Nullable final Screen screen)
    {
        if (!(screen instanceof ParchmentScreen))
        {
            return null;
        }
        if (!panelLooked)
        {
            panelLooked = true;
            try
            {
                final Field[] fields = new Field[4];
                final String[] names = {"x0", "y0", "w", "h"};
                for (int i = 0; i < names.length; i++)
                {
                    fields[i] = ParchmentScreen.class.getDeclaredField(names[i]);
                    fields[i].setAccessible(true);
                }
                panelFields = fields;
            }
            catch (final ReflectiveOperationException | RuntimeException e)
            {
                InterregneMod.LOGGER.warn("Tutoriel : cadre des fenêtres illisible, la bulle se place sans lui", e);
            }
        }
        if (panelFields == null)
        {
            return null;
        }
        try
        {
            final int[] p = new int[4];
            for (int i = 0; i < 4; i++)
            {
                p[i] = panelFields[i].getInt(screen);
            }
            return p[2] > 0 && p[3] > 0 ? new Box(p[0], p[1], p[2], p[3]) : null;
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            return null;
        }
    }

    // --- What the test tools read ---

    /**
     * The tip drawn last on this screen at its current size, or null.
     */
    @Nullable
    public static Conseil dernier(@Nullable final Screen screen)
    {
        return screen != null && ecran.get() == screen && screen.width == ecranW && screen.height == ecranH ? affiche : null;
    }

    /**
     * What was drawn last on this screen at its current size.
     */
    public static Bulle.Rendu dernierRendu(@Nullable final Screen screen)
    {
        return dernier(screen) == null ? Bulle.Rendu.RIEN : rendu;
    }

    /**
     * Ids of the tips closed on the screen open now (tests), and those marked seen here.
     */
    public static Map<String, Boolean> etatInterne()
    {
        final Map<String, Boolean> out = new HashMap<>();
        fermes.forEach(id -> out.put(id, false));
        vusIci.forEach(id -> out.put(id, true));
        out.put("voile-leve", explore);
        return out;
    }
}
