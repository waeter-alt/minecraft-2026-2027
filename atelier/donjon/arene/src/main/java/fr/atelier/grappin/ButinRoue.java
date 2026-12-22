// [claude-build] Le type de tirage « roue » enregistre aupres de Gacha Addiction (son API GachaTypes / GachaTypeClients) : c'est lui que Butin
// demande en ouvrant l'ecran du tirage. Le cote client (ButinRoueEcran) s'enregistre dans GrappinClient.
package fr.atelier.grappin;

import net.minecraft.resources.ResourceLocation;
import xiaojin.gachaaddiction.api.GachaType;
import xiaojin.gachaaddiction.init.GachaTypes;

public final class ButinRoue {
    public static final GachaType TYPE = GachaTypes.register(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "roue"), GachaType::new);

    private ButinRoue() {
    }

    /** Appele dans le constructeur du mod : charge la classe, donc enregistre le type des deux cotes avant toute connexion. */
    static void charger() {
    }
}
