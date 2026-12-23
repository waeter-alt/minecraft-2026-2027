package fr.kodistan.interregne;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public final class Config
{
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static
    {
        BUILDER.push("instantBuild");
    }

    public static final ModConfigSpec.BooleanValue INSTANT_BUILD = BUILDER
      .comment("Replace MineColonies builders: build and upgrade orders are paid and placed directly")
      .define("enabled", true);

    public static final ModConfigSpec.IntValue COST_PER_LEVEL = BUILDER
      .comment("Cost of a building order in Couronnes, multiplied by the target level")
      .defineInRange("costPerLevel", 8, 0, 4096);

    public static final ModConfigSpec.IntValue REPAIR_COST = BUILDER
      .comment("Flat cost of a repair order")
      .defineInRange("repairCost", 4, 0, 4096);

    public static final ModConfigSpec.IntValue DECORATION_COST = BUILDER
      .comment("Flat cost of a decoration order (walls, roads, ...)")
      .defineInRange("decorationCost", 4, 0, 4096);

    public static final ModConfigSpec.IntValue PATH_COST_PER_BLOCK = BUILDER
      .comment("Couronnes per block of length of a path traced by hand in the build mode (three blocks wide)")
      .defineInRange("pathCostPerBlock", 1, 0, 4096);

    public static final ModConfigSpec.IntValue MIN_BUILD_SECONDS = BUILDER
      .comment("Construction time of a level 1 building, a repair or a decoration, whatever its size")
      .defineInRange("minBuildSeconds", 30, 1, 600);

    public static final ModConfigSpec.IntValue MAX_BUILD_SECONDS = BUILDER
      .comment("Construction time of a max level (5) upgrade; levels in between scale linearly")
      .defineInRange("maxBuildSeconds", 120, 1, 1800);

    public static final ModConfigSpec.IntValue FLYING_SHARE = BUILDER
      .comment("One placed block out of this many flies into place (0 disables flying blocks)")
      .defineInRange("flyingShare", 6, 0, 1000);

    public static final ModConfigSpec.IntValue MAX_FLYING = BUILDER
      .comment("Maximum flying blocks in the air at once, per construction site")
      .defineInRange("maxFlying", 24, 0, 256);

    public static final ModConfigSpec.IntValue DEMOLITION_COST = BUILDER
      .comment("Flat cost of demolishing a building")
      .defineInRange("demolitionCost", 0, 0, 4096);

    public static final ModConfigSpec.IntValue DEMOLITION_SECONDS = BUILDER
      .comment("How long a demolition takes, whatever the building's size")
      .defineInRange("demolitionSeconds", 20, 1, 600);

    static
    {
        BUILDER.pop();
        BUILDER.push("citizens");
    }

    public static final ModConfigSpec.BooleanValue UNBREAKABLE_TOOLS = BUILDER
      .comment("Citizens' tools and weapons never lose durability")
      .define("unbreakableTools", true);

    public static final ModConfigSpec.BooleanValue UNBREAKABLE_ARMOR = BUILDER
      .comment("Citizens' armor (guards) never loses durability")
      .define("unbreakableArmor", true);

    public static final ModConfigSpec.BooleanValue AUTO_TOOLS = BUILDER
      .comment("Workers receive the best tool their building allows when they need one, upgraded with the building")
      .define("autoTools", true);

    public static final ModConfigSpec.BooleanValue CITIZEN_ITEM_ALLOWLIST = BUILDER
      .comment("Citizens refuse any item whose mod is not in citizenItemNamespaces (a modded class-mod armor given to a citizen froze the 2025 server for hours)")
      .define("citizenItemAllowlist", true);

    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> CITIZEN_ITEM_NAMESPACES = BUILDER
      .comment("Mods whose items citizens may carry and wear")
      .defineListAllowEmpty("citizenItemNamespaces", java.util.List.of("minecraft", "minecolonies", "structurize", "domum_ornamentum", "interregne"), () -> "minecraft", o -> o instanceof String);

    public static final ModConfigSpec.DoubleValue HUNGRY_SLOWDOWN = BUILDER
      .comment("Hungry citizens (saturation under 6, the limit the Intendance feeds at) work and produce this many times slower")
      .defineInRange("hungrySlowdown", 2.0, 1.0, 10.0);

    public static final ModConfigSpec.DoubleValue STARVING_SLOWDOWN = BUILDER
      .comment("Starving citizens (saturation 0) work and produce this many times slower, instead of the hungry slowdown")
      .defineInRange("starvingSlowdown", 4.0, 1.0, 10.0);

    public static final ModConfigSpec.DoubleValue SICK_SLOWDOWN = BUILDER
      .comment("Sick citizens keep working, this many times slower, until the Intendance cures them; multiplies with hunger")
      .defineInRange("sickSlowdown", 3.0, 1.0, 10.0);

    public static final ModConfigSpec.IntValue IMMIGRATION_SECONDS = BUILDER
      .comment("An adult settler moves into a town with a free bed every this many seconds (0 disables; children are still born as usual)")
      .defineInRange("immigrationSeconds", 180, 0, 86400);

    static
    {
        BUILDER.pop();
        BUILDER.push("production");
    }

    public static final ModConfigSpec.DoubleValue OUTPUT_PER_LEVEL = BUILDER
      .comment("Raw producers' output multiplier gained per building level: 0.5 gives x1.5 at level 1 up to x3.5 at level 5")
      .defineInRange("outputPerLevel", 0.5, 0.0, 10.0);

    public static final ModConfigSpec.DoubleValue MAX_SPEED = BUILDER
      .comment("Work speed multiplier at level 5 (level 1 works at normal speed); applies to every worker except guards")
      .defineInRange("maxSpeed", 1.5, 1.0, 4.0);

    public static final ModConfigSpec.DoubleValue HAPPINESS_FOR_FULL_BONUS = BUILDER
      .comment("Workers at or above this happiness (0-10) get the full output bonus; below it the bonus shrinks, down to 30%")
      .defineInRange("happinessForFullBonus", 7.0, 0.0, 10.0);

    static
    {
        BUILDER.pop();
        BUILDER.push("intendance");
    }

    public static final ModConfigSpec.BooleanValue INTENDANCE = BUILDER
      .comment("Requests nobody in the town can fill are bought automatically from the town hall treasury after a grace period (off: players settle them from the town hall's Intendance page)")
      .define("enabled", false);

    public static final ModConfigSpec.DoubleValue INTENDANCE_MARKUP = BUILDER
      .comment("The Intendance's supplies cost this many times the automatic purchase price: building the right hut stays cheaper")
      .defineInRange("markup", 2.0, 1.0, 100.0);

    public static final ModConfigSpec.IntValue INTENDANCE_CURE_COST = BUILDER
      .comment("Couronnes the Intendance charges to cure one sick citizen")
      .defineInRange("cureCost", 20, 0, 100_000);

    public static final ModConfigSpec.IntValue INTENDANCE_MEAL_COST = BUILDER
      .comment("Couronnes the Intendance charges to feed one hungry citizen")
      .defineInRange("mealCost", 3, 0, 100_000);

    public static final ModConfigSpec.IntValue INTENDANCE_CROWNS_PER_INFLUENCE = BUILDER
      .comment("Settling with the Intendance also costs the town one Influence per this many Couronnes (at least one)")
      .defineInRange("crownsPerInfluence", 10, 1, 100_000);

    public static final ModConfigSpec.IntValue GRACE_SECONDS = BUILDER
      .comment("Grace period before the Intendance buys a request, leaving players time to supply it themselves")
      .defineInRange("graceSeconds", 300, 0, 86400);

    public static final ModConfigSpec.IntValue ITEMS_PER_CROWN = BUILDER
      .comment("Items the Intendance buys for one Couronne; every purchase costs at least one")
      .defineInRange("itemsPerCrown", 16, 1, 4096);

    static
    {
        BUILDER.pop();
        BUILDER.push("warehouse");
    }

    public static final ModConfigSpec.BooleanValue MAGIC_NETWORK = BUILDER
      .comment("No couriers: deliveries and pickups move straight between the warehouse and the huts")
      .define("magicNetwork", true);

    public static final ModConfigSpec.IntValue TRANSFER_TICKS = BUILDER
      .comment("Delay before a delivery or pickup lands, in ticks (20 = 1 second)")
      .defineInRange("transferTicks", 30, 0, 1200);

    public static final ModConfigSpec.IntValue SWEEP_SECONDS = BUILDER
      .comment("Every worker hut's surplus is sent to the warehouse this often (0 disables; MineColonies alone waits days)")
      .defineInRange("sweepSeconds", 10, 0, 3600);

    public static final ModConfigSpec.IntValue CIRCLE_VIEW_DISTANCE = BUILDER
      .comment("How far away players are told of the magic network's transfers (circles above the roofs), in blocks")
      .defineInRange("circleViewDistance", 384, 32, 512);

    public static final ModConfigSpec.IntValue CIRCLES_AT_ONCE = BUILDER
      .comment("Huts of one city whose circle is open at the same time, at most (the warehouse's comes on top); every busy hut gets its turn. Only what is shown: the goods never wait (0: no circle)")
      .defineInRange("circlesAtOnce", 3, 0, 64);

    public static final ModConfigSpec.IntValue SWEEP_ITEMS_PER_LEVEL = BUILDER
      .comment("Items a hut sends to the warehouse in one trip, per building level (level 3 hut: 3 x this)")
      .defineInRange("sweepItemsPerLevel", 16, 1, 4096);

    public static final ModConfigSpec.IntValue AUTO_SORT_SECONDS = BUILDER
      .comment("The warehouse racks sort themselves this often (0 disables)")
      .defineInRange("autoSortSeconds", 60, 0, 3600);

    static
    {
        BUILDER.pop();
        BUILDER.push("intendanceAlerts");
    }

    public static final ModConfigSpec.IntValue ALERT_SECONDS = BUILDER
      .comment("A request the Intendance will not buy (strategic items) is reported to the town's players after this long")
      .defineInRange("alertSeconds", 120, 0, 86400);

    static
    {
        BUILDER.pop();
    }

    static
    {
        BUILDER.push("economy");
    }

    public static final ModConfigSpec.LongValue HEAVY_PURSE = BUILDER
      .comment("Couronnes carried from which a player is slowed down (Slowness I)")
      .defineInRange("heavyPurse", 10_000L, 1L, Long.MAX_VALUE);

    public static final ModConfigSpec.LongValue DRAGON_PURSE = BUILDER
      .comment("Couronnes carried from which a player is slowed further (Slowness II) and glows through walls")
      .defineInRange("dragonPurse", 100_000L, 1L, Long.MAX_VALUE);

    public static final ModConfigSpec.DoubleValue WITHDRAWAL_FEE = BUILDER
      .comment("Share the Imperial Bank keeps on every withdrawal (0.02 = 2%, at least one Couronne)")
      .defineInRange("withdrawalFee", 0.02, 0.0, 1.0);

    static
    {
        BUILDER.pop();
        BUILDER.push("regionalBank");
    }

    /**
     * Treasury capacity of a regional bank, by bank level (index 0 is level 1).
     */
    public static final List<ModConfigSpec.LongValue> BANK_CAPACITY = List.of(
      BUILDER.comment("Treasury capacity of a level 1 regional bank; deposits beyond it are refused").defineInRange("capacityLevel1", 10_000L, 0L, Long.MAX_VALUE),
      BUILDER.comment("Treasury capacity at level 2").defineInRange("capacityLevel2", 25_000L, 0L, Long.MAX_VALUE),
      BUILDER.comment("Treasury capacity at level 3").defineInRange("capacityLevel3", 50_000L, 0L, Long.MAX_VALUE),
      BUILDER.comment("Treasury capacity at level 4").defineInRange("capacityLevel4", 100_000L, 0L, Long.MAX_VALUE),
      BUILDER.comment("Treasury capacity at level 5").defineInRange("capacityLevel5", 250_000L, 0L, Long.MAX_VALUE));

    /**
     * Price of upgrading a regional bank to each level (index 0 is level 2).
     */
    public static final List<ModConfigSpec.LongValue> BANK_UPGRADE_COST = List.of(
      BUILDER.comment("Price of upgrading a regional bank to level 2, paid from the treasury first, then from the coins carried").defineInRange("upgradeCostLevel2", 1_000L, 0L, Long.MAX_VALUE),
      BUILDER.comment("Price of the upgrade to level 3").defineInRange("upgradeCostLevel3", 2_500L, 0L, Long.MAX_VALUE),
      BUILDER.comment("Price of the upgrade to level 4").defineInRange("upgradeCostLevel4", 5_000L, 0L, Long.MAX_VALUE),
      BUILDER.comment("Price of the upgrade to level 5").defineInRange("upgradeCostLevel5", 10_000L, 0L, Long.MAX_VALUE));

    public static final ModConfigSpec.BooleanValue VAULT_DECORATIONS = BUILDER
      .comment("The bank fills the 5x5 floor around itself with coin piles, ingots, chests and a hoard as the treasury grows")
      .define("vaultDecorations", true);

    static
    {
        BUILDER.pop();
    }

    static
    {
        BUILDER.push("death");
    }

    public static final ModConfigSpec.BooleanValue DEATH_RULE = BUILDER
      .comment("Players keep armor, hotbar and inventory on death, even with keepInventory off; items tagged interregne:drops_on_death (backpacks) always drop")
      .define("enabled", true);

    public static final ModConfigSpec.BooleanValue COINS_DROP = BUILDER
      .comment("Every Couronne carried is lost on death, whatever the cause: dropped where the player dies, destroyed in the void or in lava; never in the dimension types tagged interregne:sans_perte (arenas, dungeons)")
      .define("coinsDrop", true);

    public static final ModConfigSpec.LongValue WAR_DECLARATION_COST = BUILDER
      .comment("Influence the town that declares war on another town pays (refused if they cannot)")
      .defineInRange("warDeclarationCost", 20L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.IntValue CARAVAN_BLOCKS_PER_SECOND = BUILDER
      .comment("How fast a trade caravan walks its road, in blocks per second")
      .defineInRange("caravanBlocksPerSecond", 3, 1, 40);

    public static final ModConfigSpec.IntValue CARAVAN_SHOW_DISTANCE = BUILDER
      .comment("A caravan shows up as real animals when a player is this close (blocks); otherwise it only advances on paper")
      .defineInRange("caravanShowDistance", 96, 16, 256);

    /**
     * Price of the caravan escort by tier (index 0 is tier 1), paid by the seller at EACH contract.
     * Tier 1 is meant to hold its own against one player in basic iron gear; the top tiers against a small group.
     */
    public static final List<ModConfigSpec.LongValue> ESCORT_COST = List.of(
      BUILDER.comment("Price in Couronnes of a tier 1 escort (2 swordsmen, 1 archer), paid at every contract, refunded if the offer is withdrawn before departure").defineInRange("escortCostTier1", 150L, 0L, Long.MAX_VALUE),
      BUILDER.comment("Price of a tier 2 escort (3 swordsmen, 1 archer)").defineInRange("escortCostTier2", 400L, 0L, Long.MAX_VALUE),
      BUILDER.comment("Price of a tier 3 escort (4 swordsmen, 2 archers, diamond gear)").defineInRange("escortCostTier3", 900L, 0L, Long.MAX_VALUE),
      BUILDER.comment("Price of a tier 4 escort (5 swordsmen, 3 archers)").defineInRange("escortCostTier4", 2_000L, 0L, Long.MAX_VALUE),
      BUILDER.comment("Price of a tier 5 escort (6 swordsmen, 4 archers, netherite gear)").defineInRange("escortCostTier5", 4_500L, 0L, Long.MAX_VALUE));

    public static final List<ModConfigSpec.IntValue> ESCORT_SWORDSMEN = List.of(
      BUILDER.comment("Swordsmen in a tier 1 escort").defineInRange("escortSwordsmenTier1", 2, 0, 32),
      BUILDER.comment("Swordsmen in a tier 2 escort").defineInRange("escortSwordsmenTier2", 3, 0, 32),
      BUILDER.comment("Swordsmen in a tier 3 escort").defineInRange("escortSwordsmenTier3", 4, 0, 32),
      BUILDER.comment("Swordsmen in a tier 4 escort").defineInRange("escortSwordsmenTier4", 5, 0, 32),
      BUILDER.comment("Swordsmen in a tier 5 escort").defineInRange("escortSwordsmenTier5", 6, 0, 32));

    public static final List<ModConfigSpec.IntValue> ESCORT_ARCHERS = List.of(
      BUILDER.comment("Archers in a tier 1 escort").defineInRange("escortArchersTier1", 1, 0, 32),
      BUILDER.comment("Archers in a tier 2 escort").defineInRange("escortArchersTier2", 1, 0, 32),
      BUILDER.comment("Archers in a tier 3 escort").defineInRange("escortArchersTier3", 2, 0, 32),
      BUILDER.comment("Archers in a tier 4 escort").defineInRange("escortArchersTier4", 3, 0, 32),
      BUILDER.comment("Archers in a tier 5 escort").defineInRange("escortArchersTier5", 4, 0, 32));

    public static final ModConfigSpec.IntValue WAR_NOTICE_SECONDS = BUILDER
      .comment("Seconds between a declaration of war and the war being open (assaults allowed)")
      .defineInRange("warNoticeSeconds", 180, 0, 86400);

    public static final ModConfigSpec.IntValue SIEGE_BANNER_CAPTURE_SECONDS = BUILDER
      .comment("Seconds one lone defender needs to bring the siege banner down (2 defenders twice as fast, capped at 3)")
      .defineInRange("siegeBannerCaptureSeconds", 20, 3, 600);

    public static final ModConfigSpec.IntValue SIEGE_BANNER_RADIUS = BUILDER
      .comment("Radius in blocks of the siege banner's capture zone")
      .defineInRange("siegeBannerRadius", 6, 2, 32);

    public static final ModConfigSpec.IntValue SIEGE_BANNER_DISTANCE = BUILDER
      .comment("Blocks between the defender town's border and the siege banner, along the war road")
      .defineInRange("siegeBannerDistance", 40, 8, 200);

    public static final ModConfigSpec.IntValue ROAD_DECAY_SECONDS = BUILDER
      .comment("Seconds a road takes to vanish once the alliance it served is broken")
      .defineInRange("roadDecaySeconds", 300, 10, 86400);

    public static final ModConfigSpec.LongValue WAR_ROAD_COST = BUILDER
      .comment("Couronnes taken from the declaring town's treasury to build the war road when the two towns have no road yet (the war is refused without them)")
      .defineInRange("warRoadCost", 300L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.IntValue WAR_ROAD_SECONDS = BUILDER
      .comment("Seconds the war road takes to build; troops wait for it before marching")
      .defineInRange("warRoadSeconds", 60, 5, 3600);

    public static final ModConfigSpec.LongValue ALLIANCE_ROAD_COST = BUILDER
      .comment("Couronnes taken from a town's treasury when it traces the road to an ally from the Diplomatie tab (given back if no road can be traced). "
                 + "The road the signing of an alliance lays is free; this is the price of tracing it again when that one failed. Below the war road "
                 + "(imposed on an enemy) and the imperial road (opens the Empire's market)")
      .defineInRange("allianceRoadCost", 200L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.IntValue WAR_TRIBUTE_PERCENT = BUILDER
      .comment("Percent of its own treasury the loser pays the winner: the defender to capitulate, or the attacker when its surrender is demanded. A share rather than a fixed sum, so it hurts a young town as much as a rich one")
      .defineInRange("warTributePercent", 25, 0, 100);

    public static final ModConfigSpec.IntValue WAR_SHIELD_SECONDS = BUILDER
      .comment("Seconds a town that lost a war (town hall taken or capitulation) cannot be declared war on")
      .defineInRange("warShieldSeconds", 7200, 0, 604800);

    public static final ModConfigSpec.IntValue WAR_ASSAULT_LOCK_MINUTES = BUILDER
      .comment("Minutes of game time a defender is reserved for the town that first assaulted it: the others at war with it cannot assault it meanwhile")
      .defineInRange("warAssaultLockMinutes", 120, 0, 10080);

    public static final ModConfigSpec.IntValue WAR_IDLE_SURRENDER_HOURS = BUILDER
      .comment("Hours of game time without any assault from the attacker (counted from the end of the notice or of its last assault) after which the defender may demand its surrender")
      .defineInRange("warIdleSurrenderHours", 6, 0, 720);

    public static final ModConfigSpec.IntValue WAR_RUIN_CAPTURE_SECONDS = BUILDER
      .comment("Seconds of cumulated presence of an assault troop around a ruined town hall to take it (the war is then won)")
      .defineInRange("warRuinCaptureSeconds", 60, 1, 3600);

    public static final ModConfigSpec.LongValue WAR_LOOT_PER_BUILDING = BUILDER
      .comment("Most couronnes one fallen building moves from the defender's treasury to the attacker's")
      .defineInRange("warLootPerBuilding", 100L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.LongValue WAR_LOOT_PER_ASSAULT = BUILDER
      .comment("Most couronnes one assault can loot in total")
      .defineInRange("warLootPerAssault", 1000L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.LongValue WAR_TREASURY_RESERVE = BUILDER
      .comment("Couronnes of a defender's treasury that loot never touches")
      .defineInRange("warTreasuryReserve", 200L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.LongValue WAR_VICTORY_INFLUENCE = BUILDER
      .comment("Influence given to the winning town's owner when the enemy town hall falls or the enemy capitulates")
      .defineInRange("warVictoryInfluence", 50L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.LongValue INFLUENCE_REPELLED = BUILDER
      .comment("Influence given to the defending town's owner for each assault it repels (its troops all fell or the clock ran out; not a recall)")
      .defineInRange("influenceRepelled", 12L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.LongValue INFLUENCE_ALLY_AID = BUILDER
      .comment("Influence given to the owner of each allied town whose clan-aid contingent was at the defender when an assault was repelled")
      .defineInRange("influenceAllyAid", 12L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.LongValue INFLUENCE_ALLIANCE_SIGNED = BUILDER
      .comment("Influence given to both towns' owners the first time a pair of towns signs an alliance (never again for that pair)")
      .defineInRange("influenceAllianceSigned", 10L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.LongValue INFLUENCE_ALLIANCE_DAILY = BUILDER
      .comment("Influence given to both towns' owners for each full Minecraft day (24000 ticks) of active alliance")
      .defineInRange("influenceAllianceDaily", 1L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.IntValue ALLY_AID_MAX_TROOPS = BUILDER
      .comment("Aide de clan (provisional): most soldiers a town keeps in reserve for one ally")
      .defineInRange("allyAidMaxTroops", 10, 1, 100);

    public static final ModConfigSpec.LongValue ALLY_AID_TROOP_PRICE = BUILDER
      .comment("Aide de clan (provisional): couronnes the helper's town hall treasury pays per soldier put back into the reserve")
      .defineInRange("allyAidTroopPrice", 150L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.IntValue ALLY_AID_TROOP_LEVEL = BUILDER
      .comment("Aide de clan (provisional): troop level (1 to 5) of the contingent's soldiers")
      .defineInRange("allyAidTroopLevel", 2, 1, 5);

    static
    {
        BUILDER.pop();
        BUILDER.push("gear");
    }

    public static final ModConfigSpec.BooleanValue UNBREAKABLE_PLAYER_GEAR = BUILDER
      .comment("Players' tools, weapons and armor never break: they stop at 1 durability and become damaged (abîmé) until repaired")
      .define("neverBreaks", true);

    public static final ModConfigSpec.DoubleValue DAMAGED_STAT_PENALTY = BUILDER
      .comment("Share of attack damage, armor and armor toughness lost by a damaged item (0.5 = -50%)")
      .defineInRange("damagedStatPenalty", 0.5, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue DAMAGED_MINING_PENALTY = BUILDER
      .comment("Share of mining speed lost with a damaged tool in the main hand (0.5 = -50%)")
      .defineInRange("damagedMiningPenalty", 0.5, 0.0, 1.0);

    static
    {
        BUILDER.pop();
        BUILDER.push("safeZones");
    }

    public static final ModConfigSpec.BooleanValue SAFE_ZONES = BUILDER
      .comment("Player-vs-player damage is cancelled inside safe zones (/interregne zone sure)")
      .define("enabled", true);

    public static final ModConfigSpec.BooleanValue SAFE_ZONE_MESSAGES = BUILDER
      .comment("Show an action-bar message when a player enters or leaves a safe zone")
      .define("messages", true);

    static
    {
        BUILDER.pop();
    }

    static
    {
        BUILDER.push("regions");
    }

    public static final ModConfigSpec.IntValue CRATES_SLOWNESS_1 = BUILDER
      .comment("Crates a player can carry before being slowed down; each crate beyond adds to the slowness (see cratesPerSlowLevel)")
      .defineInRange("cratesSlowness1", 6, 0, 10_000);

    public static final ModConfigSpec.IntValue CRATES_PER_SLOW_LEVEL = BUILDER
      .comment("Crates carried beyond the free ones that add one level of Slowness (the first level comes with the first crate beyond them)")
      .defineInRange("cratesPerSlowLevel", 10, 1, 10_000);

    public static final ModConfigSpec.IntValue CRATES_SLOW_MAX = BUILDER
      .comment("Highest level of Slowness the weight of crates can give (1 = Slowness I; 0 turns the slowing off)")
      .defineInRange("cratesSlowMax", 4, 0, 10);

    public static final ModConfigSpec.LongValue FOUNDING_TREASURY = BUILDER
      .comment("Couronnes put in a town's treasury when it is founded: a new player has none, and every hut after the free town hall costs some")
      .defineInRange("foundingTreasury", 500L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.LongValue IMPERIAL_ROAD_COST = BUILDER
      .comment("Couronnes taken from a town's treasury to open its road to the Entrepôts de la Couronne (refused without them, given back if no road can be traced)")
      .defineInRange("imperialRoadCost", 400L, 0L, Long.MAX_VALUE);

    public static final ModConfigSpec.IntValue IMPERIAL_ROAD_SECONDS = BUILDER
      .comment("Seconds the road to the Entrepôts de la Couronne takes to build")
      .defineInRange("imperialRoadSeconds", 60, 5, 3600);

    public static final ModConfigSpec.DoubleValue IMPERIAL_ROAD_JOIN_SHARE = BUILDER
      .comment("Share of imperialRoadCost given back to a town whose road to the Empire ends on one already built (only its branch is built)")
      .defineInRange("imperialRoadJoinShare", 0.5, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue IMPERIAL_BUY_MARKUP = BUILDER
      .comment("Crates bought from the Empire by a town's imperial road (Relais commercial) cost the Entrepôts' price times this: dearer than the counter, but brought home by caravan")
      .defineInRange("imperialBuyMarkup", 1.5, 1.0, 10.0);

    public static final ModConfigSpec.IntValue IMPERIAL_MAX_CRATES = BUILDER
      .comment("Most crates one caravan to the Entrepôts de la Couronne may carry")
      .defineInRange("imperialMaxCrates", 64, 1, 256);

    public static final ModConfigSpec.ConfigValue<String> COMPTOIR_SECONDS = BUILDER
      .comment("Seconds a Comptoir régional takes to produce one crate, for levels 1 to 5, comma-separated")
      .define("comptoirSeconds", "300,240,180,120,60");

    public static final ModConfigSpec.ConfigValue<String> COMPTOIR_UPGRADE_COSTS = BUILDER
      .comment("Couronnes to upgrade a Comptoir régional to levels 2, 3, 4 and 5, comma-separated")
      .define("comptoirUpgradeCosts", "200,400,800,1600");

    public static final ModConfigSpec.ConfigValue<String> COMPTOIR_RESERVE = BUILDER
      .comment("Crates a Dépôt régional's reserve holds at levels 1 to 5, comma-separated; production stops when full")
      .define("comptoirReserve", "48,60,80,120,240");

    public static final ModConfigSpec.IntValue COMPTOIR_CATCH_UP_MINUTES = BUILDER
      .comment("When a Comptoir's chunk loads again, it catches up on at most this many minutes of production (0 disables catch-up)")
      .defineInRange("comptoirCatchUpMinutes", 120, 0, 10_080);

    public static final ModConfigSpec.ConfigValue<String> CRATES_LEVEL_2 = BUILDER
      .comment("Crates needed to build or upgrade a building to level 2 (types: bois, brique, ble, pierre, minerai; empty for none)")
      .define("cratesLevel2", "bois:1,pierre:1");

    public static final ModConfigSpec.ConfigValue<String> CRATES_LEVEL_3 = BUILDER
      .comment("Crates needed for level 3")
      .define("cratesLevel3", "bois:2,pierre:1,brique:1");

    public static final ModConfigSpec.ConfigValue<String> CRATES_LEVEL_4 = BUILDER
      .comment("Crates needed for level 4")
      .define("cratesLevel4", "bois:2,pierre:2,brique:2,minerai:1");

    public static final ModConfigSpec.ConfigValue<String> CRATES_LEVEL_5 = BUILDER
      .comment("Crates needed for level 5")
      .define("cratesLevel5", "bois:3,brique:3,ble:3,pierre:3,minerai:3");

    public static final ModConfigSpec.IntValue MARKET_BUY_PRICE = BUILDER
      .comment("Base price, in Couronnes, at which the Entrepôts de la Couronne sell a crate to players")
      .defineInRange("marketBuyPrice", 60, 1, 1_000_000);

    public static final ModConfigSpec.IntValue MARKET_SELL_PRICE = BUILDER
      .comment("Base price, in Couronnes, at which the Entrepôts de la Couronne buy a crate from players")
      .defineInRange("marketSellPrice", 25, 1, 1_000_000);

    public static final ModConfigSpec.IntValue MARKET_BASE_STOCK = BUILDER
      .comment("Imperial stock of each crate type at which base prices apply; less stock raises prices, more lowers them")
      .defineInRange("marketBaseStock", 32, 1, 100_000);

    public static final ModConfigSpec.DoubleValue MARKET_ELASTICITY = BUILDER
      .comment("How strongly the stock moves prices: 1.0 doubles them at zero stock and halves them at 1.5x the base stock")
      .defineInRange("marketElasticity", 1.0, 0.0, 10.0);

    public static final ModConfigSpec.DoubleValue MARKET_MIN_FACTOR = BUILDER
      .comment("Price floor, as a multiple of the base prices")
      .defineInRange("marketMinFactor", 0.5, 0.01, 1.0);

    public static final ModConfigSpec.DoubleValue MARKET_MAX_FACTOR = BUILDER
      .comment("Price ceiling, as a multiple of the base prices")
      .defineInRange("marketMaxFactor", 2.5, 1.0, 100.0);

    public static final ModConfigSpec.IntValue MARKET_RESTOCK_MINUTES = BUILDER
      .comment("Every this many minutes, each imperial stock moves one crate back toward the base stock (0 disables)")
      .defineInRange("marketRestockMinutes", 10, 0, 10_080);

    static
    {
        BUILDER.pop();
    }

    static
    {
        BUILDER.push("politics");
    }

    public static final ModConfigSpec.IntValue PRESENCE_MINUTES = BUILDER
      .comment("Online minutes for each point of presence Influence (credited to the player's town)")
      .defineInRange("presenceMinutes", 10, 1, 1440);

    public static final ModConfigSpec.IntValue PRESENCE_CAP = BUILDER
      .comment("Most presence Influence a town can earn per real day from each of its players")
      .defineInRange("presenceDailyCap", 12, 0, 10_000);

    public static final ModConfigSpec.IntValue FAVOR_CAP = BUILDER
      .comment("Most Influence the Intendants can grant to or remove from a town with one edict")
      .defineInRange("favorCap", 10, 1, 10_000);

    public static final ModConfigSpec.IntValue TITHE_HOURS = BUILDER
      .comment("Real hours between two tithes")
      .defineInRange("titheHours", 48, 1, 24 * 30);

    public static final ModConfigSpec.IntValue TITHE_PER_TYPE = BUILDER
      .comment("Crates of each type (except the town's own) owed per tithe, before the tithe-weight edict")
      .defineInRange("tithePerType", 2, 0, 64);

    public static final ModConfigSpec.IntValue TITHE_BONUS = BUILDER
      .comment("Influence the town earns per crate delivered to the tithe")
      .defineInRange("titheInfluencePerCrate", 1, 0, 100);

    public static final ModConfigSpec.IntValue TITHE_PENALTY = BUILDER
      .comment("Influence the town loses when the tithe is not fully paid at the deadline")
      .defineInRange("tithePenalty", 10, 0, 10_000);

    static
    {
        BUILDER.pop();
    }

    static
    {
        BUILDER.push("production");
    }

    public static final ModConfigSpec.IntValue PRODUCTION_SECONDS = BUILDER
      .comment("Every staffed production hut (breeders, fisher, farm) yields its goods this often, whatever its animals or water")
      .defineInRange("productionSeconds", 30, 5, 3600);

    public static final ModConfigSpec.IntValue PRODUCTION_PER_LEVEL = BUILDER
      .comment("Main goods per production cycle, per building level (a level 1 chicken coop: 1 raw chicken every cycle)")
      .defineInRange("productionPerLevel", 1, 0, 64);

    public static final ModConfigSpec.IntValue FIELD_BONUS = BUILDER
      .comment("Plantation only: extra goods per cycle for each plantation field, shared between the staffed plantations")
      .defineInRange("fieldBonus", 1, 0, 64);

    public static final ModConfigSpec.IntValue HERD_PER_LEVEL = BUILDER
      .comment("Animals shown in a breeder's pen after each construction or upgrade, per building level (plus a starting pair)")
      .defineInRange("herdPerLevel", 2, 0, 16);

    public static final ModConfigSpec.IntValue FOREST_SAPLINGS = BUILDER
      .comment("Saplings a forester makes sure exist around its hut after each construction or upgrade, per building level (plus 4)")
      .defineInRange("forestSaplingsPerLevel", 2, 0, 16);

    public static final ModConfigSpec.DoubleValue SAPLING_GROWTH = BUILDER
      .comment("Chance per level, every 10 seconds, that a sapling near a staffed forester grows a stage (level 5 at 0.15: 75%)")
      .defineInRange("saplingGrowthPerLevel", 0.15, 0.0, 1.0);

    public static final ModConfigSpec.IntValue KITCHEN_SURPLUS_PER_LEVEL = BUILDER
      .comment("Raw food a restaurant whose own stock is full cooks for the warehouse every production cycle, per level")
      .defineInRange("kitchenSurplusPerLevel", 16, 0, 1024);

    public static final ModConfigSpec.IntValue CRAFT_SURPLUS_PER_LEVEL = BUILDER
      .comment("Items a crafter makes from the warehouse's surplus every production cycle, per level")
      .defineInRange("craftSurplusPerLevel", 16, 0, 1024);

    public static final ModConfigSpec.IntValue CRAFT_TARGET = BUILDER
      .comment("A crafter stops making an item once the warehouse holds this many of it")
      .defineInRange("craftTarget", 64, 1, 100_000);

    public static final ModConfigSpec.IntValue CRAFT_RESERVE = BUILDER
      .comment("Crafters never use an ingredient below this many in the warehouse, so the player always keeps some")
      .defineInRange("craftReserve", 16, 0, 100_000);

    public static final ModConfigSpec.IntValue HOSPITAL_CURE_COST = BUILDER
      .comment("Couronnes the hospital's « Tout soigner » charges per sick citizen (cheaper than the Intendance, no Influence)")
      .defineInRange("hospitalCureCost", 10, 0, 100_000);

    public static final ModConfigSpec.IntValue DECORATION_BLOCKS_PER_COURONNE = BUILDER
      .comment("A decoration costs one Couronne per this many blocks (at least decorationCost)")
      .defineInRange("decorationBlocksPerCouronne", 100, 1, 100_000);

    public static final ModConfigSpec.IntValue DECORATION_BLOCKS_PER_CRATE = BUILDER
      .comment("A decoration needs one regional crate (wood and stone in turn) per this many blocks; 0 disables")
      .defineInRange("decorationBlocksPerCrate", 1000, 0, 100_000);

    static
    {
        BUILDER.pop();
        BUILDER.push("roads");
    }

    public static final ModConfigSpec.ConfigValue<String> ROAD_UPGRADE_COSTS = BUILDER
      .comment("Couronnes to raise a trade road from level 1 to 2, 2 to 3, 3 to 4 and 4 to 5 (level 5 is the Roman road),",
               "paid at the Poste commercial from the colony treasury; each step should cost more than the one before")
      .define("roadUpgradeCosts", "500,1500,4000,10000");

    public static final ModConfigSpec.IntValue ROAD_UPGRADE_SECONDS = BUILDER
      .comment("How long the works raising a road one level last, whatever its length")
      .defineInRange("roadUpgradeSeconds", 120, 10, 3600);

    public static final ModConfigSpec.BooleanValue ROAD_EFFECTS = BUILDER
      .comment("Whether walking on a trade road gives the bonuses below, growing with the road level")
      .define("roadEffects", true);

    public static final ModConfigSpec.ConfigValue<String> ROAD_SPEED = BUILDER
      .comment("Extra walking speed on a road of level 1 to 5, as a fraction (0.10 = +10%)")
      .define("roadSpeed", "0.10,0.20,0.30,0.40,0.50");

    public static final ModConfigSpec.ConfigValue<String> ROAD_JUMP = BUILDER
      .comment("Extra jump strength on a road of level 1 to 5, as a fraction")
      .define("roadJump", "0,0,0.05,0.10,0.15");

    public static final ModConfigSpec.ConfigValue<String> ROAD_STEP = BUILDER
      .comment("Extra step height in blocks on a road of level 1 to 5 (0.5 lets a player walk up slabs and steps without jumping)")
      .define("roadStep", "0,0.1,0.2,0.4,0.5");

    public static final ModConfigSpec.ConfigValue<String> ROAD_SAFE_FALL = BUILDER
      .comment("Extra blocks a player can fall without damage on a road of level 1 to 5")
      .define("roadSafeFall", "0,0,1,2,3");

    public static final ModConfigSpec.BooleanValue ROAD_POTIONS = BUILDER
      .comment("Whether high roads also give light potions: regeneration on level 4, regeneration and resistance on level 5")
      .define("roadPotions", true);

    static
    {
        BUILDER.pop();
        BUILDER.push("tourelles");
    }

    public static final ModConfigSpec.BooleanValue TOURELLES = BUILDER
      .comment("Whether guard towers and the barracks shoot arrows at foes in range (values in garrison/Tourelle.java)")
      .define("enabled", true);

    public static final ModConfigSpec.BooleanValue TOURELLE_GARDE_REQUISE = BUILDER
      .comment("Whether a turret only shoots when at least one guard lives in the building (by default it shoots on its own)")
      .define("gardeRequise", false);

    static
    {
        BUILDER.pop();
        BUILDER.push("tutorial");
    }

    public static final ModConfigSpec.BooleanValue TUTORIAL = BUILDER
      .comment("Whether new players are guided through founding their town (steps, rewards, faster first constructions)",
        "and through the first opening of each system. Off: no guide, no reward, no speed-up (tutorial/Tutorial.java)")
      .define("enabled", true);

    // RPG (docs/rpg.md): only read when Spell Engine or Puffish Skills are loaded, harmless otherwise
    static
    {
        BUILDER.pop();
        BUILDER.push("rpg");
    }

    public static final ModConfigSpec.ConfigValue<String> RPG_SPELL_BINDING_COSTS = BUILDER
      .comment("Couronnes paid to bind a spell to a wand or staff at the Spell Binding Table, by spell rank: the first price for ranks 0 and 1,",
        "then one per rank up to 4; higher ranks pay the last one. Replaces vanilla levels and lapis")
      .define("spellBindingCosts", "80,200,500,1200");

    static
    {
        BUILDER.push("xpColonie");
    }

    public static final ModConfigSpec.IntValue XP_COLONIE_HDV_PAR_NIVEAU = BUILDER
      .comment("Skill tree (K) XP given to the town's members when the town hall reaches level N: this value times N")
      .defineInRange("hotelDeVilleParNiveau", 250, 0, 100_000);

    public static final ModConfigSpec.IntValue XP_COLONIE_BATIMENT_PAR_NIVEAU = BUILDER
      .comment("Skill tree XP when another building is built or upgraded to level N: this value times N")
      .defineInRange("batimentParNiveau", 30, 0, 100_000);

    public static final ModConfigSpec.IntValue XP_COLONIE_ROUTE = BUILDER
      .comment("Skill tree XP to each linked town's members when a new trade road (alliance or imperial) is finished")
      .defineInRange("route", 200, 0, 100_000);

    public static final ModConfigSpec.IntValue XP_COLONIE_RELAIS = BUILDER
      .comment("Skill tree XP when a Relais commercial is built (level 1), instead of the building XP; its upgrades count as buildings")
      .defineInRange("relais", 200, 0, 100_000);

    public static final ModConfigSpec.IntValue XP_COLONIE_SIEGE = BUILDER
      .comment("Skill tree XP to each player of the winning side present at the end of a siege, attacking or defending")
      .defineInRange("siege", 400, 0, 100_000);

    static
    {
        BUILDER.pop(2);
    }

    // Arena (docs/arenes-gameplay.md)
    static
    {
        BUILDER.push("arena");
    }

    public static final ModConfigSpec.BooleanValue ARENA_AUTO_IMPORT = BUILDER
      .comment("Whether the arena of the day is placed again on its own at startup and on every opening (off in the GameTest server)")
      .define("autoImport", true);

    public static final ModConfigSpec.ConfigValue<String> ARENA_ROTATION = BUILDER
      .comment("Arenas in day order, Monday first, Paris time (files data/interregne/arene/<id>.json)")
      .define("rotation", "croissant,feu,jungle,piege,abysses,tenebres,portes");

    public static final ModConfigSpec.IntValue ARENA_COMBAT_LOCK_SECONDS = BUILDER
      .comment("No entering nor leaving an arena of one's own will for this long after being hit (no escaping a fight)")
      .defineInRange("combatLockSeconds", 10, 0, 120);

    public static final ModConfigSpec.IntValue ARENA_RESPAWN_SECONDS = BUILDER
      .comment("Countdown between a death in the arena and the respawn at the chosen point")
      .defineInRange("respawnSeconds", 4, 3, 5);

    public static final ModConfigSpec.IntValue ARENA_SPAWN_PROTECTION_TICKS = BUILDER
      .comment("Invulnerability after a respawn in the arena, lost at the first hit given")
      .defineInRange("spawnProtectionTicks", 60, 0, 200);

    public static final ModConfigSpec.IntValue ARENA_KILL_CREDIT_SECONDS = BUILDER
      .comment("A death with no player behind it (void, lava, trap) or a logout counts for the last player who hit the victim this recently")
      .defineInRange("killCreditSeconds", 10, 0, 60);

    public static final ModConfigSpec.IntValue ARENA_MULTI_KILL_SECONDS = BUILDER
      .comment("Longest gap between two kills of a multi-kill (distinct victims only)")
      .defineInRange("multiKillSeconds", 10, 0, 60);

    public static final ModConfigSpec.IntValue ARENA_SAME_VICTIM_SECONDS = BUILDER
      .comment("Killing the same victim again before this: the kill is shown but pays no Influence, and feeds no multi-kill nor series")
      .defineInRange("sameVictimSeconds", 120, 0, 3600);

    public static final ModConfigSpec.IntValue ARENA_AFK_SECONDS = BUILDER
      .comment("A victim who neither moved nor acted for this long: the kill pays no Influence")
      .defineInRange("afkSeconds", 30, 0, 3600);

    public static final ModConfigSpec.IntValue ARENA_INFLUENCE_KILL = BUILDER
      .comment("Influence for a kill")
      .defineInRange("influenceKill", 5, 0, 1000);

    public static final ModConfigSpec.IntValue ARENA_INFLUENCE_FIRST_BLOOD = BUILDER
      .comment("Influence for the first kill since the arena opened")
      .defineInRange("influenceFirstBlood", 5, 0, 1000);

    public static final ModConfigSpec.IntValue ARENA_INFLUENCE_DOUBLE = BUILDER
      .comment("Bonus for a double kill, on top of the kill")
      .defineInRange("influenceDouble", 3, 0, 1000);

    public static final ModConfigSpec.IntValue ARENA_INFLUENCE_TRIPLE = BUILDER
      .comment("Bonus for a triple kill, on top of the kill")
      .defineInRange("influenceTriple", 6, 0, 1000);

    public static final ModConfigSpec.IntValue ARENA_INFLUENCE_QUADRA = BUILDER
      .comment("Bonus for a quadra kill, on top of the kill")
      .defineInRange("influenceQuadra", 10, 0, 1000);

    public static final ModConfigSpec.IntValue ARENA_INFLUENCE_PENTA = BUILDER
      .comment("Bonus for a penta kill (and for every kill chained after it)")
      .defineInRange("influencePenta", 20, 0, 1000);

    public static final ModConfigSpec.IntValue ARENA_INFLUENCE_STREAK = BUILDER
      .comment("Bonus for each kill made while on a series of 3 or more")
      .defineInRange("influenceStreak", 2, 0, 1000);

    public static final ModConfigSpec.IntValue ARENA_INFLUENCE_SHUTDOWN = BUILDER
      .comment("Bonus for killing a player on a series of 3 or more")
      .defineInRange("influenceShutdown", 8, 0, 1000);

    public static final ModConfigSpec.IntValue ARENA_INFLUENCE_REINFORCEMENT_KILL = BUILDER
      .comment("Influence for a kill by a reinforcement soldier (no multi-kill, no series)")
      .defineInRange("influenceReinforcementKill", 2, 0, 1000);

    public static final ModConfigSpec.IntValue ARENA_INFLUENCE_OBJECTIVE_DEFAULT = BUILDER
      .comment("Influence for an arena objective that does not say")
      .defineInRange("influenceObjectiveDefault", 5, 0, 1000);

    public static final ModConfigSpec.IntValue ARENA_KIT_SWAP_COOLDOWN_SECONDS = BUILDER
      .comment("Shortest time between two kit changes at the counter")
      .defineInRange("kitSwapCooldownSeconds", 30, 0, 600);

    public static final ModConfigSpec.IntValue ARENA_CRYSTAL_RESPAWN_SMALL_SECONDS = BUILDER
      .comment("A small heart pedestal is full again this long after being picked up")
      .defineInRange("crystalRespawnSmallSeconds", 20, 1, 3600);

    public static final ModConfigSpec.IntValue ARENA_CRYSTAL_RESPAWN_LARGE_SECONDS = BUILDER
      .comment("A large heart pedestal is full again this long after being picked up")
      .defineInRange("crystalRespawnLargeSeconds", 45, 1, 3600);

    public static final ModConfigSpec.IntValue ARENA_SMALL_BONUS_SECONDS = BUILDER
      .comment("Length of a small bonus (Haste, Leap)")
      .defineInRange("smallBonusSeconds", 18, 1, 600);

    public static final ModConfigSpec.IntValue ARENA_SMALL_BONUS_RESPAWN_SECONDS = BUILDER
      .comment("A small bonus comes back on its pedestal this long after being picked up")
      .defineInRange("smallBonusRespawnSeconds", 45, 1, 3600);

    public static final ModConfigSpec.IntValue ARENA_BIG_BONUS_SECONDS = BUILDER
      .comment("Length of a big bonus (Rage, Shield)")
      .defineInRange("bigBonusSeconds", 20, 1, 600);

    public static final ModConfigSpec.IntValue ARENA_BIG_BONUS_RESPAWN_SECONDS = BUILDER
      .comment("A big bonus comes back on its pedestal this long after being picked up, without announcement")
      .defineInRange("bigBonusRespawnSeconds", 180, 1, 3600);

    public static final ModConfigSpec.DoubleValue ARENA_RAGE_SCALE = BUILDER
      .comment("Size reached under Rage, the giant (capped by the free height above the player)")
      .defineInRange("rageScale", 2.2, 1.0, 3.0);

    public static final ModConfigSpec.DoubleValue ARENA_RAGE_DAMAGE_BONUS = BUILDER
      .comment("Extra attack damage under Rage, as a share (0.2 = +20 %)")
      .defineInRange("rageDamageBonus", 0.2, 0.0, 5.0);

    public static final ModConfigSpec.DoubleValue ARENA_GIANT_SWEEP_REACH = BUILDER
      .comment("Giant (Rage): reach of the sweep (left click), in blocks from the giant's feet")
      .defineInRange("giantSweepReach", 7.0, 2.0, 16.0);

    public static final ModConfigSpec.DoubleValue ARENA_GIANT_SLAM_RANGE = BUILDER
      .comment("Giant (Rage): how far in front of the giant the hammer's wave goes, in blocks")
      .defineInRange("giantSlamRange", 20.0, 4.0, 40.0);

    public static final ModConfigSpec.DoubleValue ARENA_GIANT_SLAM_CHARGE_SECONDS = BUILDER
      .comment("Giant (Rage): seconds of charge for a full (red) hammer; yellow from half of it")
      .defineInRange("giantSlamChargeSeconds", 5.0, 0.5, 20.0);

    public static final ModConfigSpec.DoubleValue ARENA_GIANT_CHARGE_SPEED = BUILDER
      .comment("Giant (Rage): speed factor while charging the hammer (0.1 = a tenth of its speed)")
      .defineInRange("giantChargeSpeed", 0.1, 0.0, 1.0);

    public static final ModConfigSpec.IntValue ARENA_SHIELD_AMOUNT = BUILDER
      .comment("Absorption given by the Shield (2 = one heart)")
      .defineInRange("shieldAmount", 20, 1, 200);

    public static final ModConfigSpec.IntValue ARENA_AIRDROP_MINUTES = BUILDER
      .comment("Open arenas: a crate (bat or banner) falls this often")
      .defineInRange("airdropMinutes", 5, 1, 120);

    public static final ModConfigSpec.IntValue ARENA_BAT_SECONDS = BUILDER
      .comment("The bat breaks after one hit or after this long")
      .defineInRange("batSeconds", 30, 1, 600);

    public static final ModConfigSpec.DoubleValue ARENA_BAT_KNOCKBACK_BASE = BUILDER
      .comment("Bat knockback on a victim at full health, at full charge")
      .defineInRange("batKnockbackBase", 1.5, 0.0, 20.0);

    public static final ModConfigSpec.DoubleValue ARENA_BAT_KNOCKBACK_FACTOR = BUILDER
      .comment("Bat knockback added by the victim's missing health (times missing/max), at full charge")
      .defineInRange("batKnockbackFactor", 4.0, 0.0, 50.0);

    public static final ModConfigSpec.IntValue ARENA_REINFORCEMENT_SECONDS = BUILDER
      .comment("Reinforcement soldiers vanish this long after landing")
      .defineInRange("reinforcementSeconds", 30, 1, 600);

    // Lots 5 to 8: safe zones, launchpads, objectives, common items, events, gimmicks (mod/docs/arenes-gameplay.md, 10)

    public static final ModConfigSpec.IntValue ARENA_SAFE_ZONE_SECONDS = BUILDER
      .comment("A player is thrown out of their safe zone (spawn balcony) this long after appearing there")
      .defineInRange("safeZoneSeconds", 60, 3, 600);

    public static final ModConfigSpec.IntValue ARENA_SAFE_ZONE_MENU_EXTRA_SECONDS = BUILDER
      .comment("The kit menu open in a safe zone delays the throw-out by this much at most, once")
      .defineInRange("safeZoneMenuExtraSeconds", 10, 0, 600);

    public static final ModConfigSpec.IntValue ARENA_LAUNCH_FALL_IMMUNITY_SECONDS = BUILDER
      .comment("After a launchpad or a drop out of a safe zone, no fall damage until the first landing or this long")
      .defineInRange("launchFallImmunitySeconds", 6, 1, 60);

    public static final ModConfigSpec.IntValue ARENA_OBJECTIVE_CAPTURE_MIN = BUILDER
      .comment("Shortest capture time of a hill (seconds), with few players")
      .defineInRange("objectiveCaptureMin", 6, 1, 600);

    public static final ModConfigSpec.IntValue ARENA_OBJECTIVE_CAPTURE_MAX = BUILDER
      .comment("Longest capture time of a hill (seconds), with many players")
      .defineInRange("objectiveCaptureMax", 14, 1, 600);

    public static final ModConfigSpec.IntValue ARENA_OBJECTIVE_MOVE_SECONDS = BUILDER
      .comment("A captured objective comes back elsewhere this long after")
      .defineInRange("objectiveMoveSeconds", 20, 0, 600);

    public static final ModConfigSpec.IntValue ARENA_OBJECTIVE_TIMEOUT_SECONDS = BUILDER
      .comment("An objective nobody takes moves elsewhere after this long")
      .defineInRange("objectiveTimeoutSeconds", 45, 5, 3600);

    public static final ModConfigSpec.IntValue ARENA_CARRIER_HOLD_SECONDS = BUILDER
      .comment("Holding a relic this long counts as one capture, then the relic goes back to its base")
      .defineInRange("carrierHoldSeconds", 30, 1, 600);

    public static final ModConfigSpec.BooleanValue ARENA_OBJECTIVE_NEEDS_OPPONENT = BUILDER
      .comment("An objective pays only while an active player of another town is in the arena")
      .define("objectiveNeedsOpponent", true);

    public static final ModConfigSpec.IntValue ARENA_BOUNTY_STREAK = BUILDER
      .comment("Kills in a row that put a bounty (crown) on the leader; killing them pays no extra Influence")
      .defineInRange("bountyStreak", 5, 2, 100);

    public static final ModConfigSpec.ConfigValue<String> ARENA_STREAK_REWARDS = BUILDER
      .comment("Rewards of a series, kills:reward separated by commas (hate, plein, soin); never a big bonus")
      .define("streakRewards", "3:hate,5:plein,7:soin");

    public static final ModConfigSpec.IntValue ARENA_LIFE_SHARD_SECONDS = BUILDER
      .comment("The heart dropped by a victim stays on the ground this long")
      .defineInRange("lifeShardSeconds", 20, 1, 600);

    static
    {
        BUILDER.push("hearts");
    }

    public static final ModConfigSpec.IntValue ARENA_HEART_GOLD_PERCENT_SMALL = BUILDER
      .comment("Share of the hearts of a small pedestal that are golden, in percent")
      .defineInRange("goldPercentSmall", 8, 0, 100);

    public static final ModConfigSpec.IntValue ARENA_HEART_GOLD_PERCENT_LARGE = BUILDER
      .comment("Share of the hearts of a large pedestal that are golden, in percent")
      .defineInRange("goldPercentLarge", 25, 0, 100);

    static
    {
        BUILDER.pop();
    }

    public static final ModConfigSpec.IntValue ARENA_TRAP_SIGNAL_TICKS = BUILDER
      .comment("Ticks of red warning between pulling a trap lever and the trap going off")
      .defineInRange("trapSignalTicks", 20, 0, 200);

    public static final ModConfigSpec.IntValue ARENA_TRAP_COOLDOWN_SECONDS = BUILDER
      .comment("A trap can be fired again this long after")
      .defineInRange("trapCooldownSeconds", 12, 0, 600);

    public static final ModConfigSpec.IntValue ARENA_FRENZY_MINUTES = BUILDER
      .comment("Frenzy (no cooldowns, Boost pedestals back) comes about this often")
      .defineInRange("frenzyMinutes", 6, 1, 120);

    public static final ModConfigSpec.IntValue ARENA_FRENZY_SECONDS = BUILDER
      .comment("Length of a Frenzy")
      .defineInRange("frenzySeconds", 90, 1, 600);

    public static final ModConfigSpec.IntValue ARENA_EVENT_WARNING_SECONDS = BUILDER
      .comment("Warning before an arena event (announcement and countdown)")
      .defineInRange("eventWarningSeconds", 5, 0, 60);

    public static final ModConfigSpec.DoubleValue ARENA_EVENT_JITTER = BUILDER
      .comment("Random spread of the time between two arena events, as a share of the period (0.2 = 20 % either way)")
      .defineInRange("eventJitter", 0.2, 0.0, 0.9);

    static
    {
        BUILDER.push("glace");
    }

    public static final ModConfigSpec.DoubleValue ARENA_GLACE_KNOCKBACK = BUILDER
      .comment("Croissant de glace: knockback taken is multiplied by this")
      .defineInRange("knockback", 1.8, 0.0, 10.0);

    public static final ModConfigSpec.DoubleValue ARENA_GLACE_ICE_SPEED = BUILDER
      .comment("Croissant de glace: extra sprint speed on blue ice, as a share")
      .defineInRange("iceSpeed", 0.35, 0.0, 5.0);

    public static final ModConfigSpec.IntValue ARENA_GLACE_BLIZZARD_PERIOD = BUILDER
      .comment("Croissant de glace: seconds between two Blizzards")
      .defineInRange("blizzardPeriod", 120, 10, 3600);

    public static final ModConfigSpec.IntValue ARENA_GLACE_BLIZZARD_DURATION = BUILDER
      .comment("Croissant de glace: length of a Blizzard")
      .defineInRange("blizzardDuration", 105, 1, 600);

    static
    {
        BUILDER.pop();
        BUILDER.push("feu");
    }

    public static final ModConfigSpec.IntValue ARENA_FEU_LAVA_BOUNCE = BUILDER
      .comment("Le Feu: damage of a lava touch, which throws the player up instead of burning them slowly")
      .defineInRange("lavaBounce", 5, 0, 100);

    public static final ModConfigSpec.IntValue ARENA_FEU_ERUPTION_PERIOD = BUILDER
      .comment("Le Feu: seconds between two Eruptions")
      .defineInRange("eruptionPeriod", 150, 10, 3600);

    public static final ModConfigSpec.IntValue ARENA_FEU_ERUPTION_DURATION = BUILDER
      .comment("Le Feu: length of an Eruption")
      .defineInRange("eruptionDuration", 90, 1, 600);

    public static final ModConfigSpec.DoubleValue ARENA_FEU_FORGE_DAMAGE = BUILDER
      .comment("Le Feu: extra damage of the Molten blade given by the Forge, as a share")
      .defineInRange("forgeDamage", 0.25, 0.0, 5.0);

    public static final ModConfigSpec.IntValue ARENA_FEU_FLOOD_TOP = BUILDER
      .comment("Le Feu: highest layer (y) the rising lava of the underground reaches during an Eruption; the ground of the arena is at y 86")
      .defineInRange("floodTop", 78, 65, 89);

    public static final ModConfigSpec.IntValue ARENA_FEU_FLOOD_LAYER_TICKS = BUILDER
      .comment("Le Feu: ticks between two layers of the rising lava (less when the Eruption is too short to rise and fall at this pace)")
      .defineInRange("floodLayerTicks", 40, 1, 1200);

    static
    {
        BUILDER.pop();
        BUILDER.push("jungle");
    }

    public static final ModConfigSpec.IntValue ARENA_JUNGLE_STORM_PERIOD = BUILDER
      .comment("Jungle: seconds between two Storms")
      .defineInRange("stormPeriod", 120, 10, 3600);

    public static final ModConfigSpec.IntValue ARENA_JUNGLE_STORM_DURATION = BUILDER
      .comment("Jungle: length of a Storm")
      .defineInRange("stormDuration", 105, 1, 600);

    public static final ModConfigSpec.IntValue ARENA_JUNGLE_BOLT_DAMAGE = BUILDER
      .comment("Jungle: damage of a lightning bolt on the highest player")
      .defineInRange("boltDamage", 6, 0, 100);

    public static final ModConfigSpec.DoubleValue ARENA_JUNGLE_BLESSING_KNOCKBACK = BUILDER
      .comment("Jungle: knockback multiplier of the relic carrier's blows (Fromager's Blessing)")
      .defineInRange("blessingKnockback", 1.5, 1.0, 5.0);

    static
    {
        BUILDER.pop();
        BUILDER.push("piege");
    }

    public static final ModConfigSpec.DoubleValue ARENA_PIEGE_SURGE_SPEED = BUILDER
      .comment("Piège: speed bonus for every fighter during a Surge, as a share of base speed")
      .defineInRange("surgeSpeed", 0.30, 0.0, 2.0);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_SURGE_PERIOD = BUILDER
      .comment("Piège: seconds between two Surges")
      .defineInRange("surgePeriod", 120, 10, 3600);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_SURGE_DURATION = BUILDER
      .comment("Piège: length of a Surge")
      .defineInRange("surgeDuration", 90, 1, 600);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_DART_DAMAGE = BUILDER
      .comment("Piège: damage of one dart volley")
      .defineInRange("dartDamage", 8, 0, 100);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_GAS_DAMAGE = BUILDER
      .comment("Piège: damage of the gas cloud every 10 ticks")
      .defineInRange("gasDamage", 2, 0, 100);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_GAS_POISON_LEVEL = BUILDER
      .comment("Piège: poison level (0 = I) applied by the gas, 4 s renewed")
      .defineInRange("gasPoisonLevel", 1, 0, 5);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_SPRING_CEILING_DAMAGE = BUILDER
      .comment("Piège: damage of the spring crushing against the ceiling")
      .defineInRange("springCeilingDamage", 10, 0, 100);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_PRESS_PERIOD_TICKS = BUILDER
      .comment("Piège: ticks between two blows of a press")
      .defineInRange("pressPeriodTicks", 120, 20, 1200);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_PRESS_OFFSET_TICKS = BUILDER
      .comment("Piège: tick offset between two presses")
      .defineInRange("pressOffsetTicks", 20, 0, 600);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_OVERLOAD_IMMUNITY_SECONDS = BUILDER
      .comment("Piège: seconds the capturing side is immune to the Core overload")
      .defineInRange("overloadImmunitySeconds", 15, 0, 120);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_SURGE_AUTO_FIRE_TICKS = BUILDER
      .comment("Piège: ticks between two traps firing on their own during the Surge")
      .defineInRange("surgeAutoFireTicks", 40, 5, 600);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_ARC_DAMAGE = BUILDER
      .comment("Piège: damage of an electric arc")
      .defineInRange("arcDamage", 6, 0, 100);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_SURGE_MOTOR_RPM = BUILDER
      .comment("Piège: motor speed during the Surge (Create caps at 256)")
      .defineInRange("surgeMotorRpm", 256, 1, 256);

    public static final ModConfigSpec.IntValue ARENA_PIEGE_STROBE_TICKS = BUILDER
      .comment("Piège: ticks between two flips of the strobing lamps")
      .defineInRange("strobeTicks", 5, 1, 100);

    static
    {
        BUILDER.pop();
        BUILDER.push("portes");
    }

    public static final ModConfigSpec.DoubleValue ARENA_PORTES_BOOST = BUILDER
      .comment("Les Portes: speed added at each portal, as a share of the speed kept")
      .defineInRange("boost", 0.2, 0.0, 5.0);

    public static final ModConfigSpec.DoubleValue ARENA_PORTES_MAX_SPEED = BUILDER
      .comment("Les Portes: highest horizontal speed out of a portal, in blocks per tick")
      .defineInRange("maxSpeed", 1.6, 0.1, 10.0);

    public static final ModConfigSpec.IntValue ARENA_PORTES_SCRAMBLE_PERIOD = BUILDER
      .comment("Les Portes: seconds between two Scramblings")
      .defineInRange("scramblePeriod", 120, 10, 3600);

    public static final ModConfigSpec.IntValue ARENA_PORTES_SCRAMBLE_DURATION = BUILDER
      .comment("Les Portes: length of a Scrambling")
      .defineInRange("scrambleDuration", 120, 1, 600);

    public static final ModConfigSpec.IntValue ARENA_PORTES_GOLDEN_DOOR_SECONDS = BUILDER
      .comment("Les Portes: a golden door opens this often")
      .defineInRange("goldenDoorSeconds", 60, 5, 3600);

    static
    {
        BUILDER.pop();
        BUILDER.push("tenebres");
    }

    public static final ModConfigSpec.IntValue ARENA_TENEBRES_BLACKOUT_MIN = BUILDER
      .comment("Ténèbres: shortest time between two blackouts")
      .defineInRange("blackoutMin", 100, 10, 3600);

    public static final ModConfigSpec.IntValue ARENA_TENEBRES_BLACKOUT_MAX = BUILDER
      .comment("Ténèbres: longest time between two blackouts")
      .defineInRange("blackoutMax", 160, 10, 3600);

    public static final ModConfigSpec.IntValue ARENA_TENEBRES_BLACKOUT_DURATION = BUILDER
      .comment("Ténèbres: length of a blackout")
      .defineInRange("blackoutDuration", 90, 1, 600);

    public static final ModConfigSpec.IntValue ARENA_TENEBRES_NOISE_RADIUS = BUILDER
      .comment("Ténèbres: how close to a listening point a noisy move is heard")
      .defineInRange("noiseRadius", 8, 1, 64);

    static
    {
        BUILDER.pop();
        BUILDER.push("abysses");
    }

    public static final ModConfigSpec.IntValue ARENA_ABYSSES_VORTEX_PERIOD = BUILDER
      .comment("Abysses: seconds between two Maelstroms")
      .defineInRange("vortexPeriod", 120, 10, 3600);

    public static final ModConfigSpec.IntValue ARENA_ABYSSES_VORTEX_DURATION = BUILDER
      .comment("Abysses: length of a Maelstrom")
      .defineInRange("vortexDuration", 105, 1, 600);

    public static final ModConfigSpec.DoubleValue ARENA_ABYSSES_VORTEX_PULL = BUILDER
      .comment("Abysses: pull of the Maelstrom, in blocks per tick")
      .defineInRange("vortexPull", 0.22, 0.0, 2.0);

    public static final ModConfigSpec.DoubleValue ARENA_ABYSSES_CURRENT_SPEED = BUILDER
      .comment("Abysses: target speed of a current, in blocks per tick")
      .defineInRange("currentSpeed", 1.5, 0.0, 5.0);

    public static final ModConfigSpec.DoubleValue ARENA_ABYSSES_CURRENT_RADIUS = BUILDER
      .comment("Abysses: radius of a current around its ring, in blocks")
      .defineInRange("currentRadius", 2.5, 0.5, 10.0);

    public static final ModConfigSpec.DoubleValue ARENA_ABYSSES_VORTEX_WEIGHTED_FACTOR = BUILDER
      .comment("Abysses: share of the Maelstrom pull suffered when weighted (lead cape)")
      .defineInRange("vortexWeightedFactor", 0.45, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue ARENA_ABYSSES_VORTEX_DASH_FACTOR = BUILDER
      .comment("Abysses: share of the Maelstrom pull suffered while dashing")
      .defineInRange("vortexDashFactor", 0.6, 0.0, 1.0);

    public static final ModConfigSpec.IntValue ARENA_ABYSSES_HEART_BONUS_SECONDS = BUILDER
      .comment("Abysses: length of the Heart's Favour granted by capturing the heart, in seconds")
      .defineInRange("heartBonusSeconds", 30, 1, 600);

    public static final ModConfigSpec.DoubleValue ARENA_ABYSSES_CAPE_SWIM_FACTOR = BUILDER
      .comment("Abysses: the Heart's Favour multiplies the swimming speed of the weighted cape (donjon mod) by this")
      .defineInRange("capeSwimFactor", 1.5, 1.0, 4.0);

    static
    {
        BUILDER.pop();
        BUILDER.push("bonuses");
    }

    public static final ModConfigSpec.IntValue ARENA_BONUSES_INVISIBILITY_SECONDS = BUILDER
      .comment("Invisibility effect: seconds")
      .defineInRange("invisibilitySeconds", 8, 1, 600);

    public static final ModConfigSpec.IntValue ARENA_BONUSES_VAMPIRISM_SECONDS = BUILDER
      .comment("Vampirism effect: seconds")
      .defineInRange("vampirismSeconds", 15, 1, 600);

    public static final ModConfigSpec.DoubleValue ARENA_BONUSES_VAMPIRISM_SHARE = BUILDER
      .comment("Vampirism: share of the damage dealt returned as healing")
      .defineInRange("vampirismShare", 0.3, 0.0, 1.0);

    public static final ModConfigSpec.IntValue ARENA_BONUSES_IRON_SKIN_SECONDS = BUILDER
      .comment("Iron skin effect: seconds")
      .defineInRange("ironSkinSeconds", 12, 1, 600);

    static
    {
        BUILDER.pop();
        BUILDER.pop();
    }

    // The imperial city's lands (cite/CiteGarde) and where towns may be founded around it (colony/FondationLimites)
    static
    {
        BUILDER.push("cite");
    }

    public static final ModConfigSpec.BooleanValue CITE_GARDE = BUILDER
      .comment("The imperial city is kept as built: only Intendants (and operators in creative) break, place or empty its decor.",
        "Its shops, NPCs, portals, games, benches and doors keep working for everyone (cite/CiteGarde.java)")
      .define("garde", true);

    public static final ModConfigSpec.IntValue CITE_MARGE = BUILDER
      .comment("How far outside the city's zone (walls, towers, barbican, bridge) the protection reaches, in blocks: the mound, the moat and its banks")
      .defineInRange("marge", 120, 0, 512);

    public static final ModConfigSpec.BooleanValue CITE_PVP = BUILDER
      .comment("Whether players may fight each other in the city's lands. Off by default: the city is a safe zone")
      .define("citePvp", false);

    static
    {
        BUILDER.pop();
        BUILDER.push("fondation");
    }

    public static final ModConfigSpec.IntValue FONDATION_CITE_EXCLUSION = BUILDER
      .comment("Least distance from a new town hall to the imperial city's edge, in blocks (0 = no rule).",
        "Only in a world that has a city: test worlds without one are not concerned")
      .defineInRange("citeExclusion", 300, 0, 100_000);

    public static final ModConfigSpec.IntValue FONDATION_ESPACEMENT_VILLES = BUILDER
      .comment("Least distance between two towns' centres, in blocks (0 = no rule). Only in a world that has a city")
      .defineInRange("espacementVilles", 900, 0, 100_000);

    public static final ModConfigSpec.IntValue FONDATION_RAYON_ROYAUME = BUILDER
      .comment("Greatest distance from the imperial city's centre to a new town hall, in blocks (0 = no rule). Only in a world that has a city")
      .defineInRange("rayonRoyaume", fr.kodistan.interregne.colony.FondationLimites.RAYON_ROYAUME_DEFAUT, 0, 100_000);

    static
    {
        BUILDER.pop();
    }

    // Terraformation (terrain/): ground prepared under a new building, the terraforming tool, the first territory smoothed
    static
    {
        BUILDER.push("terraformation");
    }

    public static final ModConfigSpec.BooleanValue TERRA_SOL_AUTO = BUILDER
      .comment("Prepare the ground under a building placed from the catalogue: platform and gentle slopes (terrain/Sol)")
      .define("solAuto", true);

    public static final ModConfigSpec.IntValue TERRA_DECALAGE = BUILDER
      .comment("How far the player may raise or lower the advised ground height of a building (Ctrl up/down), in blocks")
      .defineInRange("decalage", 2, 0, 16);

    public static final ModConfigSpec.IntValue TERRA_PINCEAU_PETIT = BUILDER
      .comment("Terraforming tool: small brush side, in blocks")
      .defineInRange("pinceauPetit", 3, 1, 63);

    public static final ModConfigSpec.IntValue TERRA_PINCEAU_MOYEN = BUILDER
      .comment("Terraforming tool: medium brush side, in blocks")
      .defineInRange("pinceauMoyen", 7, 1, 63);

    public static final ModConfigSpec.IntValue TERRA_PINCEAU_GRAND = BUILDER
      .comment("Terraforming tool: large brush side, in blocks")
      .defineInRange("pinceauGrand", 15, 1, 63);

    public static final ModConfigSpec.IntValue TERRA_LIMITE = BUILDER
      .comment("Terraforming tool: how far a column may move from its original ground, in blocks")
      .defineInRange("limite", 4, 1, 32);

    public static final ModConfigSpec.IntValue TERRA_PENTE_CENTIEMES = BUILDER
      .comment("Ground under a building: gentle slope of the banks around the platform, in hundredths of a block per column (40 = 1 block every 2.5 columns); a steeper relief raises it up to 100")
      .defineInRange("penteCentiemes", 40, 10, 100);

    public static final ModConfigSpec.IntValue TERRA_RAVIN_PROFONDEUR = BUILDER
      .comment("Ground under a building: a column of the banks that would be raised by more than this, in blocks, is left as it is (ravine, pit)")
      .defineInRange("ravinProfondeur", 12, 0, 64);

    public static final ModConfigSpec.IntValue TERRA_MARGE_MAX = BUILDER
      .comment("Ground under a building: widest banks around the footprint, in columns, 36 at most. They grow by steps of 6 until the relief"
                 + " at their outer edge is at rest; a hollow too deep to fill (ravinProfondeur) never makes them grow")
      // Renommé de « margeMax » (borne 24) quand la borne est passée à 36 : une config déjà écrite aurait gardé 24
      .defineInRange("margeTalusMax", 36, 0, 36);

    public static final ModConfigSpec.IntValue TERRA_EAU_PROFONDE_POURCENT = BUILDER
      .comment("Share of the footprint in water more than 2 blocks deep, in percent, beyond which the building is refused; shallower water is filled")
      .defineInRange("eauProfondePourCent", 50, 0, 100);

    public static final ModConfigSpec.IntValue TERRA_FAILLE_PROFONDEUR = BUILDER
      .comment("A column of the footprint more than this many blocks under the building's ground counts as a chasm")
      .defineInRange("failleProfondeur", 32, 0, 256);

    public static final ModConfigSpec.IntValue TERRA_FAILLE_POURCENT = BUILDER
      .comment("Share of the footprint in chasm columns, in percent, beyond which the building is refused")
      .defineInRange("faillePourCent", 25, 0, 100);

    public static final ModConfigSpec.IntValue TERRA_BROSSE_MIN = BUILDER
      .comment("Terraforming brush: smallest diameter, in blocks (odd)")
      .defineInRange("brosseMin", 3, 1, 63);

    public static final ModConfigSpec.IntValue TERRA_BROSSE_MAX = BUILDER
      .comment("Terraforming brush: largest diameter, in blocks (odd)")
      .defineInRange("brosseMax", 21, 1, 63);

    public static final ModConfigSpec.IntValue TERRA_BROSSE_LIMITE = BUILDER
      .comment("Terraforming brush: how far a column may move from its original ground, in blocks")
      .defineInRange("brosseLimite", 12, 1, 64);

    public static final ModConfigSpec.IntValue TERRA_BROSSE_ANNULATIONS = BUILDER
      .comment("Terraforming brush: strokes a player can undo")
      .defineInRange("brosseAnnulations", 32, 1, 256);

    public static final ModConfigSpec.BooleanValue TERRA_TERRITOIRE = BUILDER
      .comment("Smooth the first territory lightly when a town hall is founded (terrain/TerritoireLisse)")
      .define("territoire", true);

    public static final ModConfigSpec.IntValue TERRA_COMBLE_MAX = BUILDER
      .comment("Territory smoothing: deepest hole or crack filled, in blocks")
      .defineInRange("combleMax", 8, 0, 64);

    public static final ModConfigSpec.IntValue TERRA_RASE = BUILDER
      .comment("Territory smoothing: trees felled up to this distance from the town hall, in blocks (one in six kept)")
      .defineInRange("rase", 48, 0, 256);

    public static final ModConfigSpec.IntValue TERRA_BOIS = BUILDER
      .comment("Territory smoothing: beyond this distance from the town hall every tree is kept; between rase and bois, a thinning edge")
      .defineInRange("bois", 72, 0, 256);

    static
    {
        BUILDER.pop();
    }

    static final ModConfigSpec SPEC = BUILDER.build();

    private Config()
    {
    }
}
