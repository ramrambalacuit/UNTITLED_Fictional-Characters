package untitledfc.characters.spread;

import arc.Core;
import arc.Events;
import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.GlyphLayout;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Rect;
import arc.math.geom.Vec2;
import arc.scene.Element;
import arc.scene.event.Touchable;
import arc.struct.IntMap;
import arc.struct.IntSeq;
import arc.struct.IntSet;
import arc.struct.Seq;
import arc.util.Align;
import arc.util.Log;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.StatusEffects;
import mindustry.entities.Effect;
import mindustry.entities.Fires;
import mindustry.entities.Units;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.bullet.BulletType;
import mindustry.game.EventType.BlockDestroyEvent;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.UnitDestroyEvent;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Groups;
import mindustry.gen.Sounds;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.ui.Fonts;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.defense.Wall;
import mindustry.world.blocks.defense.turrets.Turret;
import mindustry.world.blocks.storage.CoreBlock.CoreBuild;
import mindustry.world.blocks.units.UnitFactory;
import mindustry.world.blocks.units.UnitFactory.UnitFactoryBuild;
import untitledfc.characters.spread.SeedPodBlock.SeedPodBuild;
import untitledfc.characters.spread.SpreadMainTreeBlock.SpreadMainTreeBuild;
import untitledfc.characters.spread.SpreadTreeBlock.SpreadTreeBuild;
import untitledfc.characters.spread.SpreadTurretBlock.SpreadTurretBuild;
import untitledfc.content.ModBlocks;
import untitledfc.content.ModStatuses;
import untitledfc.content.ModUnits;

public class SpreadSystem {
    public static final Team SPREAD_TEAM = Team.get(7);

    public static final int MAX_NORMAL_TREES = 700;
    public static final int MAX_MAIN_TREES = 5;
    public static final int MAX_INFECTED_FLOORS = 3000;
    public static final int MAX_TURRETS = 45;
    public static final int MAX_SEED_PODS = 25;

