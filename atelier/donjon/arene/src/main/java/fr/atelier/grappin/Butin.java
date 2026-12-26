// [claude-build] Le butin des coffres vides des trois donjons (demande de Luca, 2026-12-18) : un coffre marque NeoForgeData{butin:"<groupe>"} donne,
// a chaque joueur une fois, un objet des mods Wizard RPG Series tire au hasard (rarete puis objet : ButinLogique, tags donjon:butin/<rarete>, liste
// classee par atelier/scripts/butin_rpg.py). Le tirage s'affiche dans une roue facon « case opening » (ButinRoue, via Gacha Addiction).
// Aleatoire a chaque passage : le hasard du monde a chaque ouverture, jamais de graine. Le coffre se regarnit a chaque remise a zero du donjon :
// le datapack ajoute 1 au score <groupe> de l'objectif « butin » (scoreboard players add suspendu butin 1) ; un coffre dont le tour est en retard
// oublie qui l'a deja ouvert. Un coffre de quete (Trouvaille) ne passe jamais ici. Accroupi, ou deja servi, on ouvre le coffre normalement.
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import xiaojin.gachaaddiction.api.ItemStackEntry;
import xiaojin.gachaaddiction.network.OpenGachaScreenPayload;

import fr.atelier.grappin.ButinLogique.Rarete;

