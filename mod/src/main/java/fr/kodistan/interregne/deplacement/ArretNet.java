package fr.kodistan.interregne.deplacement;

import fr.kodistan.interregne.InterregneMod;
import org.apache.logging.log4j.LogManager;
import org.jetbrains.annotations.Nullable;

/**
 * Couper le serveur quand un déplacement a échoué à mi-chemin. Un arrêt normal enregistrerait le monde à moitié déplacé et
 * ferait sortir les joueurs d'arène en supprimant leur inventaire rangé : ici, ni événement, ni sauvegarde. Au redémarrage le
 * monde est celui d'avant ({@link CopieDeSecours}). Les tests donnent leur propre version.
 */
@FunctionalInterface
public interface ArretNet
{
    ArretNet PROCESSUS = (raison, cause) -> {
        try
        {
            InterregneMod.LOGGER.error("Déplacement d'un bâtiment interrompu, le serveur s'arrête sans rien enregistrer : {}. "
                                         + "Relance-le : le bâtiment sera à son ancien emplacement, rien n'est perdu.", raison, cause);
            // Le journal est écrit en différé : sans cela la raison serait perdue avec le processus
            LogManager.shutdown();
        }
        finally
        {
            Runtime.getRuntime().halt(1);
        }
    };

    /** Ne revient pas, sauf dans les tests : l'appelant ne doit plus rien écrire après. */
    void couper(String raison, @Nullable Throwable cause);
}
