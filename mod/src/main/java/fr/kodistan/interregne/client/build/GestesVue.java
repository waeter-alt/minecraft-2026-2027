package fr.kodistan.interregne.client.build;

import net.minecraft.Util;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;

/**
 * La seule table des gestes des vues aériennes (bâtiment, chemin, muraille, terrain) : les cartes « Raccourcis » la lisent. Les
 * vues lisent aussi ici Ctrl+Z et Ctrl+Y, par la lettre écrite sur la touche. Un geste ajouté sans être déclaré dans chaque
 * état fait échouer {@code GestesVueTest}.
 */
public final class GestesVue
{
    public enum Vue
    {
        BATIMENT, CHEMIN, MURAILLE, TERRAIN
    }

    /** Dans l'ordre des lignes de la carte. */
    public enum Geste
    {
        CLIC_GAUCHE, CLIC_DROIT, MAJ_CLIC, GLISSER, DOUBLE_CLIC, CHIFFRES, CTRL_MOLETTE, FLECHES, CTRL_FLECHES, ANNULER, RETABLIR,
        TOURNER, VALIDER, CATALOGUE, CHEMIN, REPLIER, CAMERA, ORBITER, ZOOM, ECHAP
    }

    /** Où en est le joueur dans sa vue. */
    public enum Etat
    {
        BATIMENT_EN_MAIN(Vue.BATIMENT),
        BATIMENT_POSE(Vue.BATIMENT),
        /** Fantôme lâché : la vue attend un choix au catalogue. */
        MAINS_VIDES(Vue.BATIMENT),
        /** L'ordre est parti, on regarde le bâtiment monter. */
        BATIMENT_MONTE(Vue.BATIMENT),
        /** Camp ou navire : pas de catalogue, et on ne le lâche pas. */
        CAMP_EN_MAIN(Vue.BATIMENT),
        CAMP_POSE(Vue.BATIMENT),

        CHEMIN_VIDE(Vue.CHEMIN),
        /** Un segment suit la souris et aucun n'est posé : rien à valider encore. */
        PREMIER_SEGMENT(Vue.CHEMIN),
        /** Un segment suit la souris, après d'autres. */
        SEGMENT_OUVERT(Vue.CHEMIN),
        SEGMENTS_POSES(Vue.CHEMIN),

        MURAILLE_VIDE(Vue.MURAILLE),
        TRACE(Vue.MURAILLE),
        /** Le tracé d'une muraille debout, rouvert : Échap n'efface pas ce qui est bâti. */
        TRACE_BATIE(Vue.MURAILLE),
        TOUR_CHOISIE(Vue.MURAILLE),
        /** Une tour choisie sur un tracé fini : les étapes et « Bâtir » restent à portée. */
        TOUR_CHOISIE_RETOUCHE(Vue.MURAILLE),
        /** Tracé fini, repris à l'étape 1. */
        RETOUCHE(Vue.MURAILLE),
        /** Pareil, sur une muraille debout. */
        RETOUCHE_BATIE(Vue.MURAILLE),
        PORTES(Vue.MURAILLE),
        /** Étape 3, prête à bâtir. */
        MURAILLE_PRETE(Vue.MURAILLE),
        MURAILLE_EN_CHANTIER(Vue.MURAILLE),

        APLANIR(Vue.TERRAIN),
        LISSER(Vue.TERRAIN);

        public final Vue vue;

        Etat(final Vue vue)
        {
            this.vue = vue;
        }
    }

    /** Une ligne de la carte : les touches, puis ce qu'elles font. */
    public record Ligne(String touches, String effet)
    {
    }

    /** La touche qui valide, que les vues retirent de la carte quand leur bouton est gris. */
    public static final String ENTREE = "Entrée";

    private static final String ANNULATION = "Ctrl Z, Ctrl Y";

    /** Mis à la place des touches de déplacement, que le joueur peut avoir changées. */
    private static final String DEPLACEMENT = "";

    private static final Map<Etat, Map<Geste, List<Ligne>>> TABLE = new EnumMap<>(Etat.class);

