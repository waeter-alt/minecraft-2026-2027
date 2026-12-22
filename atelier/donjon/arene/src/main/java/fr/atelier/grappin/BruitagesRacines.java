// [claude-build] Les bruitages des monstres du Donjon Suspendu (demande de Luca : plus aucun bruit de zombie ni de squelette). Les sons sont
// fabriques par atelier/scripts/bruitages_racines.py (vieux bois qui grince, ecorce qui craque, brindilles seches) et declares dans sounds.json.
package fr.atelier.grappin;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class BruitagesRacines {
    public static final DeferredRegister<SoundEvent> SONS = DeferredRegister.create(Registries.SOUND_EVENT, Grappin.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> SENTINELLE_GEMIT = son("sentinelle_racines.gemit");
    public static final DeferredHolder<SoundEvent, SoundEvent> SENTINELLE_TOUCHEE = son("sentinelle_racines.touchee");
    public static final DeferredHolder<SoundEvent, SoundEvent> SENTINELLE_MORT = son("sentinelle_racines.mort");
    public static final DeferredHolder<SoundEvent, SoundEvent> SENTINELLE_PAS = son("sentinelle_racines.pas");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARCHER_CLIQUETTE = son("archer_ecorce.cliquette");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARCHER_TOUCHE = son("archer_ecorce.touche");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARCHER_MORT = son("archer_ecorce.mort");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARCHER_PAS = son("archer_ecorce.pas");
    /** La trouvaille (Trouvaille, atelier/scripts/son_trouvaille.py) : le couvercle et la lumiere, puis la fanfare quand on leve l'objet. */
    public static final DeferredHolder<SoundEvent, SoundEvent> TROUVAILLE_OUVERTURE = son("trouvaille.ouverture");
    public static final DeferredHolder<SoundEvent, SoundEvent> TROUVAILLE_FANFARE = son("trouvaille.fanfare");
    /** La roue du butin (ButinRoueEcran, atelier/scripts/son_butin.py) : le clic d'une case qui passe, et l'objet gagne. */
    public static final DeferredHolder<SoundEvent, SoundEvent> BUTIN_CLIC = son("butin.clic");
    public static final DeferredHolder<SoundEvent, SoundEvent> BUTIN_REVELE = son("butin.revele");

    private BruitagesRacines() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> son(String nom) {
        return SONS.register(nom, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, nom)));
    }
}
