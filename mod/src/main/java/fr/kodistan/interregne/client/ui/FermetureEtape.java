package fr.kodistan.interregne.client.ui;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.PlacementClose;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * « Une fenêtre se ferme seule quand le joueur n'a plus rien à y faire pour l'étape, sinon elle reste » (Duncan, retour 2
 * du chantier tuto-interface : l'académie restait ouverte après le premier légionnaire, et le bandeau de réussite attend
 * la fermeture des écrans).
 * <p>
 * A screen arms the closing when THIS player clicks the step's button ({@link #armer}); the screen then closes, back to the
 * game, {@link #DELAI_MS} after the tutorial's action goes from « à faire » to « faite » in
 * {@code ClientTutorial.etat().actions()}. Never outside the tutorial, never for an action already done at the click (a
 * second légionnaire is bought without the window closing), never by another member's action (the actions are the
 * town's: without a local click nothing is armed), and dropped if the player clicks again in the screen during the delay.
 * <p>
 * Lives outside {@code client/tutorial}, where {@code NoAutoOpenTest} forbids {@code setScreen}. The rule itself is
 * {@link Regle}, pure: {@code FermetureEtapeTest}.
 */
public final class FermetureEtape
{
    /** How long a click keeps the closing armed, waiting for the server's word. */
    public static final long ARME_MS = 5000;
    /** From the action done to the closing: the time to see its effect (the count at 1, the reserve emptied). */
    public static final long DELAI_MS = 600;

    private static final Regle REGLE = new Regle();
    /** The screen the closing was armed on: only this very screen is ever closed. */
    @Nullable
    private static Screen ecran;
    /** The screen of the last click {@link Regle#clic} recorded. */
    @Nullable
    private static Screen ecranClic;

    private FermetureEtape()
    {
    }

    /**
     * To call from the click handler of the step's button, on the screen shown now: once the tutorial's {@code action}
     * (a key of {@code Parcours}: {@code Parcours.RECRUTEMENT}, {@code Parcours.MURAILLE}…) is done, the screen closes.
     * Harmless outside the tutorial or once the action is done: nothing is armed.
     */
    public static void armer(final String action)
    {
        ecran = Minecraft.getInstance().screen;
        REGLE.armer(action, Util.getMillis(), ClientTutorial.actif(), ClientTutorial.etat().actions().contains(action));
    }

    /**
     * For a step whose button is in the tutorial's bubble (« Je joue seul »), which takes the click before the screen
     * sees it: to call from the screen's tick, it arms on the last click the bubble took on this screen, as it was when
     * clicked.
     */
    public static void armerDuClicAvale(final String action)
    {
        final Screen screen = Minecraft.getInstance().screen;
        if (screen != null && screen == ecranClic && REGLE.armerDuClicAvale(action, Util.getMillis(), ClientTutorial.actif()))
        {
            ecran = screen;
        }
    }

    /**
     * The click led elsewhere after all (a refusal, another page of the screen): nothing will close.
     */
    public static void desarmer()
    {
        REGLE.desarmer();
        ecran = null;
    }

    /**
     * The pure rule: no Minecraft, times in milliseconds given by the caller.
     */
    public static final class Regle
    {
        @Nullable
        private String action;
        private long armeA;
        /** When the action was seen done, or -1 while it is awaited. */
        private long faiteA = -1;

        private long clicA = -1;
        private boolean clicAvale;
        private Set<String> faitesAuClic = Set.of();

        /**
         * The player clicked the step's button.
         *
         * @param dejaFaite whether the action was already done at the click: then there is nothing to wait for
         */
        public void armer(final String action, final long now, final boolean tutoActif, final boolean dejaFaite)
        {
            if (!tutoActif || dejaFaite)
            {
                desarmer();
                return;
            }
            this.action = action;
            armeA = now;
            faiteA = -1;
        }

        /**
         * Any click of the player in the screen, before the screen handles it: a closing under way is dropped (he is
         * still busy there), and the click is remembered for {@link #armerDuClicAvale}.
         *
         * @param avale  whether the tutorial's bubble took it
         * @param faites the tutorial's actions done at that moment
         */
        public void clic(final long now, final boolean avale, final Set<String> faites)
        {
            if (action != null && faiteA >= 0)
            {
                desarmer();
            }
            clicA = now;
            clicAvale = avale;
            faitesAuClic = Set.copyOf(faites);
        }

        /**
         * Arms on the last click, if the bubble took it less than {@link #ARME_MS} ago and the action was not done then.
         * A click serves once.
         *
         * @return whether it armed
         */
        public boolean armerDuClicAvale(final String action, final long now, final boolean tutoActif)
        {
            if (clicA < 0 || !clicAvale || now - clicA > ARME_MS)
            {
                return false;
            }
            final long quand = clicA;
            clicA = -1;
            armer(action, quand, tutoActif, faitesAuClic.contains(action));
            return this.action != null;
        }

        public void desarmer()
        {
            action = null;
            faiteA = -1;
        }

        @Nullable
        public String action()
        {
            return action;
        }

        /**
         * @param faite whether the armed action is done now
         * @return true once, when the screen must close
         */
        public boolean tick(final long now, final boolean tutoActif, final boolean faite)
        {
            if (action == null)
            {
                return false;
            }
            if (!tutoActif)
            {
                desarmer();
                return false;
            }
            if (faiteA < 0)
            {
                if (faite)
                {
                    faiteA = now;
                }
                else if (now - armeA > ARME_MS)
                {
                    desarmer();
                }
                return false;
            }
            if (now - faiteA >= DELAI_MS)
            {
                desarmer();
                return true;
            }
            return false;
        }
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Suivi
    {
        private Suivi()
        {
        }

        // Last, and even when cancelled: the tutorial's bubble cancels the clicks it takes (Conseils, HIGHEST)
        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        public static void onClic(final ScreenEvent.MouseButtonPressed.Pre event)
        {
            ecranClic = event.getScreen();
            REGLE.clic(Util.getMillis(), event.isCanceled(), ClientTutorial.etat().actions());
        }

        @SubscribeEvent
        public static void onTick(final ClientTickEvent.Post event)
        {
            final String action = REGLE.action();
            if (action == null)
            {
                return;
            }
            final Minecraft mc = Minecraft.getInstance();
            if (ecran == null || mc.screen != ecran)
            {
                // Another screen took its place: never close what the player did not click in
                desarmer();
                return;
            }
            if (REGLE.tick(Util.getMillis(), ClientTutorial.actif(), ClientTutorial.etat().actions().contains(action)))
            {
                ecran = null;
                mc.setScreen(null);
            }
        }

        /**
         * {@link PlacementClose} is pure: it is told here, before any build mode of the session, when the tutorial waits for
         * the town's first decoration.
         */
        @SubscribeEvent
        public static void onLogin(final ClientPlayerNetworkEvent.LoggingIn event)
        {
            PlacementClose.decorationDemandee = () -> {
                if (!ClientTutorial.actif())
                {
                    return false;
                }
                final Parcours.Etat etat = ClientTutorial.etat();
                final Parcours.Objectif decoration = Parcours.byId(Parcours.DECORATION);
                return decoration != null && Parcours.ouvert(decoration, etat) && !etat.actions().contains(Parcours.DECORE);
            };
        }

        @SubscribeEvent
        public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
        {
            desarmer();
            ecranClic = null;
        }
    }
}
