// [claude-build] Le coffre de butin disparait pour le joueur qui a eu son objet (demande de Luca, 2026-12-18 : « une fois le coffre ouvert et
// l'objet obtenu le coffre doit disparaitre »), et pour lui seul : chaque joueur a son propre tirage, les autres le voient toujours. Le vrai
// coffre reste dans le monde ; le serveur dit seulement au jeu de ce joueur qu'a cet endroit il n'y a que de l'air (ou de l'eau, s'il etait
// noye). A la fin de la roue (Butin) : un petit nuage et un son pour lui seul, puis le coffre n'est plus la. Il revient a la remise a zero du
// donjon (nouveau tour du groupe : Butin.tour). Un coffre qui garde quelque chose (les vivres du tunnel) attend d'etre vide : il disparait
// quand le joueur le referme vide. Rien n'est garde a part : a chaque chunk envoye, on relit les coffres (NeoForgeData.butin_pris), donc
// un redemarrage du serveur ou une reconnexion ne fait pas revenir les coffres. Les coffres de quete ne sont jamais concernes.
// Limite connue : le bloc existe toujours pour le serveur, un joueur qui marche dessus bute contre un coffre qu'il ne voit plus.
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = Grappin.MODID)
public final class ButinDisparition {
    /** Le coffre disparait quand la derniere des 5 lignes de la roue s'est arretee (ButinRoueEcran.arret(4) : 7,7 s). */
    static final int DELAI = 160;
    /** Distance au-dela de laquelle on ne redit plus au joueur que le coffre est absent (le chunk lui sera renvoye, et relu, s'il revient). */
    private static final double PORTEE = 160;

    private record Cache(ResourceKey<Level> monde, BlockPos pos, String groupe, int tour) {
    }

    private record Attente(UUID joueur, ResourceKey<Level> monde, BlockPos pos, int reste) {
    }

    private static final Map<UUID, List<Cache>> CACHES = new HashMap<>();
    private static final List<Attente> ATTENTES = new ArrayList<>();

    private ButinDisparition() {
    }

    /** Appele par Butin.ouvrir : le coffre disparaitra pour ce joueur a la fin de la roue. */
    static void apresLaRoue(ServerPlayer joueur, BlockPos pos) {
        ATTENTES.add(new Attente(joueur.getUUID(), joueur.serverLevel().dimension(), pos.immutable(), DELAI));
    }

    static boolean cache(ServerPlayer joueur, BlockPos pos) {
        return CACHES.getOrDefault(joueur.getUUID(), List.of()).stream()
                .anyMatch(c -> c.pos.equals(pos) && c.monde == joueur.serverLevel().dimension());
    }

    /** Vide : plus rien dedans, et pas de butin de Minecraft encore a tirer. */
    static boolean vide(BaseContainerBlockEntity coffre) {
        return coffre.isEmpty() && !(coffre instanceof RandomizableContainer r && r.getLootTable() != null);
    }

    /** Le joueur a-t-il eu son objet dans ce coffre, a ce tour du donjon ? (sans rien effacer, contrairement a Butin.dejaServi) */
    static boolean servi(ServerPlayer joueur, BaseContainerBlockEntity coffre) {
        CompoundTag d = coffre.getPersistentData();
        return Butin.estUnButin(coffre) && d.getInt("butin_tour") == Butin.tour(joueur.serverLevel(), d.getString("butin"))
                && d.getList("butin_pris", Tag.TAG_STRING).contains(StringTag.valueOf(joueur.getStringUUID()));
    }

    /** Fait disparaitre le coffre pour ce joueur, avec un petit nuage et un son que lui seul voit et entend. */
    static void disparaitre(ServerPlayer joueur, BaseContainerBlockEntity coffre) {
        ServerLevel niveau = joueur.serverLevel();
        BlockPos pos = coffre.getBlockPos();
        double x = pos.getX() + 0.5, y = pos.getY() + 0.45, z = pos.getZ() + 0.5;
        niveau.sendParticles(joueur, ParticleTypes.POOF, true, x, y, z, 18, 0.3, 0.3, 0.3, 0.02);
        niveau.sendParticles(joueur, ParticleTypes.END_ROD, true, x, y + 0.2, z, 10, 0.25, 0.3, 0.25, 0.04);
        joueur.playNotifySound(SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.BLOCKS, 0.6F, 1.3F);
        cacher(joueur, coffre);
    }

    /** Sans effet : retient le coffre comme absent pour ce joueur, et le lui dit tout de suite. */
    static void cacher(ServerPlayer joueur, BaseContainerBlockEntity coffre) {
        CompoundTag d = coffre.getPersistentData();
        Cache c = new Cache(joueur.serverLevel().dimension(), coffre.getBlockPos().immutable(), d.getString("butin"), d.getInt("butin_tour"));
        List<Cache> liste = CACHES.computeIfAbsent(joueur.getUUID(), u -> new ArrayList<>());
        liste.removeIf(a -> a.pos.equals(c.pos) && a.monde == c.monde);
        liste.add(c);
        envoyerAbsent(joueur, coffre.getBlockPos(), coffre.getBlockState());
    }

