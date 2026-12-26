package fr.kodistan.interregne.cite.boutiques;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * The vendors that do more than sell a catalogue: the town crier explains the market, the innkeeper rents beds, the warehouses' clerk opens his counter (the
 * banker is {@code cite.centre.Banquier}, registered once, there). The other vendors (armourer, mage, enchanter, apothecary, bazaar, jeweller) are catalogues
 * only: data/interregne/cite_shops/&lt;id&gt;.json, written by mod/tools/gen_boutiques.py.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Boutiques
{
    private Boutiques()
    {
    }

    @SubscribeEvent
    public static void setup(final FMLCommonSetupEvent event)
    {
        event.enqueueWork(Boutiques::register);
    }

    public static void register()
    {
        ShopBehaviour.register("crieur_marche", new CrieurMarche());
        ShopBehaviour.register("aubergiste", new Aubergiste());
        ShopBehaviour.register(fr.kodistan.interregne.tutorial.Messager.VENDOR, new fr.kodistan.interregne.tutorial.Messager());
        ShopBehaviour.register(fr.kodistan.interregne.cite.entrepots.CommisEntrepots.VENDOR, new fr.kodistan.interregne.cite.entrepots.CommisEntrepots());
        fr.kodistan.interregne.cite.shop.Figurants.register();
    }
}