    static
    {
        new Declaration(Etat.BATIMENT_EN_MAIN).camera().annulable().catalogue()
          .fait(Geste.CLIC_GAUCHE, "Clic gauche", "Poser")
          .fait(Geste.CHIFFRES, "1 2 3", "Variante")
          .fait(Geste.TOURNER, "R", "Tourner")
          .fait(Geste.ECHAP, "Échap", "Quitter")
          .sansObjet(Geste.MAJ_CLIC, Geste.GLISSER, Geste.DOUBLE_CLIC, Geste.CTRL_MOLETTE, Geste.FLECHES, Geste.CTRL_FLECHES,
            Geste.VALIDER, Geste.CHEMIN, Geste.REPLIER);
        new Declaration(Etat.BATIMENT_POSE).camera().annulable().tab().pose()
          .sansObjet(Geste.MAJ_CLIC, Geste.GLISSER, Geste.DOUBLE_CLIC, Geste.CTRL_MOLETTE, Geste.CHEMIN, Geste.REPLIER);
        new Declaration(Etat.MAINS_VIDES).camera().annulable().catalogue()
          .fait(Geste.ECHAP, "Échap", "Quitter")
          .sansObjet(Geste.CLIC_GAUCHE, Geste.MAJ_CLIC, Geste.GLISSER, Geste.DOUBLE_CLIC, Geste.CHIFFRES,
            Geste.CTRL_MOLETTE, Geste.FLECHES, Geste.CTRL_FLECHES, Geste.TOURNER, Geste.VALIDER, Geste.CHEMIN, Geste.REPLIER);
        new Declaration(Etat.BATIMENT_MONTE).camera().catalogue()
          .fait(Geste.ECHAP, "Échap", "Quitter")
          .sansObjet(Geste.CLIC_GAUCHE, Geste.MAJ_CLIC, Geste.GLISSER, Geste.DOUBLE_CLIC, Geste.CHIFFRES,
            Geste.CTRL_MOLETTE, Geste.FLECHES, Geste.CTRL_FLECHES, Geste.ANNULER, Geste.RETABLIR, Geste.TOURNER, Geste.VALIDER,
            Geste.CHEMIN, Geste.REPLIER);
        new Declaration(Etat.CAMP_EN_MAIN).camera().annulable()
          .fait(Geste.CLIC_GAUCHE, "Clic gauche", "Poser")
          .fait(Geste.CHIFFRES, "1 2 3", "Variante")
          .fait(Geste.TOURNER, "R", "Tourner")
          .fait(Geste.ECHAP, "Échap", "Quitter")
          .sansObjet(Geste.CLIC_DROIT, Geste.MAJ_CLIC, Geste.GLISSER, Geste.DOUBLE_CLIC, Geste.CTRL_MOLETTE, Geste.FLECHES,
            Geste.CTRL_FLECHES, Geste.VALIDER, Geste.CATALOGUE, Geste.CHEMIN, Geste.REPLIER);
        new Declaration(Etat.CAMP_POSE).camera().annulable().pose()
          .sansObjet(Geste.MAJ_CLIC, Geste.GLISSER, Geste.DOUBLE_CLIC, Geste.CTRL_MOLETTE, Geste.CATALOGUE, Geste.CHEMIN,
            Geste.REPLIER);

        new Declaration(Etat.CHEMIN_VIDE).chemin().catalogue()
          .fait(Geste.CLIC_GAUCHE, "Clic gauche", "Début du segment")
          .fait(Geste.ECHAP, "Échap", "Quitter")
          .sansObjet(Geste.VALIDER);
        new Declaration(Etat.PREMIER_SEGMENT).chemin().tab()
          .fait(Geste.CLIC_GAUCHE, "Clic gauche", "Fin du segment")
          .fait(Geste.CLIC_DROIT, "Clic droit, Échap", "Retirer le point").avec(Geste.ECHAP, Geste.CLIC_DROIT)
          .sansObjet(Geste.VALIDER);
        new Declaration(Etat.SEGMENT_OUVERT).chemin().tab()
          .fait(Geste.CLIC_GAUCHE, "Clic gauche", "Fin du segment")
          .fait(Geste.CLIC_DROIT, "Clic droit, Échap", "Annuler le segment").avec(Geste.ECHAP, Geste.CLIC_DROIT)
          .fait(Geste.VALIDER, ENTREE, "Valider");
        new Declaration(Etat.SEGMENTS_POSES).chemin().tab()
          .fait(Geste.CLIC_GAUCHE, "Clic gauche", "Nouveau segment")
          .fait(Geste.CLIC_DROIT, "Clic droit", "Retirer le point")
          .fait(Geste.VALIDER, ENTREE, "Valider")
          .fait(Geste.ECHAP, "Échap", "Tout effacer");

        new Declaration(Etat.MURAILLE_VIDE).muraille().annulable().catalogue()
          .fait(Geste.CLIC_GAUCHE, "Clic au sol", "Poser une tour")
          .fait(Geste.ECHAP, "Échap", "Quitter")
          .sansObjet(Geste.MAJ_CLIC, Geste.GLISSER, Geste.DOUBLE_CLIC, Geste.CHIFFRES, Geste.VALIDER);
        new Declaration(Etat.TRACE).trace()
          .fait(Geste.CLIC_DROIT, "Clic droit", "Retirer la dernière tour")
          .fait(Geste.ECHAP, "Échap", "Tout effacer");
        new Declaration(Etat.TRACE_BATIE).trace()
          .fait(Geste.CLIC_DROIT, "Clic droit", "Revenir en arrière")
          .fait(Geste.ECHAP, "Échap", "Quitter");
        new Declaration(Etat.TOUR_CHOISIE).tourChoisie()
          .fait(Geste.CLIC_DROIT, "Clic droit, Échap", "Lâcher la tour")
          .sansObjet(Geste.CHIFFRES, Geste.VALIDER);
        new Declaration(Etat.TOUR_CHOISIE_RETOUCHE).tourChoisie()
          .fait(Geste.CLIC_DROIT, new Ligne("Clic droit, Échap", "Lâcher la tour"), new Ligne("Clic droit sur une tour", "Retirer"))
          .fait(Geste.CHIFFRES, "1 2 3", "Étape")
          .fait(Geste.VALIDER, ENTREE, "Bâtir");
        new Declaration(Etat.RETOUCHE).retouche()
          .fait(Geste.ECHAP, "Échap", "Tout effacer");
        new Declaration(Etat.RETOUCHE_BATIE).retouche()
          .fait(Geste.ECHAP, "Échap", "Quitter");
        new Declaration(Etat.PORTES).muraille().annulable().tab()
          .fait(Geste.CLIC_GAUCHE, "Clic sur un pan", "Poser une porte")
          .fait(Geste.CLIC_DROIT, new Ligne("Clic droit sur une porte", "Retirer"), new Ligne("Clic droit", "Revenir en arrière"))
          .fait(Geste.GLISSER, "Glisser une porte", "Déplacer")
          .fait(Geste.CHIFFRES, "1 2 3", "Étape")
          .fait(Geste.VALIDER, ENTREE, "Bâtir")
          .fait(Geste.ECHAP, "Échap", "Étape précédente")
          .sansObjet(Geste.MAJ_CLIC, Geste.DOUBLE_CLIC);
        new Declaration(Etat.MURAILLE_PRETE).muraille().annulable().tab()
          .fait(Geste.GLISSER, "Glisser une tour", "Déplacer").avec(Geste.CLIC_GAUCHE, Geste.GLISSER)
          .fait(Geste.CLIC_DROIT, "Clic droit", "Revenir en arrière")
          .fait(Geste.CHIFFRES, "1 2 3", "Étape")
          .fait(Geste.VALIDER, ENTREE, "Bâtir")
          .fait(Geste.ECHAP, "Échap", "Étape précédente")
          .sansObjet(Geste.MAJ_CLIC, Geste.DOUBLE_CLIC);
        new Declaration(Etat.MURAILLE_EN_CHANTIER).muraille().catalogue()
          .fait(Geste.ECHAP, "Échap", "Quitter")
          .sansObjet(Geste.CLIC_GAUCHE, Geste.MAJ_CLIC, Geste.GLISSER, Geste.DOUBLE_CLIC, Geste.CHIFFRES,
            Geste.ANNULER, Geste.RETABLIR, Geste.VALIDER);

        new Declaration(Etat.APLANIR).terrain()
          .fait(Geste.MAJ_CLIC, "Maj clic", "Lisser");
        new Declaration(Etat.LISSER).terrain()
          .sansObjet(Geste.MAJ_CLIC);
    }

