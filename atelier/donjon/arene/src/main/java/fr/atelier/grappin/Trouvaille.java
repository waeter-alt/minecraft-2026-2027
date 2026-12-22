// [claude-build] La trouvaille : l'animation d'ouverture d'un coffre a objet, commune aux trois donjons (demande de Luca, 2026-12-16 : « comme dans
// les jeux Zelda »). Le joueur ouvre un coffre (coffre des racines, de la Station, des Souffles, ou le casier de la cape lestee) qui contient un objet de
// progression (tag d'objet donjon:trouvailles : cles, grappin, cape lestee, paravoile...) : au lieu de l'inventaire, il s'arrete devant, la vue passe
// derriere lui, le couvercle se souleve, une lumiere monte du coffre ; il se retourne vers la camera et leve l'objet au-dessus de sa tete sur une
// petite fanfare ; puis l'objet (tout le contenu du coffre) va dans son inventaire. Le contenu reste dans le coffre (ferme a tous) jusqu'a la
// fin : un jeu coupe en pleine scene ne perd pas la cle, et la trouvaille se rejoue. Seuls nos trois coffres de donjon la jouent (un coffre de
// Minecraft, un tonneau, une boite de shulker d'une base ou un joueur range son grappin s'ouvrent normalement), sauf drapeau trouvaille:1b. Aucun texte. Deroule : TrouvailleLogique ; dessin : TrouvailleClient.
// Pour un datapack : rien a faire si l'objet est dans le tag (un datapack peut l'allonger : data/donjon/tags/item/trouvailles.json, replace false).
// Forcer ou interdire sur un coffre precis : {NeoForgeData:{trouvaille:1b}} ou {NeoForgeData:{trouvee:1b}} dans le setblock. Un coffre deja trouve
// (trouvee:1b, pose par la trouvaille) s'ouvre ensuite comme un coffre normal ; accroupi, on l'ouvre aussi normalement (pour construire).
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = Grappin.MODID)
public final class Trouvaille {
    public static final TagKey<Item> TROUVAILLES = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "trouvailles"));

    /** Une trouvaille en cours : qui, quel coffre, depuis quand, ou le joueur est fige et ce qu'il va recevoir. */
    static final class EnCours {
        final ServerPlayer joueur;
        final BlockPos coffre;
        final BaseContainerBlockEntity entite;
        final Vec3 place;
        final float versCoffre;
        int tick;

        EnCours(ServerPlayer joueur, BaseContainerBlockEntity entite, Vec3 place, float versCoffre) {
            this.joueur = joueur;
            this.coffre = entite.getBlockPos();
            this.entite = entite;
            this.place = place;
            this.versCoffre = versCoffre;
        }
    }

    private static final Map<UUID, EnCours> EN_COURS = new HashMap<>();

    private Trouvaille() {
    }

    static boolean enCours(ServerPlayer joueur) {
        return EN_COURS.containsKey(joueur.getUUID());
    }

    /** Le coffre doit-il jouer une trouvaille ? Pas deja trouve (trouvee:1b) ; force (trouvaille:1b) ; ou un de nos coffres de donjon avec un objet du tag. */
    static boolean estUneTrouvaille(BaseContainerBlockEntity coffre) {
        CompoundTag donnees = coffre.getPersistentData();
        if (donnees.getBoolean("trouvee")) {
            return false;
        }
        if (donnees.getBoolean("trouvaille")) {
            return true;
        }
        if (!(coffre instanceof CoffreRacinesEntite || coffre instanceof CoffreStationEntite || coffre instanceof CoffreSoufflesEntite
                || coffre instanceof CasierEntite)) {
            return false;
        }
        for (int i = 0; i < coffre.getContainerSize(); i++) {
            if (coffre.getItem(i).is(TROUVAILLES)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    static void clic(PlayerInteractEvent.RightClickBlock evenement) {
        if (!(evenement.getEntity() instanceof ServerPlayer joueur) || joueur.isSpectator() || joueur.isShiftKeyDown()) {
            return;
        }
        BlockPos pos = evenement.getPos();
        BlockState etat = joueur.serverLevel().getBlockState(pos);
        if (etat.getBlock() instanceof CasierBloc) {
            pos = CasierBloc.bas(etat, pos);                                // le casier fait deux blocs : son contenu est dans celui du bas
        }
        final BlockPos ici = pos;
        BlockEntity be = joueur.serverLevel().getBlockEntity(pos);
        if (!(be instanceof BaseContainerBlockEntity coffre)) {
            return;
        }
        if (be instanceof RandomizableContainer tirage) {
            tirage.unpackLootTable(joueur);                                  // le butin tire a la premiere ouverture, comme un coffre normal
        }
        if (enCours(joueur) || EN_COURS.values().stream().anyMatch(e -> e.coffre.equals(ici))) {
            evenement.setCanceled(true);                                     // une trouvaille deja en cours : le coffre ne s'ouvre pas en meme temps
            evenement.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        if (!estUneTrouvaille(coffre)) {
            if (Butin.clic(joueur, coffre)) {                                // un coffre vide : l'objet tire au hasard, dans la roue
                evenement.setCanceled(true);
                evenement.setCancellationResult(InteractionResult.CONSUME);
            }
            return;
        }
        evenement.setCanceled(true);
        evenement.setCancellationResult(InteractionResult.CONSUME);
        commencer(joueur, coffre);
    }

    /** Demarre la trouvaille : le coffre est ferme a tous jusqu'a la fin (clic), le joueur se fige face au coffre. */
    public static void commencer(ServerPlayer joueur, BaseContainerBlockEntity coffre) {
        ItemStack montre = ItemStack.EMPTY;
        for (int i = 0; i < coffre.getContainerSize(); i++) {
            ItemStack o = coffre.getItem(i);
            if (!o.isEmpty() && (montre.isEmpty() || (o.is(TROUVAILLES) && !montre.is(TROUVAILLES)))) {
                montre = o;
            }
        }
        BlockPos pos = coffre.getBlockPos();
        Vec3 centre = Vec3.atBottomCenterOf(pos);
        float versCoffre = (float) (Mth.atan2(centre.z - joueur.getZ(), centre.x - joueur.getX()) * Mth.RAD_TO_DEG) - 90.0F;
        EnCours e = new EnCours(joueur, coffre, joueur.position(), Mth.wrapDegrees(versCoffre));
        EN_COURS.put(joueur.getUUID(), e);
        joueur.closeContainer();
        figer(e, e.versCoffre, 20.0F);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(joueur, new TrouvaillePayload(joueur.getId(), pos, montre.copyWithCount(1), TrouvaillePayload.DEBUT));
    }

    private static void figer(EnCours e, float lacet, float tangage) {
        e.joueur.setDeltaMovement(Vec3.ZERO);
        e.joueur.connection.teleport(e.place.x, e.place.y, e.place.z, lacet, tangage);
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post evenement) {
        if (EN_COURS.isEmpty()) {
            return;
        }
        for (EnCours e : new ArrayList<>(EN_COURS.values())) {
            avancer(e);
        }
    }

    static void avancer(EnCours e) {
        ServerPlayer joueur = e.joueur;
        if (joueur.isRemoved() || !joueur.isAlive()) {
            finir(e);
            return;
        }
        ServerLevel niveau = joueur.serverLevel();
        int t = e.tick++;
        boolean leve = t >= TrouvailleLogique.LEVER;
        float lacet = leve ? TrouvailleLogique.dosAuCoffre(e.versCoffre) : e.versCoffre;
        if (joueur.position().distanceToSqr(e.place) > 0.01 || t == TrouvailleLogique.LEVER) {
            figer(e, lacet, leve ? -5.0F : 20.0F);
        } else {
            joueur.setDeltaMovement(Vec3.ZERO);
            joueur.setYRot(lacet);                   // le client tient deja la vue ; ceci garde le corps tourne pour les autres joueurs
            joueur.setYHeadRot(lacet);
            joueur.yBodyRot = lacet;
        }
        Vec3 c = Vec3.atBottomCenterOf(e.coffre);
        if (t == 0) {
            niveau.playSound(null, e.coffre, BruitagesRacines.TROUVAILLE_OUVERTURE.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        if (t == TrouvailleLogique.OUVERTURE) {
            couvercle(niveau, e.coffre, true);
        }
        if (t >= TrouvailleLogique.OUVERTURE && t < TrouvailleLogique.FIN) {
            double h = TrouvailleLogique.hauteurLumiere(t);
            niveau.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 0.8 + niveau.random.nextDouble() * h, c.z, 2, 0.18, 0.05, 0.18, 0.01);
            if (t % 3 == 0) {
                niveau.sendParticles(ParticleTypes.GLOW, c.x, c.y + 0.9, c.z, 3, 0.25, 0.1, 0.25, 0.02);
            }
        }
        if (t == TrouvailleLogique.LEVER) {
            niveau.playSound(null, joueur.blockPosition(), BruitagesRacines.TROUVAILLE_FANFARE.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(joueur, new TrouvaillePayload(joueur.getId(), e.coffre, ItemStack.EMPTY, TrouvaillePayload.LEVER));
        }
        if (t >= TrouvailleLogique.LEVER && t < TrouvailleLogique.FIN && t % 4 == 0) {
            niveau.sendParticles(ParticleTypes.END_ROD, joueur.getX(), joueur.getY() + joueur.getBbHeight() + 0.6, joueur.getZ(), 2, 0.3, 0.2, 0.3, 0.02);
        }
        if (t >= TrouvailleLogique.FIN) {
            finir(e);
        }
    }

    /** Fin : le joueur recoit le contenu du coffre (au sol s'il n'a plus de place), le coffre est « trouve », le couvercle retombe. S'il est mort
     *  en pleine scene, on ne lui donne rien : le coffre reste plein et se rejouera. Un coffre casse entre-temps a deja lache son contenu. */
    static void finir(EnCours e) {
        EN_COURS.remove(e.joueur.getUUID());
        ServerPlayer joueur = e.joueur;
        ServerLevel niveau = joueur.serverLevel();
        boolean vivant = joueur.isAlive();
        if (vivant && niveau.getBlockEntity(e.coffre) == e.entite) {
            for (int i = 0; i < e.entite.getContainerSize(); i++) {
                ItemStack o = e.entite.removeItemNoUpdate(i);
                if (!o.isEmpty() && !joueur.getInventory().add(o) && !o.isEmpty()) {
                    niveau.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(niveau, joueur.getX(), joueur.getY() + 0.5, joueur.getZ(), o));
                }
            }
            e.entite.getPersistentData().putBoolean("trouvee", true);
            e.entite.setChanged();
        }
        joueur.containerMenu.broadcastChanges();
        couvercle(joueur.serverLevel(), e.coffre, false);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(joueur, new TrouvaillePayload(joueur.getId(), e.coffre, ItemStack.EMPTY, TrouvaillePayload.FIN));
    }

    /** Ouvre ou ferme le couvercle : etat open de nos coffres, evenement de bloc du coffre de Minecraft. */
    static void couvercle(ServerLevel niveau, BlockPos pos, boolean ouvert) {
        BlockState etat = niveau.getBlockState(pos);
        if (etat.hasProperty(BlockStateProperties.OPEN)) {
            niveau.setBlock(pos, etat.setValue(BlockStateProperties.OPEN, ouvert), 3);
        } else {
            niveau.blockEvent(pos, etat.getBlock(), 1, ouvert ? 1 : 0);
        }
        if (!ouvert) {
            niveau.playSound(null, pos, net.minecraft.sounds.SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, 0.9F);
        }
    }

    /** Pendant la scene, le joueur ne peut pas etre blesse (il ne peut pas se defendre). */
    @SubscribeEvent
    static void degats(LivingIncomingDamageEvent evenement) {
        if (evenement.getEntity() instanceof ServerPlayer joueur && enCours(joueur)) {
            evenement.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void depart(PlayerEvent.PlayerLoggedOutEvent evenement) {
        if (evenement.getEntity() instanceof ServerPlayer joueur && EN_COURS.containsKey(joueur.getUUID())) {
            finir(EN_COURS.get(joueur.getUUID()));
        }
    }
}
