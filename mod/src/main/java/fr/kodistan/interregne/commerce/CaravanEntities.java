package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.ecurie.EcurieStatePayload;
import fr.kodistan.interregne.ecurie.MontureEntites;
import fr.kodistan.interregne.ecurie.Race;
import icy.betterhorses.net.ModItems;
import icy.betterhorses.net.entity.HorseCartEntity;
import icy.betterhorses.net.item.HorseCartItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * The people of a caravan: the driver who walks beside its animal, and the soldiers of its escort. Neither is saved with
 * the chunk: the contract owns them and spawns them again when a player comes near.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class CaravanEntities
{
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);

    public static final Supplier<EntityType<EntConducteur>> CONDUCTEUR = ENTITIES.register("conducteur",
      () -> EntityType.Builder.of(EntConducteur::new, MobCategory.MISC).sized(0.6F, 1.95F).clientTrackingRange(10).noSave().build("conducteur"));

    public static final Supplier<EntityType<EntEscorte>> ESCORTE = ENTITIES.register("escorte",
      () -> EntityType.Builder.of(EntEscorte::new, MobCategory.MISC).sized(0.6F, 1.95F).clientTrackingRange(10).noSave().build("escorte"));

    private CaravanEntities()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ENTITIES.register(modBus);
    }

    @SubscribeEvent
    public static void attributes(final EntityAttributeCreationEvent event)
    {
        event.put(CONDUCTEUR.get(), EntConducteur.attributes().build());
        event.put(ESCORTE.get(), EntEscorte.attributes().build());
    }

    /**
     * The caravan's draft horse and its large cart, from Icy's Better Horses: the only place of the caravans that names the
     * mod's types, so call it only when {@code Montures.disponible()} (this class is loaded at its first call, never before).
     * The horse is hitched as the stables hitch one ({@link MontureEntites#harnacher} then {@link MontureEntites#atteler}).
     */
    public static final class Chariots
    {
        private Chariots()
        {
        }

        /**
         * A Belgian (the stables' draft horse) under the improved saddle, harnessed to the large cart, or to the small one
         * should the mod stop counting it as a draft horse. The cart picks nobody up: by default it seats the passive and
         * neutral mobs it brushes past, the driver and the escort walking beside it among them. Not in the world yet.
         */
        @Nullable
        public static AbstractHorse cheval(final ServerLevel level)
        {
            final AbstractHorse horse = MontureEntites.creer(level, Race.BELGE);
            if (horse == null)
            {
                return null;
            }
            horse.equipSaddle(new ItemStack(ModItems.UPGRADED_SADDLE), null);
            final ItemStack objet = MontureEntites.objet(MontureEntites.trait(level, Race.BELGE) ? EcurieStatePayload.Charrette.CHARIOT : EcurieStatePayload.Charrette.CHARRETTE);
            HorseCartItem.setPickup(objet, 0);
            MontureEntites.harnacher(horse, objet);
            return horse;
        }

        /** The cart of this horse once it is in the world (made now if missing), marked as the caravan's; null if none. */
        @Nullable
        public static Entity atteler(final AbstractHorse horse)
        {
            final Entity cart = MontureEntites.atteler(horse);
            if (cart != null)
            {
                marquer(cart);
            }
            return cart;
        }

        /** A caravan's cart: nobody breaks it, nobody climbs in, and it does not outlive its contract. */
        public static void marquer(final Entity cart)
        {
            cart.addTag(Contracts.CART_TAG);
            cart.setInvulnerable(true);
        }

        public static boolean estCharrette(final Entity entity)
        {
            return entity instanceof HorseCartEntity;
        }

        /** The horse this cart is bound to, server side; null for a cart left standing on its own. */
        @Nullable
        public static Entity chevalDe(final Entity cart)
        {
            return cart instanceof HorseCartEntity horseCart ? horseCart.boundHorse() : null;
        }

        /**
         * The caravan's horse is dying: its cart leaves the world and its harness is emptied before the mod's death drops
         * run, which would otherwise set the cart down on its own ({@code HorseCartEntity.strand}) and drop its item:
         * a free large cart at every pillage.
         */
        public static void deteler(final AbstractHorse horse)
        {
            MontureEntites.deteler(horse);
        }
    }
}
