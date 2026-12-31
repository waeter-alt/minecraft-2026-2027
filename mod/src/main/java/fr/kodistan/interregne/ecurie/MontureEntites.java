package fr.kodistan.interregne.ecurie;

import icy.betterhorses.net.BhHorseAttachments;
import icy.betterhorses.net.BhJumpHeight;
import icy.betterhorses.net.HorsePlacement;
import icy.betterhorses.net.HorseTracker;
import icy.betterhorses.net.IHorseData;
import icy.betterhorses.net.ModItems;
import icy.betterhorses.net.entity.BhBreedHorse;
import icy.betterhorses.net.entity.CartType;
import icy.betterhorses.net.entity.HorseCartEntity;
import icy.betterhorses.net.item.HorseCartItem;
import icy.betterhorses.net.inventory.GearSlot;
import icy.betterhorses.net.registry.BhContent;
import icy.betterhorses.net.registry.BhRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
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
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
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

    /** On the horse's body: the order its rider chose in the saddle, until they dismount. */
    private static final String ORDRE_EN_SELLE = "interregne_ordre_en_selle";

    private MontureEntites()
    {
    }

    /**
     * The horse mod gives its wheel to a player on foot and sets an order of its own (wander) at every dismount: chosen in the
     * saddle, where our key opens the wheel, « Rester ici » would never have been obeyed. The order is kept until then.
     */
    public static void retenirOrdre(final ServerPlayer player, final int cheval)
    {
        if (player.getVehicle() instanceof AbstractHorse horse && horse.getId() == cheval)
        {
            horse.getPersistentData().putString(ORDRE_EN_SELLE, IHorseData.of(horse).bh_getCommand().location().toString());
        }
    }

    /** The rider leaves the saddle; the horse mod has just set its own order. */
    static void rendreOrdre(final AbstractHorse horse)
    {
        final ResourceLocation ordre = ResourceLocation.tryParse(horse.getPersistentData().getString(ORDRE_EN_SELLE));
        horse.getPersistentData().remove(ORDRE_EN_SELLE);
        if (ordre != null && !ordre.getPath().isEmpty())
        {
            IHorseData.of(horse).bh_setCommand(ResourceKey.create(BhRegistries.COMMAND_TYPES, ordre));
        }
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

    /**
     * Everything Icy's Better Horses 2.1.8 draws of this horse, so a copy that is not in the world can be drawn the same
     * ({@link #appliquer}). Read only from a living horse, once each time its body changes ({@code Montures.photographier}).
     * <p>
     * Inventory of the jar (renderers {@code BhHorseRenderer}, {@code BhNamedCoats}, {@code BhBreedCarpets}, layers
     * {@code BhTackLayer}, {@code HorseChestLayer}, {@code BhBannerLayer}, {@code HorseStabilizerLayer},
     * {@code BhUnicornHornLayer}, model {@code BhHorseModel}, the breeds' {@code *StabilizerGeoModel}):
     * <ul>
     * <li>coat: {@code BhBreedHorse.bhCoat()} (synched entity data), read with the coat set of the breed;</li>
     * <li>blood: attachments {@code GENDER}, {@code BREED}, {@code SPECIES} (strings) and {@code BREED_MIXED};</li>
     * <li>gear: the whole {@code bh_getGearContainer()}, one stack per {@code GearSlot} (CHEST, HOOVES, MEDKIT, STABILIZER,
     * CARPET), and what the server derives from it for the client, which has no container: {@code GEAR_FLAGS} whole (read by
     * {@code bh_hasGear}, so the chest layer, the stabilizer layer and the renderer), {@code CARPET} (colour id, read by
     * {@code bh_getCarpet}), {@code ENDER_CHEST}, {@code UPGRADED_SADDLE}, {@code CART}, {@code STABILIZER_STATE};</li>
     * <li>body armour ({@code getBodyArmorItem}, read by the renderer, the banner and the horn layers);</li>
     * <li>banner: {@code bh_getBannerContainer()} slot 0 on the server, the {@code BANNER} attachment on the client;</li>
     * <li>saddle and name: {@code isSaddled}, {@code getCustomName} (a named coat follows the name).</li>
     * </ul>
     * Not kept: what only moves (gait, begging, kick, combat, surge, charge), the owner, the bond and the cart's own entity.
     */
    public static CompoundTag apparence(final AbstractHorse horse)
    {
        final HolderLookup.Provider registres = horse.registryAccess();
        final IHorseData data = IHorseData.of(horse);
        final CompoundTag tag = new CompoundTag();
        if (horse instanceof BhBreedHorse race)
        {
            tag.putInt("robe", race.bhCoat());
        }
        tag.putString("sexe", horse.getData(BhHorseAttachments.GENDER));
        tag.putString("lignee", horse.getData(BhHorseAttachments.BREED));
        tag.putString("espece", horse.getData(BhHorseAttachments.SPECIES));
        tag.putBoolean("croise", horse.getData(BhHorseAttachments.BREED_MIXED));
        tag.putInt("equipement_drapeaux", horse.getData(BhHorseAttachments.GEAR_FLAGS));
        tag.putInt("tapis", horse.getData(BhHorseAttachments.CARPET));
        tag.putBoolean("coffre_ender", horse.getData(BhHorseAttachments.ENDER_CHEST));
        tag.putBoolean("selle_amelioree", horse.getData(BhHorseAttachments.UPGRADED_SADDLE));
        tag.putBoolean("charrette", horse.getData(BhHorseAttachments.CART));
        tag.putInt("stabilisateur", horse.getData(BhHorseAttachments.STABILIZER_STATE));
        final ListTag equipement = new ListTag();
        final SimpleContainer gear = data.bh_getGearContainer();
        for (int i = 0; i < gear.getContainerSize(); i++)
        {
            equipement.add(gear.getItem(i).saveOptional(registres));
        }
        tag.put("equipement", equipement);
        tag.put("armure", horse.getBodyArmorItem().saveOptional(registres));
        tag.put("banniere", data.bh_getBannerContainer().getItem(0).saveOptional(registres));
        tag.putBoolean("selle", horse.isSaddled());
        if (horse.getCustomName() != null)
        {
            tag.putString("nom", horse.getCustomName().getString());
        }
        return tag;
    }

    /** Dresses a horse that is not in the world (a box's, a screen's) as {@link #apparence} saw the real one; either side. */
    public static void appliquer(final AbstractHorse horse, final CompoundTag tag)
    {
        if (tag.isEmpty())
        {
            return;
        }
        final HolderLookup.Provider registres = horse.registryAccess();
        final IHorseData data = IHorseData.of(horse);
        if (horse instanceof BhBreedHorse race)
        {
            race.bhSetCoat(tag.getInt("robe"));
        }
        horse.setData(BhHorseAttachments.GENDER, tag.getString("sexe"));
        horse.setData(BhHorseAttachments.BREED, tag.getString("lignee"));
        horse.setData(BhHorseAttachments.SPECIES, tag.getString("espece"));
        horse.setData(BhHorseAttachments.BREED_MIXED, tag.getBoolean("croise"));
        final ListTag equipement = tag.getList("equipement", Tag.TAG_COMPOUND);
        final SimpleContainer gear = data.bh_getGearContainer();
        for (int i = 0; i < gear.getContainerSize() && i < equipement.size(); i++)
        {
            gear.setItem(i, ItemStack.parseOptional(registres, equipement.getCompound(i)));
        }
        // After the container: on the server, filling it derives these again, the same
        horse.setData(BhHorseAttachments.GEAR_FLAGS, tag.getInt("equipement_drapeaux"));
        horse.setData(BhHorseAttachments.CARPET, tag.getInt("tapis"));
        horse.setData(BhHorseAttachments.ENDER_CHEST, tag.getBoolean("coffre_ender"));
        horse.setData(BhHorseAttachments.UPGRADED_SADDLE, tag.getBoolean("selle_amelioree"));
        horse.setData(BhHorseAttachments.CART, tag.getBoolean("charrette"));
        horse.setData(BhHorseAttachments.STABILIZER_STATE, tag.getInt("stabilisateur"));
        horse.setItemSlot(EquipmentSlot.BODY, ItemStack.parseOptional(registres, tag.getCompound("armure")));
        final ItemStack banniere = ItemStack.parseOptional(registres, tag.getCompound("banniere"));
        data.bh_getBannerContainer().setItem(0, banniere);
        horse.setData(BhHorseAttachments.BANNER, banniere);
        if (tag.getBoolean("selle") && !horse.isSaddled())
        {
            horse.equipSaddle(new ItemStack(ModItems.UPGRADED_SADDLE), null);
        }
        horse.setCustomName(tag.contains("nom") ? Component.literal(tag.getString("nom")) : null);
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

    // ------------------------------------------------------------------------------------------------ Carts
    //
    // Icy's Better Horses 2.1.8, read in its bytecode (mod/docs/ecuries.md, « Charrettes »): the cart's item
    // (HorseCartItem, its type in custom data) sits in the harness slot GearSlot.STABILIZER; the gear container's listener
    // derives CART and CART_TYPE from it at once (a wagon on a horse that is not a draft one becomes a buggy, without a word);
    // CartRig.tick then makes the entity (HorseCartEntity.spawnFor) on the horse's next tick, or after 100 ticks when the
    // horse still names a cart that is gone. Hitching here takes the same two steps, the second without waiting.

    private static final Map<Race, Boolean> TRAIT = new EnumMap<>(Race.class);

    /** A draft horse for the mod (its archetype allows the large cart): the only kind that pulls the Grand chariot. */
    public static boolean trait(final Level level, final Race race)
    {
        return TRAIT.computeIfAbsent(race, r -> {
            final AbstractHorse horse = creer(level, r);
            if (horse == null)
            {
                return false;
            }
            final boolean trait = IHorseData.of(horse).bh_mayUseLargeCart();
            oublier(horse);
            return trait;
        });
    }

    /** A new cart's item, typed as the mod reads it and named as the saddler sells it. */
    public static ItemStack objet(final EcurieStatePayload.Charrette charrette)
    {
        final ItemStack stack = new ItemStack(ModItems.HORSE_CART);
        HorseCartItem.setType(stack, charrette == EcurieStatePayload.Charrette.CHARIOT ? CartType.WAGON : CartType.BUGGY);
        stack.set(DataComponents.ITEM_NAME, Component.literal(charrette.nom));
        return stack;
    }

    /** What this horse pulls, AUCUNE when it is not harnessed. */
    public static EcurieStatePayload.Charrette charrette(final AbstractHorse horse)
    {
        final IHorseData data = IHorseData.of(horse);
        if (!data.bh_hasCartGear())
        {
            return EcurieStatePayload.Charrette.AUCUNE;
        }
        return data.bh_getCartType() == CartType.WAGON ? EcurieStatePayload.Charrette.CHARIOT : EcurieStatePayload.Charrette.CHARRETTE;
    }

    /**
     * Why this horse cannot pull that cart, said in French, or null. The mod's own check ({@code HorseCartEntity.switchRefusal})
     * is for switching a cart that is already in the world (riders, plough, chest, room); a new hitch only meets its
     * {@code DRAFT_ONLY}.
     */
    @Nullable
    public static String refusAttelage(final AbstractHorse horse, final EcurieStatePayload.Charrette charrette)
    {
        if (charrette == EcurieStatePayload.Charrette.CHARIOT && !IHorseData.of(horse).bh_mayUseLargeCart())
        {
            return "Seuls les chevaux de trait tirent le grand chariot.";
        }
        return null;
    }

    /**
     * Step 1 of hitching: puts the cart's item in the harness, which is all the mod reads; the horse need not be in the world.
     * Check {@link #refusAttelage} first: the mod would quietly turn a refused wagon into a buggy.
     */
    public static void harnacher(final AbstractHorse horse, final ItemStack objet)
    {
        IHorseData.of(horse).bh_getGearContainer().setItem(GearSlot.STABILIZER.ordinal(), objet);
    }

    /**
     * Step 2, once the harnessed horse is in a server's world: the cart is made by the mod's own path
     * ({@code HorseCartEntity.spawnFor}: typed from the horse, bound to it, put beside it in the level) and handed to the
     * horse's rig at once, so it is there before the next tick. Answers the cart (the one already there if any), null when
     * the horse is not harnessed or not in a server's world. For the stables, and for the caravans' carts.
     */
    @Nullable
    public static Entity atteler(final AbstractHorse horse)
    {
        final IHorseData data = IHorseData.of(horse);
        if (!data.bh_hasCartGear() || !(horse.level() instanceof ServerLevel))
        {
            return null;
        }
        final Entity deja = charretteDe(horse);
        if (deja != null)
        {
            return deja;
        }
        final HorseCartEntity cart = HorseCartEntity.spawnFor(horse);
        if (cart != null)
        {
            data.bh_bindCartEntity(cart);
        }
        return cart;
    }

    /** The cart entity this horse pulls, if it is in the world. */
    @Nullable
    public static Entity charretteDe(final AbstractHorse horse)
    {
        final IHorseData data = IHorseData.of(horse);
        final HorseCartEntity lie = data.bh_getCartEntity();
        if (lie != null && !lie.isRemoved())
        {
            return lie;
        }
        final UUID id = data.bh_getCartId();
        return id != null && horse.level() instanceof ServerLevel level && level.getEntity(id) instanceof HorseCartEntity cart && !cart.isRemoved() ? cart : null;
    }

    /** Takes the cart entity out of the world, its riders set down; the harness stays (the cart comes back with the horse). */
    public static void retirerCharrette(final AbstractHorse horse)
    {
        final Entity cart = charretteDe(horse);
        if (cart != null)
        {
            cart.ejectPassengers();
            cart.discard();
        }
        IHorseData.of(horse).bh_bindCartEntity(null);
    }

    /** Nothing in the chest fitted on its cart (or no chest): its cart can go back to the player. */
    public static boolean coffreCharretteVide(final AbstractHorse horse)
    {
        return IHorseData.of(horse).bh_getCartChestContainer().isEmpty();
    }

    /**
     * Unhitches: the cart leaves the world, the harness is emptied (the mod sees no cart any more), and everything is answered
     * for the player: what lay in the cart's chest (emptied, so nothing comes back twice), the cart's item, and the chest and
     * the plough set on it. A horse wounded while hitched comes out of its box still harnessed: whatever unhitches it then
     * must lose nothing.
     */
    public static List<ItemStack> deteler(final AbstractHorse horse)
    {
        final IHorseData data = IHorseData.of(horse);
        final List<ItemStack> rendu = new ArrayList<>();
        retirerCharrette(horse);
        data.bh_setCartId(null);
        final SimpleContainer coffre = data.bh_getCartChestContainer();
        for (int i = 0; i < coffre.getContainerSize(); i++)
        {
            rendu.add(coffre.removeItemNoUpdate(i));
        }
        coffre.setChanged();
        if (data.bh_hasCartChest())
        {
            rendu.add(data.bh_getCartChestItem().copy());
            data.bh_setCartChest(ItemStack.EMPTY);
        }
        if (data.bh_hasCartPlough())
        {
            rendu.add(data.bh_getCartPlough().copy());
            data.bh_setCartPlough(ItemStack.EMPTY);
        }
        final SimpleContainer gear = data.bh_getGearContainer();
        if (gear.getItem(GearSlot.STABILIZER.ordinal()).is(ModItems.HORSE_CART))
        {
            rendu.add(gear.getItem(GearSlot.STABILIZER.ordinal()).copy());
            // setItem, not removeItemNoUpdate: the container's listener is what tells the mod the cart is gone
            gear.setItem(GearSlot.STABILIZER.ordinal(), ItemStack.EMPTY);
        }
        rendu.removeIf(ItemStack::isEmpty);
        return rendu;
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