    private GestesVue()
    {
    }

    /** Ce que fait ce geste, ligne par ligne : vide quand il est sans objet, null quand la table l'a oublié. */
    @Nullable
    static List<Ligne> declare(final Etat etat, final Geste geste)
    {
        return TABLE.get(etat).get(geste);
    }

    /** Vrai si ce geste a un effet dans cet état. */
    public static boolean agit(final Etat etat, final Geste geste)
    {
        final List<Ligne> lignes = declare(etat, geste);
        return lignes != null && !lignes.isEmpty();
    }

    /**
     * Les lignes de la carte « Raccourcis », dans l'ordre d'affichage.
     *
     * @param variantes   variantes du bâtiment en main : seuls les chiffres qui en ont une sont montrés (ignoré hors bâtiment).
     * @param deplacement les touches de déplacement du joueur, « ZQSD » par exemple.
     */
    public static List<Ligne> lignes(final Etat etat, final int variantes, final String deplacement)
    {
        final List<Ligne> lignes = new ArrayList<>();
        for (final Geste geste : Geste.values())
        {
            final boolean variante = geste == Geste.CHIFFRES && etat.vue == Vue.BATIMENT;
            if (variante && variantes < 2)
            {
                continue;
            }
            for (final Ligne ligne : TABLE.get(etat).getOrDefault(geste, List.of()))
            {
                final Ligne dite = geste == Geste.CAMERA ? new Ligne(deplacement, ligne.effet())
                                     : variante && variantes == 2 ? new Ligne("1 2", ligne.effet()) : ligne;
                if (!lignes.contains(dite))
                {
                    lignes.add(dite);
                }
            }
        }
        return lignes;
    }

