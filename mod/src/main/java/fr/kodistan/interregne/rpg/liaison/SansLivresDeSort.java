package fr.kodistan.interregne.rpg.liaison;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.kodistan.interregne.InterregneMod;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.List;
import java.util.function.Supplier;

/**
 * Keeps spell books and spell scrolls out of every loot table (docs/rpg-liaison.md, « Livres et parchemins hors
 * gameplay »): every spell is bound at the table. The RPG Series loot injection puts scrolls in chests; no pack content
 * drops books today, this guards against a mod or config added later. The creative tab is not loot, so both stay there.
 * <p>
 * Registered even without Spell Engine: books and scrolls are matched by id, no Spell Engine type here, and the codec must exist
 * whenever data/neoforge/loot_modifiers/global_loot_modifiers.json names it.
 */
public final class SansLivresDeSort extends LootModifier
{
    public static final ResourceLocation LIVRE = ResourceLocation.fromNamespaceAndPath("spell_engine", "spell_book");
    public static final ResourceLocation PARCHEMIN = ResourceLocation.fromNamespaceAndPath("spell_engine", "spell_scroll");

    public static final MapCodec<SansLivresDeSort> CODEC = RecordCodecBuilder.mapCodec(instance -> codecStart(instance).apply(instance, SansLivresDeSort::new));

    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> CODECS =
      DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, InterregneMod.MODID);

    public static final Supplier<MapCodec<SansLivresDeSort>> TYPE = CODECS.register("sans_livres_de_sort", () -> CODEC);

    public SansLivresDeSort(final LootItemCondition[] conditions)
    {
        super(conditions);
    }

    public static void register(final IEventBus modBus)
    {
        CODECS.register(modBus);
    }

    /**
     * Removes every spell book and spell scroll from this loot, in place.
     */
    public static void retirer(final List<ItemStack> butin)
    {
        butin.removeIf(stack -> {
            final ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            return LIVRE.equals(id) || PARCHEMIN.equals(id);
        });
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(final ObjectArrayList<ItemStack> generatedLoot, final LootContext context)
    {
        retirer(generatedLoot);
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec()
    {
        return CODEC;
    }
}