    /** L'air a la place du coffre (de l'eau s'il etait noye), pour ce seul joueur. */
    private static void envoyerAbsent(ServerPlayer joueur, BlockPos pos, BlockState vrai) {
        joueur.connection.send(new ClientboundBlockUpdatePacket(pos, vrai.getFluidState().createLegacyBlock()));
    }

    /** Le coffre est de nouveau la pour ce joueur (nouveau tour, ou coffre change). */
    private static void rendre(ServerPlayer joueur, ServerLevel niveau, BlockPos pos) {
        joueur.connection.send(new ClientboundBlockUpdatePacket(niveau, pos));
        BlockEntity be = niveau.getBlockEntity(pos);
        if (be != null) {
            var paquet = be.getUpdatePacket();
            if (paquet != null) {
                joueur.connection.send(paquet);
            }
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post evenement) {
        var serveur = evenement.getServer();
        for (Iterator<Attente> it = ATTENTES.iterator(); it.hasNext();) {
            Attente a = it.next();
            if (a.reste > 1) {
                continue;
            }
            it.remove();
            ServerPlayer joueur = serveur.getPlayerList().getPlayer(a.joueur);
            ServerLevel niveau = serveur.getLevel(a.monde);
            if (joueur == null || niveau == null || !niveau.isLoaded(a.pos)) {
                continue;                               // il revoit le coffre plus tard : le chunk envoye sera relu (vu)
            }
            if (niveau.getBlockEntity(a.pos) instanceof BaseContainerBlockEntity coffre && servi(joueur, coffre) && vide(coffre)) {
                disparaitre(joueur, coffre);
            }
        }
        ATTENTES.replaceAll(a -> new Attente(a.joueur, a.monde, a.pos, a.reste - 1));
        if (serveur.getTickCount() % 10 != 0 || CACHES.isEmpty()) {
            return;
        }
        // Toutes les demi-secondes : un coffre ouvert par un autre joueur (couvercle), un nouveau tour ou un chunk renvoye le referaient voir.
        for (Iterator<Map.Entry<UUID, List<Cache>>> it = CACHES.entrySet().iterator(); it.hasNext();) {
            Map.Entry<UUID, List<Cache>> e = it.next();
            ServerPlayer joueur = serveur.getPlayerList().getPlayer(e.getKey());
            if (joueur == null) {
                it.remove();
                continue;
            }
            ServerLevel niveau = joueur.serverLevel();
            for (Iterator<Cache> ic = e.getValue().iterator(); ic.hasNext();) {
                Cache c = ic.next();
                if (c.monde != niveau.dimension() || !niveau.isLoaded(c.pos)) {
                    continue;
                }
                boolean toujours = niveau.getBlockEntity(c.pos) instanceof BaseContainerBlockEntity coffre && Butin.estUnButin(coffre)
                        && Butin.tour(niveau, c.groupe) == c.tour;
                if (!toujours) {
                    ic.remove();
                    rendre(joueur, niveau, c.pos);
                } else if (joueur.distanceToSqr(c.pos.getCenter()) < PORTEE * PORTEE) {
                    envoyerAbsent(joueur, c.pos, niveau.getBlockState(c.pos));
                }
            }
        }
    }

    /** Chaque chunk envoye au joueur : ses coffres de butin deja ouverts par lui, a ce tour, restent absents (reconnexion, redemarrage). */
    @SubscribeEvent
    static void chunk(ChunkWatchEvent.Sent evenement) {
        ServerPlayer joueur = evenement.getPlayer();
        for (BlockEntity be : evenement.getChunk().getBlockEntities().values()) {
            if (be instanceof BaseContainerBlockEntity coffre && servi(joueur, coffre) && vide(coffre)) {
                cacher(joueur, coffre);
            }
        }
    }

    /** Un coffre qui gardait quelque chose (les vivres du tunnel) disparait quand le joueur le referme vide. */
    @SubscribeEvent
    static void fermeture(PlayerContainerEvent.Close evenement) {
        if (evenement.getEntity() instanceof ServerPlayer joueur && evenement.getContainer() instanceof ChestMenu menu
                && menu.getContainer() instanceof BaseContainerBlockEntity coffre && servi(joueur, coffre) && vide(coffre)
                && !cache(joueur, coffre.getBlockPos())) {
            disparaitre(joueur, coffre);
        }
    }

    @SubscribeEvent
    static void depart(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent evenement) {
        CACHES.remove(evenement.getEntity().getUUID());
    }
}