    /** La ligne d'Entrée avec le mot du bouton ; sans elle ({@code mot} null) quand le bouton est gris, car la touche ne fait rien. */
    public static List<Ligne> valider(final List<Ligne> lignes, @Nullable final String mot)
    {
        return lignes.stream().filter(ligne -> mot != null || !ligne.touches().equals(ENTREE))
                 .map(ligne -> ligne.touches().equals(ENTREE) ? new Ligne(ENTREE, mot) : ligne).toList();
    }

    /** La ligne d'annulation réduite à ce que les touches feraient maintenant ; sans elle quand il n'y a rien à annuler ni à rétablir. */
    public static List<Ligne> annulation(final List<Ligne> lignes, final boolean annulable, final boolean retablissable)
    {
        return lignes.stream().filter(ligne -> annulable || retablissable || !ligne.touches().equals(ANNULATION))
                 .map(ligne -> !ligne.touches().equals(ANNULATION) || annulable && retablissable ? ligne
                                 : annulable ? new Ligne("Ctrl Z", "Annuler") : new Ligne("Ctrl Y", "Rétablir")).toList();
    }

    /** Remplit la table pour un état ; un geste déclaré deux fois est une erreur d'écriture. */
    private static final class Declaration
    {
        private final Map<Geste, List<Ligne>> gestes = new EnumMap<>(Geste.class);

        private Declaration(final Etat etat)
        {
            TABLE.put(etat, gestes);
        }

        private Declaration fait(final Geste geste, final String touches, final String effet)
        {
            return fait(geste, new Ligne(touches, effet));
        }

        private Declaration fait(final Geste geste, final Ligne... lignes)
        {
            if (gestes.put(geste, List.of(lignes)) != null)
            {
                throw new IllegalStateException("Geste déclaré deux fois : " + geste);
            }
            return this;
        }

        private Declaration sansObjet(final Geste... absents)
        {
            for (final Geste geste : absents)
            {
                fait(geste);
            }
            return this;
        }

        /** Ce geste fait la même chose que l'autre, déjà déclaré : la carte n'a qu'une ligne pour les deux. */
        private Declaration avec(final Geste geste, final Geste autre)
        {
            return fait(geste, gestes.get(autre).toArray(Ligne[]::new));
        }

        /** Partout les mêmes, muraille comprise (où le clic droit glissé pivote aussi). */
        private Declaration camera()
        {
            return fait(Geste.CAMERA, DEPLACEMENT, "Bouger")
                     .fait(Geste.ORBITER, "Clic molette", "Pivoter")
                     .fait(Geste.ZOOM, "Molette", "Zoomer");
        }

        private Declaration annulable()
        {
            return fait(Geste.ANNULER, ANNULATION, "Annuler, rétablir").avec(Geste.RETABLIR, Geste.ANNULER);
        }

        /** Il reste quelque chose à retirer au clic droit : seul Tab ouvre le catalogue. */
        private Declaration tab()
        {
            return fait(Geste.CATALOGUE, "Tab", "Catalogue");
        }

        /** Plus rien à retirer, ou un bâtiment à la souris : le clic droit ouvre le catalogue. */
        private Declaration catalogue()
        {
            return fait(Geste.CATALOGUE, "Clic droit, Tab", "Catalogue").avec(Geste.CLIC_DROIT, Geste.CATALOGUE);
        }

