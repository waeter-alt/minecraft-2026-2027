package fr.kodistan.interregne.rarete;

import fr.kodistan.interregne.InterregneMod;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/**
 * Point d'entrée unique de la rareté d'un objet : infobulle, cadre des cases et boutiques passent tous par {@link #of}.
 * La data map ne contient que les entrées non communes (une entrée absente vaut commun).
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class Raretes {
    private Raretes() {
    }

    // Synchronisée : le client en a besoin pour l'infobulle et les cadres. Non obligatoire : une donnée cosmétique ne doit
    // jamais faire échouer une connexion.
    public static final DataMapType<Item, Rarete> DATA_MAP = DataMapType
            .builder(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "rarete"), Registries.ITEM, Rarete.CODEC)
            .synced(Rarete.CODEC, false)
            .build();

    @SubscribeEvent
    static void register(RegisterDataMapTypesEvent event) {
        event.register(DATA_MAP);
    }

    public static Rarete of(ItemStack stack) {
        if (stack.isEmpty()) return Rarete.COMMUN;
        // Tous les livres sont minecraft:enchanted_book, indexé une seule fois dans la data map : la rareté se calcule
        // sur la pile, et une valeur de la data map pour enchanted_book ne vaut que pour un livre vide.
        final ItemEnchantments stockes = stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (!stockes.isEmpty()) return livre(stockes);
        final Rarete r = stack.getItemHolder().getData(DATA_MAP);
        return r != null ? r : Rarete.COMMUN;
    }

    static Rarete livre(ItemEnchantments enchantements) {
        Rarete max = Rarete.COMMUN;
        for (final Object2IntMap.Entry<Holder<Enchantment>> e : enchantements.entrySet()) {
            final Holder<Enchantment> holder = e.getKey();
            final String id = holder.unwrapKey().map(k -> k.location().toString()).orElse("inconnu:inconnu");
            max = Rarete.max(max, RareteRegles.livre(id, e.getIntValue(), holder.value().getMaxLevel()));
        }
        return max;
    }

    /**
     * Équipement au sens des règles : l'objet s'abîme, porte des modificateurs d'attributs, ou donne de l'armure par ses
     * modificateurs par défaut. Ces derniers ne sont pas un composant : les armures sans durabilité (celles des chevaux,
     * certaines armures de mods) ne les déclarent que dans leur classe, et sortaient « douteuses » à tort.
     */
    public static boolean estEquipement(Item item) {
        if (item.components().getOrDefault(DataComponents.MAX_DAMAGE, 0) > 0) return true;
        final ItemAttributeModifiers mods = item.components().get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (mods != null && !mods.modifiers().isEmpty()) return true;
        return donneDeLArmure(item.getDefaultAttributeModifiers(new ItemStack(item)));
    }

    static boolean donneDeLArmure(ItemAttributeModifiers mods) {
        for (final ItemAttributeModifiers.Entry e : mods.modifiers()) {
            if (e.attribute().is(Attributes.ARMOR) || e.attribute().is(Attributes.ARMOR_TOUGHNESS)) return true;
        }
        return false;
    }
}
