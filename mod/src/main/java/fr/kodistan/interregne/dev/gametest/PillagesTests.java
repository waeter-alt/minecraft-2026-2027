package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.commerce.EntEscorte;
import fr.kodistan.interregne.commerce.Escort;
import fr.kodistan.interregne.commerce.Pillages;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.DiplomacySyncPayload;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.ColonyGone;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Guerres;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.PrixAttaque;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Caravans plundered without a war: who may, what the escort does, what is kept of it, and the free revenge attack. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class PillagesTests
{
    private static final int CAISSES = 20;
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final AtomicLong CONTRAT = new AtomicLong(9_870_000);

    private PillagesTests()
    {
    }

    /** Three real towns out of the tutorial: one sells, one buys, one plunders; and a player without a town. */
    private record Scene(GameTestHelper helper, ServerPlayer vendeur, ServerPlayer acheteur, ServerPlayer pilleur, ServerPlayer errant,
                         IColony v, IColony a, IColony p)
    {
        static Scene de(final GameTestHelper helper)
        {
            sol(helper, Blocks.STONE);
            final int n = NEXT.incrementAndGet();
            final ServerPlayer vendeur = joueur(helper, "pil_v" + n, new BlockPos(1, 2, 1));
            final ServerPlayer acheteur = joueur(helper, "pil_a" + n, new BlockPos(1, 2, 39));
            final ServerPlayer pilleur = joueur(helper, "pil_p" + n, new BlockPos(39, 2, 39));
            final ServerPlayer errant = joueur(helper, "pil_e" + n, new BlockPos(39, 2, 1));
            final Scene scene = new Scene(helper, vendeur, acheteur, pilleur, errant, AdminTests.town(helper, vendeur, "Vendeuse " + n, new BlockPos(2, 2, 2)),
              AdminTests.town(helper, acheteur, "Acheteuse " + n, new BlockPos(2, 2, 40)), AdminTests.town(helper, pilleur, "Pilleuse " + n, new BlockPos(40, 2, 40)));
            scene.etape(() -> List.of(scene.v, scene.a, scene.p).forEach(Tutorial::exempt));
            return scene;
        }

        private static void sol(final GameTestHelper helper, final Block bloc)
        {
            for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(-20, 1, -20)), helper.absolutePos(new BlockPos(60, 1, 60))))
            {
                helper.getLevel().setBlock(pos, bloc.defaultBlockState(), Block.UPDATE_ALL);
            }
        }

        private static ServerPlayer joueur(final GameTestHelper helper, final String nom, final BlockPos rel)
        {
            final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), nom));
            final BlockPos at = helper.absolutePos(rel);
            player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            player.setGameMode(GameType.SURVIVAL);
            return player;
        }

        ServerLevel level()
        {
            return helper.getLevel();
        }

        MinecraftServer server()
        {
            return level().getServer();
        }

        long now()
        {
            return server().overworld().getGameTime();
        }

        Pillages pillages()
        {
            return Pillages.get(server());
        }

        long revanche(final IColony victime)
        {
            return pillages().revanche(victime.getID(), p.getID(), now());
        }

        BlockPos lieu()
        {
            return helper.absolutePos(new BlockPos(20, 2, 20));
        }

        /** A caravan loaded with wood, halfway, that hardly moves during the test. */
        Contract caravane(final int vendeuse, final int acheteuse, final int escorte)
        {
            final Contract contract = new Contract(CONTRAT.incrementAndGet(), vendeuse, acheteuse, Crate.BOIS.id(), CAISSES, 5);
            contract.state = Contract.TRANSIT;
            contract.left = CAISSES;
            contract.path = new long[4000];
            for (int i = 0; i < contract.path.length; i++)
            {
                contract.path[i] = helper.absolutePos(new BlockPos(18 + i / 800, 1, 20)).asLong();
            }
            contract.progress = 1500;
            contract.escort = escorte;
            contract.swordsmenLeft = Escort.swordsmen(escorte);
            contract.archersLeft = Escort.archers(escorte);
            Contracts.get(server()).all().add(contract);
            return contract;
        }

        LivingEntity mule(final Contract contract)
        {
            Contracts.get(server()).showOrHide(server(), level(), contract, true);
            EcoTests.check(helper, contract.puppet != null && level().getEntity(contract.puppet) instanceof LivingEntity, "pas de bête sur la route");
            return (LivingEntity) level().getEntity(contract.puppet);
        }

        boolean blesse(final LivingEntity cible, final ServerPlayer par, final float degats)
        {
            cible.invulnerableTime = 0;
            return cible.hurt(par.damageSources().playerAttack(par), degats);
        }

        /** Takes the contract's crates off the ground. */
        int ramasser()
        {
            int n = 0;
            for (final ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, new AABB(lieu()).inflate(12)))
            {
                n += item.getItem().getCount();
                item.discard();
            }
            return n;
        }

        void etape(final Runnable corps)
        {
            try
            {
                corps.run();
            }
            catch (final RuntimeException e)
            {
                ranger();
                throw e;
            }
        }

        void fini()
        {
            ranger();
            helper.succeed();
        }

        private void ranger()
        {
            final Contracts contracts = Contracts.get(server());
            for (final Contract contract : List.copyOf(contracts.all()))
            {
                if (contract.seller == v.getID() || contract.buyer == v.getID() || contract.buyer == a.getID())
                {
                    contracts.showOrHide(server(), level(), contract, false);
                    contracts.all().remove(contract);
                }
            }
            ramasser();
            final Wars.War war = Wars.get(server()).entre(v.getID(), p.getID());
            if (war != null)
            {
                Guerres.annuler(server(), war, "Essai.");
            }
            GuerreEssai.nettoyer(level(), v, p);
            for (final IColony ville : List.of(v, a, p))
            {
                Wars.get(server()).unshield(ville.getID());
                level().setBlock(ville.getCenter(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, level());
            }
            List.of(vendeur, acheteur, pilleur, errant).forEach(ArenaSessionTests::leave);
            sol(helper, Blocks.AIR);
        }
    }

    /** What the rule answers and what a real blow on the animal does go together, case by case; then the plunder is kept. */
    @GameTest(template = "empty", batch = "pillage_droits", timeoutTicks = 200)
    public static void quiPeutPillerEtCeQuiEstGarde(final GameTestHelper helper)
    {
        final Scene s = Scene.de(helper);
        s.etape(() -> {
            final Contract contract = s.caravane(s.v.getID(), s.a.getID(), 0);
            final LivingEntity mule = s.mule(contract);
            mule.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
            mule.setHealth(500);
            permis(s, contract, mule, "ville non alliée, sans guerre");
            refuse(s, contract, mule, s.errant, "sans ville", "Il te faut une ville");
            refuse(s, contract, mule, s.vendeur, "membre de la ville vendeuse", "à ta ville");
            refuse(s, contract, mule, s.acheteur, "membre de la ville acheteuse", "à ta ville");

            final Alliances alliances = Alliances.get(s.server());
            for (final IColony partie : List.of(s.v, s.a))
            {
                alliances.doPropose(partie.getID(), s.p.getID());
                alliances.doAccept(s.p.getID(), partie.getID());
                refuse(s, contract, mule, s.pilleur, "alliée de " + partie.getName(), "ton alliée");
                alliances.doBreak(partie.getID(), s.p.getID());
            }
            permis(s, contract, mule, "alliance rompue");

            final Wars wars = Wars.get(s.server());
            for (final IColony ville : List.of(s.v, s.a, s.p))
            {
                wars.shield(ville.getID(), s.now() + 115 * 1200);
                refuse(s, contract, mule, s.pilleur, "long bouclier de " + ville.getName(), "1 h 55.");
                wars.unshield(ville.getID());
                wars.shield(ville.getID(), s.now() + 2400);
                refuse(s, contract, mule, s.pilleur, "bouclier de " + ville.getName(), "2 min");
                wars.unshield(ville.getID());
            }
            final TutorialData tuto = TutorialData.get(s.server());
            for (final IColony ville : List.of(s.v, s.a, s.p))
            {
                tuto.setHorsTuto(Tutorial.entry(s.server(), ville), false);
                refuse(s, contract, mule, s.pilleur, "tuto de " + ville.getName(), "tutoriel");
                if (ville == s.v)
                {
                    tuto.setPasse(tuto.player(s.vendeur.getUUID()), true);
                    permis(s, contract, mule, "tuto passé par tous les membres");
                }
                Tutorial.exempt(ville);
            }

            EcoTests.check(helper, s.pillages().all().stream().noneMatch(e -> e.victime() == s.v.getID()) && s.revanche(s.v) == 0, "un coup sans mort compte déjà");
            final long avant = System.currentTimeMillis();
            s.blesse(mule, s.pilleur, 5000);
            EcoTests.check(helper, Contracts.get(s.server()).byId(contract.id) == null, "la caravane abattue roule encore");
            EcoTests.expect(helper, CAISSES, s.ramasser(), "caisses au sol");
            final String dit = ((io.netty.channel.embedded.EmbeddedChannel) s.vendeur.connection.getConnection().channel()).outboundMessages().stream()
              .filter(p -> p instanceof net.minecraft.network.protocol.game.ClientboundSystemChatPacket).map(p -> ((net.minecraft.network.protocol.game.ClientboundSystemChatPacket) p).content().getString())
              .filter(t -> t.contains("pillée")).findFirst().orElse("");
            EcoTests.check(helper, dit.contains("Ta caravane") && dit.contains("par " + s.pilleur.getGameProfile().getName() + " (" + s.p.getName() + ")")
                                     && dit.contains("Attaque " + s.p.getName() + " sans Influence pendant 1 h."), "le pillage est dit sans nom ou sans suite : " + dit);
            final List<Pillages.Pillage> gardes = s.pillages().all().stream().filter(e -> e.victime() == s.v.getID()).toList();
            EcoTests.expect(helper, 1, gardes.size(), "pillages gardés");
            final Pillages.Pillage garde = gardes.getFirst();
            EcoTests.check(helper, garde.pilleuse() == s.p.getID() && garde.joueur().equals(s.pilleur.getUUID()) && garde.nom().equals(s.pilleur.getGameProfile().getName())
                                     && garde.caisse().equals(Crate.BOIS.id()) && garde.caisses() == CAISSES && garde.instant() >= avant, "pillage mal noté : " + garde);
            EcoTests.expect(helper, Config.CARAVAN_REVENGE_SECONDS.get() * 20L, s.revanche(s.v), "droit de revanche de la vendeuse");
            EcoTests.expect(helper, 0, s.revanche(s.a), "l'acheteuse, remboursée, n'a rien perdu");

            // Purged with the town: the next one founded gets its number
            EcoTests.check(helper, s.pillages().colonyIds().containsAll(List.of(s.v.getID(), s.p.getID())), "villes du pillage inconnues de la purge");
            ColonyGone.purge(s.server(), s.p.getID(), s.p.getName());
            EcoTests.check(helper, !s.pillages().colonyIds().contains(s.p.getID()) && s.revanche(s.v) == 0, "la ville supprimée est encore nommée");
            s.fini();
        });
    }

    private static void permis(final Scene s, final Contract contract, final LivingEntity mule, final String quoi)
    {
        final String refus = Contracts.peutPiller(s.level(), s.pilleur, contract);
        EcoTests.check(s.helper, refus == null, quoi + " : refusé, " + refus);
        EcoTests.check(s.helper, s.blesse(mule, s.pilleur, 1), quoi + " : le coup ne porte pas");
    }

    private static void refuse(final Scene s, final Contract contract, final LivingEntity mule, final ServerPlayer player, final String quoi, final String mot)
    {
        final String refus = Contracts.peutPiller(s.level(), player, contract);
        EcoTests.check(s.helper, refus != null && refus.contains(mot), quoi + " : " + refus);
        EcoTests.check(s.helper, !s.blesse(mule, player, 1), quoi + " : le coup porte");
    }

    /** Who loses the goods is who was plundered; an empty cart is no plunder. */
    @GameTest(template = "empty", batch = "pillage_victime", timeoutTicks = 200)
    public static void laVictimeEstCelleQuiPerdLaMarchandise(final GameTestHelper helper)
    {
        final Scene s = Scene.de(helper);
        s.etape(() -> {
            final int v = s.v.getID();
            final Contract venteVide = s.caravane(v, Contract.IMPERIAL, 0);
            venteVide.phase = Contract.RETOUR;
            piller(s, venteVide, s.pilleur);
            final Contract achatVide = s.caravane(Contract.IMPERIAL, v, 0);
            piller(s, achatVide, s.pilleur);
            EcoTests.expect(helper, 0, s.ramasser(), "caisses d'une charrette vide");
            final Contract sansJoueur = s.caravane(v, Contract.IMPERIAL, 0);
            piller(s, sansJoueur, null);
            EcoTests.check(helper, !s.pillages().colonyIds().contains(v), "caravane vide, ou perdue sans joueur : un pillage est noté");

            final Contract achat = s.caravane(Contract.IMPERIAL, v, 0);
            achat.phase = Contract.RETOUR;
            piller(s, achat, s.pilleur);
            dernier(s, v, Crate.BOIS.id(), CAISSES, 0);
            s.pillages().forget(v);

            final Contract objets = Contracts.get(s.server()).dispatchHotelVentes(v, List.of(new ItemStack(Items.DIAMOND, 3)), new long[] {s.lieu().asLong(), s.lieu().asLong()});
            piller(s, objets, s.pilleur);
            dernier(s, v, "", 0, 1);
            final Pillages relu = Pillages.load(s.pillages().save(new CompoundTag(), s.level().registryAccess()), s.level().registryAccess());
            final ItemStack perdu = relu.all().getLast().objets().getFirst();
            EcoTests.check(helper, perdu.is(Items.DIAMOND) && perdu.getCount() == 3, "objets perdus après relecture : " + perdu);
            EcoTests.expect(helper, s.revanche(s.v), relu.revanche(v, s.p.getID(), s.now()), "droit de revanche après relecture");
            s.fini();
        });
    }

    private static void piller(final Scene s, final Contract contract, final ServerPlayer par)
    {
        Contracts.get(s.server()).plunder(s.level(), contract, s.lieu(), id -> IColonyManager.getInstance().getColonyByWorld(id, s.level()), par);
    }

    private static void dernier(final Scene s, final int victime, final String caisse, final int caisses, final int piles)
    {
        final List<Pillages.Pillage> gardes = s.pillages().all().stream().filter(e -> e.victime() == victime).toList();
        EcoTests.expect(s.helper, 1, gardes.size(), "pillages gardés");
        final Pillages.Pillage garde = gardes.getFirst();
        EcoTests.check(s.helper, garde.caisse().equals(caisse) && garde.caisses() == caisses && garde.objets().size() == piles, "pillage mal noté : " + garde);
        EcoTests.check(s.helper, s.revanche(s.v) > 0, "pas de droit de revanche");
    }

    /** The escort lets a passer-by pass, strikes back at who strikes, gives up once he is far, and attacks an enemy at war on sight. */
    @GameTest(template = "empty", batch = "pillage_escorte", timeoutTicks = 400)
    public static void lEscorteRiposteSansAttaquerUnPassant(final GameTestHelper helper)
    {
        final Scene s = Scene.de(helper);
        final Contract[] contract = new Contract[1];
        final BlockPos pres = helper.absolutePos(new BlockPos(20, 2, 26));
        s.etape(() -> {
            contract[0] = s.caravane(s.v.getID(), Contract.IMPERIAL, 1);
            s.pilleur.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            s.pilleur.setHealth(1000);
            s.pilleur.teleportTo(s.level(), pres.getX() + 0.5, pres.getY(), pres.getZ() + 0.5, 180, 0);
            s.mule(contract[0]);
        });
        helper.runAfterDelay(80, () -> s.etape(() -> {
            EcoTests.check(helper, Contracts.peutPiller(s.level(), s.pilleur, contract[0]) == null, "le passant ne peut pas piller");
            EcoTests.expect(helper, 3, contract[0].escorts.size(), "soldats de l'escorte");
            EcoTests.check(helper, engages(s, contract[0]) == 0 && s.pilleur.getHealth() == 1000, "l'escorte attaque un passant");
            EcoTests.check(helper, !s.blesse(s.mule(contract[0]), s.pilleur, 1), "la bête est touchée malgré l'escorte");
            EcoTests.expect(helper, 3, engages(s, contract[0]), "soldats qui ripostent quand on frappe la caravane");
        }));
        helper.runAfterDelay(140, () -> s.etape(() -> {
            EcoTests.check(helper, s.pilleur.getHealth() < 1000, "l'escorte ne blesse pas le pilleur");
            s.pilleur.teleportTo(s.level(), pres.getX() + 0.5, pres.getY() + 60, pres.getZ() + 0.5, 180, 0);
        }));
        helper.runAfterDelay(160, () -> s.etape(() -> {
            EcoTests.check(helper, engages(s, contract[0]) == 0 && !contract[0].engaged, "la caravane attend encore un pilleur parti");
            s.pilleur.setHealth(1000);
            GuerreEssai.ouvrir(s.server(), s.p, s.v);
            s.pilleur.teleportTo(s.level(), pres.getX() + 0.5, pres.getY(), pres.getZ() + 0.5, 180, 0);
            // Around the caravan, on the seller's land: two of its members never hurt each other, the enemy at war is hurt
            s.v.getPermissions().addPlayer(s.errant.getUUID(), s.errant.getGameProfile().getName(), s.v.getPermissions().getRankOfficer());
            final boolean pvp = s.server().isPvpAllowed();
            s.server().setPvpAllowed(true);
            try
            {
                for (final ServerPlayer membre : List.of(s.vendeur, s.errant))
                {
                    membre.teleportTo(s.level(), pres.getX() + 1.5, pres.getY(), pres.getZ() + 0.5, 180, 0);
                }
                List.of(s.vendeur, s.errant, s.pilleur).forEach(ArenaSafeZoneTests::ready);
                EcoTests.check(helper, !s.blesse(s.vendeur, s.errant, 1) && !s.blesse(s.errant, s.vendeur, 1), "deux joueurs d'une même ville se blessent autour de la caravane");
                EcoTests.check(helper, s.blesse(s.pilleur, s.vendeur, 1), "un ennemi en guerre n'est plus blessable autour de la caravane");
            }
            finally
            {
                s.server().setPvpAllowed(pvp);
            }
        }));
        helper.runAfterDelay(260, () -> s.etape(() -> {
            EcoTests.check(helper, engages(s, contract[0]) > 0, "l'escorte laisse passer un ennemi en guerre");
            Wars.get(s.server()).end(s.p.getID(), s.v.getID());
            s.fini();
        }));
    }

    private static int engages(final Scene s, final Contract contract)
    {
        int n = 0;
        for (final UUID id : contract.escorts)
        {
            n += s.level().getEntity(id) instanceof EntEscorte soldat && soldat.engaged() ? 1 : 0;
        }
        return n;
    }

    /** One free attack within the hour: shown, used up by the attack, given back by a war called off, then paid again. */
    @GameTest(template = "empty", batch = "pillage_revanche", timeoutTicks = 200)
    public static void laRevancheEstGratuiteUneFois(final GameTestHelper helper)
    {
        final Scene s = Scene.de(helper);
        s.etape(() -> {
            final int v = s.v.getID();
            final int p = s.p.getID();
            final long prix = Config.WAR_DECLARATION_COST.get();
            final long heure = Config.CARAVAN_REVENGE_SECONDS.get() * 20L;
            final var motifs = s.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN);
            final var drapeau = new net.minecraft.world.level.block.entity.BannerPatternLayers.Builder()
              .add(motifs.getOrThrow(net.minecraft.world.level.block.entity.BannerPatterns.CREEPER), net.minecraft.world.item.DyeColor.RED).build();
            s.p.setColonyFlag(drapeau);
            final var tampon = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), s.level().registryAccess());
            DiplomacySyncPayload.STREAM_CODEC.encode(tampon, synchro(s.server(), s.v));
            EcoTests.check(helper, DiplomacySyncPayload.STREAM_CODEC.decode(tampon).entries().stream().anyMatch(e -> e.id() == p && e.banniere().equals(drapeau))
                                     && tampon.readableBytes() == 0, "la bannière de l'autre ville n'arrive pas chez le joueur");
            GuerreEssai.garnison(s.level(), s.v, 2, 1);
            GuerreEssai.route(s.level(), s.v, s.p);
            Influence.remove(s.server(), v, Influence.get(s.server(), v), "essai");
            EcoTests.expect(helper, prix, PrixAttaque.pour(s.server(), v, p).influence(), "prix sans pillage");
            EcoTests.check(helper, GuerreEssai.attaquer(s.vendeur, s.v, s.p, 1, 0) != null, "attaque sans Influence ni droit");

            piller(s, s.caravane(v, Contract.IMPERIAL, 0), s.pilleur);
            EcoTests.expect(helper, 0, PrixAttaque.pour(s.server(), v, p).influence(), "prix de la revanche");
            EcoTests.expect(helper, prix, PrixAttaque.pour(s.server(), p, v).influence(), "prix du pilleur");
            EcoTests.expect(helper, heure / 20, synchro(s), "secondes de revanche à l'écran");
            EcoTests.expect(helper, 0, s.pillages().revanche(v, p, s.now() + heure), "droit au bout de l'heure");

            EcoTests.check(helper, GuerreEssai.attaquer(s.vendeur, s.v, s.p, 1, 0) == null, "revanche refusée");
            EcoTests.expect(helper, 0, s.revanche(s.v), "droit après l'attaque");
            EcoTests.expect(helper, 0, synchro(s), "secondes à l'écran pendant la guerre");
            final Wars.War war = Wars.get(s.server()).war(v, p);
            EcoTests.expect(helper, heure, war.revanche(), "temps restant retenu par la guerre");
            EcoTests.expect(helper, 0, war.influence(), "Influence retenue par la guerre");
            Guerres.annuler(s.server(), war, "Essai.");
            EcoTests.expect(helper, heure, s.revanche(s.v), "droit rendu");
            EcoTests.expect(helper, 0, Influence.get(s.server(), v), "Influence créée par l'annulation");

            s.pillages().slideGameTime(600);
            EcoTests.expect(helper, heure + 600, s.revanche(s.v), "droit après 30 s de pause");

            EcoTests.check(helper, GuerreEssai.attaquer(s.vendeur, s.v, s.p, 1, 0) == null, "revanche rendue puis refusée");
            EcoTests.check(helper, Diplomacy.apply(s.vendeur, s.v, s.p, DiplomacyActionPayload.SE_RENDRE) == null, "reddition refusée");
            EcoTests.expect(helper, prix, PrixAttaque.pour(s.server(), v, p).influence(), "prix après la revanche");
            EcoTests.check(helper, GuerreEssai.attaquer(s.vendeur, s.v, s.p, 1, 0) != null, "seconde attaque gratuite");

            s.pillages().accorder(v, p, s.now());
            EcoTests.expect(helper, prix, PrixAttaque.pour(s.server(), v, p).influence(), "prix une fois l'heure passée");
            // The page showed a free attack, the hour ran out since
            Influence.add(s.server(), v, prix, "essai");
            final String refus = Guerres.attaquer(s.vendeur, s.v, s.p, 1, 0, 0, 0);
            EcoTests.check(helper, refus != null && refus.contains("prix") && Influence.get(s.server(), v) == prix, "droit expiré sous les yeux : " + refus);
            s.fini();
        });
    }

    /** What the page of the plundered town shows for the plunderer. */
    private static long synchro(final Scene s)
    {
        return synchro(s.server(), s.v).entries().stream().filter(e -> e.id() == s.p.getID()).findFirst().orElseThrow().revancheSecondes();
    }

    /** What the players of this town receive. */
    static DiplomacySyncPayload synchro(final MinecraftServer server, final IColony ville)
    {
        try
        {
            final var methode = Alliances.class.getDeclaredMethod("syncOf", MinecraftServer.class, IColony.class, ServerLevel.class);
            methode.setAccessible(true);
            return (DiplomacySyncPayload) methode.invoke(null, server, ville, server.overworld());
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