        /** Le fantôme posé, bâtiment ou camp. */
        private Declaration pose()
        {
            return fait(Geste.CLIC_DROIT, "Clic droit, Échap", "Reprendre")
                     .avec(Geste.CLIC_GAUCHE, Geste.CLIC_DROIT).avec(Geste.ECHAP, Geste.CLIC_DROIT)
                     .fait(Geste.CHIFFRES, "1 2 3", "Variante")
                     .fait(Geste.FLECHES, "Flèches", "Décaler")
                     .fait(Geste.CTRL_FLECHES, "Ctrl ↑↓", "Monter, descendre")
                     .fait(Geste.TOURNER, "R", "Tourner")
                     .fait(Geste.VALIDER, ENTREE, "Valider");
        }

        private Declaration chemin()
        {
            return camera().annulable()
                     .sansObjet(Geste.MAJ_CLIC, Geste.GLISSER, Geste.DOUBLE_CLIC, Geste.CHIFFRES, Geste.CTRL_MOLETTE, Geste.FLECHES,
                       Geste.CTRL_FLECHES, Geste.TOURNER, Geste.CHEMIN, Geste.REPLIER);
        }

        private Declaration trace()
        {
            return tours()
                     .fait(Geste.CLIC_GAUCHE, new Ligne("Clic au sol", "Poser une tour"), new Ligne("Clic 1ʳᵉ tour", "Fermer"),
                       new Ligne("Clic dernière tour", "Finir"))
                     .sansObjet(Geste.DOUBLE_CLIC, Geste.CHIFFRES, Geste.VALIDER);
        }

        private Declaration tourChoisie()
        {
            return tours()
                     .fait(Geste.CLIC_GAUCHE, "Clic au sol", "Déplacer la tour")
                     .fait(Geste.ECHAP, "Clic droit, Échap", "Lâcher la tour")
                     .sansObjet(Geste.DOUBLE_CLIC);
        }

        private Declaration retouche()
        {
            return tours().avec(Geste.CLIC_GAUCHE, Geste.GLISSER)
                     .fait(Geste.CLIC_DROIT, new Ligne("Clic droit sur une tour", "Retirer"), new Ligne("Clic droit", "Revenir en arrière"))
                     .fait(Geste.DOUBLE_CLIC, "Double clic sur un pan", "Ajouter une tour")
                     .fait(Geste.CHIFFRES, "1 2 3", "Étape")
                     .fait(Geste.VALIDER, ENTREE, "Bâtir");
        }

        /** Ce qu'on fait des tours à l'étape 1, tracé fini ou non. */
        private Declaration tours()
        {
            return muraille().annulable().tab()
                     .fait(Geste.MAJ_CLIC, "Maj clic", "Angle libre")
                     .fait(Geste.GLISSER, "Glisser une tour", "Déplacer");
        }

        private Declaration muraille()
        {
            return camera().sansObjet(Geste.CTRL_MOLETTE, Geste.FLECHES, Geste.CTRL_FLECHES, Geste.TOURNER, Geste.CHEMIN, Geste.REPLIER);
        }

        private Declaration terrain()
        {
            return camera().annulable().catalogue()
                     .fait(Geste.CLIC_GAUCHE, "Clic maintenu", "Façonner")
                     .fait(Geste.CHIFFRES, "1 2", "Mode")
                     .fait(Geste.CTRL_MOLETTE, "Ctrl molette, ↑↓", "Taille").avec(Geste.FLECHES, Geste.CTRL_MOLETTE)
                     .fait(Geste.CHEMIN, "P", "Tracer un chemin")
                     .fait(Geste.REPLIER, "H", "Replier la carte")
                     .fait(Geste.ECHAP, "Échap", "Quitter")
                     .sansObjet(Geste.GLISSER, Geste.DOUBLE_CLIC, Geste.CTRL_FLECHES, Geste.TOURNER, Geste.VALIDER);
        }
    }

    // --- Lettres ---

    /** Ce qui est écrit sur une touche, selon la disposition du clavier. */
    @FunctionalInterface
    public interface NomsTouches
    {
        @Nullable
        String nom(int keyCode, int scanCode);
    }

    /** Le clavier du joueur. */
    public static final NomsTouches CLAVIER = (keyCode, scanCode) -> GLFW.glfwGetKeyName(keyCode, scanCode);