@EventBusSubscriber(modid = Grappin.MODID)
public final class Butin {
    public static final String OBJECTIF = "butin";
    private static final Map<Rarete, TagKey<Item>> TAGS = new HashMap<>();
    static {
        for (Rarete r : ButinLogique.RARETES) {
            TAGS.put(r, TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "butin/" + r.nom)));
        }
    }

    /** Couvercles ouverts par un tirage : ils retombent apres ce nombre de ticks. */
    private static final Map<BlockPos, Integer> OUVERTS = new HashMap<>();
    private static final Map<BlockPos, ServerLevel> NIVEAUX = new HashMap<>();
    /** Le temps de la roue (ButinRoueEcran : 6,5 s de defilement, 3,5 s d'objet montre), le joueur, qui ne voit plus le donjon, n'est pas blesse. */
    static final int PROTECTION = 240;
    /** Objets par coffre et par joueur, un par ligne de la roue (Luca, 2026-12-19 : « j'en voudrais 5 »). */
    public static final int OBJETS = 5;
    private static final Map<java.util.UUID, Integer> PROTEGES = new HashMap<>();

    /** Un objet gagne, pas encore donne : il arrive quand sa ligne de la roue s'arrete (reste : ticks avant la livraison). */
    private static final class Livraison {
        final java.util.UUID joueur;
        final ServerPlayer faux;            // un FakePlayer (GameTests) : il n'est pas dans la liste des joueurs
        final ItemStack objet;
        int reste;

        Livraison(ServerPlayer joueur, ItemStack objet, int reste) {
            this.joueur = joueur.getUUID();
            this.faux = joueur instanceof net.neoforged.neoforge.common.util.FakePlayer ? joueur : null;
            this.objet = objet;
            this.reste = reste;
        }
    }

    private static final List<Livraison> LIVRAISONS = new ArrayList<>();

    private Butin() {
    }

    public static TagKey<Item> tag(Rarete r) {
        return TAGS.get(r);
    }

    /** La rarete d'un objet (null : ce n'est pas un objet de butin). */
    public static Rarete rarete(ItemStack objet) {
        Rarete marquee = ButinVanilla.marque(objet);
        if (marquee != null) {
            return marquee;
        }
        for (int i = ButinLogique.RARETES.size() - 1; i >= 0; i--) {
            Rarete r = ButinLogique.RARETES.get(i);
            if (objet.is(TAGS.get(r))) {
                return r;
            }
        }
        return null;
    }

    /** Les objets de chaque rarete, tels que les tags les donnent (vides si les mods Wizard RPG ne sont pas la). */
    public static Map<Rarete, List<Item>> objetsDuJeu() {
        Map<Rarete, List<Item>> objets = new HashMap<>();
        for (Rarete r : ButinLogique.RARETES) {
            List<Item> liste = new ArrayList<>();
            BuiltInRegistries.ITEM.getTagOrEmpty(TAGS.get(r)).forEach((Holder<Item> h) -> liste.add(h.value()));
            objets.put(r, liste);
        }
        return objets;
    }

    public static boolean estUnButin(BaseContainerBlockEntity coffre) {
        return coffre.getPersistentData().contains("butin", Tag.TAG_STRING);
    }

    /** Ce joueur a-t-il deja eu son objet dans ce coffre, a ce tour du donjon ? */
    static boolean dejaServi(ServerPlayer joueur, BaseContainerBlockEntity coffre) {
        return dejaServi(joueur, coffre, "butin");
    }

    /** La marque du coffre (« butin » ou Trouvaille.PAR_JOUEUR) dit son donjon ; a cote, <marque>_tour et <marque>_pris gardent le tour vu et les
     *  joueurs servis (un tour en retard efface la liste). */
    static boolean dejaServi(ServerPlayer joueur, BaseContainerBlockEntity coffre, String marque) {
        CompoundTag d = coffre.getPersistentData();
        int tour = tour(joueur.serverLevel(), d.getString(marque));
        if (d.getInt(marque + "_tour") != tour) {
            d = aLuiSeul(coffre);
            d.remove(marque + "_pris");
            d.putInt(marque + "_tour", tour);
            coffre.setChanged();
        }
        return d.getList(marque + "_pris", Tag.TAG_STRING).contains(StringTag.valueOf(joueur.getStringUUID()));
    }

    static void noterServi(ServerPlayer joueur, BaseContainerBlockEntity coffre, String marque) {
        CompoundTag d = aLuiSeul(coffre);
        ListTag pris = d.getList(marque + "_pris", Tag.TAG_STRING);
        pris.add(StringTag.valueOf(joueur.getStringUUID()));
        d.put(marque + "_pris", pris);
        coffre.setChanged();
    }

    /** Les donnees du coffre, pour y ecrire. Un coffre pose par setblock partage les siennes avec la commande, qui les redonnerait, liste des joueurs
     *  servis comprise, au coffre suivant : on lui en fait d'abord une copie. */
    private static CompoundTag aLuiSeul(BaseContainerBlockEntity coffre) {
        var registres = coffre.getLevel().registryAccess();
        coffre.loadWithComponents(coffre.saveWithoutMetadata(registres), registres);
        return coffre.getPersistentData();
    }

    /** Le tour du donjon : le score du groupe dans l'objectif « butin » (0 sans objectif ni score). */
    static int tour(ServerLevel niveau, String groupe) {
        var tableau = niveau.getServer().getScoreboard();
        Objective objectif = tableau.getObjective(OBJECTIF);
        if (objectif == null) {
            return 0;
        }
        ReadOnlyScoreInfo score = tableau.getPlayerScoreInfo(ScoreHolder.forNameOnly(groupe), objectif);
        return score == null ? 0 : score.value();
    }

    /** Le clic sur un coffre de butin (appele par Trouvaille.clic, apres le test du coffre de quete) : true si le tirage a eu lieu. */
    static boolean clic(ServerPlayer joueur, BaseContainerBlockEntity coffre) {
        if (!estUnButin(coffre) || dejaServi(joueur, coffre)) {
            return false;
        }
        return !ouvrir(joueur, coffre, joueur.getRandom(), objetsDuJeu()).isEmpty();
    }

    /** Un tirage : la rarete (60/25/12/3), puis la famille (RPG, equipement vanilla enchante, minerais), puis l'objet. */
    static ItemStack tirage(Rarete r, RandomSource hasard, Map<Rarete, List<Item>> objets, net.minecraft.core.RegistryAccess registres) {
        List<Item> liste = objets.get(r);
        int famille = hasard.nextInt(100);
        if (famille < ButinVanilla.PART_RPG && !liste.isEmpty()) {
            return new ItemStack(liste.get(hasard.nextInt(liste.size())));
        } else if (famille < ButinVanilla.PART_RPG + ButinVanilla.PART_EQUIPEMENT) {
            return ButinVanilla.equipement(r, hasard, registres);
        }
        return ButinVanilla.minerai(r, hasard);
    }

    /** Tire OBJETS objets pour ce joueur (chacun son tirage), les lui donne, note qu'il est servi, ouvre le couvercle et montre la roue. */
    public static List<ItemStack> ouvrir(ServerPlayer joueur, BaseContainerBlockEntity coffre, RandomSource hasard, Map<Rarete, List<Item>> objets) {
        var registres = joueur.serverLevel().registryAccess();
        List<ItemStack> gagnes = new ArrayList<>();
        List<ItemStack> montres = new ArrayList<>();
        for (int k = 0; k < OBJETS; k++) {
            Rarete r = ButinLogique.disponible(ButinLogique.rarete(hasard.nextInt(100)), i -> true);
            ItemStack o = tirage(r, hasard, objets, registres);
            gagnes.add(o);
            montres.add(ButinVanilla.marquer(o, r));
        }
        noterServi(joueur, coffre, "butin");

        // La bande de la roue : chaque objet possible, du poids de sa rarete et de sa famille (les cases vanilla sont enchantees pour l'oeil).
        List<ItemStackEntry> roue = new ArrayList<>();
        for (Rarete q : ButinLogique.RARETES) {
            List<Item> rpg = objets.get(q);
            List<Item> equipement = ButinVanilla.EQUIPEMENT.get(q);
            List<ButinVanilla.Lot> lots = ButinVanilla.MINERAIS.get(q);
            for (Item o : rpg) {
                roue.add(new ItemStackEntry(ButinVanilla.marquer(new ItemStack(o), q), poids(q, ButinVanilla.PART_RPG, rpg.size())));
            }
            for (Item o : equipement) {
                ItemStack montre = ButinVanilla.enchanter(new ItemStack(o), q, hasard, registres);
                roue.add(new ItemStackEntry(ButinVanilla.marquer(montre, q), poids(q, ButinVanilla.PART_EQUIPEMENT, equipement.size())));
            }
            for (ButinVanilla.Lot l : lots) {
                ItemStack montre = new ItemStack(l.objet(), l.min() + hasard.nextInt(l.max() - l.min() + 1));
                roue.add(new ItemStackEntry(ButinVanilla.marquer(montre, q), poids(q, ButinVanilla.PART_MINERAIS, lots.size())));
            }
        }
        PacketDistributor.sendToPlayer(joueur, new OpenGachaScreenPayload(Optional.of(ButinRoue.TYPE), List.of(), roue, montres));

        // Rien dans l'inventaire avant que la ligne s'arrete ; fermer la roue ne change rien (le serveur livre a l'heure), une deconnexion
        // ou l'arret du serveur livre tout de suite ce qui reste. Chaque objet n'est livre qu'une fois (retire de la liste en le donnant).
        for (int k = 0; k < gagnes.size(); k++) {
            LIVRAISONS.add(new Livraison(joueur, gagnes.get(k).copy(), ButinLogique.tickLivraison(k)));
        }
        joueur.containerMenu.broadcastChanges();
        BlockPos pos = coffre.getBlockPos().immutable();
        ServerLevel niveau = joueur.serverLevel();
        Trouvaille.couvercle(niveau, pos, true);
        niveau.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.6F, 1.0F);
        OUVERTS.put(pos, 50);
        PROTEGES.put(joueur.getUUID(), PROTECTION);
        ButinDisparition.apresLaRoue(joueur, pos);
        NIVEAUX.put(pos, niveau);
        return gagnes;
    }

    /** Poids d'une case de la roue : la chance de sa rarete, la part de sa famille, partagees entre les objets de la famille. */
    static int poids(Rarete r, int part, int n) {
        return Math.max(1, Math.round(r.chances * 10.0F * part / Math.max(1, n)));
    }

    private static void donner(ServerPlayer joueur, ItemStack objet) {
        ItemStack donne = objet.copy();
        if (!joueur.getInventory().add(donne) && !donne.isEmpty()) {
            joueur.serverLevel().addFreshEntity(new ItemEntity(joueur.serverLevel(), joueur.getX(), joueur.getY() + 0.5, joueur.getZ(), donne));
        }
        joueur.containerMenu.broadcastChanges();
    }

    /** Les objets encore attendus par ce joueur. */
    static int enAttente(ServerPlayer joueur) {
        return (int) LIVRAISONS.stream().filter(l -> l.joueur.equals(joueur.getUUID())).count();
    }

    /** Donne tout de suite a ce joueur ce qui lui reste a recevoir (deconnexion, arret du serveur). */
    static void livrerTout(ServerPlayer joueur) {
        for (var it = LIVRAISONS.iterator(); it.hasNext();) {
            Livraison l = it.next();
            if (l.joueur.equals(joueur.getUUID())) {
                it.remove();
                donner(joueur, l.objet);
            }
        }
    }

    @SubscribeEvent
    static void depart(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent evenement) {
        if (evenement.getEntity() instanceof ServerPlayer joueur) {
            livrerTout(joueur);                     // avant la sauvegarde du joueur (l'evenement passe avant)
        }
    }

    @SubscribeEvent
    static void arretServeur(net.neoforged.neoforge.event.server.ServerStoppingEvent evenement) {
        for (ServerPlayer joueur : evenement.getServer().getPlayerList().getPlayers()) {
            livrerTout(joueur);
        }
        LIVRAISONS.clear();
    }

    static boolean protege(ServerPlayer joueur) {
        return PROTEGES.containsKey(joueur.getUUID());
    }

    @SubscribeEvent
    static void degats(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent evenement) {
        if (evenement.getEntity() instanceof ServerPlayer joueur && protege(joueur)
                && !evenement.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            evenement.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post evenement) {
        PROTEGES.replaceAll((u, reste) -> reste - 1);
        PROTEGES.values().removeIf(reste -> reste <= 0);
        for (var it = LIVRAISONS.iterator(); it.hasNext();) {
            Livraison l = it.next();
            if (--l.reste > 0) {
                continue;
            }
            ServerPlayer joueur = evenement.getServer().getPlayerList().getPlayer(l.joueur);
            if (joueur == null) {
                joueur = l.faux;
            }
            it.remove();
            if (joueur != null) {
                donner(joueur, l.objet);
            }
        }
        if (OUVERTS.isEmpty()) {
            return;
        }
        for (BlockPos pos : new ArrayList<>(OUVERTS.keySet())) {
            int reste = OUVERTS.get(pos) - 1;
            if (reste > 0) {
                OUVERTS.put(pos, reste);
                continue;
            }
            OUVERTS.remove(pos);
            ServerLevel niveau = NIVEAUX.remove(pos);
            if (niveau != null && niveau.isLoaded(pos)) {
                Trouvaille.couvercle(niveau, pos, false);
            }
        }
    }
}
