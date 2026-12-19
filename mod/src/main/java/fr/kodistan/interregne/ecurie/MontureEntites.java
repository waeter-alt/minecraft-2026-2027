package fr.kodistan.interregne.ecurie;

import icy.betterhorses.net.BhJumpHeight;
import icy.betterhorses.net.HorsePlacement;
import icy.betterhorses.net.HorseTracker;
import icy.betterhorses.net.IHorseData;
import icy.betterhorses.net.ModItems;
import icy.betterhorses.net.entity.BhBreedHorse;
import icy.betterhorses.net.inventory.GearSlot;
import icy.betterhorses.net.registry.BhContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WoolCarpetBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The only class of the stables that names the types of Icy's Better Horses: never touch it unless {@link Montures#disponible}.
 */
public final class MontureEntites
{
    /** The mod's speed attribute for one block per second at a gallop. */
    private static final double BLOCS_PAR_SECONDE = 43.2;

    private static final Map<String, Item> ARMURES = Map.of("leather", Items.LEATHER_HORSE_ARMOR, "iron", Items.IRON_HORSE_ARMOR, "gold", Items.GOLDEN_HORSE_ARMOR,
      "diamond", Items.DIAMOND_HORSE_ARMOR);

    private MontureEntites()
    {
    }

    /** A bare horse of this breed, with its numbers but nothing on its back; works on both sides (the screens' previews). */
    @Nullable
    public static AbstractHorse creer(final Level level, final Race race)
    {
        final EntityType<?> type = EntityType.byString(race.entite()).orElse(null);
        if (type == null || !(type.create(level) instanceof BhBreedHorse horse))
        {
            return null;
        }
        IHorseData.of(horse).bh_setBreedKey(horse.bhFixedBreed());
        horse.setTamed(true);
        horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(race.vitesse / BLOCS_PAR_SECONDE);
        horse.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(BhJumpHeight.strength(race.saut));
        horse.getAttribute(Attributes.MAX_HEALTH).setBaseValue(race.coeurs * 2);
        horse.setHealth(horse.getMaxHealth());
        return horse;
    }

    public static void seller(final AbstractHorse horse, final UUID proprietaire)
    {
        horse.setPersistenceRequired();
        horse.setOwnerUUID(proprietaire);
        IHorseData.of(horse).bh_setOwner(proprietaire);
        horse.equipSaddle(new ItemStack(ModItems.UPGRADED_SADDLE), null);
    }

    public static void robe(final AbstractHorse horse, final String robe)
    {
        if (horse instanceof BhBreedHorse race)
        {
            race.bhSetCoat(Math.max(0, race.bhCoatSet().coatIds().indexOf(robe)));
        }
    }

    /** Dresses the horse; only what differs from {@code avant} (null: everything) is touched, so nothing is made twice. */
    public static void habiller(final AbstractHorse horse, @Nullable final Style avant, final Style style, @Nullable final BannerPatternLayers armes)
    {
        robe(horse, style.robe());
        horse.setCustomName(style.nom().isBlank() ? null : Component.literal(style.nom()));
        final IHorseData data = IHorseData.of(horse);
        if (avant == null || !avant.tapis().equals(style.tapis()))
        {
            data.bh_getGearContainer().setItem(GearSlot.CARPET.ordinal(), tapis(style.tapis()));
        }
        if (avant == null || avant.sacoches() != style.sacoches())
        {
            data.bh_getGearContainer().setItem(GearSlot.CHEST.ordinal(), style.sacoches() ? new ItemStack(Items.CHEST) : ItemStack.EMPTY);
        }
        if (avant == null || !avant.armure().equals(style.armure()))
        {
            horse.setItemSlot(EquipmentSlot.BODY, armure(style.armure()));
            horse.setDropChance(EquipmentSlot.BODY, 0);
        }
        if (avant == null || avant.banniere() != style.banniere())
        {
            data.bh_getBannerContainer().setItem(0, style.banniere() ? banniere(armes) : ItemStack.EMPTY);
        }
    }

    public static ItemStack armure(final String id)
    {
        return ARMURES.containsKey(id) ? new ItemStack(ARMURES.get(id)) : ItemStack.EMPTY;
    }

    public static ItemStack tapis(final String couleur)
    {
        return couleur.isEmpty() ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(couleur + "_carpet")));
    }

    private static ItemStack banniere(@Nullable final BannerPatternLayers armes)
    {
        final ItemStack banniere = new ItemStack(Items.WHITE_BANNER);
        if (armes != null)
        {
            banniere.set(DataComponents.BANNER_PATTERNS, armes);
        }
        return banniere;
    }

    /** What the horse really wears: its owner may have changed it by hand in the saddle's own window. */
    public static Style style(final AbstractHorse horse, final Style connu)
    {
        final IHorseData data = IHorseData.of(horse);
        final ItemStack corps = horse.getBodyArmorItem();
        String armure = "";
        for (final Map.Entry<String, Item> e : ARMURES.entrySet())
        {
            armure = corps.is(e.getValue()) ? e.getKey() : armure;
        }
        final DyeColor couleur = Block.byItem(data.bh_getGearContainer().getItem(GearSlot.CARPET.ordinal()).getItem()) instanceof WoolCarpetBlock t ? t.getColor() : null;
        final String nom = horse.getCustomName() == null ? "" : horse.getCustomName().getString();
        return new Style(connu.robe(), couleur == null ? "" : couleur.getName(), armure, !data.bh_getGearContainer().getItem(GearSlot.CHEST.ordinal()).isEmpty(),
          !data.bh_getBannerContainer().getItem(0).isEmpty(), nom);
    }

    public static int lien(final AbstractHorse horse)
    {
        return IHorseData.of(horse).bh_getBond();
    }

    public static void lien(final AbstractHorse horse, final int lien)
    {
        IHorseData.of(horse).bh_setBond(lien);
    }

    public static void suivre(final AbstractHorse horse)
    {
        IHorseData.of(horse).bh_setCommand(BhContent.COMMAND_FOLLOW.getKey());
    }

    /** Harnessed to a cart: it can neither be called nor put away without leaving the cart behind. */
    public static boolean attele(final AbstractHorse horse)
    {
        return IHorseData.of(horse).bh_hasCartGear();
    }

    @Nullable
    public static Vec3 place(final AbstractHorse horse, final BlockPos pos)
    {
        return HorsePlacement.find(horse, pos);
    }

    public static boolean sacochesVides(final AbstractHorse horse)
    {
        return IHorseData.of(horse).bh_getChestContainer().isEmpty();
    }

    /** Takes what belongs to the player off the horse: the saddlebags' content and the gear they fitted themselves. */
    public static List<ItemStack> vider(final AbstractHorse horse)
    {
        final List<ItemStack> contenu = new ArrayList<>();
        final IHorseData data = IHorseData.of(horse);
        final SimpleContainer coffre = data.bh_getChestContainer();
        for (int i = 0; i < coffre.getContainerSize(); i++)
        {
            contenu.add(coffre.removeItemNoUpdate(i));
        }
        for (final GearSlot slot : new GearSlot[] {GearSlot.HOOVES, GearSlot.MEDKIT, GearSlot.STABILIZER})
        {
            contenu.add(data.bh_getGearContainer().removeItemNoUpdate(slot.ordinal()));
        }
        contenu.removeIf(ItemStack::isEmpty);
        return contenu;
    }

    /** A horse built only to be dressed or read must not stay in the mod's list of loaded horses. */
    public static void oublier(final AbstractHorse horse)
    {
        HorseTracker.disown(horse);
    }
}
