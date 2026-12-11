package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaHud;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.ArenaZoneBonuses;
import fr.kodistan.interregne.arena.gimmick.AbyssesGimmick;
import fr.kodistan.interregne.arena.gimmick.ArenaGimmick;
import fr.kodistan.interregne.arena.gimmick.CroissantGimmick;
import fr.kodistan.interregne.arena.gimmick.FeuGimmick;
import fr.kodistan.interregne.arena.gimmick.Gimmicks;
import fr.kodistan.interregne.arena.gimmick.JungleGimmick;
import fr.kodistan.interregne.arena.gimmick.JungleParts;
import fr.kodistan.interregne.arena.gimmick.PiegeGimmick;
import fr.kodistan.interregne.arena.gimmick.PortesGimmick;
import fr.kodistan.interregne.arena.gimmick.TenebresGimmick;
import fr.kodistan.interregne.arena.gimmick.TenebresParts;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Every capturable objective of the 7 arenas pays Influence and a bonus one feels (docs/oneshot/arenes-retours-2-conception.md,
 * 6.4): two players of two colonies, the taker captures by the same way as {@code /arene dev objectif <id> capturer};
 * the taker earns Influence (> 0, the rival present and active), the rival nothing, and the taker has the bonus: a line
 * in the HUD and/or the expected effect. Each line {@code [GameTest] zone …} of the log gives the report's table.
 * <p>
 * The arenas run on Les Portes, open without being placed (ArenaSessionTests), with a layout of the test's own carrying
 * the gimmick and its objective, as the gimmick tests do.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaZoneRewardTests
{
    private static final String ARENA = "portes";
    private static final int Y = 100;
    private static final int JOINED = 80;
    private static final BlockPos AT = new BlockPos(-30, Y, -30);
    private static final BlockPos FROM = new BlockPos(-44, Y - 1, -44);
    private static final BlockPos TO = new BlockPos(-16, Y + 10, -16);
    private static final Map<UUID, IColony> COLONIES = new ConcurrentHashMap<>();

    private ArenaZoneRewardTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // One test per objective

    @GameTest(template = "empty", batch = "arene_zone_abysses", timeoutTicks = 400)
    public static void theAbyssesHeartPaysAndGivesTheFavour(final GameTestHelper helper)
    {
        final JsonObject data = gimmickData(AbyssesGimmick.TYPE);
        data.add("maelstrom", xyz(AT.above(8)));
        data.add("coeur", xyz(AT));
        data.addProperty("rayonMaelstrom", 25);
        final JsonArray currents = new JsonArray();
        final JsonObject current = new JsonObject();
        current.add("de", xyz(new BlockPos(-42, Y, -20)));
        current.add("a", xyz(new BlockPos(-18, Y, -20)));
        current.addProperty("vitesse", 1.5);
        currents.add(current);
        data.add("courants", currents);
        run(helper, layout(AbyssesGimmick.TYPE, data, zone(AbyssesGimmick.HEART)), AbyssesGimmick.HEART, setup -> {
            setup.expectHud(ArenaZoneBonuses.HEART);
            setup.expectEffect(MobEffects.CONDUIT_POWER);
            setup.expectEffect(MobEffects.DOLPHINS_GRACE);
            // a real arena death: the Favour goes with its effects, its HUD line (and the client's open fog) as well
            setup.dieThenRespawn(() -> {
                helper.assertFalse(setup.inHud(ArenaZoneBonuses.HEART), "la Faveur du Cœur survit à la mort dans le HUD : "
                  + ArenaHud.state(setup.taker).bonuses());
                setup.done("Faveur du Cœur : Puissance de conduit + Grâce du dauphin + brouillard ouvert (retirée à la mort)");
            });
        });
    }

    @GameTest(template = "empty", batch = "arene_zone_feu", timeoutTicks = 400)
    public static void theForgePaysAndGivesTheMoltenBlade(final GameTestHelper helper)
    {
        final JsonObject data = gimmickData(FeuGimmick.TYPE);
        data.add("volcan", xyz(AT.above(10)));
        data.add("lits", new JsonArray());
        data.add("cheminees", new JsonArray());
        data.addProperty("forge", FeuGimmick.DEFAULT_FORGE);
        run(helper, layout(FeuGimmick.TYPE, data, zone(FeuGimmick.DEFAULT_FORGE)), FeuGimmick.DEFAULT_FORGE, setup -> {
            setup.expectHud(FeuGimmick.HUD_BONUS);
            helper.assertTrue(FeuGimmick.INSTANCE.isMolten(setup.taker), "pas de Lame en fusion après la Forge");
            setup.done("Forge ardente : Lame en fusion + marche sur la lave");
        });
    }

    @GameTest(template = "empty", batch = "arene_zone_glace", timeoutTicks = 400)
    public static void theTowerFirePaysAndWarms(final GameTestHelper helper)
    {
        final JsonObject data = gimmickData(CroissantGimmick.TYPE);
        data.add("braseros", new JsonArray());
        data.add("feu", new JsonArray());
        data.addProperty("objectif", CroissantGimmick.DEFAULT_OBJECTIVE);
        data.addProperty("rayon", 5);
        run(helper, layout(CroissantGimmick.TYPE, data, zone(CroissantGimmick.DEFAULT_OBJECTIVE)), CroissantGimmick.DEFAULT_OBJECTIVE, setup -> {
            setup.expectHud(ArenaZoneBonuses.WARMTH);
            helper.assertTrue(CroissantGimmick.INSTANCE.isWarm(setup.taker), "le preneur du Feu de la tour n'a pas chaud");
            // a real arena death wipes the zone bonus lines, the camp's warmth runs on: the line comes back with its time left
            setup.dieThenRespawn(() -> {
                helper.assertFalse(setup.inHud(ArenaZoneBonuses.WARMTH), "la ligne Chaleur survit à la mort : "
                  + ArenaHud.state(setup.taker).bonuses());
                for (int i = 0; i < 20 && !setup.inHud(ArenaZoneBonuses.WARMTH); i++)
                {
                    CroissantGimmick.INSTANCE.tick(setup.level, setup.arena, setup.layout, List.of(setup.taker, setup.rival));
                }
                setup.expectHud(ArenaZoneBonuses.WARMTH);
                helper.assertTrue(CroissantGimmick.INSTANCE.isWarm(setup.taker), "le camp n'a plus chaud après la mort du preneur");
                setup.done("Chaleur 30 s pour le camp (plus de gel), rendue après une mort");
            });
        });
    }

    @GameTest(template = "empty", batch = "arene_zone_piege", timeoutTicks = 400)
    public static void theCorePaysAndOverloads(final GameTestHelper helper)
    {
        final JsonObject data = gimmickData("piege");
        data.add("pieges", new JsonArray());
        run(helper, layout("piege", data, zone("noyau")), "noyau", setup -> {
            setup.expectHud(ArenaZoneBonuses.OVERLOAD);
            setup.done("Surcharge : pièges contre l'ennemi + immunité aux pièges");
        });
    }

    @GameTest(template = "empty", batch = "arene_zone_jungle", timeoutTicks = 400)
    public static void theRelicPaysAndKeepsTheBlessing(final GameTestHelper helper)
    {
        final ResourceLocation glider = BuiltInRegistries.ITEM.containsKey(JungleGimmick.DEFAULT_GLIDER) ? JungleGimmick.DEFAULT_GLIDER
          : ResourceLocation.withDefaultNamespace("elytra");
        final JsonObject data = gimmickData("jungle");
        data.addProperty("orageMinY", 0);
        data.addProperty("paravoile", glider.toString());
        data.addProperty("relique", "relique");
        data.addProperty("grappin", "minecraft:ender_pearl");
        run(helper, layout("jungle", data, carrier("relique", JungleParts.RELIC.get(), true)), "relique", setup -> {
            setup.expectHud(ArenaZoneBonuses.BLESSING);
            // The relic is no longer carried: a tick of the gimmick still leaves the Blessing on
            JungleGimmick.INSTANCE.tick(setup.level, setup.arena, setup.layout, ArenaTargets.fighters(setup.level, setup.arena));
            helper.assertTrue(JungleGimmick.INSTANCE.isBlessed(setup.taker), "la Bénédiction tombe dès la prise de la relique");
            setup.done("Bénédiction prolongée 10 s (vitesse, saut, régénération)");
        });
    }

    @GameTest(template = "empty", batch = "arene_zone_tenebres", timeoutTicks = 400)
    public static void theFlamePaysAndGivesSight(final GameTestHelper helper)
    {
        final JsonObject data = gimmickData("tenebres");
        data.add("capteurs", new JsonArray());
        run(helper, layout("tenebres", data, carrier(TenebresGimmick.FLAME, TenebresParts.FLAME_ITEM.get(), false)), TenebresGimmick.FLAME, setup -> {
            setup.expectHud(ArenaZoneBonuses.FLAME);
            setup.expectEffect(MobEffects.NIGHT_VISION);
            setup.done("Vision nocturne 20 s, sans Obscurité");
        });
    }

    @GameTest(template = "empty", batch = "arene_zone_portes", timeoutTicks = 400)
    public static void theGoldenDoorPaysAndThrows(final GameTestHelper helper)
    {
        final BlockPos door = new BlockPos(-30, Y, -36);
        final JsonObject data = gimmickData(PortesGimmick.TYPE);
        final JsonArray doors = new JsonArray();
        final JsonObject golden = new JsonObject();
        golden.add("pos", xyz(door));
        golden.add("saut", xyz(new BlockPos(-30, Y, -22)));
        final JsonArray frame = new JsonArray();
        for (int y = 0; y < 4; y++)
        {
            frame.add(xyz(door.offset(-2, y, 0)));
            frame.add(xyz(door.offset(2, y, 0)));
        }
        golden.add("cadre", frame);
        doors.add(golden);
        data.add("portesDorees", doors);
        data.addProperty("apogeePorte", 4);
        final JsonObject options = new JsonObject();
        options.addProperty("id", PortesGimmick.DOOR);
        options.addProperty("type", ArenaObjectives.DOOR);
        options.addProperty("premiere", 1);
        options.addProperty("duree", 30);
        options.addProperty("rayon", 1.5);
        options.addProperty("hauteur", 3);
        final ArenaLayout.Objective objective = new ArenaLayout.Objective(PortesGimmick.DOOR, ArenaObjectives.DOOR, List.of(door), 0, options);
        run(helper, layout(PortesGimmick.TYPE, data, objective), PortesGimmick.DOOR, setup -> {
            setup.expectEffect(MobEffects.MOVEMENT_SPEED);
            setup.done("saut de la Porte dorée + Vitesse II 8 s");
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up

    private static JsonObject gimmickData(final String type)
    {
        final JsonObject data = new JsonObject();
        data.addProperty("type", type);
        return data;
    }

    private static ArenaLayout layout(final String type, final JsonObject data, final ArenaLayout.Objective objective)
    {
        return new ArenaLayout(List.of(), List.of(), List.of(), new ArenaLayout.Gimmick(type, data), List.of(objective), List.of());
    }

    private static ArenaLayout.Objective zone(final String id)
    {
        final JsonObject options = new JsonObject();
        options.addProperty("id", id);
        options.addProperty("type", ArenaObjectives.ZONE);
        options.addProperty("rayon", 4);
        options.addProperty("hauteur", 4);
        return new ArenaLayout.Objective(id, ArenaObjectives.ZONE, List.of(AT), 0, options);
    }

    private static ArenaLayout.Objective carrier(final String id, final Item item, final boolean atStart)
    {
        final JsonObject options = new JsonObject();
        options.addProperty("id", id);
        options.addProperty("type", ArenaObjectives.CARRIER);
        options.addProperty("objet", BuiltInRegistries.ITEM.getKey(item).toString());
        options.addProperty("auDepart", atStart);
        return new ArenaLayout.Objective(id, ArenaObjectives.CARRIER, List.of(AT), 0, options);
    }

    private static JsonArray xyz(final BlockPos pos)
    {
        final JsonArray a = new JsonArray();
        a.add(pos.getX());
        a.add(pos.getY());
        a.add(pos.getZ());
        return a;
    }

    private static ServerPlayer fighter(final GameTestHelper helper, final int colony)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Rank officer = new Rank(IPermissions.OFFICER_RANK_ID, "Officier", false, true);
        officer.setColonyManager(true);
        COLONIES.put(player.getUUID(), ArenaSessionTests.colony(colony, officer));
        ArenaSessionTests.enter(helper, player);
        return player;
    }

    private static final class Setup
    {
        final GameTestHelper helper;
        final ServerLevel level;
        final ArenaDefinition arena;
        final ArenaLayout layout;
        final String objective;
        ServerPlayer taker;
        ServerPlayer rival;

        Setup(final GameTestHelper helper, final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String objective)
        {
            this.helper = helper;
            this.level = level;
            this.arena = arena;
            this.layout = layout;
            this.objective = objective;
        }

        void stand(final ServerPlayer player, final BlockPos at)
        {
            player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        }

        boolean inHud(final String type)
        {
            for (final ArenaStatePayload.Bonus bonus : ArenaHud.state(taker).bonuses())
            {
                if (type.equals(bonus.type()) && bonus.ticks() > 0)
                {
                    return true;
                }
            }
            return false;
        }

        void expectHud(final String type)
        {
            helper.assertTrue(inHud(type), objective + " : pas de ligne « " + type + " » dans le HUD du preneur, lignes : "
              + ArenaHud.state(taker).bonuses());
        }

        void expectEffect(final Holder<MobEffect> effect)
        {
            helper.assertTrue(taker.hasEffect(effect), objective + " : pas d'effet " + effect.getRegisteredName() + " sur le preneur");
        }

        /** The taker dies an arena death (ArenaDeath.die, its hooks), then {@code after} once respawned. */
        void dieThenRespawn(final Runnable after)
        {
            taker.invulnerableTime = 0;
            taker.hurt(taker.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(ArenaDeath.isDead(taker), objective + " : pas en mort d'arène");
            helper.runAfterDelay(Config.ARENA_RESPAWN_SECONDS.get() * 20 + 10, () -> ArenaPickupTests.step(this::cleanup, () -> {
                helper.assertFalse(ArenaDeath.isDead(taker), objective + " : pas réapparu");
                after.run();
            }));
        }

        /** The Influence checked, the line of the report's table written, everything put back, the test passed. */
        void done(final String bonus)
        {
            final long earned = ArenaScoring.stats(taker).influence();
            helper.assertTrue(earned > 0, objective + " : la prise ne paie aucune Influence");
            helper.assertTrue(ArenaScoring.stats(rival).influence() == 0, objective + " : le rival est payé");
            InterregneMod.LOGGER.info("[GameTest] zone {} ({}) -> Influence {} -> bonus {} ; HUD : {}", objective, layout.gimmick().type(), earned, bonus,
              ArenaHud.state(taker).bonuses().stream().map(ArenaStatePayload.Bonus::type).toList());
            cleanup();
            helper.succeed();
        }

        void cleanup()
        {
            final ArenaGimmick gimmick = Gimmicks.of(layout);
            if (gimmick != null)
            {
                gimmick.onClose(level, arena, layout);
            }
            FeuGimmick.INSTANCE.resetForTest(level);
            PiegeGimmick.INSTANCE.resetForTest(level);
            CroissantGimmick.INSTANCE.resetForTest();
            JungleGimmick.INSTANCE.resetForTest();
            TenebresGimmick.INSTANCE.resetForTest();
            PortesGimmick.INSTANCE.resetForTest();
            ArenaLayouts.clearOverride(ARENA);
            ArenaObjectives.resetForTest(level);
            ArenaObjectives.manualForTest(false);
            ArenaCamps.setResolver(null);
            for (final ServerPlayer player : new ServerPlayer[] {taker, rival})
            {
                if (player != null)
                {
                    ArenaZoneBonuses.clear(player);
                    player.removeAllEffects();
                    COLONIES.remove(player.getUUID());
                    ArenaSessions.exit(player, true);
                    ArenaSessionTests.leave(player);
                }
            }
            ArenaPickupTests.clear(level, FROM, TO);
            forceChunks(level, false);
        }
    }

    /**
     * The layout on Les Portes, a floor, the taker (colony 1) at the objective and the rival (colony 2) far from it;
     * then the capture, and {@code checks} on the bonus.
     */
    private static void run(final GameTestHelper helper, final ArenaLayout layout, final String objective, final Consumer<Setup> checks)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        ArenaScoring.reset();
        ArenaCamps.setResolver(player -> COLONIES.get(player.getUUID()));
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        ArenaObjectives.manualForTest(true);
        ArenaLayouts.override(ARENA, layout);
        ArenaObjectives.resetForTest(level);
        final Setup setup = new Setup(helper, level, arena, layout, objective);
        forceChunks(level, true);
        ArenaPickupTests.whenLoaded(helper, level, AT, 200, () -> ArenaPickupTests.step(setup::cleanup, () -> {
            ArenaPickupTests.clear(level, new BlockPos(FROM.getX(), Y, FROM.getZ()), TO);
            ArenaPickupTests.floor(level, FROM, new BlockPos(TO.getX(), Y - 1, TO.getZ()));
            setup.taker = fighter(helper, 1);
            setup.rival = fighter(helper, 2);
            setup.stand(setup.taker, new BlockPos(-18, Y, -18));
            setup.stand(setup.rival, new BlockPos(-17, Y, -18));
            helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                ArenaObjectives.tickForTest(level, arena, 1);
                setup.stand(setup.taker, AT);
                setup.stand(setup.rival, new BlockPos(-18, Y, -18));
                helper.assertTrue(ArenaScoring.stats(setup.taker).influence() == 0, objective + " : de l'Influence avant la prise");
                helper.assertTrue(ArenaObjectives.trigger(level, arena, objective, setup.taker), objective + " : pas d'objectif de ce nom");
                checks.accept(setup);
            }));
        }));
    }

    private static void forceChunks(final ServerLevel level, final boolean forced)
    {
        for (int x = FROM.getX() >> 4; x <= TO.getX() >> 4; x++)
        {
            for (int z = FROM.getZ() >> 4; z <= TO.getZ() >> 4; z++)
            {
                level.setChunkForced(x, z, forced);
            }
        }
    }
}
