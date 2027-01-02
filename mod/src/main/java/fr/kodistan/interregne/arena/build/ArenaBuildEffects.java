package fr.kodistan.interregne.arena.build;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * The stronger effects of four second level bonuses: in the skill tree their strength is the effect's own, no field of
 * the spell changes it. Each goes by the name and the icon of the effect it stands for. Given by the copies of
 * data/interregne/spell/arene only.
 */
public final class ArenaBuildEffects
{
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, InterregneMod.MODID);
    private static final List<DeferredHolder<MobEffect, Renforce>> TOUS = new ArrayList<>();

    public static final Holder<MobEffect> RYTHME = ajouter("rhythm", 0xCCFF99, "ranged_weapon:haste", 0.08);
    public static final Holder<MobEffect> VENGEANCE = ajouter("vengeance", 0xFF6633, "minecraft:generic.attack_damage", 0.08);
    public static final Holder<MobEffect> CONCENTRATION_DE_SOIN = ajouter("healing_focus", 0x99FF99, "spell_engine:healing_taken", 0.08);
    public static final Holder<MobEffect> FRENESIE_MEURTRIERE = ajouter("killing_spree", 0xFFCC66, "minecraft:generic.attack_damage", 0.15);

    private ArenaBuildEffects()
    {
    }

    static void register(final IEventBus modBus)
    {
        EFFECTS.register(modBus);
        if (FMLEnvironment.dist.isClient())
        {
            Icones.register(modBus);
        }
    }

    private static Holder<MobEffect> ajouter(final String nom, final int couleur, final String attribut, final double parCharge)
    {
        final DeferredHolder<MobEffect, Renforce> effet = EFFECTS.register("arene_" + nom + "_n2",
          id -> new Renforce(id, ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", nom), couleur, ResourceLocation.parse(attribut), parCharge));
        TOUS.add(effet);
        return effet;
    }

    /** One attribute, more of it with each stack, like the effect it stands for. */
    private static final class Renforce extends MobEffect
    {
        private final ResourceLocation id;
        private final ResourceLocation origine;
        private final ResourceLocation attribut;
        private final double parCharge;

        Renforce(final ResourceLocation id, final ResourceLocation origine, final int couleur, final ResourceLocation attribut, final double parCharge)
        {
            super(MobEffectCategory.BENEFICIAL, couleur);
            this.id = id;
            this.origine = origine;
            this.attribut = attribut;
            this.parCharge = parCharge;
        }

        @Override
        public String getDescriptionId()
        {
            return "effect." + origine.getNamespace() + "." + origine.getPath();
        }

        // Looked up when used, not at the registration: two of these attributes come from optional mods
        @Override
        public void createModifiers(final int amplifier, final BiConsumer<Holder<Attribute>, AttributeModifier> output)
        {
            BuiltInRegistries.ATTRIBUTE.getHolder(attribut).ifPresent(holder -> output.accept(holder, modificateur(amplifier)));
        }

        @Override
        public void addAttributeModifiers(final AttributeMap attributs, final int amplifier)
        {
            createModifiers(amplifier, (holder, modificateur) -> {
                if (attributs.hasAttribute(holder))
                {
                    attributs.getInstance(holder).addOrReplacePermanentModifier(modificateur);
                }
            });
        }

        @Override
        public void removeAttributeModifiers(final AttributeMap attributs)
        {
            createModifiers(0, (holder, modificateur) -> {
                if (attributs.hasAttribute(holder))
                {
                    attributs.getInstance(holder).removeModifier(modificateur.id());
                }
            });
        }

        private AttributeModifier modificateur(final int amplifier)
        {
            return new AttributeModifier(id, parCharge * (amplifier + 1), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        }
    }

    /** Client only: the original's icon, drawn where the game would look for one of ours. */
    private static final class Icones
    {
        static void register(final IEventBus modBus)
        {
            modBus.addListener(RegisterClientExtensionsEvent.class, event -> TOUS.forEach(effet -> event.registerMobEffect(new Icone(effet.get().origine), effet.get())));
        }

        private record Icone(ResourceLocation origine) implements IClientMobEffectExtensions
        {
            @Override
            public boolean renderInventoryIcon(final MobEffectInstance instance, final EffectRenderingInventoryScreen<?> screen, final GuiGraphics graphics,
              final int x, final int y, final int blitOffset)
            {
                return dessiner(graphics, x, y + 7, blitOffset, 1);
            }

            @Override
            public boolean renderGuiIcon(final MobEffectInstance instance, final Gui gui, final GuiGraphics graphics, final int x, final int y, final float z,
              final float alpha)
            {
                return dessiner(graphics, x + 3, y + 3, (int) z, alpha);
            }

            private boolean dessiner(final GuiGraphics graphics, final int x, final int y, final int z, final float alpha)
            {
                return BuiltInRegistries.MOB_EFFECT.getHolder(origine).map(effet -> {
                    graphics.setColor(1, 1, 1, alpha);
                    graphics.blit(x, y, z, 18, 18, Minecraft.getInstance().getMobEffectTextures().get(effet));
                    graphics.setColor(1, 1, 1, 1);
                    return true;
                }).orElse(false);
            }
        }
    }
}