    private static final int[] dirX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] dirY = {-1, -1, -1, 0, 0, 1, 1, 1};

    public static final Seq<SpreadTreeBuild> normalTrees = new Seq<>();
    public static final Seq<SpreadMainTreeBuild> mainTrees = new Seq<>();
    public static final Seq<SpreadTurretBuild> turrets = new Seq<>();
    public static final Seq<SeedPodBuild> seedPods = new Seq<>();

    private static final IntMap<FloorState> floorStates = new IntMap<>();
    private static final IntSeq floorKeys = new IntSeq();
    private static final IntMap<PuppetState> puppetBuildings = new IntMap<>();
    private static final IntMap<UnitCorruptState> corruptedUnits = new IntMap<>();
    private static final IntMap<SeedlerLatchState> seedlerLatches = new IntMap<>();
    private static final IntMap<TangleState> tangledUnits = new IntMap<>();
    private static final IntMap<TelegraphState> tangleTelegraphs = new IntMap<>();
    private static final IntSet raidingUnitIds = new IntSet();
    private static final IntSeq removeKeys = new IntSeq();
    private static int infectedCount = 0;
    private static int floorCheckOffset = 0;

    // Audio, Heartbeat & Flash timing
    private static final float SONG_LENGTH_SEC = 170.5f;
    private static final float BEAT_PERIOD_SEC = 2.4f;
    private static final float HEART_START_SEC = 0.3f;
    private static final float HEART_DURATION_SEC = 0.9f;
    private static final float FLASH_START_SEC = 0.9f;
    private static final float FLASH_DURATION_SEC = 1.5f;
    private static final float WARN_RANGE = 240f;

    public static Sound spreadTheme;
    public static Sound spreadTalk;
    public static Sound thrustSound;
    public static Sound mainDeathSound;
    public static Sound eyeChargeSound;

    public static TextureRegion groundBlobSprite;
    public static final TextureRegion[] eyePupil = new TextureRegion[2];
    public static final TextureRegion[] eyeFrame = new TextureRegion[2];
    public static final TextureRegion[] turretMiniTops = new TextureRegion[3];

    public static float currentFlashAlpha = 0f;
    public static float heartBeatAlpha = 0f;
    public static boolean isBeating = false;
    private static float audioDuckMult = 1f;

    private static float songTimer = 0f;
    private static boolean wasAudible = false;
    private static float floorTickTimer = 0f;
    private static float unitTickTimer = 0f;
    private static float spawnSoundCooldown = 0f;
    private static float mainTreeKillCooldown = 0f;
    private static float raidCheckTimer = 0f;
    private static float mistTimer = 0f;

    private static final Vec2 defenseAlertPos = new Vec2();
    private static float defenseAlertTimer = 0f;
    private static Teamc currentRaidTarget = null;

    private static final String[] WORLD_WORD_LIST = {"SEED", "WAKEFULNESS", "SPREAD", "NOSOI", "DECAY"};
    private static final Seq<WorldWord> worldWords = new Seq<>();

    // World Eye + 1.5s Appear/Disappear + Trail Squares + 50% Stretched Word Taunt
    private static final String[] TAUNT_WORDS = {"SEED", "WAKEFULNESS", "SPREAD", "NOSOI", "DECAY"};
    private static final GlyphLayout tauntLayout = new GlyphLayout();
    private static boolean eyeExists = false;
    private static float eyeWorldX = 0f;
    private static float eyeWorldY = 0f;
    private static float eyeAppearTimer = 0f;     // 0 -> 1.5s entrance before timers start
    private static float eyeDisappearTimer = 0f;  // 0 -> 1.2s fade out if timer runs out unseen
    private static float eyeLifetime = 0f;        // 30s
    private static float eyeLookCharge = 0f;      // 4s
    private static boolean eyeChargePlaying = false;
    private static float eyeSpawnTimer = 50f;
    private static float eyeHideGlitchTimer = 0f;
    private static boolean eyeHiddenUnderSquares = false;
    private static float eyeHideScreenX = 0f;
    private static float eyeHideScreenY = 0f;
    private static String flashedWord = null;
    private static float flashedWordTimer = 0f;
    private static final Seq<GlitchSquare> glitchSquares = new Seq<>();
    private static final Seq<EyeTrailSquare> eyeTrailSquares = new Seq<>();

    public static final BulletType miniTurretSpike = new BasicBulletType(5.0f, 9f) {{
        width = 5f;
        height = 9f;
        lifetime = 22f;
        pierce = true;
        pierceBuilding = true;
        pierceCap = 2;
        frontColor = Color.valueOf("7a1212");
        backColor = Color.valueOf("3C2B1A");
        status = ModStatuses.spreadCorruption;
        statusDuration = 120f;
        hitEffect = SpreadTreeBlock.spreadDecayEffect;
    }};

    public static final Effect nosoiMistEffect = new Effect(110f, e -> {
        Draw.color(0.16f, 0.02f, 0.02f, e.fout() * 0.24f);
        Fill.circle(e.x + e.fin() * 10f, e.y + e.fin() * 5f, 7f + e.fin() * 10f);
    }).layer(Layer.weather - 1f);

    public static final Effect daggerSmokeEffect = new Effect(24f, e -> {
        Draw.color(0.14f, 0.10f, 0.09f, e.fout() * 0.45f);
        Fill.circle(e.x, e.y, 2.2f + e.fin() * 2.8f);
    }).layer(Layer.groundUnit - 0.1f);

    public static class FloorState {
        public boolean infected;
        public Block oldOverlay;
        public float hp = 100f;
        public float ageSec;
        public float corruption;
        public float healTimer;
        public float graceTimer;
        public float cooldown;
        public float exposedTimer;
        public int rotIndex;
        public boolean bigRootTile;
        public float puppeteerProgress;
    }

    public static class PuppetState {
        public Building build;
        public boolean hasMiniTurret;
        public boolean spawnedTree;
        public int miniTopIndex;
        public float miniOffX, miniOffY, miniRot, miniFireTimer;
        public float factorySpawnTimer;
        public float rootGrowTimer;
    }

    public static class UnitCorruptState {
        public float stage;
        public float walkRootTimer;
    }

    public static class SeedlerLatchState {
        public Unit seedler;
        public Unit host;
        public float offsetAng;
        public float lifeRemaining;
    }

    public static class TelegraphState {
        public int tilePos;
        public Unit target;
        public float timer;
        public boolean canSpread;
    }

    public static class TangleState {
        public Unit unit;
        public int tilePos;
        public float timeRemaining;
        public float lockedRot;
        public boolean spreadDone;
    }

    public static class WorldWord {
        public String text;
        public float x, y, offX, offY, age;
    }

    public static class GlitchSquare {
        public float nx, ny, sizeFrac, life;
        public boolean darkRed;
    }

    public static class EyeTrailSquare {
        public float wx, wy, vx, vy, sizeWorld, life, maxLife;
        public boolean darkRed;
    }

    public static void init() {
        SPREAD_TEAM.name = "nosoi";
        SPREAD_TEAM.color.set(Color.valueOf("4a0606"));
        SPREAD_TEAM.ignoreUnitCap = true;

        Events.on(WorldLoadEvent.class, e -> resetWorldState());

        Events.on(ClientLoadEvent.class, e -> {
            spreadTheme = loadSoundSafe("spread-theme");
            spreadTalk = loadSoundSafe("spread-talk");
            thrustSound = loadSoundSafe("infected-dagger-thrust");
            mainDeathSound = loadSoundSafe("spread-main-death");
            eyeChargeSound = loadSoundSafe("spread-eye-charge");

            groundBlobSprite = findSprite("spread-ground");
            eyePupil[0] = findSprite("spread-eye-pupil1");
            eyePupil[1] = findSprite("spread-eye-pupil2");
            eyeFrame[0] = findSprite("spread-eye-frame1");
            eyeFrame[1] = findSprite("spread-eye-frame2");
            for (int i = 0; i < 3; i++) {
                turretMiniTops[i] = findSprite("spread-turret1-" + (i + 1));
            }

            if (Vars.ui != null && Vars.ui.hudGroup != null) {
                Element hudOverlay = new Element() {
                    @Override
                    public void draw() {
                        if (!Vars.state.isGame()) return;
                        float sw = Core.graphics.getWidth();
                        float sh = Core.graphics.getHeight();
                        if (sw <= 1f || sh <= 1f) return;

                        drawEyeAndGlitchOnScreen(sw, sh);
                        drawStretchedWordTaunt(sw, sh);
                        Draw.reset();
                    }
                };
                hudOverlay.setFillParent(true);
                hudOverlay.touchable = Touchable.disabled;
                Vars.ui.hudGroup.addChild(hudOverlay);
            }
        });

        Events.on(UnitDestroyEvent.class, e -> {
            if (!Vars.state.isGame() || e.unit == null) return;
            Unit u = e.unit;
            UnitCorruptState cst = corruptedUnits.remove(u.id);
            raidingUnitIds.remove(u.id);
            seedlerLatches.remove(u.id);
            tangledUnits.remove(u.id);

            if (u.team == SPREAD_TEAM || Vars.net.client()) return;

            Tile t = Vars.world.tileWorld(u.x, u.y);
            boolean onOrNearSpread = isInfectedFloor(t) || findNearestTreeInRange(u.x, u.y, 88f) != null;
            if (!onOrNearSpread) return;

            if (u.type.health >= 3500f || u.type.hitSize >= 24f) {
                triggerSculkEdgeWave(t, 4, true, true);
                return;
            }

            if (cst != null && cst.stage >= 3.5f && u.type.hitSize >= 12f) {
                triggerSculkEdgeWave(t, 3, true, false);
                return;
            }

            if (Mathf.chance(0.25f) && countLivingDaggers() < getMaxDaggerCap()) {
                spawnInfectedDaggerAt(u.x, u.y);
            }

            triggerSculkEdgeWave(t, 2, false, false);
        });

        Events.on(BlockDestroyEvent.class, e -> {
            if (!Vars.state.isGame() || Vars.net.client() || e.tile == null) return;
            if (e.tile.build != null) puppetBuildings.remove(e.tile.build.id);
            if (e.tile.build != null && e.tile.build.team == SPREAD_TEAM) return;
            if (isInfectedFloor(e.tile) || findNearestTreeInRange(e.tile.worldx(), e.tile.worldy(), 72f) != null) {
                triggerSculkEdgeWave(e.tile, 2, false, false);
            }
        });

        Events.run(Trigger.update, () -> {
            if (!Vars.state.isGame() || Vars.state.isPaused()) {
                currentFlashAlpha = 0f;
                stopEyeChargeSound();
                return;
            }

            float dtSec = Time.delta / 60f;
            if (spawnSoundCooldown > 0f) spawnSoundCooldown -= dtSec;
            if (mainTreeKillCooldown > 0f) mainTreeKillCooldown -= dtSec;
            if (defenseAlertTimer > 0f) defenseAlertTimer -= dtSec;

            if (infectedCount > 0 || !mainTrees.isEmpty() || !normalTrees.isEmpty() || !puppetBuildings.isEmpty()) {
                Vars.state.teams.updateActive(SPREAD_TEAM);
            }

            if (!Vars.net.client()) {
                raidCheckTimer += dtSec;
                if (raidCheckTimer >= 12f) {
                    raidCheckTimer = 0f;
                    runSmartStrategicTick();
                }
            }

            floorTickTimer += Time.delta;
            if (floorTickTimer >= 6f) {
                float elapsedSec = floorTickTimer / 60f;
                floorTickTimer = 0f;
                updateFloorsThrottled(elapsedSec * 4f);
                updatePuppeteeredBuildings(elapsedSec);
            }

            updateTanglesAndTelegraphs(dtSec);

            unitTickTimer += Time.delta;
            if (unitTickTimer >= 12f) {
                float elapsedSec = unitTickTimer / 60f;
                unitTickTimer = 0f;
                updateUnitsAndRoots(elapsedSec);
            }

            if (Vars.headless) return;

            updateMainTreeAudioAndFlash();
            updateEyeAndTaunt(dtSec);
            updateMist(dtSec);
            updateWorldWords(dtSec);
        });

        Events.run(Trigger.draw, () -> {
            if (Vars.headless || !Vars.state.isGame()) return;
            drawVisibleInfectedFloors();
            drawTanglesAndTelegraphs();
            drawPuppeteeredOverlays();
            drawEyeTrailsInWorld();
            drawWorldWords();
            Draw.reset();
        });

        Events.run(Trigger.drawOver, () -> {
            if (Vars.headless || !Vars.state.isGame() || currentFlashAlpha <= 0.005f) return;
            Draw.color(0.26f, 0.02f, 0.02f, currentFlashAlpha);
            Fill.rect(Core.camera.position.x, Core.camera.position.y, Core.camera.width + 16f, Core.camera.height + 16f);
            Draw.reset();
        });
    }

    private static Sound loadSoundSafe(String name) {
        try {
            if (Vars.tree.resolve("sounds/" + name + ".ogg").exists()) {
                return Vars.tree.loadSound(name);
            }
        } catch (Throwable err) {
            Log.err("Failed to load sound: " + name, err);
        }
        return null;
    }

    private static TextureRegion findSprite(String shortName) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
        return r.found() ? r : Core.atlas.find(shortName);
    }

    private static void resetWorldState() {
        normalTrees.clear();
        mainTrees.clear();
        turrets.clear();
        seedPods.clear();
        floorStates.clear();
        floorKeys.clear();
        puppetBuildings.clear();
        corruptedUnits.clear();
        seedlerLatches.clear();
        tangledUnits.clear();
        tangleTelegraphs.clear();
        raidingUnitIds.clear();
        removeKeys.clear();
        worldWords.clear();
        glitchSquares.clear();
        eyeTrailSquares.clear();
        infectedCount = 0;
        floorCheckOffset = 0;
        songTimer = 0f;
        currentFlashAlpha = 0f;
        heartBeatAlpha = 0f;
        isBeating = false;
        audioDuckMult = 1f;
        wasAudible = false;
        floorTickTimer = 0f;
        unitTickTimer = 0f;
        spawnSoundCooldown = 0f;
        mainTreeKillCooldown = 0f;
        raidCheckTimer = 0f;
        mistTimer = 0f;
        defenseAlertTimer = 0f;
        currentRaidTarget = null;
        eyeExists = false;
        eyeAppearTimer = 0f;
        eyeDisappearTimer = 0f;
        eyeLifetime = 0f;
        eyeLookCharge = 0f;
        eyeSpawnTimer = 50f;
        eyeHideGlitchTimer = 0f;
        eyeHiddenUnderSquares = false;
        flashedWord = null;
        flashedWordTimer = 0f;
        stopEyeChargeSound();
    }

    public static void ensureSpreadTeam(Building b) {
        if (b == null) return;
        if (b.team != SPREAD_TEAM) {
            b.changeTeam(SPREAD_TEAM);
            Vars.state.teams.updateActive(SPREAD_TEAM);
            Vars.state.teams.updateTeamStats();
        }
    }

    public static void registerTurret(SpreadTurretBuild t) {
        if (!turrets.contains(t, true)) turrets.add(t);
    }

    public static void unregisterTurret(SpreadTurretBuild t) {
        turrets.remove(t, true);
    }

    public static void registerSeedPod(SeedPodBuild p) {
        if (!seedPods.contains(p, true)) seedPods.add(p);
    }

    public static void unregisterSeedPod(SeedPodBuild p) {
        seedPods.remove(p, true);
    }

    public static void onMainTreeKilled(float x, float y) {
        mainTreeKillCooldown = 60f;
        if (!Vars.headless) {
            if (mainDeathSound != null) {
                mainDeathSound.at(x, y, 1f, 1f * audioDuckMult);
            } else {
                Sounds.plantBreak.at(x, y, 0.7f, 1f * audioDuckMult);
            }
        }
    }

    public static void reportTreeAttacked(float x, float y) {
        defenseAlertPos.set(x, y);
        defenseAlertTimer = 10f;
    }

    public static boolean hasDefenseAlertNear(float ux, float uy, float range) {
        return defenseAlertTimer > 0f && Mathf.within(ux, uy, defenseAlertPos.x, defenseAlertPos.y, range);
    }

    public static Vec2 getDefenseAlertPos() {
        return defenseAlertPos;
    }

    public static boolean isRaiding(Unit unit) {
        return unit != null && raidingUnitIds.contains(unit.id);
    }

    public static Teamc getRaidTargetForUnit(Unit u) {
        if (currentRaidTarget != null) {
            if (currentRaidTarget instanceof Building b && b.isValid() && b.team != SPREAD_TEAM) return b;
            if (currentRaidTarget instanceof Unit tu && tu.isAdded() && !tu.dead && tu.team != SPREAD_TEAM) return tu;
        }
        return findPriorityRaidTarget(u.x, u.y);
    }

    public static void onRaidUnitIdle(Unit u) {
        Teamc next = findPriorityRaidTarget(u.x, u.y);
        if (next != null) {
            currentRaidTarget = next;
        } else if (!Vars.net.client()) {
            // Grow forest right here if enemy targets are gone
            Tile t = Vars.world.tileWorld(u.x, u.y);
            if (t != null && canSpreadHere(t)) infectTile(t, 0.2f, false);
        }
    }

    // Throttled every 12s: Smart Raid (requires 2+ Main Trees, 2 guards/Main Tree, squad >= defenders + 2) + Low-defense 2x2+ tree growth!
    private static void runSmartStrategicTick() {
        // 1. Random chance for Nosoi to grow a Normal Tree on a low-defense 2x2+ captured building spot!
        if (!puppetBuildings.isEmpty() && normalTrees.size < MAX_NORMAL_TREES && Mathf.chance(0.22f)) {
            for (IntMap.Entry<PuppetState> entry : puppetBuildings.entries()) {
                PuppetState ps = entry.value;
                Building b = ps.build;
                if (b == null || !b.isValid() || ps.spawnedTree || b.block.size < 2) continue;
                int defenders = countNearbyDefenders(b.x, b.y, 96f);
                if (defenders <= 1 && tryGrowTreeNearCaptured(b)) {
                    ps.spawnedTree = true;
                    break;
                }
            }
        }

        // 2. Smart Raid requires 2+ Main Trees (1 Main Tree = defense only!)
        if (mainTrees.size < 2) return;
        if (!Mathf.chance(0.45f)) return;

        int requiredGuards = mainTrees.size * 2;
        Seq<Unit> idleDaggers = new Seq<>();
        Seq<Unit> idleSeedlers = new Seq<>();

        for (Unit u : Groups.unit) {
            if (u.team != SPREAD_TEAM || u.dead || raidingUnitIds.contains(u.id)) continue;
            if (u.type == ModUnits.infectedDagger) idleDaggers.add(u);
            else if ((u.type == ModUnits.seedler || u.type == ModUnits.seedler3) && getLatchedHost(u) == null) idleSeedlers.add(u);
        }

        int surplusDaggers = idleDaggers.size - requiredGuards;
        if (surplusDaggers <= 0) return;

        int totalSquad = surplusDaggers + idleSeedlers.size;
        SpreadMainTreeBuild origin = mainTrees.random();
        if (origin == null || !origin.isValid()) return;

        Teamc target = findPriorityRaidTarget(origin.x, origin.y);
        if (target == null) return;

        int nearbyDefenders = countNearbyDefenders(target.x(), target.y(), 96f); // ~12 tiles
        if (totalSquad >= nearbyDefenders + 2) {
            currentRaidTarget = target;
            for (int i = requiredGuards; i < idleDaggers.size; i++) {
                raidingUnitIds.add(idleDaggers.get(i).id);
            }
            for (int i = 0; i < idleSeedlers.size; i++) {
                raidingUnitIds.add(idleSeedlers.get(i).id);
            }
        }
    }

    private static int countNearbyDefenders(float tx, float ty, float radius) {
        int[] count = {0};
        Units.nearbyEnemies(SPREAD_TEAM, tx, ty, radius, u -> {
            if (u.within(tx, ty, radius)) count[0]++;
        });
        int rTiles = Mathf.ceil(radius / 8f);
        int cx = Mathf.round(tx / 8f);
        int cy = Mathf.round(ty / 8f);
        for (int dx = -rTiles; dx <= rTiles; dx += 2) {
            for (int dy = -rTiles; dy <= rTiles; dy += 2) {
                Tile tile = Vars.world.tile(cx + dx, cy + dy);
                if (tile != null && tile.build != null && tile.build.team != SPREAD_TEAM && tile.build.block instanceof Turret) {
                    count[0]++;
                }
            }
        }
        return count[0];
    }

    // Priority: 1) small defenses -> 2) production/factories -> 3) Core last!
    private static Teamc findPriorityRaidTarget(float fromX, float fromY) {
        Building smallDefense = Vars.indexer.findEnemyTile(SPREAD_TEAM, fromX, fromY, 1600f,
            b -> b.block.targetable && !(b instanceof CoreBuild) && b.block.size <= 2 && (b.block instanceof Turret || b.block instanceof Wall));
        if (smallDefense != null) return smallDefense;

        Building production = Vars.indexer.findEnemyTile(SPREAD_TEAM, fromX, fromY, 1600f,
            b -> b.block.targetable && !(b instanceof CoreBuild) && (b instanceof UnitFactoryBuild || b.block.hasItems));
        if (production != null) return production;

        Building anyNonCore = Vars.indexer.findEnemyTile(SPREAD_TEAM, fromX, fromY, 1600f,
            b -> b.block.targetable && !(b instanceof CoreBuild));
        if (anyNonCore != null) return anyNonCore;

        return Vars.state.teams.closestEnemyCore(fromX, fromY, SPREAD_TEAM);
    }

    private static boolean tryGrowTreeNearCaptured(Building b) {
        if (b == null || b.block.size < 2) return false;
        int offset = (b.block.size / 2) + 1;
        for (int tries = 0; tries < 6; tries++) {
            int dx = Mathf.random(-offset - 1, offset + 1);
            int dy = Mathf.random(-offset - 1, offset + 1);
            Tile dest = Vars.world.tile(b.tileX() + dx, b.tileY() + dy);
            if (dest != null && dest.block() == Blocks.air && dest.floor() != null && dest.floor().placeableOn
                && !dest.isDeep() && canSpreadHere(dest) && isSpaceClearForNormalTree(dest, 4)) {
                dest.setBlock(ModBlocks.spreadTree, SPREAD_TEAM);
                SpreadTreeBlock.spreadGrowEffect.at(dest.worldx(), dest.worldy());
                return true;
            }
        }
        return false;
    }

    public static void seedlerInfectBuilding(Building b, float dtSec) {
        if (b == null || !b.isValid() || b.team == SPREAD_TEAM) return;
        Tile t = b.tile;
        if (t == null) return;
        FloorState st = floorStates.get(t.pos());
        if (st == null) {
            infectTile(t, 0.35f, false);
            st = floorStates.get(t.pos());
        }
        if (st != null) {
            st.puppeteerProgress += dtSec * 0.45f; // Accelerates capture on contact!
            if (st.puppeteerProgress >= 1f) {
                st.puppeteerProgress = 0f;
                captureBuilding(b);
            }
        }
    }

    public static float breatheScale(float seed, float speed, float amount) {
        return 1f + Mathf.sin(Time.time + seed, speed, amount);
    }

    public static void playSpawnFeedback(Tile tile, boolean isMain) {
        if (tile == null || Vars.headless) return;
        float wx = tile.worldx();
        float wy = tile.worldy();

        if (spawnSoundCooldown <= 0f) {
            Sounds.plantBreak.at(wx, wy, isMain ? 0.85f : 1.05f, (isMain ? 0.9f : 0.45f) * audioDuckMult);
            spawnSoundCooldown = isMain ? 0f : 0.14f;
        }

        if (Mathf.within(Core.camera.position.x, Core.camera.position.y, wx, wy, 420f)) {
            Effect.shake(isMain ? 5f : 1.5f, isMain ? 16f : 6f, wx, wy);
        }
    }

    public static void playThrustSound(float x, float y) {
        if (Vars.headless) return;
        if (thrustSound != null) {
            thrustSound.at(x, y, 1f, audioDuckMult);
        } else {
            Sounds.plantBreak.at(x, y, 1.4f, 0.55f * audioDuckMult);
        }
    }

    public static void spawnDaggerSmoke(Unit unit) {
        if (Vars.headless || !Mathf.chanceDelta(0.35)) return;
        daggerSmokeEffect.at(unit.x + Mathf.range(3f), unit.y + Mathf.range(3f));
    }

    public static void spawnWorldSpreadWord(float wx, float wy) {
        if (Vars.headless || worldWords.size > 12) return;
        WorldWord w = new WorldWord();
        w.text = WORLD_WORD_LIST[Mathf.random(WORLD_WORD_LIST.length - 1)];
        w.x = wx;
        w.y = wy;
        w.offX = Mathf.range(10f);
        w.offY = Mathf.random(6f, 14f);
        w.age = 0f;
        worldWords.add(w);
    }

    private static void updateWorldWords(float dtSec) {
        for (int i = worldWords.size - 1; i >= 0; i--) {
            WorldWord w = worldWords.get(i);
            w.age += dtSec;
            if (w.age >= 1.1f) worldWords.remove(i);
        }
    }

    private static void drawWorldWords() {
        if (worldWords.isEmpty()) return;
        Draw.z(Layer.flyingUnit + 2f);
        float prevX = Math.max(0.05f, Fonts.def.getScaleX());
        float prevY = Math.max(0.05f, Fonts.def.getScaleY());
        Fonts.def.getData().setScale(0.24f);

        for (int i = 0; i < worldWords.size; i++) {
            WorldWord w = worldWords.get(i);
            float alpha = 1f - Mathf.clamp(w.age / 1.1f, 0f, 1f);
            float sx = w.x + w.offX + Mathf.range(0.6f);
            float sy = w.y + w.offY + w.age * 10f;

            Fonts.def.setColor(0.55f, 0.04f, 0.04f, alpha);
            Fonts.def.draw(w.text, sx, sy, 0f, Align.center, false);
        }

        Fonts.def.setColor(Color.white);
        Fonts.def.getData().setScale(prevX, prevY);
    }

    private static void updateMainTreeAudioAndFlash() {
        if (mainTrees.isEmpty()) {
            wasAudible = false;
            songTimer = 0f;
            currentFlashAlpha = 0f;
            heartBeatAlpha = 0f;
            isBeating = false;
            return;
        }

        Rect screen = Core.camera.bounds(Tmp.r1);
        float maxProx = 0f;

        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild main = mainTrees.get(i);
            if (main == null || !main.isValid()) continue;

            if (screen.contains(main.x, main.y)) {
                maxProx = 1f;
                break;
            }

            float cx = Mathf.clamp(main.x, screen.x, screen.x + screen.width);
            float cy = Mathf.clamp(main.y, screen.y, screen.y + screen.height);
            float edgeDst = Mathf.dst(main.x, main.y, cx, cy);

            if (edgeDst < WARN_RANGE) {
                float near = (1f - (edgeDst / WARN_RANGE)) * 0.35f;
                if (near > maxProx) maxProx = near;
            }
        }

        if (maxProx > 0.01f) {
            if (!wasAudible) {
                songTimer = 0f;
                wasAudible = true;
            }

            songTimer = (songTimer + Time.delta / 60f) % SONG_LENGTH_SEC;
            float beatPhase = songTimer % BEAT_PERIOD_SEC;

            isBeating = beatPhase >= HEART_START_SEC && beatPhase <= HEART_START_SEC + HEART_DURATION_SEC;
            heartBeatAlpha = isBeating ? (1f - Mathf.clamp((beatPhase - HEART_START_SEC) / HEART_DURATION_SEC, 0f, 1f)) : 0f;

            float flash = 0f;
            if (beatPhase >= FLASH_START_SEC) {
                float ft = (beatPhase - FLASH_START_SEC) / FLASH_DURATION_SEC;
                flash = 1f - Mathf.pow(Mathf.clamp(ft, 0f, 1f), 1.6f);
            }
            currentFlashAlpha = flash * maxProx * 0.78f;

            if (spreadTheme != null) {
                Vars.control.sound.loop(spreadTheme, maxProx * 0.75f * audioDuckMult);
            }
        } else {
            wasAudible = false;
            songTimer = 0f;
            currentFlashAlpha = 0f;
            heartBeatAlpha = 0f;
            isBeating = false;
        }
    }

    private static void stopEyeChargeSound() {
        if (eyeChargePlaying && eyeChargeSound != null) {
            eyeChargeSound.stop();
        }
        eyeChargePlaying = false;
    }

    private static void updateEyeAndTaunt(float dtSec) {
        if (flashedWordTimer > 0f) {
            flashedWordTimer -= dtSec;
            if (flashedWordTimer <= 0f) flashedWord = null;
        }

        for (int i = glitchSquares.size - 1; i >= 0; i--) {
            GlitchSquare sq = glitchSquares.get(i);
            sq.life -= dtSec;
            if (sq.life <= 0f) glitchSquares.remove(i);
        }

        for (int i = eyeTrailSquares.size - 1; i >= 0; i--) {
            EyeTrailSquare tr = eyeTrailSquares.get(i);
            tr.life -= dtSec;
            tr.wx += tr.vx * dtSec;
            tr.wy += tr.vy * dtSec;
            if (tr.life <= 0f) eyeTrailSquares.remove(i);
        }

        if (mainTrees.isEmpty()) {
            eyeExists = false;
            eyeLookCharge = 0f;
            audioDuckMult = 1f;
            stopEyeChargeSound();
            return;
        }

        if (!eyeExists && eyeHideGlitchTimer <= 0f && eyeDisappearTimer <= 0f) {
            eyeSpawnTimer -= dtSec;
            if (eyeSpawnTimer <= 0f) {
                SpreadMainTreeBuild m = mainTrees.random();
                if (m != null && m.isValid()) {
                    eyeExists = true;
                    eyeWorldX = m.x + Mathf.range(140f);
                    eyeWorldY = m.y + Mathf.range(140f);
                    eyeAppearTimer = 0f;    // Starts 1.5s appear animation
                    eyeDisappearTimer = 0f;
                    eyeLifetime = 30f;
                    eyeLookCharge = 0f;
                    eyeHiddenUnderSquares = false;
                    eyeSpawnTimer = Mathf.random(50f, 75f);
                }
            }
        }

        if (eyeHideGlitchTimer > 0f) {
            eyeHideGlitchTimer -= dtSec;
            if (eyeHideGlitchTimer <= 0f) {
                eyeHiddenUnderSquares = false;
                audioDuckMult = 1f;
            }
            return;
        }

        // Smooth fade-out if 30s lifetime expired without looking
        if (eyeDisappearTimer > 0f) {
            eyeDisappearTimer -= dtSec;
            if (eyeTrailSquares.size < 24 && Mathf.chance(0.45f)) spawnEyeTrailSquare();
            if (eyeDisappearTimer <= 0f) {
                eyeExists = false;
            }
            return;
        }

        if (!eyeExists) {
            audioDuckMult = 1f;
            stopEyeChargeSound();
            return;
        }

        // Spawn trailing square particles around the Eye in the world!
        if (eyeTrailSquares.size < 26 && Mathf.chance(0.4f)) {
            spawnEyeTrailSquare();
        }

        // 1.5s appear animation: neither 30s lifetime nor 4s charge counts down until appear finishes!
        if (eyeAppearTimer < 1.5f) {
            eyeAppearTimer += dtSec;
            return;
        }

        eyeLifetime -= dtSec;
        if (eyeLifetime <= 0f) {
            eyeDisappearTimer = 1.2f;
            eyeLookCharge = 0f;
            audioDuckMult = 1f;
            stopEyeChargeSound();
            return;
        }

        Rect screen = Core.camera.bounds(Tmp.r1);
        boolean onScreen = screen.contains(eyeWorldX, eyeWorldY);

        if (onScreen) {
            eyeLookCharge += dtSec;
            audioDuckMult = Mathf.lerp(0.45f, 0.12f, Mathf.clamp(eyeLookCharge / 4f, 0f, 1f));

            if (!eyeChargePlaying && eyeChargeSound != null) {
                eyeChargeSound.loop(0.85f);
                eyeChargePlaying = true;
            }

            float intensity = Mathf.clamp(eyeLookCharge / 4f, 0f, 1f);
            int spawnCap = 14 + Mathf.round(intensity * 26f);
            if (glitchSquares.size < spawnCap && Mathf.chance(0.55f + intensity * 0.4f)) {
                spawnGlitchSquare(false);
            }

            if (eyeLookCharge >= 4f) {
                Core.camera.project(Tmp.v1.set(eyeWorldX, eyeWorldY));
                eyeHideScreenX = Tmp.v1.x;
                eyeHideScreenY = Tmp.v1.y;

                for (int i = 0; i < 16; i++) spawnGlitchSquare(true);
                eyeExists = false;
                eyeLookCharge = 0f;
                eyeHiddenUnderSquares = true;
                eyeHideGlitchTimer = 0.42f;
                stopEyeChargeSound();
                audioDuckMult = 1f;

                flashedWord = TAUNT_WORDS[Mathf.random(TAUNT_WORDS.length - 1)];
                flashedWordTimer = 1.15f;
                if (spreadTalk != null) {
                    spreadTalk.at(Core.camera.position.x, Core.camera.position.y, 1f, 0.9f);
                }
            }
        } else {
            eyeLookCharge = 0f;
            audioDuckMult = 1f;
            stopEyeChargeSound();
        }
    }

    private static void spawnEyeTrailSquare() {
        EyeTrailSquare tr = new EyeTrailSquare();
        tr.wx = eyeWorldX + Mathf.range(18f);
        tr.wy = eyeWorldY + Mathf.range(18f);
        tr.vx = Mathf.range(14f);
        tr.vy = Mathf.range(14f);
        tr.sizeWorld = Mathf.random(4f, 12f);
        tr.maxLife = Mathf.random(0.45f, 1.0f);
        tr.life = tr.maxLife;
        tr.darkRed = Mathf.chance(0.35f);
        eyeTrailSquares.add(tr);
    }

    private static void drawEyeTrailsInWorld() {
        if (eyeTrailSquares.isEmpty()) return;
        TextureRegion whiteSq = Core.atlas.white();
        Draw.z(Layer.flyingUnit + 1.5f);
        for (int i = 0; i < eyeTrailSquares.size; i++) {
            EyeTrailSquare tr = eyeTrailSquares.get(i);
            float a = Mathf.clamp(tr.life / tr.maxLife, 0f, 1f) * 0.85f;
            float sz = tr.sizeWorld * (0.4f + 0.6f * (tr.life / tr.maxLife));
            Draw.color(tr.darkRed ? 0.30f : 0.02f, 0.01f, 0.01f, a);
            Draw.rect(whiteSq, tr.wx, tr.wy, sz, sz);
        }
    }

    private static void spawnGlitchSquare(boolean nearEye) {
        GlitchSquare sq = new GlitchSquare();
        float sw = Math.max(1f, Core.graphics.getWidth());
        float sh = Math.max(1f, Core.graphics.getHeight());
        if (nearEye) {
            sq.nx = Mathf.clamp(eyeHideScreenX / sw + Mathf.range(0.14f), 0.05f, 0.95f);
            sq.ny = Mathf.clamp(eyeHideScreenY / sh + Mathf.range(0.14f), 0.05f, 0.95f);
            sq.sizeFrac = Mathf.random(0.06f, 0.16f);
        } else {
            sq.nx = Mathf.random(0.06f, 0.94f);
            sq.ny = Mathf.random(0.06f, 0.94f);
            sq.sizeFrac = Mathf.random(0.04f, 0.13f);
        }
        sq.life = Mathf.random(0.08f, 0.22f);
        sq.darkRed = Mathf.chance(0.45f);
        glitchSquares.add(sq);
    }

    private static void drawEyeAndGlitchOnScreen(float screenW, float screenH) {
        TextureRegion whiteSq = Core.atlas.white();
        float minDim = Math.min(screenW, screenH);

        for (int i = 0; i < glitchSquares.size; i++) {
            GlitchSquare sq = glitchSquares.get(i);
            float side = sq.sizeFrac * minDim;
            Draw.color(sq.darkRed ? 0.34f : 0.02f, 0.01f, 0.01f, 0.9f);
            Draw.rect(whiteSq, sq.nx * screenW, sq.ny * screenH, side, side);
        }

        if (eyeExists && !eyeHiddenUnderSquares) {
            Rect screen = Core.camera.bounds(Tmp.r1);
            if (!screen.contains(eyeWorldX, eyeWorldY)) return;

            Core.camera.project(Tmp.v1.set(eyeWorldX, eyeWorldY));
            float ex = Tmp.v1.x;
            float ey = Tmp.v1.y;

            float visAlpha = 1f;
            if (eyeAppearTimer < 1.5f) visAlpha = Mathf.clamp(eyeAppearTimer / 1.5f, 0f, 1f);
            else if (eyeDisappearTimer > 0f) visAlpha = Mathf.clamp(eyeDisappearTimer / 1.2f, 0f, 1f);

            float eyeSize = minDim * 0.22f * Mathf.lerp(0.55f, 1f, visAlpha);
            int frameIdx = Mathf.floor(Time.time / 5f) % 2;

            // Trailing dark square cluster right behind Eye (no single solid block!)
            for (int t = 0; t < 4; t++) {
                float offX = Mathf.sin(Time.time * 0.2f + t * 1.7f) * eyeSize * 0.14f;
                float offY = Mathf.cos(Time.time * 0.22f + t * 2.1f) * eyeSize * 0.14f;
                float tSide = eyeSize * (0.55f - t * 0.08f);
                Draw.color(t == 3 ? 0.22f : 0f, 0f, 0f, 0.8f * visAlpha);
                Draw.rect(whiteSq, ex + offX, ey + offY, tSide, tSide);
            }

            TextureRegion fReg = eyeFrame[frameIdx] != null && eyeFrame[frameIdx].found() ? eyeFrame[frameIdx] : eyeFrame[0];
            TextureRegion pReg = eyePupil[frameIdx] != null && eyePupil[frameIdx].found() ? eyePupil[frameIdx] : eyePupil[0];

            Draw.color(1f, 1f, 1f, visAlpha);
            if (fReg != null && fReg.found()) {
                Draw.rect(fReg, ex, ey, eyeSize, eyeSize);
            }
            if (pReg != null && pReg.found()) {
                float pShakeX = Mathf.range(eyeSize * 0.06f);
                float pShakeY = Mathf.range(eyeSize * 0.05f);
                float pupilSize = eyeSize * 0.74f;
                Draw.rect(pReg, ex + pShakeX, ey + pShakeY, pupilSize, pupilSize);
            }

            if (eyeLookCharge > 3.4f) {
                for (int c = 0; c < 8; c++) {
                    float coverSide = eyeSize * Mathf.random(0.4f, 0.75f);
                    Draw.color(c % 2 == 0 ? 0.02f : 0.28f, 0.01f, 0.01f, 0.96f);
                    Draw.rect(whiteSq, ex + Mathf.range(eyeSize * 0.26f), ey + Mathf.range(eyeSize * 0.26f), coverSide, coverSide);
                }
            }
        }
    }

    private static void drawStretchedWordTaunt(float screenW, float screenH) {
        if (flashedWord == null || flashedWordTimer <= 0f) return;

        float prevX = Math.max(0.05f, Fonts.def.getScaleX());
        float prevY = Math.max(0.05f, Fonts.def.getScaleY());

        Fonts.def.getData().setScale(1f, 1f);
        tauntLayout.setText(Fonts.def, flashedWord);
        float baseW = Math.max(1f, tauntLayout.width);
        float baseH = Math.max(1f, tauntLayout.height);

        float scaleX = Math.max(0.05f, (screenW * 0.82f) / baseW);
        float scaleY = Math.max(0.05f, (screenH * 0.58f) / baseH);
        Fonts.def.getData().setScale(scaleX, scaleY);

        float alpha = 0.5f * Mathf.clamp(flashedWordTimer / 0.3f, 0f, 1f);
        Fonts.def.setColor(0.68f, 0.04f, 0.04f, alpha);
        Fonts.def.draw(flashedWord, screenW * 0.5f, screenH * 0.5f + (baseH * scaleY) * 0.5f, 0f, Align.center, false);

        Fonts.def.setColor(Color.white);
        Fonts.def.getData().setScale(prevX, prevY);
    }

    private static void updateMist(float dtSec) {
        mistTimer += dtSec;
        if (mistTimer < 0.22f) return;
        mistTimer = 0f;

        if (!mainTrees.isEmpty()) {
            SpreadMainTreeBuild m = mainTrees.random();
            if (m != null && m.isValid()) {
                nosoiMistEffect.at(m.x + Mathf.range(56f), m.y + Mathf.range(56f));
            }
        }
        if (!normalTrees.isEmpty()) {
            SpreadTreeBuild t = normalTrees.random();
            if (t != null && t.isValid()) {
                nosoiMistEffect.at(t.x + Mathf.range(36f), t.y + Mathf.range(36f));
            }
        }
    }

    private static void triggerSculkEdgeWave(Tile center, int radius, boolean canSpawnTree, boolean spawnMainTree) {
        if (center == null) return;

        Tile waveOrigin = center;
        if (isInfectedFloor(center)) {
            Tile edge = findNearestUninfectedEdge(center, 14);
            if (edge != null) waveOrigin = edge;
        }

        // 45s Sculk grace period so death-spread roots persist long enough for a tree to form!
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                if (dx * dx + dy * dy > radius * radius) continue;
                Tile t = Vars.world.tile(waveOrigin.x + dx, waveOrigin.y + dy);
                if (t != null && canSpreadHere(t)) {
                    infectTileWithGrace(t, 0.25f, dx == 0 && dy == 0, 45f);
                }
            }
        }

        if (spawnMainTree && canEvolveMainTree(waveOrigin, false, false)) {
            evolveIntoMainTree(waveOrigin);
            return;
        }

        if (canSpawnTree && normalTrees.size < MAX_NORMAL_TREES) {
            for (int i = 0; i < 4; i++) {
                Tile dest = Vars.world.tile(waveOrigin.x + Mathf.random(-2, 2), waveOrigin.y + Mathf.random(-2, 2));
                if (dest != null && dest.block() == Blocks.air && dest.floor() != null && dest.floor().placeableOn
                    && !dest.isDeep() && canSpreadHere(dest) && isSpaceClearForNormalTree(dest, 5)) {
                    dest.setBlock(ModBlocks.spreadTree, SPREAD_TEAM);
                    SpreadTreeBlock.spreadGrowEffect.at(dest.worldx(), dest.worldy());
                    break;
                }
            }
        }
    }

    private static Tile findNearestUninfectedEdge(Tile start, int maxRadius) {
        for (int r = 1; r <= maxRadius; r++) {
            for (int tries = 0; tries < 8; tries++) {
                int dx = Mathf.random(-r, r);
                int dy = Mathf.random(-r, r);
                Tile t = Vars.world.tile(start.x + dx, start.y + dy);
                if (t != null && !isInfectedFloor(t) && canSpreadHere(t) && t.floor() != null && t.floor().placeableOn && !t.isDeep()) {
                    return t;
                }
            }
        }
        return null;
    }

    public static int getMaxDaggerCap() {
        return mainTrees.size * 5;
    }

    public static int countLivingDaggers() {
        int c = 0;
        for (Unit u : Groups.unit) {
            if (u.team == SPREAD_TEAM && u.type == ModUnits.infectedDagger && !u.dead) c++;
        }
        return c;
    }

    public static int getMaxSeedlerCap() {
        return mainTrees.isEmpty() ? 5 : mainTrees.size * 5;
    }

    public static int countLivingSeedlers() {
        int c = 0;
        for (Unit u : Groups.unit) {
            if (u.team == SPREAD_TEAM && (u.type == ModUnits.seedler || u.type == ModUnits.seedler3) && !u.dead) c++;
        }
        return c;
    }

    public static boolean canSpawnSeedler() {
        return countLivingSeedlers() < getMaxSeedlerCap();
    }

    public static void spawnSeedler(float wx, float wy) {
        if (!canSpawnSeedler()) return;
        Unit u = (Mathf.chance(0.5) ? ModUnits.seedler : ModUnits.seedler3).spawn(SPREAD_TEAM, wx, wy);
        if (u != null) SpreadTreeBlock.spreadGrowEffect.at(wx, wy);
    }

    public static void onInfectedDaggerKilled(Unit dagger) {
        if (dagger == null || Vars.net.client()) return;
        int count = Mathf.random(1, 2);
        for (int i = 0; i < count; i++) {
            if (!canSpawnSeedler()) break;
            spawnSeedler(dagger.x + Mathf.range(6f), dagger.y + Mathf.range(6f));
        }
    }

    public static void onSeedlerRemoved(Unit seedler) {
        if (seedler != null) seedlerLatches.remove(seedler.id);
    }

    private static void spawnInfectedDaggerAt(float wx, float wy) {
        if (ModUnits.infectedDagger == null || countLivingDaggers() >= getMaxDaggerCap()) return;
        Unit u = ModUnits.infectedDagger.spawn(SPREAD_TEAM, wx, wy);
        if (u != null) SpreadTreeBlock.spreadGrowEffect.at(wx, wy);
    }

    public static boolean isUnitTangled(Unit u) {
        return u != null && tangledUnits.containsKey(u.id);
    }

    public static int getHostLatchCap(Unit host) {
        int base;
        if (host.hitSize < 12f) base = 1;
        else if (host.hitSize < 18f) base = 3;
        else if (host.hitSize < 24f) base = 5;
        else if (host.hitSize < 32f) base = 8;
        else base = 10;
        return isUnitTangled(host) ? Math.min(base, 3) : base;
    }

    public static int countLatchedOnHost(Unit host) {
        int c = 0;
        for (IntMap.Entry<SeedlerLatchState> entry : seedlerLatches.entries()) {
            if (entry.value.host == host) c++;
        }
        return c;
    }

    public static boolean canAcceptMoreSeedlers(Unit host) {
        return host != null && host.isAdded() && !host.dead && countLatchedOnHost(host) < getHostLatchCap(host);
    }

    public static Unit getLatchedHost(Unit seedler) {
        if (seedler == null) return null;
        SeedlerLatchState st = seedlerLatches.get(seedler.id);
        return st != null ? st.host : null;
    }

    public static void updateSeedlerBehavior(Unit seedler) {
        if (seedler == null || seedler.dead) return;
        SeedlerLatchState st = seedlerLatches.get(seedler.id);

        if (st != null) {
            if (st.host == null || !st.host.isAdded() || st.host.dead) {
                seedlerLatches.remove(seedler.id);
                return;
            }
            float dt = Time.delta / 60f;
            st.lifeRemaining -= dt;
            float dist = Math.max(2f, st.host.hitSize * 0.55f);
            seedler.set(st.host.x + Angles.trnsx(st.offsetAng, dist), st.host.y + Angles.trnsy(st.offsetAng, dist));
            seedler.rotation = seedler.angleTo(st.host);
            seedler.vel.setZero();

            float drainDps = st.host.maxHealth * 0.015f + 4f;
            st.host.damage(drainDps * dt);
            applyUnitCorruption(st.host, 0.5f * dt);

            if (st.lifeRemaining <= 0f) {
                seedlerLatches.remove(seedler.id);
                seedler.kill();
            }
            return;
        }

        Unit openHost = Units.closestEnemy(seedler.team, seedler.x, seedler.y, 16f,
            u -> u.isGrounded() && canAcceptMoreSeedlers(u));
        if (openHost != null) {
            SeedlerLatchState nl = new SeedlerLatchState();
            nl.seedler = seedler;
            nl.host = openHost;
            nl.offsetAng = openHost.angleTo(seedler);
            nl.lifeRemaining = 30f;
            seedlerLatches.put(seedler.id, nl);
        } else {
            Tile t = Vars.world.tileWorld(seedler.x, seedler.y);
            if (t != null && !isInfectedFloor(t) && canSpreadHere(t) && Mathf.chanceDelta(0.05)) {
                infectTile(t, 0.1f, false);
            }
        }
    }

    private static void startTangleTelegraph(Unit target, Tile tile, boolean canSpread) {
        if (target == null || tile == null || isUnitTangled(target) || tangleTelegraphs.containsKey(target.id)) return;
        FloorState st = floorStates.get(tile.pos());
        if (st == null || !st.infected || st.ageSec < 60f || st.exposedTimer > 0f) return;

        TelegraphState ts = new TelegraphState();
        ts.tilePos = tile.pos();
        ts.target = target;
        ts.timer = 0.4f;
        ts.canSpread = canSpread;
        tangleTelegraphs.put(target.id, ts);
    }

    private static void pinUnit(Unit u, Tile tile, boolean allowSpread) {
        if (u == null || !u.isAdded() || u.dead || tile == null || isUnitTangled(u)) return;

        int matureNeighbors = 0;
        for (int i = 0; i < 8; i++) {
            Tile n = Vars.world.tile(tile.x + dirX[i], tile.y + dirY[i]);
            if (isMatureRootTile(n)) matureNeighbors++;
        }

        TangleState ts = new TangleState();
        ts.unit = u;
        ts.tilePos = tile.pos();
        ts.timeRemaining = Math.min(20f, 12f + matureNeighbors * 1.1f);
        ts.lockedRot = u.rotation;
        ts.spreadDone = !allowSpread;
        tangledUnits.put(u.id, ts);
        u.apply(ModStatuses.spreadRootTrap, ts.timeRemaining * 60f);

        if (allowSpread && !Vars.net.client()) {
            int[] added = {0};
            Units.nearbyEnemies(SPREAD_TEAM, u.x, u.y, 24f, other -> {
                if (added[0] >= 2) return;
                if (other != u && other.isGrounded() && !isUnitTangled(other) && other.within(u.x, u.y, 24f)) {
                    added[0]++;
                    Tile ot = Vars.world.tileWorld(other.x, other.y);
                    startTangleTelegraph(other, ot != null ? ot : tile, false);
                }
            });
        }
    }

    private static void updateTanglesAndTelegraphs(float dtSec) {
        if (!tangleTelegraphs.isEmpty()) {
            removeKeys.clear();
            for (IntMap.Entry<TelegraphState> entry : tangleTelegraphs.entries()) {
                TelegraphState ts = entry.value;
                if (ts.target == null || !ts.target.isAdded() || ts.target.dead) {
                    removeKeys.add(entry.key);
                    continue;
                }
                ts.timer -= dtSec;
                if (ts.timer <= 0f) {
                    removeKeys.add(entry.key);
                    Tile t = Vars.world.tile(ts.tilePos);
                    if (t != null && ts.target.within(t.worldx(), t.worldy(), 16f)) {
                        pinUnit(ts.target, t, ts.canSpread);
                    }
                }
            }
            for (int i = 0; i < removeKeys.size; i++) tangleTelegraphs.remove(removeKeys.get(i));
        }

        if (!tangledUnits.isEmpty()) {
            removeKeys.clear();
            for (IntMap.Entry<TangleState> entry : tangledUnits.entries()) {
                TangleState ts = entry.value;
                Unit u = ts.unit;
                if (u == null || !u.isAdded() || u.dead) {
                    removeKeys.add(entry.key);
                    continue;
                }

                u.vel.setZero();
                u.rotation = Angles.moveToward(u.rotation, ts.lockedRot, 999f);

                Tile t = Vars.world.tile(ts.tilePos);
                boolean firePresent = (t != null && Fires.has(t.x, t.y))
                    || u.hasEffect(StatusEffects.burning)
                    || u.hasEffect(StatusEffects.melting);

                if (firePresent) {
                    ts.timeRemaining -= dtSec * 4.5f;
                    if (t != null) damageFloor(t.pos(), 35f * dtSec);
                } else {
                    ts.timeRemaining -= dtSec;
                }

                if (ts.timeRemaining <= 0f) {
                    u.unapply(ModStatuses.spreadRootTrap);
                    if (t != null) {
                        FloorState fs = floorStates.get(t.pos());
                        if (fs != null) fs.exposedTimer = 4.5f;
                    }
                    removeKeys.add(entry.key);
                }
            }
            for (int i = 0; i < removeKeys.size; i++) tangledUnits.remove(removeKeys.get(i));
        }
    }

    private static void drawTanglesAndTelegraphs() {
        Draw.z(Layer.floor + 0.8f);
        for (IntMap.Entry<TelegraphState> entry : tangleTelegraphs.entries()) {
            TelegraphState ts = entry.value;
            Tile t = Vars.world.tile(ts.tilePos);
            if (t == null) continue;
            float prog = 1f - Mathf.clamp(ts.timer / 0.4f, 0f, 1f);
            Draw.color(0.45f, 0.04f, 0.04f, 0.75f);
            Lines.stroke(1.5f);
            Lines.circle(t.worldx(), t.worldy(), 2f + prog * 7f);
        }

        Draw.z(Layer.groundUnit + 0.08f);
        for (IntMap.Entry<TangleState> entry : tangledUnits.entries()) {
            TangleState ts = entry.value;
            Unit u = ts.unit;
            if (u == null || !u.isAdded() || u.dead) continue;
            Draw.color(Color.valueOf("3C2B1A"));
            Lines.stroke(1.6f);
            for (int i = 0; i < 4; i++) {
                float ang = i * 90f + 45f;
                Lines.lineAngle(u.x, u.y, ang, u.hitSize * 0.95f);
            }
        }
    }

    public static void damageFloor(int tilePos, float dmg) {
        FloorState st = floorStates.get(tilePos);
        if (st == null || !st.infected) return;
        st.hp -= dmg;
        if (st.hp <= 0f) {
            Tile tile = Vars.world.tile(tilePos);
            st.infected = false;
            st.ageSec = 0f;
            st.corruption = 0f;
            st.graceTimer = 0f;
            st.cooldown = 30f;
            infectedCount = Math.max(0, infectedCount - 1);
            if (tile != null && !Vars.net.client()) {
                if (st.oldOverlay != null && st.oldOverlay != Blocks.air) {
                    tile.setOverlay(st.oldOverlay);
                } else {
                    tile.clearOverlay();
                }
            }
        }
    }

    public static Building findNearestTree(float wx, float wy) {
        return findNearestTreeInRange(wx, wy, Float.MAX_VALUE);
    }

    public static Building findNearestTreeInRange(float wx, float wy, float maxDst) {
        Building best = null;
        float bestD2 = maxDst == Float.MAX_VALUE ? Float.MAX_VALUE : maxDst * maxDst;

        for (int i = 0; i < normalTrees.size; i++) {
            SpreadTreeBuild t = normalTrees.get(i);
            if (t != null && t.isValid()) {
                float d2 = Mathf.dst2(wx, wy, t.x, t.y);
                if (d2 < bestD2) { bestD2 = d2; best = t; }
            }
        }
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid()) {
                float d2 = Mathf.dst2(wx, wy, m.x, m.y);
                if (d2 < bestD2) { bestD2 = d2; best = m; }
            }
        }
        return best;
    }

    private static boolean isWithinAnySpreadAnchorRadius(Tile tile) {
        float wx = tile.worldx();
        float wy = tile.worldy();
        for (int i = 0; i < normalTrees.size; i++) {
            SpreadTreeBuild t = normalTrees.get(i);
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, t.getSpreadRadiusWorld())) return true;
        }
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, m.getSpreadRadiusWorld())) return true;
        }
        for (IntMap.Entry<PuppetState> entry : puppetBuildings.entries()) {
            Building b = entry.value.build;
            if (b != null && b.isValid()) {
                float r = b.block.size == 1 ? 2.2f * 8f : (b.block.size * 0.5f + 2.5f) * 8f;
                if (Mathf.within(wx, wy, b.x, b.y, r)) return true;
            }
        }
        return false;
    }

    public static boolean canSpreadHere(Tile tile) {
        if (tile == null) return false;
        FloorState st = floorStates.get(tile.pos());
        return st == null || st.cooldown <= 0f;
    }

    public static boolean isInfectedFloor(Tile tile) {
        if (tile == null) return false;
        FloorState st = floorStates.get(tile.pos());
        return st != null && st.infected;
    }

    public static boolean isMatureRootTile(Tile tile) {
        if (tile == null) return false;
        FloorState st = floorStates.get(tile.pos());
        return st != null && st.infected && st.ageSec >= 60f;
    }

    public static boolean infectTile(Tile tile, float initialCorruption, boolean playSound) {
        return infectTileWithGrace(tile, initialCorruption, playSound, 0f);
    }

    public static boolean infectTileWithGrace(Tile tile, float initialCorruption, boolean playSound, float graceSec) {
        if (tile == null || tile.floor() == null || !tile.floor().placeableOn || tile.isDeep()) return false;
        if (infectedCount >= MAX_INFECTED_FLOORS) return false;

        int pos = tile.pos();
        FloorState st = floorStates.get(pos);
        if (st != null && st.cooldown > 0f) return false;

        if (st == null) {
            st = new FloorState();
            st.rotIndex = Mathf.randomSeed(pos, 0, 3);
            st.bigRootTile = (Mathf.mod(tile.x + tile.y * 2, 4) == 0);
            floorStates.put(pos, st);
            floorKeys.add(pos);
        }

        boolean newlyInfected = !st.infected;
        if (newlyInfected) {
            st.infected = true;
            st.hp = 100f;
            st.healTimer = 0f;
            st.exposedTimer = 0f;
            st.graceTimer = graceSec;
            st.ageSec = 0f;
            st.corruption = Mathf.clamp(initialCorruption, 0.05f, 1f);
            st.oldOverlay = tile.overlay() == ModBlocks.spreadFloor ? Blocks.air : tile.overlay();
            infectedCount++;
            if (!Vars.net.client()) tile.setOverlay(ModBlocks.spreadFloor);
            if (playSound) playSpawnFeedback(tile, false);
        } else {
            st.healTimer = 0f;
            st.graceTimer = Math.max(st.graceTimer, graceSec);
            st.corruption = Math.max(st.corruption, initialCorruption);
        }
        return newlyInfected;
    }

    public static void clearAndLockRoots(int cx, int cy, int radius, float lockSeconds) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                if (dx * dx + dy * dy > radius * radius) continue;
                Tile tile = Vars.world.tile(cx + dx, cy + dy);
                if (tile == null) continue;

                int pos = tile.pos();
                FloorState st = floorStates.get(pos);
                if (st == null) {
                    st = new FloorState();
                    st.rotIndex = Mathf.randomSeed(pos, 0, 3);
                    st.bigRootTile = (Mathf.mod(tile.x + tile.y * 2, 4) == 0);
                    floorStates.put(pos, st);
                    floorKeys.add(pos);
                }

                if (st.infected) {
                    st.infected = false;
                    st.ageSec = 0f;
                    st.corruption = 0f;
                    st.graceTimer = 0f;
                    infectedCount = Math.max(0, infectedCount - 1);
                    if (st.oldOverlay != null && st.oldOverlay != Blocks.air) {
                        tile.setOverlay(st.oldOverlay);
                    } else {
                        tile.clearOverlay();
                    }
                }
                st.cooldown = Math.max(st.cooldown, lockSeconds);
            }
        }
    }

    private static void updateFloorsThrottled(float elapsedSec) {
        if (floorKeys.isEmpty()) return;

        int total = floorKeys.size;
        int start = floorCheckOffset % 4;
        floorCheckOffset = (floorCheckOffset + 1) % 4;
        removeKeys.clear();

        for (int idx = start; idx < total; idx += 4) {
            int pos = floorKeys.get(idx);
            FloorState st = floorStates.get(pos);
            if (st == null) {
                removeKeys.add(pos);
                continue;
            }

            if (!st.infected) {
                st.cooldown -= elapsedSec;
                if (st.cooldown <= 0f) removeKeys.add(pos);
                continue;
            }

            Tile tile = Vars.world.tile(pos);
            if (tile == null) {
                st.infected = false;
                infectedCount = Math.max(0, infectedCount - 1);
                removeKeys.add(pos);
                continue;
            }

            if (st.exposedTimer > 0f) st.exposedTimer -= elapsedSec;
            if (st.graceTimer > 0f) st.graceTimer -= elapsedSec;

            if (Fires.has(tile.x, tile.y)) {
                damageFloor(pos, 32f * elapsedSec);
                if (!st.infected) continue;
            }

            st.ageSec = Math.min(60f, st.ageSec + elapsedSec);
            boolean anchored = hasLivingAnchorNear(tile) || st.graceTimer > 0f;
            if (anchored) {
                st.healTimer = 0f;
                st.corruption = Math.min(1f, st.corruption + elapsedSec * 0.35f);
            } else {
                st.healTimer += elapsedSec;
                if (st.healTimer >= 3.2f) {
                    st.corruption -= elapsedSec * 0.35f;
                    if (st.corruption <= 0f) {
                        st.infected = false;
                        st.ageSec = 0f;
                        st.healTimer = 0f;
                        st.cooldown = 30f;
                        infectedCount = Math.max(0, infectedCount - 1);
                        if (!Vars.net.client()) {
                            if (st.oldOverlay != null && st.oldOverlay != Blocks.air) {
                                tile.setOverlay(st.oldOverlay);
                            } else {
                                tile.clearOverlay();
                            }
                        }
                        continue;
                    }
                } else {
                    st.corruption = Math.min(1f, st.corruption + elapsedSec * 0.12f);
                }
            }

            if (!Vars.net.client() && st.ageSec >= 2.5f && isWithinAnySpreadAnchorRadius(tile) && Mathf.chance(0.06f)) {
                int dir = Mathf.random(7);
                Tile next = Vars.world.tile(tile.x + dirX[dir], tile.y + dirY[dir]);
                if (next != null && !isInfectedFloor(next) && canSpreadHere(next) && isWithinAnySpreadAnchorRadius(next)) {
                    infectTile(next, 0.08f, false);
                }
            }

            // Instant Hijack Chance (18% walls, 10% turrets/factories) + 4-5s Puppeteer fallback!
            if (!Vars.net.client()) {
                for (int i = 0; i < 4; i++) {
                    Tile n = Vars.world.tile(tile.x + dirX[i * 2 + 1], tile.y + dirY[i * 2 + 1]);
                    if (n == null || n.build == null || n.build.team == SPREAD_TEAM) continue;
                    Building targetB = n.build;
                    boolean isWall = targetB.block instanceof Wall;
                    boolean isFast = targetB.block instanceof Turret || targetB instanceof UnitFactoryBuild;
                    if (!isWall && !isFast && st.ageSec < 60f) continue;

                    if (st.puppeteerProgress <= 0.001f) {
                        float instantChance = isWall ? 0.18f : (isFast ? 0.10f : 0f);
                        if (instantChance > 0f && Mathf.chance(instantChance)) {
                            captureBuilding(targetB);
                            break;
                        }
                    }

                    st.puppeteerProgress += elapsedSec * (isFast ? 0.23f : 0.12f);
                    if (st.puppeteerProgress >= 1f) {
                        st.puppeteerProgress = 0f;
                        captureBuilding(targetB);
                    }
                    break;
                }
            }

            if (!Vars.net.client() && st.ageSec >= 60f && tile.block() == Blocks.air && Mathf.chance(0.015f)) {
                if (turrets.size < MAX_TURRETS && Mathf.chance(0.5f) && isTurretSpaceClear(tile, 3)) {
                    tile.setBlock(ModBlocks.spreadTurret1, SPREAD_TEAM);
                } else if (seedPods.size < MAX_SEED_PODS && isSeedPodSpaceClear(tile, 3)) {
                    tile.setBlock(ModBlocks.seedPod, SPREAD_TEAM);
                }
            }
        }

        for (int i = 0; i < removeKeys.size; i++) {
            int k = removeKeys.get(i);
            floorStates.remove(k);
            floorKeys.removeValue(k);
        }
    }

    private static void captureBuilding(Building b) {
        if (b == null || !b.isValid() || b.team == SPREAD_TEAM) return;
        b.changeTeam(SPREAD_TEAM);
        Vars.state.teams.updateActive(SPREAD_TEAM);
        Vars.state.teams.updateTeamStats();

        PuppetState ps = new PuppetState();
        ps.build = b;
        // 1x1 = 0% mini turret; 2x2+ = 28% chance for mini spread-turret1-1/2/3 edge turret
        if (b.block.size >= 2 && Mathf.chance(0.28f)) {
            ps.hasMiniTurret = true;
            ps.miniTopIndex = Mathf.random(2);
            float edge = (b.block.size * 4f) - 2f;
            int side = Mathf.random(3);
            ps.miniOffX = side == 0 ? edge : (side == 1 ? -edge : Mathf.range(edge * 0.5f));
            ps.miniOffY = side == 2 ? edge : (side == 3 ? -edge : Mathf.range(edge * 0.5f));
        }
        puppetBuildings.put(b.id, ps);
    }

    private static void updatePuppeteeredBuildings(float elapsedSec) {
        if (puppetBuildings.isEmpty()) return;
        removeKeys.clear();

        for (IntMap.Entry<PuppetState> entry : puppetBuildings.entries()) {
            PuppetState ps = entry.value;
            Building b = ps.build;
            if (b == null || !b.isValid() || b.team != SPREAD_TEAM) {
                removeKeys.add(entry.key);
                continue;
            }

            // No decay on captured buildings! They stay alive & grow roots as permanent anchors.
            b.applySlowdown(0f, 20f);

            // Infected buildings grow roots around themselves (1x1 = 2 tiles; 2x2+ = bigger + can sprout Seed Pods/Turrets)
            if (!Vars.net.client()) {
                ps.rootGrowTimer += elapsedSec;
                if (ps.rootGrowTimer >= 1.5f) {
                    ps.rootGrowTimer = 0f;
                    int r = b.block.size == 1 ? 2 : (b.block.size / 2 + 2);
                    Tile dest = Vars.world.tile(b.tileX() + Mathf.random(-r, r), b.tileY() + Mathf.random(-r, r));
                    if (dest != null && !isInfectedFloor(dest) && canSpreadHere(dest)) {
                        infectTile(dest, 0.25f, false);
                    }
                }
            }

            // Ground Factory uses its OWN production cycle and spawns OUTSIDE its solid walls!
            if (!Vars.net.client() && b instanceof UnitFactoryBuild ufb) {
                UnitFactory uf = (UnitFactory) ufb.block;
                float prodSeconds = (ufb.currentPlan >= 0 && ufb.currentPlan < uf.plans.size)
                    ? Math.max(4f, uf.plans.get(ufb.currentPlan).time / 60f)
                    : 12f;

                ps.factorySpawnTimer += elapsedSec;
                if (ps.factorySpawnTimer >= prodSeconds) {
                    ps.factorySpawnTimer = 0f;
                    if (countLivingDaggers() < getMaxDaggerCap()) {
                        spawnOutsideBuilding(b);
                    }
                }
            }

            if (ps.hasMiniTurret) {
                ps.miniFireTimer += elapsedSec;
                float tx = b.x + ps.miniOffX;
                float ty = b.y + ps.miniOffY;
                Teamc target = Units.closestTarget(SPREAD_TEAM, tx, ty, 88f, u -> u.isValid(), ob -> ob.block.targetable);
                if (target != null) {
                    ps.miniRot = Angles.moveToward(ps.miniRot, Angles.angle(tx, ty, target.x(), target.y()), 6f);
                    if (ps.miniFireTimer >= 0.7f && !Vars.net.client()) {
                        ps.miniFireTimer = 0f;
                        miniTurretSpike.create(b, SPREAD_TEAM, tx, ty, ps.miniRot + Mathf.range(6f));
                    }
                }
            }
        }

        for (int i = 0; i < removeKeys.size; i++) {
            puppetBuildings.remove(removeKeys.get(i));
        }
    }

    private static void spawnOutsideBuilding(Building b) {
        float outDist = (b.block.size * 4f) + 7f;
        for (int tries = 0; tries < 8; tries++) {
            float ang = tries * 45f;
            float sx = b.x + Angles.trnsx(ang, outDist);
            float sy = b.y + Angles.trnsy(ang, outDist);
            Tile st = Vars.world.tileWorld(sx, sy);
            if (st != null && !st.solid() && !st.isDeep()) {
                spawnInfectedDaggerAt(sx, sy);
                return;
            }
        }
    }

    private static void drawPuppeteeredOverlays() {
        if (puppetBuildings.isEmpty()) return;
        TextureRegion rootReg = ModBlocks.spreadFloor != null ? ModBlocks.spreadFloor.rootSprite : null;

        for (IntMap.Entry<PuppetState> entry : puppetBuildings.entries()) {
            PuppetState ps = entry.value;
            Building b = ps.build;
            if (b == null || !b.isValid()) continue;

            float sizePx = b.block.size * 8f;
            Draw.z(Layer.blockOver + 0.1f);
            Draw.color(0.08f, 0.02f, 0.02f, 0.55f);
            Fill.rect(b.x, b.y, sizePx, sizePx);

            if (rootReg != null && rootReg.found()) {
                Draw.color(Color.white);
                Draw.rect(rootReg, b.x, b.y, sizePx, sizePx, (b.id % 4) * 90f);
            }

            if (ps.hasMiniTurret) {
                TextureRegion mini = turretMiniTops[ps.miniTopIndex];
                if (mini != null && mini.found()) {
                    Draw.z(Layer.turret + 0.2f);
                    Draw.color(Color.white);
                    Draw.rect(mini, b.x + ps.miniOffX, b.y + ps.miniOffY, 7f, 7f, ps.miniRot - 90f);
                }
            }
        }
    }

    private static void drawVisibleInfectedFloors() {
        if (floorStates.isEmpty()) return;

        Rect bounds = Core.camera.bounds(Tmp.r1);
        int minX = Math.max(0, Mathf.floor((bounds.x - 24f) / 8f));
        int minY = Math.max(0, Mathf.floor((bounds.y - 24f) / 8f));
        int maxX = Math.min(Vars.world.width() - 1, Mathf.ceil((bounds.x + bounds.width + 24f) / 8f));
        int maxY = Math.min(Vars.world.height() - 1, Mathf.ceil((bounds.y + bounds.height + 24f) / 8f));

        Draw.z(Layer.floor + 0.4f);
        for (int tx = minX; tx <= maxX; tx++) {
            for (int ty = minY; ty <= maxY; ty++) {
                Tile t = Vars.world.tile(tx, ty);
                if (t == null) continue;
                FloorState st = floorStates.get(t.pos());
                if (st == null || !st.infected) continue;

                float c = st.corruption;
                if (c <= 0.45f) {
                    Draw.color(0.28f, 0.02f, 0.02f, (c / 0.45f) * 0.8f);
                } else {
                    float blackT = (c - 0.45f) / 0.55f;
                    Draw.color(Mathf.lerp(0.28f, 0f, blackT), Mathf.lerp(0.02f, 0f, blackT), Mathf.lerp(0.02f, 0f, blackT), Mathf.lerp(0.8f, 1f, blackT));
                }

                float ageFrac = st.ageSec / 60f;
                float groundSize = st.bigRootTile ? Mathf.lerp(10f, 22f, ageFrac) : 10.5f;
                if (groundBlobSprite != null && groundBlobSprite.found()) {
                    Draw.rect(groundBlobSprite, t.worldx(), t.worldy(), groundSize, groundSize, st.rotIndex * 90f);
                } else {
                    Fill.rect(t.worldx(), t.worldy(), groundSize * 0.85f, groundSize * 0.85f);
                }
            }
        }

        TextureRegion rootReg = ModBlocks.spreadFloor != null ? ModBlocks.spreadFloor.rootSprite : null;
        if (rootReg != null && rootReg.found()) {
            Draw.z(Layer.floor + 0.6f);
            for (int tx = minX; tx <= maxX; tx++) {
                for (int ty = minY; ty <= maxY; ty++) {
                    Tile t = Vars.world.tile(tx, ty);
                    if (t == null) continue;
                    FloorState st = floorStates.get(t.pos());
                    if (st == null || !st.infected) continue;

                    Draw.color(st.exposedTimer > 0f ? Color.valueOf("9e2a2a") : Color.white);
                    float ageFrac = st.ageSec / 60f;
                    float baseSize = st.bigRootTile ? Mathf.lerp(8f, 18.75f, ageFrac) : 8f;
                    float drawSize = baseSize * breatheScale((tx * 31 + ty * 17) * 0.7f, 45f, 0.05f);
                    Draw.rect(rootReg, t.worldx(), t.worldy(), drawSize, drawSize, st.rotIndex * 90f);
                }
            }
        }
    }

    public static void applyUnitCorruption(Unit unit, float stageDelta) {
        if (unit == null || !unit.isAdded() || unit.dead || unit.team == SPREAD_TEAM) return;
        unit.apply(ModStatuses.spreadCorruption, 60f * 4.5f);

        UnitCorruptState cst = corruptedUnits.get(unit.id);
        if (cst == null) {
            cst = new UnitCorruptState();
            cst.stage = 1f;
            corruptedUnits.put(unit.id, cst);
        } else {
            cst.stage = Math.min(4f, cst.stage + stageDelta);
        }
    }

    private static void updateUnitsAndRoots(float elapsedSec) {
        for (Unit u : Groups.unit) {
            if (u == null || !u.isAdded() || u.dead || u.team == SPREAD_TEAM) continue;

            if (u.isGrounded()) {
                Tile t = Vars.world.tileWorld(u.x, u.y);
                if (isMatureRootTile(t)) {
                    startTangleTelegraph(u, t, true);
                    applyUnitCorruption(u, 0.45f * elapsedSec);
                } else if (isInfectedFloor(t)) {
                    u.damage(45f * elapsedSec);
                }
            }

            UnitCorruptState cst = corruptedUnits.get(u.id);
            if (cst != null && cst.stage >= 3f && u.moving() && !Vars.net.client()) {
                cst.walkRootTimer += elapsedSec;
                if (cst.walkRootTimer >= 0.65f) {
                    cst.walkRootTimer = 0f;
                    Tile t = Vars.world.tileWorld(u.x, u.y);
                    if (t != null && !isInfectedFloor(t) && canSpreadHere(t)) {
                        infectTile(t, 0.15f, false);
                    }
                }
                if (cst.stage >= 4f && u.type.hitSize >= 12f && Mathf.chance(0.05f)) {
                    Tile t = Vars.world.tileWorld(u.x, u.y);
                    triggerSculkEdgeWave(t, 2, true, false);
                    u.kill();
                }
            }
        }
    }

    private static boolean hasLivingAnchorNear(Tile tile) {
        float wx = tile.worldx();
        float wy = tile.worldy();
        for (int i = 0; i < normalTrees.size; i++) {
            SpreadTreeBuild t = normalTrees.get(i);
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, 6.0f * 8f)) return true;
        }
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, 10.0f * 8f)) return true;
        }
        for (IntMap.Entry<PuppetState> entry : puppetBuildings.entries()) {
            Building b = entry.value.build;
            if (b != null && b.isValid()) {
                float r = b.block.size == 1 ? 2.6f * 8f : (b.block.size * 0.5f + 3f) * 8f;
                if (Mathf.within(wx, wy, b.x, b.y, r)) return true;
            }
        }
        return false;
    }

    public static boolean isSpaceClearForNormalTree(Tile dest, int minTileGap) {
        float minDst = minTileGap * 8f;
        float wx = dest.worldx();
        float wy = dest.worldy();

        for (int i = 0; i < normalTrees.size; i++) {
            SpreadTreeBuild t = normalTrees.get(i);
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, minDst)) return false;
        }
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, (minTileGap + 3) * 8f)) return false;
        }
        return true;
    }

    public static boolean isTurretSpaceClear(Tile dest, int minTileGap) {
        float minDst = minTileGap * 8f;
        float wx = dest.worldx();
        float wy = dest.worldy();
        for (int i = 0; i < turrets.size; i++) {
            SpreadTurretBuild t = turrets.get(i);
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, minDst)) return false;
        }
        return true;
    }

    public static boolean isSeedPodSpaceClear(Tile dest, int minTileGap) {
        float minDst = minTileGap * 8f;
        float wx = dest.worldx();
        float wy = dest.worldy();
        for (int i = 0; i < seedPods.size; i++) {
            SeedPodBuild p = seedPods.get(i);
            if (p != null && p.isValid() && Mathf.within(wx, wy, p.x, p.y, minDst)) return false;
        }
        return true;
    }

    public static boolean canEvolveMainTree(Tile center, boolean obeyCooldown, boolean obeyTreeGates) {
        if (obeyCooldown && mainTreeKillCooldown > 0f) return false;
        if (mainTrees.size >= MAX_MAIN_TREES) return false;
        if (center == null || center.block() == ModBlocks.spreadMainTree) return false;

        float wx = center.worldx();
        float wy = center.worldy();
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, 24f * 8f)) return false;
        }

        if (!obeyTreeGates) {
            return center.floor() != null && center.floor().placeableOn && !center.isDeep()
                && (center.block() == Blocks.air || center.block() == ModBlocks.spreadTree);
        }

        if (normalTrees.size < 18) return false;
        int infectedAround = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                Tile t = Vars.world.tile(center.x + dx, center.y + dy);
                if (t == null || t.isDeep() || t.floor() == null || !t.floor().placeableOn) return false;
                if (t.block() != Blocks.air && t.block() != ModBlocks.spreadTree) return false;
                if (isInfectedFloor(t)) infectedAround++;
            }
        }
        return infectedAround >= 18;
    }

    public static void evolveIntoMainTree(Tile center) {
        if (center == null) return;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -4; dy <= 4; dy++) {
                Tile t = Vars.world.tile(center.x + dx, center.y + dy);
                if (t != null && t != center && t.build instanceof SpreadTreeBuild) {
                    t.build.kill();
                }
            }
        }
        center.setBlock(ModBlocks.spreadMainTree, SPREAD_TEAM);
        if (center.build instanceof SpreadMainTreeBuild mb) {
            mb.skipEntranceAnim();
        }
        SpreadTreeBlock.spreadGrowEffect.at(center.worldx(), center.worldy());
    }
} 