    /**
     * Vrai si la touche porte cette lettre : {@code GLFW_KEY_Z} est une place sur le clavier, celle du W en AZERTY.
     *
     * @param qwerty la touche à prendre quand le système ne sait pas nommer celle-ci.
     */
    public static boolean touche(final NomsTouches noms, final int keyCode, final int scanCode, final String lettre, final int qwerty)
    {
        final String nom = noms.nom(keyCode, scanCode);
        return nom != null ? nom.equalsIgnoreCase(lettre) : keyCode == qwerty;
    }

    // --- Ctrl+Z et Ctrl+Y ---

    /** Ce que demande un appui. */
    public enum Appui
    {
        /** Rien pour l'historique : la vue lit la touche comme d'habitude. */
        AUTRE,
        ANNULER,
        RETABLIR,
        /** Ctrl+Z ou Ctrl+Y encore tenu, ou lettre déjà tenue avant Ctrl : la vue ne fait rien. */
        TENUE
    }

    /**
     * Ctrl+Z et Ctrl+Y dans les vues bâtiment, chemin et muraille. En AZERTY, Z fait avancer la caméra et Ctrl la fait courir :
     * Ctrl tenu puis Z annule sans bouger la vue, Z tenu puis Ctrl avance vite sans rien annuler. Une action par appui.
     *
     * <p>La vue appelle {@link #amorcer} dans {@code init}, {@link #purger} à chaque image avant de bouger la caméra,
     * {@link #appui} en tête de {@code keyPressed}, {@link #relacher} dans {@code keyReleased} et {@link #vider} dans
     * {@code removed} ; sa caméra ignore les touches {@link #consommee}.</p>
     */
    public static final class SuiviTouches
    {
        private final NomsTouches noms;
        private final Set<Integer> tenues = new HashSet<>();
        private final Set<Integer> consommees = new HashSet<>();

        public SuiviTouches()
        {
            this(CLAVIER);
        }

        SuiviTouches(final NomsTouches noms)
        {
            this.noms = noms;
        }

        /**
         * Note les touches déjà enfoncées : ouvrir la vue en marchant puis appuyer sur Ctrl n'annule rien. {@code init} repasse
         * aussi quand la fenêtre change de taille : une touche consommée le reste.
         */
        public void amorcer(final IntPredicate enfoncee)
        {
            purger(enfoncee);
            for (int touche = GLFW.GLFW_KEY_SPACE; touche <= GLFW.GLFW_KEY_LAST; touche++)
            {
                if (enfoncee.test(touche))
                {
                    tenues.add(touche);
                }
            }
        }

        /** Oublie les touches relâchées sans que la vue l'ait su (Alt+Tab, autre écran) : sinon « avancer » resterait morte. */
        public void purger(final IntPredicate enfoncee)
        {
            tenues.removeIf(touche -> !enfoncee.test(touche));
            consommees.retainAll(tenues);
        }

        public Appui appui(final int keyCode, final int scanCode, final int modifiers)
        {
            // Une touche inconnue n'a pas de numéro à elle, et GLFW refuse qu'on demande si elle est enfoncée
            if (keyCode < GLFW.GLFW_KEY_SPACE)
            {
                return Appui.AUTRE;
            }
            final boolean neuve = tenues.add(keyCode);
            if ((modifiers & CTRL) == 0)
            {
                return Appui.AUTRE;
            }
            final boolean z = touche(noms, keyCode, scanCode, "z", GLFW.GLFW_KEY_Z);
            if (!z && !touche(noms, keyCode, scanCode, "y", GLFW.GLFW_KEY_Y))
            {
                return Appui.AUTRE;
            }
            if (!neuve)
            {
                return Appui.TENUE;
            }
            consommees.add(keyCode);
            // Ctrl+Maj+Z rétablit, comme au terrain
            return z && (modifiers & GLFW.GLFW_MOD_SHIFT) == 0 ? Appui.ANNULER : Appui.RETABLIR;
        }

        public void relacher(final int keyCode)
        {
            tenues.remove(keyCode);
            consommees.remove(keyCode);
        }

        /** Vrai si cette touche a servi à annuler ou rétablir et n'est pas encore relâchée : la caméra l'ignore. */
        public boolean consommee(final int keyCode)
        {
            return consommees.contains(keyCode);
        }

        public void vider()
        {
            tenues.clear();
            consommees.clear();
        }
    }

    private static final int CTRL = Util.getPlatform() == Util.OS.OSX ? GLFW.GLFW_MOD_SUPER : GLFW.GLFW_MOD_CONTROL;
}
