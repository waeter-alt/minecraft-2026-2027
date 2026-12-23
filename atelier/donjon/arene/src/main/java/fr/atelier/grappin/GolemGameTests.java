// [claude-build] GameTests de la mort du Gardien des Racines. La remise a zero du donjon l'enleve par /kill : il doit partir tout de suite. Dans une zone
// chargee mais endormie (personne tout pres), un corps ne finit pas de mourir, et ses cinq pieces, que @e[type=donjon:golem,distance=..150] compte encore,
// font croire a la partie suivante qu'un boss est deja la : il n'en vient plus jamais (playtest, 2026-12-23).
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class GolemGameTests {
    private GolemGameTests() {
    }

    private static Golem golem(GameTestHelper aide) {
        return aide.spawn(Grappin.GOLEM.get(), new BlockPos(1, 1, 1));
    }

    /** /kill sur ce golem seulement (d'autres tests ont le leur). */
    private static void tuerParCommande(GameTestHelper aide, Golem golem) {
        var serveur = aide.getLevel().getServer();
        serveur.getCommands().performPrefixedCommand(serveur.createCommandSourceStack().withSuppressedOutput().withPermission(4), "kill " + golem.getStringUUID());
    }

    /** Ce que @e[type=donjon:golem,distance=..150] compte de ce golem : les vivants de son type, ses pieces comprises (le donjon s'en sert pour savoir
     *  si un boss est deja la). Ses pieces ne le rejoignent qu'a son premier tick. */
    private static long comptes(GameTestHelper aide, Golem golem) {
        return aide.getLevel().getEntities(EntityTypeTest.forClass(Entity.class), golem.getBoundingBox().inflate(40),
                e -> e.isAlive() && (e == golem || e instanceof GolemPiece piece && piece.getParent() == golem)).size();
    }

    /** Le coup fatal d'un combat : il commence a mourir, son corps reste le temps de s'effondrer. */
    private static void vaincre(Golem golem) {
        golem.hurt(golem.damageSources().genericKill(), Float.MAX_VALUE);
    }

    @GameTest(template = "vide")
    public static void gardienTueParCommandePart(GameTestHelper aide) {
        Golem g = golem(aide);
        aide.startSequence().thenIdle(2).thenExecute(() -> {
            aide.assertTrue(comptes(aide, g) == 1 + g.getParts().length, "le Gardien vivant compte pour " + comptes(aide, g));
            tuerParCommande(aide, g);
            aide.assertTrue(g.isDeadOrDying(), "/kill n'a pas touche le Gardien");
            aide.assertTrue(comptes(aide, g) == 0, "apres /kill, " + comptes(aide, g) + " pieces du Gardien comptent encore comme un boss");
            aide.assertTrue(g.isRemoved(), "le corps du Gardien reste apres /kill");
        }).thenSucceed();
    }

    /** Une remise a zero pendant les 2 s de son effondrement. */
    @GameTest(template = "vide")
    public static void gardienMourantTueParCommandePart(GameTestHelper aide) {
        Golem g = golem(aide);
        vaincre(g);
        aide.assertTrue(g.isDeadOrDying() && !g.isRemoved(), "le Gardien vaincu n'est pas en train de mourir");
        tuerParCommande(aide, g);
        aide.assertTrue(g.isRemoved(), "/kill n'enleve pas un Gardien deja en train de mourir");
        aide.succeed();
    }

    /** Vaincu, son corps reste 2 s : une partie relancee a ce moment ne doit pas le prendre pour son boss. */
    @GameTest(template = "vide")
    public static void gardienQuiSEffondreNeComptePlus(GameTestHelper aide) {
        Golem g = golem(aide);
        aide.startSequence().thenIdle(2).thenExecute(() -> {
            vaincre(g);
            aide.assertTrue(!g.isRemoved(), "le Gardien vaincu disparait sans s'effondrer");
            aide.assertTrue(comptes(aide, g) == 0, comptes(aide, g) + " pieces du Gardien vaincu comptent encore comme un boss");
        }).thenSucceed();
    }

    @GameTest(template = "vide", timeoutTicks = 100)
    public static void gardienVaincuSEffondre(GameTestHelper aide) {
        Golem g = golem(aide);
        aide.startSequence()
                .thenIdle(2).thenExecute(() -> vaincre(g))
                .thenIdle(Golem.DUREE_MORT - 5).thenExecute(() -> aide.assertTrue(!g.isRemoved(), "le Gardien vaincu disparait sans s'effondrer"))
                .thenIdle(10).thenExecute(() -> aide.assertTrue(g.isRemoved(), "le Gardien vaincu ne disparait pas")).thenSucceed();
    }
}
