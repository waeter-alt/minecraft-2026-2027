// [claude-build] La chute de la trombe du Roc des Souffles. La Tour coupe les degats de chute (gamerule fallDamage false) : un joueur que la
// trombe projette est marque, et a son atterrissage le mod lui inflige lui-meme les degats d'une chute (type donjon:trombe : il ignore
// l'armure comme une chute, Protection le reduit). La paravoile remet la chute a zero tant qu'elle plane (ParavoileEvenements) : ouverte,
// elle en protege. La marque saute au premier atterrissage, dans l'eau, au sol apres le depart, a la mort, a la reapparition, a la
// deconnexion, en changeant de monde, et au bout de 10 s : une marque oubliee rendrait mortelle une chute ordinaire de la Tour.
package fr.atelier.grappin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = Grappin.MODID)
public final class RocTrombe {
    static final ResourceKey<DamageType> DEGATS = ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "trombe"));

    private static final int DUREE_MAX = 200;
    private static final int DEPART = 5;           // un atterrissage annonce si tot vient d'avant le lancer (une marche descendue)
    private static final int AU_SOL_APRES = 10;    // au sol passe ce delai (l'info de sol d'un vrai joueur retarde sur son lancer) : il est retombe

    /** Les joueurs projetes, avec le temps du monde au lancer. Cote serveur seulement. */
    private static final Map<UUID, Long> LANCES = new HashMap<>();

    private RocTrombe() {
    }

    /** Projette le joueur tout droit vers le haut, a `elan` blocs par tick, et le marque pour sa chute. */
    static void lancer(Player j, double elan) {
        j.setDeltaMovement(0, elan, 0);
        j.hurtMarked = true;
        j.resetFallDistance();
        LANCES.put(j.getUUID(), j.level().getGameTime());
    }

    /** Vrai tant que la trombe l'a projete et qu'il n'est pas retombe : le Roc ne le vise pas. */
    static boolean enLAir(Player j) {
        return LANCES.containsKey(j.getUUID());
    }

    @SubscribeEvent
    static void chute(LivingFallEvent evenement) {
        if (!(evenement.getEntity() instanceof Player j) || j.level().isClientSide()) {
            return;
        }
        Long depuis = LANCES.get(j.getUUID());
        if (depuis == null || j.level().getGameTime() - depuis < DEPART) {
            return;
        }
        LANCES.remove(j.getUUID());
        double chute = (evenement.getDistance() - j.getAttributeValue(Attributes.SAFE_FALL_DISTANCE)) * evenement.getDamageMultiplier()
                * j.getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER);
        evenement.setCanceled(true);                // la ou les chutes comptent, pas la chute ordinaire en plus
        if (chute > 0) {
            j.hurt(j.damageSources().source(DEGATS), (float) Math.ceil(chute));
        }
    }

    @SubscribeEvent
    static void tick(PlayerTickEvent.Post evenement) {
        Player j = evenement.getEntity();
        if (j.level().isClientSide()) {
            return;
        }
        Long depuis = LANCES.get(j.getUUID());
        if (depuis == null) {
            return;
        }
        long ecoule = j.level().getGameTime() - depuis;
        if (!j.isAlive() || j.isInWater() || j.isInLava() || ecoule < 0 || ecoule > DUREE_MAX || (ecoule > AU_SOL_APRES && j.onGround())) {
            LANCES.remove(j.getUUID());
        }
    }

    @SubscribeEvent
    static void mort(LivingDeathEvent evenement) {
        if (evenement.getEntity() instanceof Player j && !j.level().isClientSide()) {
            LANCES.remove(j.getUUID());
        }
    }

    @SubscribeEvent
    static void reapparition(PlayerEvent.PlayerRespawnEvent evenement) {
        LANCES.remove(evenement.getEntity().getUUID());
    }

    @SubscribeEvent
    static void deconnexion(PlayerEvent.PlayerLoggedOutEvent evenement) {
        LANCES.remove(evenement.getEntity().getUUID());
    }

    @SubscribeEvent
    static void changementDeMonde(PlayerEvent.PlayerChangedDimensionEvent evenement) {
        LANCES.remove(evenement.getEntity().getUUID());
    }
}
