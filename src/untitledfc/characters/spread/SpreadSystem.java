package untitledfc.characters.spread;

import arc.Core;
import arc.Events;
import arc.audio.Sound;
import arc.func.Boolf;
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
import arc.scene.Group;
import arc.scene.event.Touchable;
import arc.scene.ui.ImageButton;
import arc.scene.ui.ImageButton.ImageButtonStyle;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextButton;
import arc.scene.ui.layout.Table;
import arc.struct.IntFloatMap;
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
import mindustry.core.GameState.State;
import mindustry.entities.Effect;
import mindustry.entities.Fires;
import mindustry.entities.Units;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.bullet.BulletType;
import mindustry.game.EventType.BlockDestroyEvent;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.ResetEvent;
import mindustry.game.EventType.ServerLoadEvent;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.UnitDestroyEvent;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Gamemode;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Call;
import mindustry.gen.Groups;
import mindustry.gen.Icon;
import mindustry.gen.Sounds;
import mindustry.gen.Teamc;
import mindustry.gen.Tex;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.maps.Map;
import mindustry.type.Category;
import mindustry.ui.Fonts;
import mindustry.ui.Styles;
import mindustry.ui.dialogs.BaseDialog;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.defense.Wall;
import mindustry.world.blocks.defense.turrets.Turret;
import mindustry.world.blocks.environment.Prop;
import mindustry.world.blocks.environment.SeaBush;
import mindustry.world.blocks.environment.StaticTree;
import mindustry.world.blocks.environment.StaticWall;
import mindustry.world.blocks.environment.SteamVent;
import mindustry.world.blocks.environment.TreeBlock;
import mindustry.world.blocks.storage.CoreBlock.CoreBuild;
import mindustry.world.blocks.units.UnitFactory.UnitFactoryBuild;
import untitledfc.characters.spread.DormantSeedBlock.DormantSeedBuild;
import untitledfc.characters.spread.HealRootBlock.HealRootBuild;
import untitledfc.characters.spread.InfectedHuskWall.InfectedHuskBuild;
import untitledfc.characters.spread.PurifierDomeBlock.PurifierBuild;
import untitledfc.characters.spread.SeedPodBlock.SeedPodBuild;
import untitledfc.characters.spread.SpreadMainTreeBlock.SpreadMainTreeBuild;
import untitledfc.characters.spread.SpreadTreeBlock.SpreadTreeBuild;
import untitledfc.characters.spread.SpreadTurretBlock.SpreadTurretBuild;
import untitledfc.characters.spread.TrapRootBlock.TrapRootBuild;
import untitledfc.content.ModBlocks;
import untitledfc.content.ModStatuses;
import untitledfc.content.ModUnits;

import java.lang.reflect.Field;

public class SpreadSystem {
    public static final Team SPREAD_TEAM = Team.get(7);

    public static final int MAX_NORMAL_TREES = 700;
    public static final int MAX_MAIN_TREES = 5;
    public static final int MAX_INFECTED_FLOORS = 4500;
    public static final int MAX_TURRETS = 45;
    public static final int MAX_SEED_PODS = 25;
    public static final int MAX_TRAP_ROOTS = 22;
    public static final int MAX_HEAL_ROOTS = 14;

    private static final int[] dirX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] dirY = {-1, -1, -1, 0, 0, 1, 1, 1};

    public static final Seq<SpreadTreeBuild> normalTrees = new Seq<>();
    public static final Seq<SpreadMainTreeBuild> mainTrees = new Seq<>();
    public static final Seq<DormantSeedBuild> dormantSeeds = new Seq<>();
    public static final Seq<PurifierBuild> purifiers = new Seq<>();
    public static final Seq<SpreadTurretBuild> turrets = new Seq<>();
    public static final Seq<SeedPodBuild> seedPods = new Seq<>();
    public static final Seq<TrapRootBuild> trapRoots = new Seq<>();
    public static final Seq<HealRootBuild> healRoots = new Seq<>();
    public static final Seq<InfectedHuskBuild> husks = new Seq<>();
    private static final Seq<ResurrectEntry> resurrectQueue = new Seq<>();

    private static final IntMap<FloorState> floorStates = new IntMap<>();
    private static final IntSeq floorKeys = new IntSeq();
    private static final IntSeq infectedVents = new IntSeq();
    private static final IntMap<PartialInfectState> partialInfections = new IntMap<>();
    private static final IntMap<UnitCorruptState> corruptedUnits = new IntMap<>();
    private static final IntMap<SeedlerLatchState> seedlerLatches = new IntMap<>();
    private static final IntMap<AirDiveState> airDives = new IntMap<>();
    private static final IntMap<TrapCatchState> trapCatches = new IntMap<>();
    private static final IntFloatMap purifierSlowTimers = new IntFloatMap();
    private static final IntSet raidingUnitIds = new IntSet();
    private static final IntSeq removeKeys = new IntSeq();
    private static final IntSeq netAddBatch = new IntSeq();
    private static final IntSeq netClearBatch = new IntSeq();
    private static int infectedCount = 0;
    private static int floorCheckOffset = 0;

    private static final float SONG_LENGTH_SEC = 170.5f;
    private static final float BEAT_PERIOD_SEC = 2.4f;
    private static final float HEART_START_SEC = 0.3f;
    private static final float HEART_DURATION_SEC = 0.9f;
    private static final float FLASH_START_SEC = 0.9f;
    private static final float FLASH_DURATION_SEC = 1.5f;
    private static final float WARN_RANGE = 240f;

    public static Sound spreadTheme, spreadTalk, thrustSound, mainDeathSound, eyeChargeSound;
    public static Sound jumpscareHeartbeatSound, jumpscareSound;
    public static TextureRegion groundBlobSprite, infectedVentSprite, jumpscareSprite;
    private static boolean infectedVentSpriteTried = false;
    public static final TextureRegion[] eyePupil = new TextureRegion[2];
    public static final TextureRegion[] eyeFrame = new TextureRegion[2];
    public static final TextureRegion[] turretMiniTops = new TextureRegion[3];
    public static final TextureRegion[] tangleAnimFrames = new TextureRegion[3];

    public static float currentFlashAlpha = 0f, heartBeatAlpha = 0f;
    public static boolean isBeating = false;
    private static float audioDuckMult = 1f;

    private static float songTimer = 0f;
    private static boolean wasAudible = false;
    private static float floorTickTimer = 0f, unitTickTimer = 0f, netSyncTimer = 0f;
    private static float spawnSoundCooldown = 0f, mainTreeKillCooldown = 0f;
    private static float raidCheckTimer = 0f, resurrectTimer = 0f, forestGasTimer = 0f;
    private static float mapScanTimer = 0f;

    private static final Vec2 defenseAlertPos = new Vec2();
    private static float defenseAlertTimer = 0f;
    private static final Vec2 trapPingPos = new Vec2();
    private static Unit trapPingTarget = null;
    private static float trapPingTimer = 0f;
    private static Teamc currentRaidTarget = null;

    private static final Seq<DangerZone> dangerZones = new Seq<>();
    private static final Seq<Teamc> raidCandidates = new Seq<>();
    private static final Seq<HealWave> healWaves = new Seq<>();
    private static final Seq<GasCloud> gasClouds = new Seq<>();
    private static final String[] WORLD_WORD_LIST = {"SEED", "WAKEFULNESS", "SPREAD", "NOSOI", "DECAY"};
    private static final Seq<WorldWord> worldWords = new Seq<>();

    private static final String[] TAUNT_WORDS = {"SEED", "WAKEFULNESS", "SPREAD", "NOSOI", "DECAY"};
    private static final GlyphLayout tauntLayout = new GlyphLayout();
    private static boolean eyeExists = false, eyeSleeping = false, eyeChargePlaying = false, eyeHiddenUnderSquares = false;
    private static float eyeWorldX = 0f, eyeWorldY = 0f, eyeAppearTimer = 0f, eyeDisappearTimer = 0f;
    private static float eyeOffScreenTimer = 0f, eyeLifetime = 0f, eyeLookCharge = 0f;
    private static float eyeSpawnTimer = 50f, eyeHideGlitchTimer = 0f, eyeHideScreenX = 0f, eyeHideScreenY = 0f;
    private static String flashedWord = null;
    private static float flashedWordTimer = 0f;
    private static float hatchGlitchTimer = 0f;
    private static final Seq<GlitchSquare> glitchSquares = new Seq<>();
    private static final Seq<EyeTrailSquare> eyeTrailSquares = new Seq<>();
    private static boolean serverHandlersRegistered = false;

    private static ImageButton nosoiSkipBtn = null;
    private static Element hudOverlayElement = null;
    private static Table fakeCrashPanel = null;
    private static Label fakeCrashAutoLabel = null;
    private static float skipGlitchBurstTimer = 0f;
    private static int jumpscarePhase = 0;
    private static float jumpscareTimer = 0f;
    private static boolean jumpscareWasPaused = false;
    private static boolean jumpscareHeartbeatStarted = false, jumpscareBlastStarted = false;

    public static final BulletType miniTurretSpike = new BasicBulletType(5.0f, 9f) {{
        width = 5f; height = 9f; lifetime = 22f;
        pierce = true; pierceBuilding = true; pierceCap = 2;
        frontColor = Color.valueOf("7a1212"); backColor = Color.valueOf("3C2B1A");
        status = ModStatuses.spreadCorruption; statusDuration = 120f;
        hitEffect = SpreadTreeBlock.spreadDecayEffect;
    }};

    public static final Effect daggerSmokeEffect = new Effect(24f, e -> {
        Draw.color(0.14f, 0.10f, 0.09f, e.fout() * 0.45f);
        Fill.circle(e.x, e.y, 2.2f + e.fin() * 2.8f);
    }).layer(Layer.groundUnit - 0.1f);

    public static class FloorState {
        public boolean infected, bigRootTile, isVent;
        public Block oldOverlay;
        public float hp = 100f, ageSec, corruption, graceTimer;
        public int rotIndex;
    }

    public static class PartialInfectState { public Building build; public float seconds, decayDelay; }
    public static class ResurrectEntry {
        public float x, y; public boolean isMace;
        public ResurrectEntry(float x, float y, boolean isMace) { this.x = x; this.y = y; this.isMace = isMace; }
    }
    public static class UnitCorruptState { public float stage, walkRootTimer; }
    public static class SeedlerLatchState { public Unit seedler, host; public float offsetAng, lifeRemaining; }
    public static class AirDiveState { public Unit unit; public Building target; public float timer; }
    public static class TrapCatchState { public Unit unit; public Building trap; public boolean swallowed; public float scaleJitter; }
    public static class DangerZone { public float x, y, heat, timer; }
    public static class GasCloud {
        public float x, y, radius, age, duration = 3.2f;
        public boolean isExplosionGas, infectionStarted;
        public float[] puffAng = new float[9], puffDist = new float[9], puffSize = new float[9];
    }
    public static class HealWave { public float x, y, maxRadius, age, duration = 1.8f; }
    public static class WorldWord { public String text; public float x, y, offX, offY, age; }
    public static class GlitchSquare { public float nx, ny, sizeFrac, life; public boolean darkRed; }
    public static class EyeTrailSquare { public float wx, wy, vx, vy, sizeWorld, life, maxLife; public boolean darkRed; }

    public static void init() {
        SPREAD_TEAM.name = "nosoi";
        SPREAD_TEAM.color.set(Color.valueOf("4a0606"));
        SPREAD_TEAM.ignoreUnitCap = true;

        Events.on(ResetEvent.class, e -> resetWorldState());

        Events.on(WorldLoadEvent.class, e -> {
            NosoiObjectives.ensureObjective();
            if (Vars.net.client()) scanExistingRootsOnClient();
            attachSkipOverlayIfReady();
        });

        Events.on(ServerLoadEvent.class, e -> registerServerHandlers());

        Events.on(ClientLoadEvent.class, e -> {
            spreadTheme = loadSoundSafe("spread-theme");
            spreadTalk = loadSoundSafe("spread-talk");
            thrustSound = loadSoundSafe("infected-dagger-thrust");
            mainDeathSound = loadSoundSafe("spread-main-death");
            eyeChargeSound = loadSoundSafe("spread-eye-charge");
            jumpscareHeartbeatSound = loadSoundSafe("jumpscare-heartbeat");
            jumpscareSound = loadSoundSafe("jumpscare");

            groundBlobSprite = findSprite("spread-ground");
            jumpscareSprite = findSprite("jumpscare");
            eyePupil[0] = findSprite("spread-eye-pupil1");
            eyePupil[1] = findSprite("spread-eye-pupil2");
            eyeFrame[0] = findSprite("spread-eye-frame1");
            eyeFrame[1] = findSprite("spread-eye-frame2");
            for (int i = 0; i < 3; i++) {
                turretMiniTops[i] = findSprite("spread-turret1-" + (i + 1));
                tangleAnimFrames[i] = findSprite("spread-tangle" + (i + 1));
            }

            if (Vars.netClient != null) Vars.netClient.addPacketHandler("nosoi", SpreadSystem::handleClientPacket);
            registerServerHandlers();
            unlockSurvivalWithoutSpawns();
            refreshNosoiSurvivalMaps();
            buildHudOverlayAndCrashUi();
            attachSkipOverlayIfReady();
        });

        Events.on(UnitDestroyEvent.class, e -> {
            if (!Vars.state.isGame() || e.unit == null) return;
            Unit u = e.unit;
            UnitCorruptState cst = corruptedUnits.remove(u.id);
            raidingUnitIds.remove(u.id);
            seedlerLatches.remove(u.id);
            airDives.remove(u.id);
            trapCatches.remove(u.id);
            purifierSlowTimers.remove(u.id, 0f);
            if (trapPingTarget == u) trapPingTarget = null;
            if (Vars.net.client()) return;

            if (u.team == SPREAD_TEAM) {
                float heatAdd = (u.hasEffect(StatusEffects.burning) || u.hasEffect(StatusEffects.melting)) ? 2.4f : 1.5f;
                recordDangerZone(u.x, u.y, heatAdd);
                if (!mainTrees.isEmpty()) {
                    if (u.type == ModUnits.infectedDagger) resurrectQueue.add(new ResurrectEntry(u.x, u.y, false));
                    else if (u.type == ModUnits.infectedMace) resurrectQueue.add(new ResurrectEntry(u.x, u.y, true));
                }
                return;
            }

            Tile t = Vars.world.tileWorld(u.x, u.y);
            boolean onOrNearSpread = isInfectedFloor(t) || findNearestTreeInRange(u.x, u.y, 88f) != null;
            if (!onOrNearSpread) return;

            if (u.type.health >= 3500f || u.type.hitSize >= 24f) {
                triggerSculkEdgeWave(t, 4, true, true);
                return;
            }

            if (Mathf.chance(0.40f) && !mainTrees.isEmpty()) {
                resurrectQueue.add(new ResurrectEntry(u.x, u.y, u.type.hitSize >= 12f));
            }
            boolean spawnTree = (cst != null && cst.stage >= 3.5f) || u.type.hitSize >= 12f || Mathf.chance(0.45f);
            triggerSculkEdgeWave(t, 2, spawnTree, false);
        });

        Events.on(BlockDestroyEvent.class, e -> {
            if (!Vars.state.isGame() || Vars.net.client() || e.tile == null) return;
            if (e.tile.build != null) partialInfections.remove(e.tile.build.id);
            if (e.tile.build != null && e.tile.build.team == SPREAD_TEAM) return;
            if (isInfectedFloor(e.tile) || findNearestTreeInRange(e.tile.worldx(), e.tile.worldy(), 72f) != null) {
                triggerSculkEdgeWave(e.tile, 2, false, false);
            }
        });

        Events.run(Trigger.update, () -> {
            if (!Vars.headless) {
                float rawDt = Math.min(0.05f, Core.graphics.getDeltaTime());
                mapScanTimer += rawDt;
                if (mapScanTimer >= 0.45f) {
                    mapScanTimer = 0f;
                    tagEditorNosoiMap();
                    refreshNosoiSurvivalMaps();
                }
                if (Vars.state.isGame()) attachSkipOverlayIfReady();
            }

            if (!Vars.state.isGame() || Vars.state.isPaused()) {
                currentFlashAlpha = 0f;
                stopEyeChargeSound();
                return;
            }

            float dtSec = Time.delta / 60f;
            if (spawnSoundCooldown > 0f) spawnSoundCooldown -= dtSec;
            if (mainTreeKillCooldown > 0f) mainTreeKillCooldown -= dtSec;
            if (defenseAlertTimer > 0f) defenseAlertTimer -= dtSec;
            if (trapPingTimer > 0f) trapPingTimer -= dtSec;
            if (skipGlitchBurstTimer > 0f) skipGlitchBurstTimer -= dtSec;

            if (!mainTrees.isEmpty()) NosoiObjectives.markAwakened();
            else if (NosoiObjectives.hasAnyNosoiLeft()) NosoiObjectives.ensureObjective();

            if (infectedCount > 0 || !mainTrees.isEmpty() || !normalTrees.isEmpty() || !husks.isEmpty()) {
                Vars.state.teams.updateActive(SPREAD_TEAM);
            }

            if (!purifierSlowTimers.isEmpty()) {
                for (Unit u : Groups.unit) {
                    float st = purifierSlowTimers.get(u.id, 0f);
                    if (st > 0f) {
                        u.vel.scl(0.86f);
                        purifierSlowTimers.put(u.id, Math.max(0f, st - dtSec));
                    }
                }
            }

            if (!Vars.net.client()) {
                for (int i = dangerZones.size - 1; i >= 0; i--) {
                    DangerZone dz = dangerZones.get(i);
                    dz.timer -= dtSec;
                    if (dz.timer <= 0f) dangerZones.remove(i);
                }

                raidCheckTimer += dtSec;
                if (raidCheckTimer >= 6f) {
                    raidCheckTimer = 0f;
                    runSmartStrategicTick();
                    NosoiObjectives.updateWinLose();
                }

                resurrectTimer += dtSec;
                if (resurrectTimer >= 15f) {
                    resurrectTimer = 0f;
                    processMainTreeResurrectionWave();
                }

                netSyncTimer += dtSec;
                if (netSyncTimer >= 0.35f) {
                    netSyncTimer = 0f;
                    flushMultiplayerBatches();
                }
            }

            updatePartialBuildingInfections(dtSec);
            updateGasClouds(dtSec);

            floorTickTimer += Time.delta;
            if (floorTickTimer >= 6f) {
                float elapsedSec = floorTickTimer / 60f;
                floorTickTimer = 0f;
                updateFloorsThrottled(elapsedSec * 4f);
            }

            unitTickTimer += Time.delta;
            if (unitTickTimer >= 12f) {
                float elapsedSec = unitTickTimer / 60f;
                unitTickTimer = 0f;
                updateUnitsAndRoots(elapsedSec);
            }

            for (int i = healWaves.size - 1; i >= 0; i--) {
                HealWave hw = healWaves.get(i);
                hw.age += dtSec;
                if (hw.age >= hw.duration) healWaves.remove(i);
            }

            if (Vars.headless) return;

            updateMainTreeAudioAndFlash();
            updateEyeAndTaunt(dtSec);
            updateForestGroundGas(dtSec);
            updateWorldWords(dtSec);
        });

        Events.run(Trigger.draw, () -> {
            if (Vars.headless || !Vars.state.isGame()) return;
            drawVisibleInfectedFloors();
            drawInfectedVentSprites();
            drawPartialInfections();
            drawTrapWraps();
            drawGasClouds();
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

    private static boolean isNosoiMap(Map m) {
        if (m == null || m.tags == null) return false;
        if (m.tags.containsKey("nosoi-map")) return true;
        String rules = m.tags.get("rules", "");
        return rules.contains("DestroyMainTreesObjective") || rules.contains("nosoi-awakened");
    }

    private static void unlockSurvivalWithoutSpawns() {
        try {
            Field f = Gamemode.class.getDeclaredField("valid");
            f.setAccessible(true);
            Boolf<Map> customValid = m -> m != null && (m.spawns > 0 || m.custom || isNosoiMap(m));
            f.set(Gamemode.survival, customValid);
        } catch (Throwable err) {
            Log.err("Could not hook Gamemode.survival.valid", err);
        }
    }

    private static void tagEditorNosoiMap() {
        if (Vars.ui == null || Vars.ui.editor == null || !Vars.ui.editor.isShown() || Vars.editor == null) return;
        if (Vars.editor.tags.containsKey("nosoi-map")) return;
        for (Tile t : Vars.editor.tiles()) {
            if (t == null) continue;
            Block b = t.block();
            if (b == ModBlocks.dormantSeed || b == ModBlocks.spreadMainTree || b == ModBlocks.spreadTree
                || t.overlay() == ModBlocks.spreadFloor) {
                Vars.editor.tags.put("nosoi-map", "1");
                break;
            }
        }
    }

    private static void refreshNosoiSurvivalMaps() {
        if (Vars.maps == null) return;
        for (Map m : Vars.maps.all()) {
            if (m != null && m.spawns <= 0 && (m.custom || isNosoiMap(m))) {
                m.spawns = 1;
            }
        }
    }

    public static void triggerHatchEntrance() {
        if (Vars.headless) return;
        hatchGlitchTimer = 1.9f;
        flashedWord = "WAKEFULNESS";
        flashedWordTimer = 1.45f;
        for (int i = 0; i < 24; i++) spawnGlitchSquare(false);
        if (spreadTalk != null) spreadTalk.at(Core.camera.position.x, Core.camera.position.y, 0.92f, 0.95f);
        Effect.shake(7f, 30f, Core.camera.position.x, Core.camera.position.y);
    }

    private static void recordDangerZone(float wx, float wy, float heatAdd) {
        for (int i = 0; i < dangerZones.size; i++) {
            DangerZone dz = dangerZones.get(i);
            if (Mathf.within(wx, wy, dz.x, dz.y, 72f)) {
                dz.x = Mathf.lerp(dz.x, wx, 0.3f);
                dz.y = Mathf.lerp(dz.y, wy, 0.3f);
                dz.heat = Math.min(8f, dz.heat + heatAdd);
                dz.timer = 75f;
                return;
            }
        }
        if (dangerZones.size >= 40) dangerZones.remove(0);
        DangerZone dz = new DangerZone();
        dz.x = wx; dz.y = wy; dz.heat = heatAdd; dz.timer = 75f;
        dangerZones.add(dz);
    }

    public static float getDangerAt(float wx, float wy) {
        float danger = 0f;
        for (int i = 0; i < dangerZones.size; i++) {
            DangerZone dz = dangerZones.get(i);
            float d = Mathf.dst(wx, wy, dz.x, dz.y);
            if (d < 110f) danger += dz.heat * (1f - d / 110f);
        }
        for (int i = 0; i < purifiers.size; i++) {
            PurifierBuild p = purifiers.get(i);
            if (p != null && p.isValid() && p.isActiveDome()) {
                float r = ((PurifierDomeBlock) p.block).range;
                if (Mathf.within(wx, wy, p.x, p.y, r + 16f)) danger += 2.2f;
            }
        }
        return danger;
    }

    public static int countTurretsNear(float tx, float ty, float radius) {
        int count = 0;
        int rTiles = Mathf.ceil(radius / 8f), cx = Mathf.round(tx / 8f), cy = Mathf.round(ty / 8f);
        for (int dx = -rTiles; dx <= rTiles; dx += 2) {
            for (int dy = -rTiles; dy <= rTiles; dy += 2) {
                Tile tile = Vars.world.tile(cx + dx, cy + dy);
                if (tile != null && tile.build != null && tile.build.team != SPREAD_TEAM && tile.build.block instanceof Turret) {
                    count++;
                }
            }
        }
        return count;
    }

    public static boolean isKillzoneAt(float wx, float wy) {
        return getDangerAt(wx, wy) >= 2.1f || countTurretsNear(wx, wy, 76f) >= 2;
    }

    private static void scanExistingRootsOnClient() {
        for (Tile t : Vars.world.tiles) {
            if (t != null && t.overlay() == ModBlocks.spreadFloor) {
                int pos = t.pos();
                if (!floorStates.containsKey(pos)) {
                    FloorState st = new FloorState();
                    st.infected = true; st.ageSec = 30f; st.corruption = 0.7f;
                    st.rotIndex = Mathf.randomSeed(pos, 0, 3);
                    st.bigRootTile = (Mathf.mod(t.x + t.y * 2, 4) == 0);
                    st.isVent = t.floor() instanceof SteamVent;
                    floorStates.put(pos, st);
                    floorKeys.add(pos);
                    infectedCount++;
                    if (st.isVent) infectedVents.add(pos);
                }
            }
        }
    }

    private static void flushMultiplayerBatches() {
        if (!Vars.net.server()) { netAddBatch.clear(); netClearBatch.clear(); return; }
        if (!netAddBatch.isEmpty()) {
            StringBuilder sb = new StringBuilder("I:");
            for (int i = 0; i < netAddBatch.size; i++) { if (i > 0) sb.append(','); sb.append(netAddBatch.get(i)); }
            Call.clientPacketReliable("nosoi", sb.toString());
            netAddBatch.clear();
        }
        if (!netClearBatch.isEmpty()) {
            StringBuilder sb = new StringBuilder("C:");
            for (int i = 0; i < netClearBatch.size; i++) { if (i > 0) sb.append(','); sb.append(netClearBatch.get(i)); }
            Call.clientPacketReliable("nosoi", sb.toString());
            netClearBatch.clear();
        }
    }

    private static void handleClientPacket(String msg) {
        if (msg == null || msg.length() < 3) return;
        try {
            if (msg.startsWith("I:")) {
                for (String s : msg.substring(2).split(",")) {
                    Tile t = Vars.world.tile(Integer.parseInt(s));
                    if (t != null) infectTileInternal(t, 0.25f, false, 0f, true);
                }
            } else if (msg.startsWith("C:")) {
                for (String s : msg.substring(2).split(",")) {
                    int pos = Integer.parseInt(s);
                    Tile t = Vars.world.tile(pos);
                    FloorState st = floorStates.get(pos);
                    if (t != null && st != null && st.infected) clearSingleTile(t, st);
                }
            } else if (msg.startsWith("W:")) {
                flashedWord = msg.substring(2);
                flashedWordTimer = 1.15f;
            }
        } catch (Throwable ignored) {}
    }

    private static Sound loadSoundSafe(String name) {
        try {
            Sound existing = Core.assets.getOrNull("sounds/" + name + ".ogg", Sound.class);
            if (existing != null) return existing;
            if (Vars.tree.resolve("sounds/" + name + ".ogg").exists()) return Vars.tree.loadSound(name);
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
        NosoiObjectives.reset();
        normalTrees.clear(); mainTrees.clear(); dormantSeeds.clear(); purifiers.clear();
        turrets.clear(); seedPods.clear(); trapRoots.clear(); healRoots.clear(); husks.clear();
        resurrectQueue.clear(); floorStates.clear(); floorKeys.clear(); infectedVents.clear();
        partialInfections.clear(); corruptedUnits.clear(); seedlerLatches.clear();
        airDives.clear(); trapCatches.clear(); purifierSlowTimers.clear(); raidingUnitIds.clear();
        removeKeys.clear(); netAddBatch.clear(); netClearBatch.clear();
        dangerZones.clear(); raidCandidates.clear();
        healWaves.clear(); gasClouds.clear(); worldWords.clear(); glitchSquares.clear(); eyeTrailSquares.clear();
        infectedCount = 0; floorCheckOffset = 0; songTimer = 0f; currentFlashAlpha = 0f;
        heartBeatAlpha = 0f; isBeating = false; audioDuckMult = 1f; wasAudible = false;
        floorTickTimer = 0f; unitTickTimer = 0f; netSyncTimer = 0f; spawnSoundCooldown = 0f;
        mainTreeKillCooldown = 0f; raidCheckTimer = 0f; resurrectTimer = 0f; forestGasTimer = 0f;
        defenseAlertTimer = 0f; trapPingTimer = 0f; trapPingTarget = null; currentRaidTarget = null;
        eyeExists = false; eyeSleeping = false; eyeAppearTimer = 0f; eyeDisappearTimer = 0f;
        eyeOffScreenTimer = 0f; eyeLifetime = 0f; eyeLookCharge = 0f; eyeSpawnTimer = 50f;
        eyeHideGlitchTimer = 0f; eyeHiddenUnderSquares = false; flashedWord = null; flashedWordTimer = 0f;
        hatchGlitchTimer = 0f; skipGlitchBurstTimer = 0f;
        finishJumpscareCleanup();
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

    public static void registerDormantSeed(DormantSeedBuild s) { if (!dormantSeeds.contains(s, true)) dormantSeeds.add(s); }
    public static void unregisterDormantSeed(DormantSeedBuild s) { dormantSeeds.remove(s, true); }
    public static void registerPurifier(PurifierBuild p) { if (!purifiers.contains(p, true)) purifiers.add(p); }
    public static void unregisterPurifier(PurifierBuild p) { purifiers.remove(p, true); }
    public static void registerTurret(SpreadTurretBuild t) { if (!turrets.contains(t, true)) turrets.add(t); }
    public static void unregisterTurret(SpreadTurretBuild t) { turrets.remove(t, true); }
    public static void registerSeedPod(SeedPodBuild p) { if (!seedPods.contains(p, true)) seedPods.add(p); }
    public static void unregisterSeedPod(SeedPodBuild p) { seedPods.remove(p, true); }
    public static void registerTrapRoot(TrapRootBuild r) { if (!trapRoots.contains(r, true)) trapRoots.add(r); }
    public static void unregisterTrapRoot(TrapRootBuild r) { trapRoots.remove(r, true); }
    public static void registerHealRoot(HealRootBuild h) { if (!healRoots.contains(h, true)) healRoots.add(h); }
    public static void unregisterHealRoot(HealRootBuild h) { healRoots.remove(h, true); }
    public static void registerHusk(InfectedHuskBuild h) { if (!husks.contains(h, true)) husks.add(h); }
    public static void unregisterHusk(InfectedHuskBuild h) { husks.remove(h, true); }

    public static float getSpreadLevel() { return Mathf.clamp((float) infectedCount / MAX_INFECTED_FLOORS, 0f, 1f); }

    public static boolean isPurifierSpaceClear(Tile tile, float minTiles) {
        if (tile == null) return false;
        float minDst = minTiles * 8f;
        for (int i = 0; i < purifiers.size; i++) {
            PurifierBuild p = purifiers.get(i);
            if (p != null && p.isValid() && Mathf.within(tile.worldx(), tile.worldy(), p.x, p.y, minDst)) return false;
        }
        return true;
    }

    private static boolean hasImmediateRootBase(Tile tile) {
        float wx = tile.worldx(), wy = tile.worldy();
        for (int i = 0; i < normalTrees.size; i++) {
            SpreadTreeBuild t = normalTrees.get(i);
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, 2.5f * 8f)) return true;
        }
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, 3.5f * 8f)) return true;
        }
        for (int i = 0; i < husks.size; i++) {
            InfectedHuskBuild h = husks.get(i);
            if (h != null && h.isValid() && Mathf.within(wx, wy, h.x, h.y, (h.block.size * 0.5f + 1.5f) * 8f)) return true;
        }
        return false;
    }

    private static boolean isPurifierBlocking(Tile tile) {
        return isInsideActivePurifier(tile) && !hasImmediateRootBase(tile);
    }

    public static boolean isInsideActivePurifier(Tile tile) {
        if (tile == null || purifiers.isEmpty()) return false;
        float wx = tile.worldx(), wy = tile.worldy();
        for (int i = 0; i < purifiers.size; i++) {
            PurifierBuild p = purifiers.get(i);
            if (p != null && p.isValid() && p.isActiveDome() && Mathf.within(wx, wy, p.x, p.y, ((PurifierDomeBlock) p.block).range)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isStrongestPurifierAt(PurifierBuild self, float wx, float wy) {
        for (int i = 0; i < purifiers.size; i++) {
            PurifierBuild other = purifiers.get(i);
            if (other == self || other == null || !other.isValid() || !other.isActiveDome()) continue;
            if (Mathf.within(wx, wy, other.x, other.y, ((PurifierDomeBlock) other.block).range) && other.id < self.id) return false;
        }
        return true;
    }

    public static float scanInfectionLoad(float wx, float wy, float range) {
        float load = 0f;
        int rTiles = Mathf.ceil(range / 8f), cx = Mathf.round(wx / 8f), cy = Mathf.round(wy / 8f);
        for (int dx = -rTiles; dx <= rTiles; dx++) {
            for (int dy = -rTiles; dy <= rTiles; dy++) {
                if (dx * dx + dy * dy > rTiles * rTiles) continue;
                Tile t = Vars.world.tile(cx + dx, cy + dy);
                if (t == null) continue;
                FloorState st = floorStates.get(t.pos());
                if (st != null && st.infected) load += 0.15f;
                if (t.build != null && t.build.team != SPREAD_TEAM && partialInfections.containsKey(t.build.id)) load += 1.2f;
            }
        }
        for (int i = 0; i < husks.size; i++) if (husks.get(i).isValid() && Mathf.within(wx, wy, husks.get(i).x, husks.get(i).y, range)) load += 3.5f;
        for (int i = 0; i < normalTrees.size; i++) if (normalTrees.get(i).isValid() && Mathf.within(wx, wy, normalTrees.get(i).x, normalTrees.get(i).y, range)) load += 4f;
        for (int i = 0; i < mainTrees.size; i++) if (mainTrees.get(i).isValid() && Mathf.within(wx, wy, mainTrees.get(i).x, mainTrees.get(i).y, range)) load += 12f;
        for (Unit u : Groups.unit) if (u.team == SPREAD_TEAM && !u.dead && Mathf.within(wx, wy, u.x, u.y, range)) load += 1.5f;
        return load;
    }

    public static void cureBuildingsInRadius(float wx, float wy, float rangeWorld, float secondsPerSec) {
        if (partialInfections.isEmpty()) return;
        for (IntMap.Entry<PartialInfectState> entry : partialInfections.entries()) {
            PartialInfectState ps = entry.value;
            Building b = ps.build;
            if (b != null && b.isValid() && Mathf.within(wx, wy, b.x, b.y, rangeWorld)) ps.seconds = Math.max(0f, ps.seconds - secondsPerSec);
        }
    }

    public static void applyPurifierScanEffects(float wx, float wy, float range, float dtSec) {
        PurifierBuild owner = null;
        for (int i = 0; i < purifiers.size; i++) {
            PurifierBuild p = purifiers.get(i);
            if (p != null && p.isValid() && Mathf.within(wx, wy, p.x, p.y, 1f)) { owner = p; break; }
        }
        cureBuildingsInRadius(wx, wy, range, 6.0f * dtSec);

        int rTiles = Mathf.ceil(range / 8f), cx = Mathf.round(wx / 8f), cy = Mathf.round(wy / 8f);
        for (int dx = -rTiles; dx <= rTiles; dx++) {
            for (int dy = -rTiles; dy <= rTiles; dy++) {
                if (dx * dx + dy * dy > rTiles * rTiles) continue;
                Tile t = Vars.world.tile(cx + dx, cy + dy);
                if (t == null) continue;
                FloorState st = floorStates.get(t.pos());
                if (st != null && st.infected) {
                    if (owner != null && !isStrongestPurifierAt(owner, t.worldx(), t.worldy())) continue;
                    if (hasImmediateRootBase(t)) continue;
                    st.corruption -= 1.2f * dtSec;
                    if (st.corruption <= 0f) clearSingleTile(t, st);
                }
            }
        }
        for (Unit u : Groups.unit) {
            if (u.team == SPREAD_TEAM && !u.dead && Mathf.within(wx, wy, u.x, u.y, range)) purifierSlowTimers.put(u.id, 0.7f);
        }
    }

    public static void onMainTreeKilled(float x, float y) {
        mainTreeKillCooldown = 30f;
        if (!Vars.headless) {
            if (mainDeathSound != null) mainDeathSound.at(x, y, 1f, 1f * audioDuckMult);
            else Sounds.plantBreak.at(x, y, 0.7f, 1f * audioDuckMult);
        }
    }

    private static void processMainTreeResurrectionWave() {
        if (resurrectQueue.isEmpty() || mainTrees.isEmpty()) { resurrectQueue.clear(); return; }
        int daggers = countLivingDaggers(), maxDaggers = getMaxDaggerCap();
        int maces = countLivingMaces(), maxMaces = getMaxMaceCap();
        while (!resurrectQueue.isEmpty()) {
            ResurrectEntry entry = resurrectQueue.pop();
            SpreadMainTreeBuild nearestMain = findNearestMainTree(entry.x, entry.y);
            if (nearestMain == null) break;
            float sx = nearestMain.x + Mathf.range(18f), sy = nearestMain.y + Mathf.range(18f);
            if (entry.isMace) { if (maces < maxMaces) { spawnInfectedMaceAt(sx, sy); maces++; } }
            else { if (daggers < maxDaggers) { spawnInfectedDaggerAt(sx, sy); daggers++; } }
        }
    }

    private static SpreadMainTreeBuild findNearestMainTree(float wx, float wy) {
        SpreadMainTreeBuild best = null; float bestD2 = Float.MAX_VALUE;
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid()) { float d2 = Mathf.dst2(wx, wy, m.x, m.y); if (d2 < bestD2) { bestD2 = d2; best = m; } }
        }
        return best;
    }

    public static void reportTreeAttacked(float x, float y) { defenseAlertPos.set(x, y); defenseAlertTimer = 10f; }
    public static boolean hasDefenseAlertNear(float ux, float uy, float range) { return defenseAlertTimer > 0f && Mathf.within(ux, uy, defenseAlertPos.x, defenseAlertPos.y, range); }
    public static Vec2 getDefenseAlertPos() { return defenseAlertPos; }

    public static boolean isCaughtByTrap(Unit u) { return u != null && trapCatches.containsKey(u.id); }
    public static void registerTrapCatch(Unit u, Building trap) {
        if (u == null || trap == null) return;
        TrapCatchState st = new TrapCatchState();
        st.unit = u; st.trap = trap; st.scaleJitter = Mathf.random(1.35f, 1.75f);
        trapCatches.put(u.id, st);
    }
    public static void markTrapSwallowed(Unit u) { TrapCatchState st = u != null ? trapCatches.get(u.id) : null; if (st != null) st.swallowed = true; }
    public static void releaseTrapCatch(Unit u) { if (u != null) trapCatches.remove(u.id); }
    public static void pingTrapCatch(float x, float y, Unit target) { trapPingPos.set(x, y); trapPingTarget = target; trapPingTimer = 4f; }
    public static Unit getTrapPingTargetNear(float ux, float uy, float range) {
        if (trapPingTimer <= 0f || trapPingTarget == null || trapPingTarget.dead || !trapPingTarget.isAdded()) return null;
        return Mathf.within(ux, uy, trapPingPos.x, trapPingPos.y, range) ? trapPingTarget : null;
    }

    public static void relocateTrapForward(float fromX, float fromY) {
        if (trapRoots.size >= MAX_TRAP_ROOTS) return;
        Building nearest = findNearestTree(fromX, fromY);
        float outAng = nearest != null ? Angles.angle(nearest.x, nearest.y, fromX, fromY) : Mathf.random(360f);
        for (int tries = 0; tries < 5; tries++) {
            float ang = outAng + Mathf.range(35f), dist = Mathf.random(36f, 64f);
            Tile dest = Vars.world.tileWorld(fromX + Angles.trnsx(ang, dist), fromY + Angles.trnsy(ang, dist));
            if (dest != null && dest.block() == Blocks.air && !dest.solid() && dest.floor() != null && dest.floor().placeableOn
                && !dest.isDeep() && !isInfectedFloor(dest) && !isInsideActivePurifier(dest)
                && !isInsideHiveInterior(dest.worldx(), dest.worldy()) && isTrapSpaceClear(dest, 4)) {
                dest.setNet(ModBlocks.trapRoot, SPREAD_TEAM, 0);
                return;
            }
        }
    }

    private static void drawTrapWraps() {
        if (trapCatches.isEmpty()) return;
        Draw.z(Layer.groundUnit + 0.09f);
        for (IntMap.Entry<TrapCatchState> entry : trapCatches.entries()) {
            TrapCatchState st = entry.value;
            Unit u = st.unit;
            if (u == null || !u.isAdded() || u.dead || !st.swallowed) continue;
            u.apply(StatusEffects.disarmed, 20f);
            TextureRegion fReg = tangleAnimFrames[Mathf.floor(Time.time / 6f) % 3];
            float sz = Math.max(12f, u.hitSize * st.scaleJitter);
            if (fReg != null && fReg.found()) {
                Draw.color(Color.white);
                Draw.rect(fReg, u.x, u.y, sz, sz, (u.id % 4) * 90f);
            } else {
                Draw.color(Color.valueOf("3C2B1A"));
                Lines.stroke(1.8f);
                for (int i = 0; i < 4; i++) Lines.lineAngle(u.x, u.y, i * 90f + Time.time * 0.6f, sz * 0.45f);
            }
        }
    }

    public static boolean isInsideHiveInterior(float wx, float wy) {
        int closeTrees = 0;
        for (int i = 0; i < normalTrees.size; i++) {
            SpreadTreeBuild t = normalTrees.get(i);
            if (t != null && t.isValid()) {
                if (Mathf.within(wx, wy, t.x, t.y, 26f)) return true;
                if (Mathf.within(wx, wy, t.x, t.y, 48f)) closeTrees++;
            }
        }
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, 56f)) return true;
        }
        return closeTrees >= 2;
    }

    public static boolean triggerHealPulse(float hx, float hy, float radius, float buildHeal, float unitHeal) {
        boolean anyHurt = false;
        for (int i = 0; i < normalTrees.size; i++) { SpreadTreeBuild t = normalTrees.get(i); if (t != null && t.isValid() && t.health < t.maxHealth && Mathf.within(hx, hy, t.x, t.y, radius)) { t.heal(buildHeal); anyHurt = true; } }
        for (int i = 0; i < mainTrees.size; i++) { SpreadMainTreeBuild m = mainTrees.get(i); if (m != null && m.isValid() && m.health < m.maxHealth && Mathf.within(hx, hy, m.x, m.y, radius)) { m.heal(buildHeal); anyHurt = true; } }
        for (int i = 0; i < turrets.size; i++) { SpreadTurretBuild tr = turrets.get(i); if (tr != null && tr.isValid() && tr.health < tr.maxHealth && Mathf.within(hx, hy, tr.x, tr.y, radius)) { tr.heal(buildHeal * 0.7f); anyHurt = true; } }
        for (Unit u : Groups.unit) { if (u != null && u.team == SPREAD_TEAM && !u.dead && u.health < u.maxHealth && Mathf.within(hx, hy, u.x, u.y, radius)) { u.heal(unitHeal); anyHurt = true; } }
        if (anyHurt && !Vars.headless) {
            HealWave hw = new HealWave();
            hw.x = hx; hw.y = hy; hw.maxRadius = radius; hw.age = 0f;
            healWaves.add(hw);
        }
        return anyHurt;
    }

    public static Building findNearestHealer(float ux, float uy) {
        Building best = null; float bestD2 = Float.MAX_VALUE;
        for (int i = 0; i < healRoots.size; i++) { HealRootBuild h = healRoots.get(i); if (h != null && h.isValid()) { float d2 = Mathf.dst2(ux, uy, h.x, h.y); if (d2 < bestD2) { bestD2 = d2; best = h; } } }
        for (int i = 0; i < mainTrees.size; i++) { SpreadMainTreeBuild m = mainTrees.get(i); if (m != null && m.isValid()) { float d2 = Mathf.dst2(ux, uy, m.x, m.y); if (d2 < bestD2) { bestD2 = d2; best = m; } } }
        return best;
    }

    public static boolean isRaiding(Unit unit) { return unit != null && raidingUnitIds.contains(unit.id); }

    public static Teamc getRaidTargetForUnit(Unit u) {
        if (!raidCandidates.isEmpty()) {
            Teamc pick = raidCandidates.get(Mathf.mod(u.id, raidCandidates.size));
            if (pick instanceof Building b && b.isValid() && b.team != SPREAD_TEAM) return b;
            if (pick instanceof Unit tu && tu.isAdded() && !tu.dead && tu.team != SPREAD_TEAM) return tu;
        }
        if (currentRaidTarget != null) {
            if (currentRaidTarget instanceof Building b && b.isValid() && b.team != SPREAD_TEAM) return b;
            if (currentRaidTarget instanceof Unit tu && tu.isAdded() && !tu.dead && tu.team != SPREAD_TEAM) return tu;
        }
        return findPriorityRaidTarget(u.x, u.y);
    }

    public static void onRaidUnitIdle(Unit u) {
        Teamc next = findPriorityRaidTarget(u.x, u.y);
        if (next != null) currentRaidTarget = next;
        else if (!Vars.net.client()) {
            Tile t = Vars.world.tileWorld(u.x, u.y);
            if (t != null && canSpreadHere(t)) infectTile(t, 0.2f, false);
        }
    }

    public static Building findSoftBuildingTarget(float fromX, float fromY) {
        return findWeakSpotBuilding(fromX, fromY, 1200f, 0);
    }

    public static boolean isAirDiving(Unit u) { return u != null && airDives.containsKey(u.id); }
    public static float getAirDiveProgress(Unit u) { AirDiveState st = u != null ? airDives.get(u.id) : null; return st != null ? Mathf.clamp(st.timer / 0.55f, 0f, 1f) : 0f; }

    public static void startAirSeedlerDive(Unit u, Building target) {
        if (u == null || target == null || airDives.containsKey(u.id)) return;
        AirDiveState st = new AirDiveState(); st.unit = u; st.target = target; st.timer = 0f;
        airDives.put(u.id, st);
    }

    public static void updateAirSeedlerDive(Unit u) {
        if (u != null && !u.dead && Mathf.chanceDelta(0.04)) tryInfectVentNear(u.x, u.y);
        AirDiveState st = airDives.get(u.id);
        if (st == null) return;
        st.timer += Time.delta / 60f;
        if (st.target != null && st.target.isValid()) u.set(Mathf.lerp(u.x, st.target.x, 0.18f), Mathf.lerp(u.y, st.target.y, 0.18f));
        if (st.timer >= 0.55f) { airDives.remove(u.id); u.kill(); }
    }

    public static void onAirSeedlerDestroyed(Unit u) {
        if (u == null) return;
        airDives.remove(u.id);
        spawnGasCloud(u.x, u.y, 34f, 3.2f, true);
    }

    private static void spawnGasCloud(float wx, float wy, float radius, float duration, boolean isExplosion) {
        if (gasClouds.size > 18) return;
        GasCloud gc = new GasCloud();
        gc.x = wx; gc.y = wy; gc.radius = radius; gc.duration = duration; gc.isExplosionGas = isExplosion; gc.age = 0f;
        for (int i = 0; i < 9; i++) {
            gc.puffAng[i] = i * 40f + Mathf.range(16f);
            gc.puffDist[i] = Mathf.random(0.25f, 1.0f);
            gc.puffSize[i] = Mathf.random(0.55f, 1.05f);
        }
        gasClouds.add(gc);
    }

    private static void updateGasClouds(float dtSec) {
        for (int i = gasClouds.size - 1; i >= 0; i--) {
            GasCloud gc = gasClouds.get(i);
            gc.age += dtSec;
            if (gc.isExplosionGas && !gc.infectionStarted && gc.age >= 1.6f) {
                gc.infectionStarted = true;
                if (!Vars.net.client()) {
                    int rTiles = Mathf.ceil(gc.radius / 8f), cx = Mathf.round(gc.x / 8f), cy = Mathf.round(gc.y / 8f);
                    for (int dx = -rTiles; dx <= rTiles; dx++) {
                        for (int dy = -rTiles; dy <= rTiles; dy++) {
                            if (dx * dx + dy * dy > rTiles * rTiles) continue;
                            Tile t = Vars.world.tile(cx + dx, cy + dy);
                            if (t == null) continue;
                            if (t.build != null && t.build.team != SPREAD_TEAM) addBuildingInfection(t.build, 2.2f);
                            else if (canSpreadHere(t) && Mathf.chance(0.28f)) infectTileWithGrace(t, 0.18f, false, 20f);
                        }
                    }
                }
            }
            if (gc.age >= gc.duration) gasClouds.remove(i);
        }
    }

    private static void drawGasClouds() {
        if (gasClouds.isEmpty()) return;
        TextureRegion circleTex = Core.atlas.find("circle-shadow");
        Draw.z(Layer.floor + 0.9f);
        for (int i = 0; i < gasClouds.size; i++) {
            GasCloud gc = gasClouds.get(i);
            float t = Mathf.clamp(gc.age / gc.duration, 0f, 1f);
            float expand = gc.isExplosionGas ? Mathf.clamp(gc.age / 0.8f, 0f, 1f) : Mathf.clamp(gc.age / 1.4f, 0.25f, 1f);
            float fade = t < 0.6f ? Mathf.clamp(t / 0.25f, 0f, 1f) : Mathf.clamp((1f - t) / 0.4f, 0f, 1f);
            for (int p = 0; p < 9; p++) {
                float px = gc.x + Angles.trnsx(gc.puffAng[p], gc.radius * gc.puffDist[p] * expand);
                float py = gc.y + Angles.trnsy(gc.puffAng[p], gc.radius * gc.puffDist[p] * expand);
                float r = gc.radius * 0.62f * gc.puffSize[p] * (0.5f + 0.5f * expand);
                Draw.color(0.18f, 0.03f, 0.02f, (gc.isExplosionGas ? 0.34f : 0.22f) * fade);
                if (circleTex.found()) Draw.rect(circleTex, px, py, r * 2f, r * 2f);
                else Fill.circle(px, py, r);
            }
        }
    }

    public static void spawnBalloonTrail(Unit u) {
        if (!Vars.headless) daggerSmokeEffect.at(u.x + Mathf.range(3f), u.y + Mathf.range(3f));
    }

    private static void runSmartStrategicTick() {
        if (!husks.isEmpty() && normalTrees.size < MAX_NORMAL_TREES && Mathf.chance(0.24f)) {
            for (int i = 0; i < husks.size; i++) {
                InfectedHuskBuild h = husks.get(i);
                if (!h.isValid() || h.spawnedTree || h.block.size < 2) continue;
                if (countNearbyDefenders(h.x, h.y, 96f) <= 1 && tryGrowTreeNearCaptured(h)) { h.spawnedTree = true; break; }
            }
        }

        if (mainTrees.isEmpty()) return;
        if (!Mathf.chance(0.65f)) return;

        Seq<Unit> idleDaggers = new Seq<>(), idleMaces = new Seq<>(), idleSeedlers = new Seq<>();
        for (Unit u : Groups.unit) {
            if (u.team != SPREAD_TEAM || u.dead || raidingUnitIds.contains(u.id)) continue;
            if (u.type == ModUnits.infectedDagger) idleDaggers.add(u);
            else if (u.type == ModUnits.infectedMace) idleMaces.add(u);
            else if ((u.type == ModUnits.seedler || u.type == ModUnits.seedler3 || u.type == ModUnits.seedlerAir)
                && getLatchedHost(u) == null && !isAirDiving(u)) idleSeedlers.add(u);
        }

        int keepGuards = Math.min(idleDaggers.size, mainTrees.size);
        int totalSquad = Math.max(0, idleDaggers.size - keepGuards) + idleMaces.size + idleSeedlers.size;
        if (totalSquad < 2) return;

        SpreadMainTreeBuild origin = mainTrees.random();
        if (origin == null || !origin.isValid()) return;

        raidCandidates.clear();
        Building weak1 = findWeakSpotBuilding(origin.x, origin.y, 1800f, 0);
        Building weak2 = findWeakSpotBuilding(origin.x, origin.y, 1800f, 1);
        if (weak1 != null) raidCandidates.add(weak1);
        if (weak2 != null && weak2 != weak1) raidCandidates.add(weak2);

        Teamc target = !raidCandidates.isEmpty() ? raidCandidates.first() : findPriorityRaidTarget(origin.x, origin.y);
        if (target == null) return;

        int nearbyDefenders = countNearbyDefenders(target.x(), target.y(), 96f);
        if (totalSquad >= Math.max(2, nearbyDefenders)) {
            currentRaidTarget = target;
            for (int i = keepGuards; i < idleDaggers.size; i++) raidingUnitIds.add(idleDaggers.get(i).id);
            for (int i = 0; i < idleMaces.size; i++) raidingUnitIds.add(idleMaces.get(i).id);
            for (int i = 0; i < idleSeedlers.size; i++) raidingUnitIds.add(idleSeedlers.get(i).id);
        }
    }

    private static int countNearbyDefenders(float tx, float ty, float radius) {
        int[] count = {0};
        Units.nearbyEnemies(SPREAD_TEAM, tx, ty, radius, u -> { if (u.within(tx, ty, radius)) count[0]++; });
        count[0] += countTurretsNear(tx, ty, radius);
        return count[0];
    }

    public static Building findWeakSpotBuilding(float fromX, float fromY, float maxRange, int rankPick) {
        final Building[] best = new Building[3];
        final float[] bestScore = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

        for (Building b : Groups.build) {
            if (b == null || !b.isValid() || b.team == SPREAD_TEAM || !b.block.targetable) continue;
            float dst = Mathf.dst(fromX, fromY, b.x, b.y);
            if (dst > maxRange) continue;

            float value = 10f;
            if (b.block.category == Category.power) value = 65f;
            else if (b.block.category == Category.production || b instanceof UnitFactoryBuild) value = 55f;
            else if (b.block.category == Category.distribution) value = 42f;
            else if (b instanceof CoreBuild) value = 48f;
            else if (b.block instanceof Turret) value = 24f;
            else if (b.block instanceof Wall) value = 4f;

            int turretsNear = countTurretsNear(b.x, b.y, 92f);
            float danger = getDangerAt(b.x, b.y);
            float score = value - turretsNear * 28f - danger * 24f - (dst / 65f);

            if (score > bestScore[0]) {
                bestScore[2] = bestScore[1]; best[2] = best[1];
                bestScore[1] = bestScore[0]; best[1] = best[0];
                bestScore[0] = score; best[0] = b;
            } else if (score > bestScore[1]) {
                bestScore[2] = bestScore[1]; best[2] = best[1];
                bestScore[1] = score; best[1] = b;
            } else if (score > bestScore[2]) {
                bestScore[2] = score; best[2] = b;
            }
        }
        int idx = Mathf.clamp(rankPick, 0, 2);
        return best[idx] != null ? best[idx] : best[0];
    }

    private static Teamc findPriorityRaidTarget(float fromX, float fromY) {
        Building weak = findWeakSpotBuilding(fromX, fromY, 1800f, 0);
        if (weak != null) return weak;
        return Vars.state.teams.closestEnemyCore(fromX, fromY, SPREAD_TEAM);
    }

    private static boolean tryGrowTreeNearCaptured(Building b) {
        if (b == null || b.block.size < 2) return false;
        int offset = (b.block.size / 2) + 1;
        for (int tries = 0; tries < 6; tries++) {
            Tile dest = Vars.world.tile(b.tileX() + Mathf.random(-offset - 1, offset + 1), b.tileY() + Mathf.random(-offset - 1, offset + 1));
            if (dest != null && dest.block() == Blocks.air && !dest.solid() && dest.floor() != null && dest.floor().placeableOn
                && !dest.isDeep() && canSpreadHere(dest) && isSpaceClearForNormalTree(dest, 4)) {
                dest.setNet(ModBlocks.spreadTree, SPREAD_TEAM, 0);
                SpreadTreeBlock.spreadGrowEffect.at(dest.worldx(), dest.worldy());
                return true;
            }
        }
        return false;
    }

    public static void addBuildingInfection(Building b, float rawAmount) {
        if (b == null || !b.isValid() || b.team == SPREAD_TEAM) return;
        PartialInfectState st = partialInfections.get(b.id);
        if (st == null) {
            st = new PartialInfectState(); st.build = b;
            partialInfections.put(b.id, st);
        }
        float hpScale = Mathf.clamp(350f / Math.max(120f, b.maxHealth), 0.25f, 2.5f);
        st.seconds += rawAmount * hpScale;
        st.decayDelay = 2.0f;
        if (st.seconds >= 30f) {
            partialInfections.remove(b.id);
            convertToInfectedHusk(b);
        }
    }

    public static void seedlerInfectBuilding(Building b, float dtSec) {
        addBuildingInfection(b, dtSec * 1.4f);
        if (Mathf.chance(0.08f)) spawnGasCloud(b.x + Mathf.range(6f), b.y + Mathf.range(6f), 14f, 1.8f, false);
    }

    private static void updatePartialBuildingInfections(float dtSec) {
        if (partialInfections.isEmpty()) return;
        removeKeys.clear();
        for (IntMap.Entry<PartialInfectState> entry : partialInfections.entries()) {
            PartialInfectState ps = entry.value;
            Building b = ps.build;
            if (b == null || !b.isValid() || b.team == SPREAD_TEAM) { removeKeys.add(entry.key); continue; }

            if (ps.decayDelay > 0f) ps.decayDelay -= dtSec;
            else ps.seconds -= dtSec * 1.5f;

            if (b.tile != null && Fires.has(b.tile.x, b.tile.y)) ps.seconds -= dtSec * 4.5f;

            float hitR = b.block.size * 4.5f + 4f;
            Groups.bullet.intersect(b.x - hitR, b.y - hitR, hitR * 2f, hitR * 2f, bul -> {
                if (bul.team != SPREAD_TEAM && bul.within(b.x, b.y, hitR)) ps.seconds -= 1.8f;
            });

            if (ps.seconds <= 0f) removeKeys.add(entry.key);
        }
        for (int i = 0; i < removeKeys.size; i++) partialInfections.remove(removeKeys.get(i));
    }

    private static void drawPartialInfections() {
        if (partialInfections.isEmpty()) return;
        TextureRegion rootReg = ModBlocks.spreadFloor != null ? ModBlocks.spreadFloor.rootSprite : null;
        Draw.z(Layer.blockOver + 0.08f);
        for (IntMap.Entry<PartialInfectState> entry : partialInfections.entries()) {
            PartialInfectState ps = entry.value;
            Building b = ps.build;
            if (b == null || !b.isValid()) continue;
            float frac = Mathf.clamp(ps.seconds / 30f, 0f, 1f);
            float sz = b.block.size * 8f * (0.4f + 0.6f * frac);
            Draw.color(0.35f, 0.03f, 0.03f, 0.3f + frac * 0.45f);
            if (rootReg != null && rootReg.found()) Draw.rect(rootReg, b.x, b.y, sz, sz, (b.id % 4) * 90f);
            else Fill.rect(b.x, b.y, sz, sz);
        }
    }

    private static void convertToInfectedHusk(Building b) {
        if (b == null || !b.isValid() || b.team == SPREAD_TEAM || b.tile == null) return;
        Tile center = b.tile;
        int sz = Math.max(1, Math.min(5, b.block.size));
        float oldMaxHp = Math.max(100f, b.maxHealth);

        center.setNet(ModBlocks.getHuskForSize(sz), SPREAD_TEAM, 0);
        if (center.build instanceof InfectedHuskBuild hb) {
            hb.maxHealth = oldMaxHp; hb.health = oldMaxHp;
            if (sz >= 2 && Mathf.chance(0.28f)) {
                hb.hasMiniTurret = true; hb.miniTopIndex = Mathf.random(2);
                float edge = (sz * 4f) - 2f;
                int side = Mathf.random(3);
                hb.miniOffX = side == 0 ? edge : (side == 1 ? -edge : Mathf.range(edge * 0.5f));
                hb.miniOffY = side == 2 ? edge : (side == 3 ? -edge : Mathf.range(edge * 0.5f));
            }
        }
        Vars.state.teams.updateActive(SPREAD_TEAM);
        Vars.state.teams.updateTeamStats();
    }

    public static void growRootsAroundBuilding(Building b) {
        if (b == null || !b.isValid()) return;
        int r = b.block.size == 1 ? 2 : (b.block.size / 2 + 2);
        for (int tries = 0; tries < 4; tries++) {
            Tile dest = Vars.world.tile(b.tileX() + Mathf.random(-r, r), b.tileY() + Mathf.random(-r, r));
            if (dest != null && !isInfectedFloor(dest) && canSpreadHere(dest)) { infectTile(dest, 0.25f, false); return; }
        }
    }

    public static float breatheScale(float seed, float speed, float amount) { return 1f + Mathf.sin(Time.time + seed, speed, amount); }

    public static void playSpawnFeedback(Tile tile, boolean isMain) {
        if (tile == null || Vars.headless) return;
        float wx = tile.worldx(), wy = tile.worldy();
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
        if (thrustSound != null) thrustSound.at(x, y, 1f, audioDuckMult);
        else Sounds.plantBreak.at(x, y, 1.4f, 0.55f * audioDuckMult);
    }

    public static void spawnDaggerSmoke(Unit unit) {
        if (!Vars.headless && Mathf.chanceDelta(0.35)) daggerSmokeEffect.at(unit.x + Mathf.range(3f), unit.y + Mathf.range(3f));
    }

    public static void spawnWorldSpreadWord(float wx, float wy) {
        if (Vars.headless || worldWords.size > 12) return;
        WorldWord w = new WorldWord();
        w.text = WORLD_WORD_LIST[Mathf.random(WORLD_WORD_LIST.length - 1)];
        w.x = wx; w.y = wy; w.offX = Mathf.range(10f); w.offY = Mathf.random(6f, 14f); w.age = 0f;
        worldWords.add(w);
    }

    private static void updateWorldWords(float dtSec) {
        for (int i = worldWords.size - 1; i >= 0; i--) { WorldWord w = worldWords.get(i); w.age += dtSec; if (w.age >= 1.1f) worldWords.remove(i); }
    }

    private static void drawWorldWords() {
        if (worldWords.isEmpty()) return;
        Draw.z(Layer.flyingUnit + 2f);
        float prevX = Math.max(0.05f, Fonts.def.getScaleX()), prevY = Math.max(0.05f, Fonts.def.getScaleY());
        Fonts.def.getData().setScale(0.24f);
        for (int i = 0; i < worldWords.size; i++) {
            WorldWord w = worldWords.get(i);
            Fonts.def.setColor(0.55f, 0.04f, 0.04f, 1f - Mathf.clamp(w.age / 1.1f, 0f, 1f));
            Fonts.def.draw(w.text, w.x + w.offX + Mathf.range(0.6f), w.y + w.offY + w.age * 10f, 0f, Align.center, false);
        }
        Fonts.def.setColor(Color.white);
        Fonts.def.getData().setScale(prevX, prevY);
    }

    private static void updateMainTreeAudioAndFlash() {
        if (mainTrees.isEmpty()) { wasAudible = false; songTimer = 0f; currentFlashAlpha = 0f; heartBeatAlpha = 0f; isBeating = false; return; }
        Rect screen = Core.camera.bounds(Tmp.r1);
        float maxProx = 0f;
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild main = mainTrees.get(i);
            if (main == null || !main.isValid()) continue;
            if (screen.contains(main.x, main.y)) { maxProx = 1f; break; }
            float cx = Mathf.clamp(main.x, screen.x, screen.x + screen.width);
            float cy = Mathf.clamp(main.y, screen.y, screen.y + screen.height);
            float edgeDst = Mathf.dst(main.x, main.y, cx, cy);
            if (edgeDst < WARN_RANGE) maxProx = Math.max(maxProx, (1f - (edgeDst / WARN_RANGE)) * 0.35f);
        }

        if (maxProx > 0.01f && jumpscarePhase == 0) {
            if (!wasAudible) { songTimer = 0f; wasAudible = true; }
            songTimer = (songTimer + Time.delta / 60f) % SONG_LENGTH_SEC;
            float beatPhase = songTimer % BEAT_PERIOD_SEC;
            isBeating = beatPhase >= HEART_START_SEC && beatPhase <= HEART_START_SEC + HEART_DURATION_SEC;
            heartBeatAlpha = isBeating ? (1f - Mathf.clamp((beatPhase - HEART_START_SEC) / HEART_DURATION_SEC, 0f, 1f)) : 0f;
            float flash = beatPhase >= FLASH_START_SEC ? (1f - Mathf.pow(Mathf.clamp((beatPhase - FLASH_START_SEC) / FLASH_DURATION_SEC, 0f, 1f), 1.6f)) : 0f;
            currentFlashAlpha = flash * maxProx * 0.78f;
            if (spreadTheme != null) Vars.control.sound.loop(spreadTheme, maxProx * 0.75f * audioDuckMult);
        } else {
            wasAudible = false; songTimer = 0f; currentFlashAlpha = 0f; heartBeatAlpha = 0f; isBeating = false;
        }
    }

    private static void stopEyeChargeSound() {
        if (eyeChargePlaying && eyeChargeSound != null) eyeChargeSound.stop();
        eyeChargePlaying = false;
    }

    private static void updateEyeAndTaunt(float dtSec) {
        if (hatchGlitchTimer > 0f) {
            hatchGlitchTimer -= dtSec;
            if (glitchSquares.size < 34 && Mathf.chance(0.75f)) spawnGlitchSquare(false);
        }
        if (flashedWordTimer > 0f) { flashedWordTimer -= dtSec; if (flashedWordTimer <= 0f) flashedWord = null; }
        for (int i = glitchSquares.size - 1; i >= 0; i--) { GlitchSquare sq = glitchSquares.get(i); sq.life -= dtSec; if (sq.life <= 0f) glitchSquares.remove(i); }
        for (int i = eyeTrailSquares.size - 1; i >= 0; i--) { EyeTrailSquare tr = eyeTrailSquares.get(i); tr.life -= dtSec; tr.wx += tr.vx * dtSec; tr.wy += tr.vy * dtSec; if (tr.life <= 0f) eyeTrailSquares.remove(i); }

        if (mainTrees.isEmpty()) { eyeExists = false; eyeSleeping = false; eyeLookCharge = 0f; audioDuckMult = 1f; stopEyeChargeSound(); return; }

        if (!eyeExists && eyeHideGlitchTimer <= 0f) {
            eyeSpawnTimer -= dtSec;
            if (eyeSpawnTimer <= 0f) {
                SpreadMainTreeBuild m = mainTrees.random();
                if (m != null && m.isValid()) {
                    eyeExists = true; eyeSleeping = false;
                    eyeWorldX = m.x + Mathf.range(140f); eyeWorldY = m.y + Mathf.range(140f);
                    eyeAppearTimer = 0f; eyeDisappearTimer = 0f; eyeOffScreenTimer = 0f;
                    eyeLifetime = 30f; eyeLookCharge = 0f; eyeHiddenUnderSquares = false;
                    eyeSpawnTimer = Mathf.random(50f, 75f);
                }
            }
        }
        if (eyeHideGlitchTimer > 0f) { eyeHideGlitchTimer -= dtSec; if (eyeHideGlitchTimer <= 0f) { eyeHiddenUnderSquares = false; audioDuckMult = 1f; } return; }
        if (!eyeExists) { audioDuckMult = 1f; stopEyeChargeSound(); return; }

        Rect screen = Core.camera.bounds(Tmp.r1);
        boolean onScreen = screen.contains(eyeWorldX, eyeWorldY);

        if (eyeSleeping) {
            eyeLifetime -= dtSec;
            if (eyeLifetime <= 0f) { eyeExists = false; eyeSleeping = false; return; }
            if (onScreen) { eyeSleeping = false; eyeAppearTimer = 0f; eyeDisappearTimer = 0f; eyeOffScreenTimer = 0f; eyeLookCharge = 0f; }
            return;
        }
        if (eyeDisappearTimer > 0f) {
            eyeDisappearTimer -= dtSec;
            if (eyeTrailSquares.size < 26 && Mathf.chance(0.45f)) spawnEyeTrailSquare();
            if (onScreen) { eyeDisappearTimer = 0f; eyeAppearTimer = 0f; eyeOffScreenTimer = 0f; return; }
            if (eyeDisappearTimer <= 0f) { if (eyeLifetime <= 0f) eyeExists = false; else eyeSleeping = true; }
            return;
        }

        if (eyeTrailSquares.size < 28 && Mathf.chance(0.45f)) spawnEyeTrailSquare();
        if (eyeAppearTimer < 1.5f) { eyeAppearTimer += dtSec; return; }

        eyeLifetime -= dtSec;
        if (eyeLifetime <= 0f) { eyeDisappearTimer = 1.0f; eyeLookCharge = 0f; audioDuckMult = 1f; stopEyeChargeSound(); return; }

        if (onScreen) {
            eyeOffScreenTimer = 0f;
            eyeLookCharge += dtSec;
            audioDuckMult = Mathf.lerp(0.45f, 0.12f, Mathf.clamp(eyeLookCharge / 4f, 0f, 1f));
            if (!eyeChargePlaying && eyeChargeSound != null) { eyeChargeSound.loop(0.85f); eyeChargePlaying = true; }

            float intensity = Mathf.clamp(eyeLookCharge / 4f, 0f, 1f);
            if (glitchSquares.size < 14 + Mathf.round(intensity * 26f) && Mathf.chance(0.55f + intensity * 0.4f)) spawnGlitchSquare(false);

            if (eyeLookCharge >= 4f) {
                Core.camera.project(Tmp.v1.set(eyeWorldX, eyeWorldY));
                eyeHideScreenX = Tmp.v1.x; eyeHideScreenY = Tmp.v1.y;
                for (int i = 0; i < 16; i++) spawnGlitchSquare(true);
                eyeExists = false; eyeSleeping = false; eyeLookCharge = 0f;
                eyeHiddenUnderSquares = true; eyeHideGlitchTimer = 0.42f;
                stopEyeChargeSound(); audioDuckMult = 1f;

                flashedWord = TAUNT_WORDS[Mathf.random(TAUNT_WORDS.length - 1)];
                flashedWordTimer = 1.15f;
                if (Vars.net.server()) Call.clientPacketReliable("nosoi", "W:" + flashedWord);
                if (spreadTalk != null) spreadTalk.at(Core.camera.position.x, Core.camera.position.y, 1f, 0.9f);
            }
        } else {
            eyeLookCharge = 0f; audioDuckMult = 1f; stopEyeChargeSound();
            eyeOffScreenTimer += dtSec;
            if (eyeOffScreenTimer >= 3f) eyeDisappearTimer = 1.0f;
        }
    }

    private static void spawnEyeTrailSquare() {
        EyeTrailSquare tr = new EyeTrailSquare();
        tr.wx = eyeWorldX + Mathf.range(22f); tr.wy = eyeWorldY + Mathf.range(22f);
        tr.vx = Mathf.range(16f); tr.vy = Mathf.range(16f);
        tr.sizeWorld = Mathf.random(4f, 11f);
        tr.maxLife = Mathf.random(0.45f, 1.05f); tr.life = tr.maxLife;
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
        float sw = Math.max(1f, Core.graphics.getWidth()), sh = Math.max(1f, Core.graphics.getHeight());
        if (nearEye) {
            sq.nx = Mathf.clamp(eyeHideScreenX / sw + Mathf.range(0.14f), 0.05f, 0.95f);
            sq.ny = Mathf.clamp(eyeHideScreenY / sh + Mathf.range(0.14f), 0.05f, 0.95f);
            sq.sizeFrac = Mathf.random(0.06f, 0.16f);
        } else {
            sq.nx = Mathf.random(0.04f, 0.96f); sq.ny = Mathf.random(0.04f, 0.96f);
            sq.sizeFrac = Mathf.random(0.05f, 0.16f);
        }
        sq.life = Mathf.random(0.08f, 0.24f); sq.darkRed = Mathf.chance(0.48f);
        glitchSquares.add(sq);
    }

    private static void drawEyeAndGlitchOnScreen(float screenW, float screenH) {
        TextureRegion whiteSq = Core.atlas.white();
        float minDim = Math.min(screenW, screenH);
        for (int i = 0; i < glitchSquares.size; i++) {
            GlitchSquare sq = glitchSquares.get(i);
            float side = sq.sizeFrac * minDim;
            Draw.color(sq.darkRed ? 0.34f : 0.02f, 0.01f, 0.01f, 0.92f);
            Draw.rect(whiteSq, sq.nx * screenW, sq.ny * screenH, side, side);
        }

        if (eyeExists && !eyeSleeping && !eyeHiddenUnderSquares) {
            Rect screen = Core.camera.bounds(Tmp.r1);
            if (!screen.contains(eyeWorldX, eyeWorldY)) return;
            Core.camera.project(Tmp.v1.set(eyeWorldX, eyeWorldY));
            float ex = Tmp.v1.x, ey = Tmp.v1.y;

            float visAlpha = 1f;
            if (eyeAppearTimer < 1.5f) visAlpha = Mathf.clamp(eyeAppearTimer / 1.5f, 0f, 1f);
            else if (eyeDisappearTimer > 0f) visAlpha = Mathf.clamp(eyeDisappearTimer / 1.0f, 0f, 1f);

            float eyeSize = minDim * 0.22f * Mathf.lerp(0.45f, 1f, visAlpha);
            int frameIdx = Mathf.floor(Time.time / 5f) % 2;

            for (int t = 0; t < 5; t++) {
                float offX = Mathf.sin(Time.time * 0.22f + t * 1.9f) * eyeSize * 0.22f;
                float offY = Mathf.cos(Time.time * 0.24f + t * 2.3f) * eyeSize * 0.22f;
                float tSide = eyeSize * (0.42f - t * 0.05f);
                Draw.color(t >= 3 ? 0.24f : 0.02f, 0.01f, 0.01f, 0.78f * visAlpha);
                Draw.rect(whiteSq, ex + offX, ey + offY, tSide, tSide);
            }

            TextureRegion fReg = eyeFrame[frameIdx] != null && eyeFrame[frameIdx].found() ? eyeFrame[frameIdx] : eyeFrame[0];
            TextureRegion pReg = eyePupil[frameIdx] != null && eyePupil[frameIdx].found() ? eyePupil[frameIdx] : eyePupil[0];
            Draw.color(1f, 1f, 1f, visAlpha);
            if (fReg != null && fReg.found()) Draw.rect(fReg, ex, ey, eyeSize, eyeSize);
            if (pReg != null && pReg.found()) {
                float pupilSize = eyeSize * 0.74f;
                Draw.rect(pReg, ex + Mathf.range(eyeSize * 0.06f), ey + Mathf.range(eyeSize * 0.05f), pupilSize, pupilSize);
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
        float prevX = Math.max(0.05f, Fonts.def.getScaleX()), prevY = Math.max(0.05f, Fonts.def.getScaleY());
        Fonts.def.getData().setScale(1f, 1f);
        tauntLayout.setText(Fonts.def, flashedWord);
        float baseW = Math.max(1f, tauntLayout.width), baseH = Math.max(1f, tauntLayout.height);
        float scaleX = Math.max(0.05f, (screenW * 0.82f) / baseW), scaleY = Math.max(0.05f, (screenH * 0.58f) / baseH);
        Fonts.def.getData().setScale(scaleX, scaleY);
        Fonts.def.setColor(0.68f, 0.04f, 0.04f, 0.5f * Mathf.clamp(flashedWordTimer / 0.3f, 0f, 1f));
        Fonts.def.draw(flashedWord, screenW * 0.5f, screenH * 0.5f + (baseH * scaleY) * 0.5f, 0f, Align.center, false);
        Fonts.def.setColor(Color.white);
        Fonts.def.getData().setScale(prevX, prevY);
    }

    private static void startJumpscareSequence() {
        if (Vars.headless || jumpscarePhase != 0) return;
        jumpscareWasPaused = Vars.state.isPaused();
        if (!Vars.net.active()) Vars.state.set(State.paused);
        jumpscarePhase = 1;
        jumpscareTimer = 0f;
        jumpscareHeartbeatStarted = false;
        jumpscareBlastStarted = false;
        if (hudOverlayElement != null) {
            hudOverlayElement.touchable = Touchable.enabled;
            hudOverlayElement.toFront();
        }
    }

    private static void finishJumpscareCleanup() {
        if (jumpscarePhase != 0 && !Vars.net.active() && !jumpscareWasPaused && Vars.state.isGame()) {
            Vars.state.set(State.playing);
        }
        jumpscarePhase = 0;
        jumpscareTimer = 0f;
        jumpscareHeartbeatStarted = false;
        jumpscareBlastStarted = false;
        if (fakeCrashPanel != null) fakeCrashPanel.visible = false;
        if (hudOverlayElement != null) hudOverlayElement.touchable = Touchable.disabled;
    }

    private static void advanceJumpscare(float rawDt, float sw, float sh) {
        if (jumpscarePhase == 0) return;
        jumpscareTimer += rawDt;

        TextureRegion white = Core.atlas.white();
        if (jumpscarePhase == 1) {
            if (jumpscareTimer >= 1.7f) {
                float dark = Mathf.clamp((jumpscareTimer - 1.7f) / 1.3f, 0f, 1f) * 0.78f;
                Draw.color(0f, 0f, 0f, dark);
                Draw.rect(white, sw * 0.5f, sh * 0.5f, sw, sh);
            }
            if (jumpscareTimer >= 3.0f) {
                jumpscarePhase = 2;
                jumpscareTimer = 0f;
            }
        } else if (jumpscarePhase == 2) {
            if (!jumpscareHeartbeatStarted) {
                jumpscareHeartbeatStarted = true;
                if (jumpscareHeartbeatSound != null) jumpscareHeartbeatSound.play(0.95f);
            }
            float prog = Mathf.clamp(jumpscareTimer / 5.0f, 0f, 1f);
            Draw.color(0f, 0f, 0f, 0.45f + prog * 0.55f);
            Draw.rect(white, sw * 0.5f, sh * 0.5f, sw, sh);
            int rects = 10 + Mathf.round(prog * 26f);
            for (int i = 0; i < rects; i++) {
                float rx = Mathf.random(sw), ry = Mathf.random(sh);
                float rw = Mathf.random(sw * 0.04f, sw * 0.28f), rh = Mathf.random(sh * 0.03f, sh * 0.18f);
                Draw.color(Mathf.chance(0.45f) ? 0.38f : 0.01f, 0f, 0f, 0.9f);
                Draw.rect(white, rx, ry, rw, rh);
            }
            if (jumpscareTimer >= 5.0f) {
                jumpscarePhase = 3;
                jumpscareTimer = 0f;
            }
        } else if (jumpscarePhase == 3) {
            Draw.color(0f, 0f, 0f, 1f);
            Draw.rect(white, sw * 0.5f, sh * 0.5f, sw, sh);
            if (jumpscareTimer >= 2.0f) {
                jumpscarePhase = 4;
                jumpscareTimer = 0f;
            }
        } else if (jumpscarePhase == 4) {
            Draw.color(0f, 0f, 0f, 1f);
            Draw.rect(white, sw * 0.5f, sh * 0.5f, sw, sh);
            if (jumpscareSprite != null && jumpscareSprite.found()) {
                float scale = Math.min((sw * 0.85f) / 735f, (sh * 0.85f) / 632f);
                Draw.color(Color.white);
                Draw.rect(jumpscareSprite, sw * 0.5f, sh * 0.5f, 735f * scale, 632f * scale);
            }
            if (jumpscareTimer >= 6.0f) {
                jumpscarePhase = 5;
                jumpscareTimer = 0f;
            }
        } else if (jumpscarePhase == 5) {
            if (!jumpscareBlastStarted) {
                jumpscareBlastStarted = true;
                if (jumpscareSound != null) jumpscareSound.play(1.0f);
            }
            Draw.color(0.72f, 0.02f, 0.02f, 1f);
            Draw.rect(white, sw * 0.5f, sh * 0.5f, sw, sh);
            if (jumpscareTimer >= 0.9f) {
                jumpscarePhase = 6;
                jumpscareTimer = 0f;
            }
        } else if (jumpscarePhase == 6) {
            boolean whiteFlash = ((int) (jumpscareTimer * 24f)) % 2 == 0;
            if (whiteFlash) Draw.color(1f, 0.92f, 0.92f, 1f);
            else Draw.color(0.75f, 0.02f, 0.02f, 1f);
            Draw.rect(white, sw * 0.5f, sh * 0.5f, sw, sh);
            if (jumpscareSprite != null && jumpscareSprite.found() && Mathf.chance(0.45f)) {
                float scale = Math.min((sw * 0.92f) / 735f, (sh * 0.92f) / 632f);
                Draw.color(1f, 1f, 1f, 0.42f);
                Draw.rect(jumpscareSprite, sw * 0.5f + Mathf.range(18f), sh * 0.5f + Mathf.range(18f), 735f * scale, 632f * scale);
            }
            if (jumpscareTimer >= 3.2f) {
                jumpscarePhase = 7;
                jumpscareTimer = 0f;
                if (fakeCrashPanel != null) {
                    fakeCrashPanel.visible = true;
                    fakeCrashPanel.toFront();
                }
            }
        } else if (jumpscarePhase == 7) {
            Draw.color(0f, 0f, 0f, 0.92f);
            Draw.rect(white, sw * 0.5f, sh * 0.5f, sw, sh);
            if (fakeCrashAutoLabel != null) {
                if (jumpscareTimer < 3.0f) {
                    fakeCrashAutoLabel.visible = false;
                } else {
                    fakeCrashAutoLabel.visible = true;
                    int left = Math.max(0, Mathf.ceil(10.0f - jumpscareTimer));
                    fakeCrashAutoLabel.setText("[lightgray]Recovering session in " + left + "s...");
                }
            }
            if (jumpscareTimer >= 10.0f) {
                if (fakeCrashPanel != null) fakeCrashPanel.visible = false;
                jumpscarePhase = 8;
                jumpscareTimer = 0f;
            }
        } else if (jumpscarePhase == 8) {
            float prog = Mathf.clamp(jumpscareTimer / 2.5f, 0f, 1f);
            Draw.color(0f, 0f, 0f, 1f);
            Draw.rect(white, sw * 0.5f, sh * 0.5f, sw, sh);

            float barW = Math.min(sw * 0.58f, 440f), barH = 26f;
            float bx = sw * 0.5f - barW * 0.5f, by = sh * 0.5f - barH * 0.5f;
            Draw.color(0.16f, 0.16f, 0.16f, 1f);
            Draw.rect(white, sw * 0.5f, sh * 0.5f, barW + 6f, barH + 6f);
            Draw.color(0.05f, 0.05f, 0.05f, 1f);
            Draw.rect(white, sw * 0.5f, sh * 0.5f, barW, barH);

            int segs = 16;
            int lit = Mathf.round(prog * segs);
            float segW = (barW - (segs - 1) * 3f) / segs;
            for (int s = 0; s < lit; s++) {
                Draw.color(prog > 0.88f && s == lit - 1 ? Pal.remove : Color.white);
                Draw.rect(white, bx + segW * 0.5f + s * (segW + 3f), by + barH * 0.5f, segW, barH - 6f);
            }

            String loadText = prog < 0.35f ? "Loading assets..." : prog < 0.72f ? "Initializing world..." : prog < 0.90f ? "Reconnecting session..." : "[scarlet]IT LET YOU BACK IN.";
            float prevX = Math.max(0.05f, Fonts.def.getScaleX()), prevY = Math.max(0.05f, Fonts.def.getScaleY());
            Fonts.def.getData().setScale(1f, 1f);
            Fonts.def.setColor(Color.white);
            Fonts.def.draw(loadText, sw * 0.5f, by + barH + 34f, 0f, Align.center, false);
            Fonts.def.getData().setScale(prevX, prevY);

            if (jumpscareTimer >= 2.5f) {
                finishJumpscareCleanup();
            }
        }
        Draw.reset();
    }

    private static void buildHudOverlayAndCrashUi() {
        if (Vars.ui == null || Vars.ui.hudGroup == null) return;

        Core.scene.table(dbg -> {
            dbg.name = "nosoi-debug-hud";
            dbg.bottom().left().margin(6f);
            dbg.touchable = Touchable.disabled;
            dbg.visible(() -> Vars.state.isGame());
            dbg.table(Styles.black6, inner -> {
                inner.margin(5f);
                Label lbl = inner.label(NosoiObjectives::getLiveDebugText).get();
                lbl.setFontScale(0.82f);
            });
        });

        hudOverlayElement = new Element() {
            @Override
            public void draw() {
                if (!Vars.state.isGame() && jumpscarePhase == 0) return;
                float sw = Core.graphics.getWidth(), sh = Core.graphics.getHeight();
                if (sw <= 1f || sh <= 1f) return;
                drawEyeAndGlitchOnScreen(sw, sh);
                drawStretchedWordTaunt(sw, sh);
                advanceJumpscare(Math.min(0.05f, Core.graphics.getDeltaTime()), sw, sh);
                Draw.reset();
            }
        };
        hudOverlayElement.setFillParent(true);
        hudOverlayElement.touchable = Touchable.disabled;
        Vars.ui.hudGroup.addChild(hudOverlayElement);

        fakeCrashPanel = new Table();
        fakeCrashPanel.setFillParent(true);
        fakeCrashPanel.visible = false;
        fakeCrashPanel.table(Tex.button, card -> {
            card.margin(16f);
            card.add("[scarlet]Mindustry has crashed!").left().row();
            card.image().color(Pal.gray).height(3f).growX().padTop(6f).padBottom(8f).row();
            card.add("An unexpected exception occurred while running Untitled_FC.").left().color(Color.lightGray).padBottom(8f).row();

            String logBody = "java.lang.IllegalStateException: [NOSOI-BRIDGE] Process link compromised.\n"
                + "  at untitledfc.characters.spread.SpreadSystem.bridge(SpreadSystem.java:1042)\n"
                + "  at mindustry.core.Control.update(Control.java:208)\n"
                + "  [SYSTEM]: Host process responded. You shouldn't have kept pressing it.\n"
                + "  [STATUS]: External synchronization active.";
            Table logBox = new Table(Styles.black9);
            logBox.margin(10f);
            Label logLabel = logBox.add(logBody).left().wrap().growX().get();
            logLabel.setAlignment(Align.topLeft);
            ScrollPane sp = new ScrollPane(logBox, Styles.smallPane);
            card.add(sp).width(520f).height(175f).padBottom(10f).row();

            fakeCrashAutoLabel = card.add("").padBottom(8f).get();
            fakeCrashAutoLabel.visible = false;
            card.row();

            TextButton restartBtn = card.button("Restart", Styles.defaultt, () -> {
                if (fakeCrashPanel != null) fakeCrashPanel.visible = false;
                jumpscarePhase = 8;
                jumpscareTimer = 0f;
            }).size(180f, 48f).get();
            restartBtn.getLabel().setAlignment(Align.center);
        });
        Vars.ui.hudGroup.addChild(fakeCrashPanel);
    }

    private static void attachSkipOverlayIfReady() {
        if (Vars.headless || Vars.ui == null || Vars.ui.hudGroup == null) return;
        Group overlayMarker = Vars.ui.hudGroup.find("overlaymarker");
        if (overlayMarker == null) return;
        Table statusTable = overlayMarker.find("statustable");
        if (statusTable == null) return;
        Element vanillaSkip = statusTable.find("skip");
        if (vanillaSkip == null) return;

        if (nosoiSkipBtn == null || nosoiSkipBtn.parent != statusTable) {
            ImageButtonStyle rightStyle = new ImageButtonStyle() {{
                over = Tex.buttonRightOver;
                down = Tex.buttonRightDown;
                up = Tex.buttonRight;
                disabled = Tex.buttonRightDisabled;
                imageUpColor = Color.white;
            }};

            nosoiSkipBtn = new ImageButton(Icon.play, rightStyle);
            nosoiSkipBtn.name = "nosoi-skip";
            nosoiSkipBtn.resizeImage(30f);
            nosoiSkipBtn.clicked(() -> {
                if (!dormantSeeds.isEmpty()) {
                    showSkipDialogs();
                } else {
                    skipGlitchBurstTimer = 0.4f;
                    if (spreadTalk != null) spreadTalk.at(Core.camera.position.x, Core.camera.position.y, 1.15f, 0.45f);
                    if (Mathf.chance(0.15f)) {
                        startJumpscareSequence();
                    }
                }
            });
            statusTable.addChild(nosoiSkipBtn);
        }

        boolean active = Vars.state.isGame() && !Vars.state.isEditor()
            && (!dormantSeeds.isEmpty() || NosoiObjectives.isAwakened())
            && Vars.ui.hudfrag.shown;
        nosoiSkipBtn.visible = active;
        if (!active) return;

        nosoiSkipBtn.toFront();
        float jx = 0f, jy = 0f;
        if (dormantSeeds.isEmpty()) {
            boolean jitterNow = skipGlitchBurstTimer > 0f || Mathf.chance(0.08f);
            if (jitterNow) {
                jx = Mathf.range(3.5f);
                jy = Mathf.range(3.5f);
                nosoiSkipBtn.getStyle().imageUp = Mathf.chance(0.45f) ? Icon.warning : Icon.play;
                nosoiSkipBtn.getImage().setColor(Mathf.chance(0.5f) ? Color.scarlet : Color.black);
                nosoiSkipBtn.setColor(0.55f, 0.05f, 0.05f, 1f);
            } else {
                nosoiSkipBtn.getStyle().imageUp = Icon.play;
                nosoiSkipBtn.getImage().setColor(Color.valueOf("b82525"));
                nosoiSkipBtn.setColor(0.85f, 0.72f, 0.72f, 1f);
            }
        } else {
            nosoiSkipBtn.getStyle().imageUp = Icon.play;
            nosoiSkipBtn.getImage().setColor(Color.white);
            nosoiSkipBtn.setColor(Color.white);
        }
        nosoiSkipBtn.setBounds(
            vanillaSkip.getX(Align.bottomLeft) + jx,
            vanillaSkip.getY(Align.bottomLeft) + jy,
            Math.max(40f, vanillaSkip.getWidth()),
            Math.max(40f, vanillaSkip.getHeight())
        );
    }

    private static void updateForestGroundGas(float dtSec) {
        forestGasTimer += dtSec;
        if (forestGasTimer < 1.2f) return;
        forestGasTimer = 0f;

        if (!mainTrees.isEmpty()) {
            SpreadMainTreeBuild m = mainTrees.random();
            if (m != null && m.isValid()) spawnGasCloud(m.x + Mathf.range(48f), m.y + Mathf.range(48f), 28f, 3.0f, false);
        }
        if (!normalTrees.isEmpty()) {
            SpreadTreeBuild t = normalTrees.random();
            if (t != null && t.isValid() && isInsideHiveInterior(t.x, t.y)) spawnGasCloud(t.x + Mathf.range(24f), t.y + Mathf.range(24f), 22f, 2.6f, false);
        }
        if (!infectedVents.isEmpty()) {
            Tile vt = Vars.world.tile(infectedVents.random());
            if (vt != null) spawnGasCloud(vt.worldx(), vt.worldy(), 24f, 2.8f, false);
        }
    }

    private static void triggerSculkEdgeWave(Tile center, int radius, boolean canSpawnTree, boolean spawnMainTree) {
        if (center == null) return;
        Tile waveOrigin = center;
        if (isInfectedFloor(center)) {
            Tile edge = findNearestUninfectedEdge(center, 14);
            if (edge != null) waveOrigin = edge;
        }
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                if (dx * dx + dy * dy > radius * radius) continue;
                Tile t = Vars.world.tile(waveOrigin.x + dx, waveOrigin.y + dy);
                if (t != null && canSpreadHere(t)) infectTileWithGrace(t, 0.25f, dx == 0 && dy == 0, 45f);
            }
        }
        if (spawnMainTree && canEvolveMainTree(waveOrigin, false, false)) { evolveIntoMainTree(waveOrigin); return; }
        if (canSpawnTree && normalTrees.size < MAX_NORMAL_TREES) {
            for (int i = 0; i < 4; i++) {
                Tile dest = Vars.world.tile(waveOrigin.x + Mathf.random(-2, 2), waveOrigin.y + Mathf.random(-2, 2));
                if (dest != null && dest.block() == Blocks.air && !dest.solid() && dest.floor() != null && dest.floor().placeableOn
                    && !dest.isDeep() && canSpreadHere(dest) && isSpaceClearForNormalTree(dest, 5)) {
                    dest.setNet(ModBlocks.spreadTree, SPREAD_TEAM, 0);
                    SpreadTreeBlock.spreadGrowEffect.at(dest.worldx(), dest.worldy());
                    break;
                }
            }
        }
    }

    private static Tile findNearestUninfectedEdge(Tile start, int maxRadius) {
        for (int r = 1; r <= maxRadius; r++) {
            for (int tries = 0; tries < 8; tries++) {
                Tile t = Vars.world.tile(start.x + Mathf.random(-r, r), start.y + Mathf.random(-r, r));
                if (t != null && !t.solid() && !isInfectedFloor(t) && canSpreadHere(t) && t.floor() != null && t.floor().placeableOn && !t.isDeep()) return t;
            }
        }
        return null;
    }

    public static int getMaxDaggerCap() { return mainTrees.size * 5; }
    public static int getMaxMaceCap() { return mainTrees.size * 3; }
    public static int countLivingDaggers() {
        int c = 0;
        for (Unit u : Groups.unit) if (u.team == SPREAD_TEAM && u.type == ModUnits.infectedDagger && !u.dead) c++;
        return c;
    }
    public static int countLivingMaces() {
        int c = 0;
        for (Unit u : Groups.unit) if (u.team == SPREAD_TEAM && u.type == ModUnits.infectedMace && !u.dead) c++;
        return c;
    }
    public static int getMaxSeedlerCap() { return mainTrees.isEmpty() ? 5 : mainTrees.size * 5; }
    public static int countLivingSeedlers() {
        int c = 0;
        for (Unit u : Groups.unit) if (u.team == SPREAD_TEAM && (u.type == ModUnits.seedler || u.type == ModUnits.seedler3 || u.type == ModUnits.seedlerAir) && !u.dead) c++;
        return c;
    }
    public static boolean canSpawnSeedler() { return countLivingSeedlers() < getMaxSeedlerCap(); }

    public static void spawnSeedler(float wx, float wy) {
        if (!canSpawnSeedler()) return;
        Unit u = Mathf.chance(0.32f) ? ModUnits.seedlerAir.spawn(SPREAD_TEAM, wx, wy)
            : (Mathf.chance(0.5) ? ModUnits.seedler : ModUnits.seedler3).spawn(SPREAD_TEAM, wx, wy);
        if (u != null) SpreadTreeBlock.spreadGrowEffect.at(wx, wy);
    }

    public static void onInfectedDaggerKilled(Unit dagger) {
        if (dagger == null || Vars.net.client()) return;
        int count = Mathf.random(1, 2);
        for (int i = 0; i < count; i++) {
            if (!canSpawnSeedler()) break;
            Unit u = (Mathf.chance(0.5) ? ModUnits.seedler : ModUnits.seedler3).spawn(SPREAD_TEAM, dagger.x + Mathf.range(6f), dagger.y + Mathf.range(6f));
            if (u != null) SpreadTreeBlock.spreadGrowEffect.at(dagger.x, dagger.y);
        }
    }

    public static void onSeedlerRemoved(Unit seedler) { if (seedler != null) seedlerLatches.remove(seedler.id); }

    private static void spawnInfectedDaggerAt(float wx, float wy) {
        if (ModUnits.infectedDagger == null || countLivingDaggers() >= getMaxDaggerCap()) return;
        Unit u = ModUnits.infectedDagger.spawn(SPREAD_TEAM, wx, wy);
        if (u != null) SpreadTreeBlock.spreadGrowEffect.at(wx, wy);
    }

    private static void spawnInfectedMaceAt(float wx, float wy) {
        if (ModUnits.infectedMace == null) return;
        Unit u = ModUnits.infectedMace.spawn(SPREAD_TEAM, wx, wy);
        if (u != null) SpreadTreeBlock.spreadGrowEffect.at(wx, wy);
    }

    public static int getHostLatchCap(Unit host) {
        if (host.hitSize < 12f) return 1;
        if (host.hitSize < 18f) return 3;
        if (host.hitSize < 24f) return 5;
        if (host.hitSize < 32f) return 8;
        return 10;
    }

    public static int countLatchedOnHost(Unit host) {
        int c = 0;
        for (IntMap.Entry<SeedlerLatchState> entry : seedlerLatches.entries()) if (entry.value.host == host) c++;
        return c;
    }

    public static boolean canAcceptMoreSeedlers(Unit host) {
        return host != null && host.isAdded() && !host.dead && countLatchedOnHost(host) < getHostLatchCap(host);
    }

    public static Unit getLatchedHost(Unit seedler) {
        SeedlerLatchState st = seedler != null ? seedlerLatches.get(seedler.id) : null;
        return st != null ? st.host : null;
    }

    private static void tryInfectVentNear(float wx, float wy) {
        if (Vars.net.client()) return;
        Tile c = Vars.world.tileWorld(wx, wy);
        if (c == null) return;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                Tile t = Vars.world.tile(c.x + dx, c.y + dy);
                if (t != null && t.floor() instanceof SteamVent && !isInfectedFloor(t)) {
                    infectTileWithGrace(t, 0.6f, false, 45f);
                }
            }
        }
    }

    public static void updateSeedlerBehavior(Unit seedler) {
        if (seedler == null || seedler.dead) return;
        if (Mathf.chanceDelta(0.04)) tryInfectVentNear(seedler.x, seedler.y);
        SeedlerLatchState st = seedlerLatches.get(seedler.id);

        if (st != null) {
            if (st.host == null || !st.host.isAdded() || st.host.dead) { seedlerLatches.remove(seedler.id); return; }
            float dt = Time.delta / 60f;
            st.lifeRemaining -= dt;
            float dist = Math.max(2f, st.host.hitSize * 0.55f);
            seedler.set(st.host.x + Angles.trnsx(st.offsetAng, dist), st.host.y + Angles.trnsy(st.offsetAng, dist));
            seedler.rotation = seedler.angleTo(st.host);
            seedler.vel.setZero();
            st.host.damage((st.host.maxHealth * 0.015f + 4f) * dt);
            applyUnitCorruption(st.host, 0.5f * dt);
            if (st.lifeRemaining <= 0f) { seedlerLatches.remove(seedler.id); seedler.kill(); }
            return;
        }

        Unit openHost = Units.closestEnemy(seedler.team, seedler.x, seedler.y, 16f, u -> u.isGrounded() && canAcceptMoreSeedlers(u));
        if (openHost != null) {
            SeedlerLatchState nl = new SeedlerLatchState();
            nl.seedler = seedler; nl.host = openHost; nl.offsetAng = openHost.angleTo(seedler); nl.lifeRemaining = 30f;
            seedlerLatches.put(seedler.id, nl);
        } else {
            Tile t = Vars.world.tileWorld(seedler.x, seedler.y);
            if (t != null && !t.solid() && !isInfectedFloor(t) && canSpreadHere(t) && Mathf.chanceDelta(0.05)) {
                infectTile(t, 0.1f, false);
            }
        }
    }

    public static Building findNearestTree(float wx, float wy) { return findNearestTreeInRange(wx, wy, Float.MAX_VALUE); }

    public static Building findNearestTreeInRange(float wx, float wy, float maxDst) {
        Building best = null;
        float bestD2 = maxDst == Float.MAX_VALUE ? Float.MAX_VALUE : maxDst * maxDst;
        for (int i = 0; i < normalTrees.size; i++) {
            SpreadTreeBuild t = normalTrees.get(i);
            if (t != null && t.isValid()) { float d2 = Mathf.dst2(wx, wy, t.x, t.y); if (d2 < bestD2) { bestD2 = d2; best = t; } }
        }
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid()) { float d2 = Mathf.dst2(wx, wy, m.x, m.y); if (d2 < bestD2) { bestD2 = d2; best = m; } }
        }
        return best;
    }

    private static boolean isWithinAnySpreadAnchorRadius(Tile tile) {
        float wx = tile.worldx(), wy = tile.worldy();
        for (int i = 0; i < normalTrees.size; i++) { SpreadTreeBuild t = normalTrees.get(i); if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, t.getSpreadRadiusWorld())) return true; }
        for (int i = 0; i < mainTrees.size; i++) { SpreadMainTreeBuild m = mainTrees.get(i); if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, m.getSpreadRadiusWorld())) return true; }
        for (int i = 0; i < husks.size; i++) {
            InfectedHuskBuild h = husks.get(i);
            if (h != null && h.isValid()) {
                float r = h.block.size == 1 ? 2.2f * 8f : (h.block.size * 0.5f + 2.5f) * 8f;
                if (Mathf.within(wx, wy, h.x, h.y, r)) return true;
            }
        }
        return false;
    }

    public static boolean canSpreadHere(Tile tile) {
        if (tile == null || isPurifierBlocking(tile)) return false;
        if (tile.solid() && tile.build == null && !canRootsErase(tile.block())) return false;
        return true;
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

    public static boolean forceInfectTile(Tile tile, float initialCorruption, boolean playSound) { return infectTileInternal(tile, initialCorruption, playSound, 0f, true); }
    public static boolean infectTile(Tile tile, float initialCorruption, boolean playSound) { return infectTileWithGrace(tile, initialCorruption, playSound, 0f); }
    public static boolean infectTileWithGrace(Tile tile, float initialCorruption, boolean playSound, float graceSec) { return infectTileInternal(tile, initialCorruption, playSound, graceSec, false); }

    private static boolean canRootsErase(Block b) {
        if (b instanceof StaticWall && !(b instanceof StaticTree)) return false;
        return b instanceof StaticTree || b instanceof TreeBlock || b instanceof Prop || b instanceof SeaBush;
    }

    private static boolean infectTileInternal(Tile tile, float initialCorruption, boolean playSound, float graceSec, boolean ignoreCap) {
        if (tile == null || tile.floor() == null || !tile.floor().placeableOn || tile.isDeep()) return false;
        if (!ignoreCap && (infectedCount >= MAX_INFECTED_FLOORS || isPurifierBlocking(tile))) return false;

        if (!Vars.net.client() && tile.block() != Blocks.air && tile.build == null) {
            if (canRootsErase(tile.block())) {
                tile.setNet(Blocks.air, Team.derelict, 0);
            } else if (tile.solid()) {
                return false;
            }
        }

        int pos = tile.pos();
        FloorState st = floorStates.get(pos);
        if (st == null) {
            st = new FloorState();
            st.rotIndex = Mathf.randomSeed(pos, 0, 3);
            st.bigRootTile = (Mathf.mod(tile.x + tile.y * 2, 4) == 0);
            st.isVent = tile.floor() instanceof SteamVent;
            floorStates.put(pos, st);
            floorKeys.add(pos);
        }

        boolean newlyInfected = !st.infected;
        if (newlyInfected) {
            st.infected = true;
            st.hp = 100f;
            st.graceTimer = Math.max(graceSec, 2.5f);
            st.ageSec = 0f;
            st.corruption = Mathf.clamp(initialCorruption, 0.18f, 1f);
            st.oldOverlay = tile.overlay() == ModBlocks.spreadFloor ? Blocks.air : tile.overlay();
            infectedCount++;
            if (st.isVent && !infectedVents.contains(pos)) infectedVents.add(pos);
            if (!Vars.net.client()) {
                tile.setOverlay(ModBlocks.spreadFloor);
                if (Vars.net.server()) netAddBatch.add(pos);
            }
            if (playSound) playSpawnFeedback(tile, false);
        } else {
            st.graceTimer = Math.max(st.graceTimer, graceSec);
            st.corruption = Math.max(st.corruption, initialCorruption);
        }
        return newlyInfected;
    }

    public static void clearAndLockRoots(int cx, int cy, int radius, float ignoredLock) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                if (dx * dx + dy * dy > radius * radius) continue;
                Tile tile = Vars.world.tile(cx + dx, cy + dy);
                if (tile == null) continue;
                FloorState st = floorStates.get(tile.pos());
                if (st != null && st.infected) clearSingleTile(tile, st);
            }
        }
    }

    private static void updateFloorsThrottled(float elapsedSec) {
        if (floorKeys.isEmpty()) return;

        int total = floorKeys.size;
        int start = floorCheckOffset % 4;
        floorCheckOffset = (floorCheckOffset + 1) % 4;
        removeKeys.clear();

        float ventBoost = 1f + Math.min(1.0f, Mathf.ceil(infectedVents.size / 9f) * 0.10f);

        for (int idx = start; idx < total; idx += 4) {
            int pos = floorKeys.get(idx);
            FloorState st = floorStates.get(pos);
            if (st == null || !st.infected) { removeKeys.add(pos); continue; }

            Tile tile = Vars.world.tile(pos);
            if (tile == null) {
                st.infected = false;
                infectedCount = Math.max(0, infectedCount - 1);
                removeKeys.add(pos);
                continue;
            }

            if (st.graceTimer > 0f) st.graceTimer -= elapsedSec;
            if (Fires.has(tile.x, tile.y)) {
                st.hp -= 32f * elapsedSec;
                if (st.hp <= 0f) { clearSingleTile(tile, st); continue; }
            }

            st.ageSec = Math.min(60f, st.ageSec + elapsedSec);
            boolean anchored = hasLivingAnchorNear(tile) || st.graceTimer > 0f;
            if (anchored) {
                st.corruption = Math.min(1f, st.corruption + elapsedSec * 0.35f);
            } else {
                st.corruption -= elapsedSec * 0.78f;
                if (st.corruption <= 0f) { clearSingleTile(tile, st); continue; }
            }

            if (!Vars.net.client() && st.ageSec >= 1.2f && isWithinAnySpreadAnchorRadius(tile) && Mathf.chance(0.10f * ventBoost)) {
                spreadToOpenNeighbor(tile);
            }

            if (!Vars.net.client() && st.ageSec >= 18f && trapRoots.size < MAX_TRAP_ROOTS && Mathf.chance(0.008f)) {
                spawnLongTrapStalk(tile);
            }

            if (!Vars.net.client()) {
                for (int i = 0; i < 4; i++) {
                    Tile n = Vars.world.tile(tile.x + dirX[i * 2 + 1], tile.y + dirY[i * 2 + 1]);
                    if (n == null || n.build == null || n.build.team == SPREAD_TEAM) continue;
                    Building targetB = n.build;
                    boolean isFast = targetB.block instanceof Wall || targetB.block instanceof Turret || targetB instanceof UnitFactoryBuild;
                    if (!isFast && st.ageSec < 60f) continue;
                    addBuildingInfection(targetB, elapsedSec * 0.35f * ventBoost);
                    break;
                }
            }

            if (!Vars.net.client() && st.ageSec >= 60f && tile.block() == Blocks.air && Mathf.chance(0.018f)) {
                if (findNearestTreeInRange(tile.worldx(), tile.worldy(), 8.5f * 8f) != null) {
                    if (mainTrees.size >= 2 && healRoots.size < MAX_HEAL_ROOTS && Mathf.chance(0.28f) && isHealRootSpaceClear(tile, 5)) {
                        tile.setNet(ModBlocks.healRoot, SPREAD_TEAM, 0);
                    } else if (turrets.size < MAX_TURRETS && Mathf.chance(0.5f) && isTurretSpaceClear(tile, 3)) {
                        tile.setNet(ModBlocks.spreadTurret1, SPREAD_TEAM, 0);
                    } else if (seedPods.size < MAX_SEED_PODS && isSeedPodSpaceClear(tile, 3)) {
                        tile.setNet(ModBlocks.seedPod, SPREAD_TEAM, 0);
                    }
                }
            }
        }

        for (int i = 0; i < removeKeys.size; i++) {
            int k = removeKeys.get(i);
            floorStates.remove(k);
            floorKeys.removeValue(k);
            infectedVents.removeValue(k);
        }
    }

    private static void spreadToOpenNeighbor(Tile origin) {
        int start = Mathf.random(7);
        for (int i = 0; i < 8; i++) {
            int idx = (start + i) % 8;
            Tile next = Vars.world.tile(origin.x + dirX[idx], origin.y + dirY[idx]);
            if (next != null && !isInfectedFloor(next) && canSpreadHere(next) && isWithinAnySpreadAnchorRadius(next)) {
                if (infectTile(next, 0.2f, false)) return;
            }
        }
    }

    private static void spawnLongTrapStalk(Tile edgeTile) {
        Building nearest = findNearestTree(edgeTile.worldx(), edgeTile.worldy());
        if (nearest == null) return;
        float outAng = Angles.angle(nearest.x, nearest.y, edgeTile.worldx(), edgeTile.worldy());
        int dirIdx = Mathf.mod(Mathf.round(outAng / 45f), 8);
        int len = Mathf.random(4, 6);

        Tile tip = null;
        for (int step = 1; step <= len; step++) {
            Tile stepTile = Vars.world.tile(edgeTile.x + dirX[dirIdx] * step, edgeTile.y + dirY[dirIdx] * step);
            if (stepTile == null || stepTile.solid() || stepTile.isDeep() || !canSpreadHere(stepTile)) break;
            infectTileWithGrace(stepTile, 0.25f, false, 35f);
            tip = stepTile;
        }
        if (tip != null && tip.block() == Blocks.air && !isInsideHiveInterior(tip.worldx(), tip.worldy()) && isTrapSpaceClear(tip, 4)) {
            tip.setNet(ModBlocks.trapRoot, SPREAD_TEAM, 0);
        }
    }

    private static void clearSingleTile(Tile tile, FloorState st) {
        st.infected = false; st.ageSec = 0f; st.graceTimer = 0f; st.corruption = 0f;
        infectedCount = Math.max(0, infectedCount - 1);
        infectedVents.removeValue(tile.pos());
        if (!Vars.net.client()) {
            if (st.oldOverlay != null && st.oldOverlay != Blocks.air) tile.setOverlay(st.oldOverlay);
            else tile.clearOverlay();
            if (Vars.net.server()) netClearBatch.add(tile.pos());
        }
    }

    private static float getHealFlashAt(float wx, float wy) {
        if (healWaves.isEmpty()) return 0f;
        float best = 0f;
        for (int i = 0; i < healWaves.size; i++) {
            HealWave hw = healWaves.get(i);
            float d = Mathf.dst(wx, wy, hw.x, hw.y);
            if (d > hw.maxRadius) continue;
            float diff = Math.abs(d - (hw.age / hw.duration) * hw.maxRadius);
            if (diff < 22f) best = Math.max(best, (1f - diff / 22f) * (1f - hw.age / hw.duration));
        }
        return best;
    }

    private static void registerServerHandlers() {
        if (serverHandlersRegistered || Vars.netServer == null) return;
        serverHandlersRegistered = true;
        Vars.netServer.addPacketHandler("nosoi-skip", (player, content) -> skipAllSeedTimers());
    }

    public static void skipAllSeedTimers() {
        for (int i = 0; i < dormantSeeds.size; i++) {
            DormantSeedBuild d = dormantSeeds.get(i);
            if (d != null && d.isValid()) d.countdown = 0f;
        }
    }

    private static void requestSkipSeedTimers() {
        if (Vars.net.client()) Call.serverPacketReliable("nosoi-skip", "1");
        else skipAllSeedTimers();
    }

    public static float minSeedCountdown() {
        float min = Float.MAX_VALUE;
        for (int i = 0; i < dormantSeeds.size; i++) {
            DormantSeedBuild d = dormantSeeds.get(i);
            if (d != null && d.isValid()) min = Math.min(min, d.countdown);
        }
        return min == Float.MAX_VALUE ? 0f : min;
    }

    public static String fmtTime(float sec) {
        int t = Math.max(0, Mathf.ceil(sec));
        return (t / 60) + ":" + (t % 60 < 10 ? "0" : "") + (t % 60);
    }

    public static void showSkipDialogs() {
        BaseDialog first = new BaseDialog("Skip the timer?");
        first.cont.add("Do you want to skip the Nosoi Seed countdown?").pad(14f).row();
        first.buttons.defaults().size(160f, 50f).pad(6f);
        first.buttons.button("Cancel", first::hide);
        first.buttons.button("Continue", () -> {
            first.hide();
            BaseDialog second = new BaseDialog("Are you sure?");
            second.cont.add("The Nosoi Heart will wake up IMMEDIATELY.\nThis cannot be undone!").pad(14f).row();
            second.buttons.defaults().size(160f, 50f).pad(6f);
            second.buttons.button("No, go back", second::hide);
            second.buttons.button("Yes, wake it!", () -> {
                second.hide();
                requestSkipSeedTimers();
            });
            second.show();
        });
        first.show();
    }

    private static void drawInfectedVentSprites() {
        if (infectedVents.isEmpty()) return;
        if (!infectedVentSpriteTried) {
            infectedVentSpriteTried = true;
            TextureRegion r = Core.atlas.find("untitled-fictional-characters-infected-vent");
            infectedVentSprite = r.found() ? r : Core.atlas.find("infected-vent");
        }
        if (infectedVentSprite == null || !infectedVentSprite.found()) return;

        Rect bounds = Core.camera.bounds(Tmp.r1);
        Draw.z(Layer.floor + 0.5f);
        Draw.color(Color.white);
        for (int i = 0; i < infectedVents.size; i++) {
            Tile t = Vars.world.tile(infectedVents.get(i));
            if (t == null || !(t.floor() instanceof SteamVent)) continue;
            boolean center = true;
            for (int dx = -1; dx <= 1 && center; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    Tile n = Vars.world.tile(t.x + dx, t.y + dy);
                    if (n == null || !(n.floor() instanceof SteamVent)) { center = false; break; }
                }
            }
            if (!center) continue;
            float w = infectedVentSprite.width * infectedVentSprite.scl();
            float h = infectedVentSprite.height * infectedVentSprite.scl();
            if (!bounds.overlaps(t.worldx() - w / 2f, t.worldy() - h / 2f, w, h)) continue;
            Draw.rect(infectedVentSprite, t.worldx(), t.worldy(), w, h);
        }
        Draw.reset();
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
                float r, g, b, a;
                if (c <= 0.45f) { r = 0.28f; g = 0.02f; b = 0.02f; a = (c / 0.45f) * 0.82f; }
                else {
                    float blackT = (c - 0.45f) / 0.55f;
                    r = Mathf.lerp(0.28f, 0f, blackT); g = Mathf.lerp(0.02f, 0f, blackT); b = Mathf.lerp(0.02f, 0f, blackT);
                    a = Mathf.lerp(0.82f, 1f, blackT);
                }

                float healGlow = getHealFlashAt(t.worldx(), t.worldy());
                if (healGlow > 0.02f) {
                    r = Mathf.lerp(r, 0.88f, healGlow); g = Mathf.lerp(g, 0.08f, healGlow); b = Mathf.lerp(b, 0.08f, healGlow);
                    a = Math.max(a, healGlow * 0.9f);
                }

                Draw.color(r, g, b, a);
                float ageFrac = st.ageSec / 60f;
                float groundSize = st.bigRootTile ? Mathf.lerp(13.5f, 23.5f, ageFrac) : 13.5f;
                if (groundBlobSprite != null && groundBlobSprite.found()) Draw.rect(groundBlobSprite, t.worldx(), t.worldy(), groundSize, groundSize, st.rotIndex * 90f);
                else Fill.rect(t.worldx(), t.worldy(), groundSize * 0.85f, groundSize * 0.85f);
            }
        }

        TextureRegion rootReg = ModBlocks.spreadFloor != null ? ModBlocks.spreadFloor.rootSprite : null;
        if (rootReg != null && rootReg.found()) {
            Draw.z(Layer.floor + 0.6f);
            Draw.color(Color.white);
            for (int tx = minX; tx <= maxX; tx++) {
                for (int ty = minY; ty <= maxY; ty++) {
                    Tile t = Vars.world.tile(tx, ty);
                    if (t == null) continue;
                    FloorState st = floorStates.get(t.pos());
                    if (st == null || !st.infected) continue;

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
        if (cst == null) { cst = new UnitCorruptState(); cst.stage = 1f; corruptedUnits.put(unit.id, cst); }
        else cst.stage = Math.min(4f, cst.stage + stageDelta);
    }

    private static void updateUnitsAndRoots(float elapsedSec) {
        for (Unit u : Groups.unit) {
            if (u == null || !u.isAdded() || u.dead || u.team == SPREAD_TEAM) continue;
            if (u.isGrounded()) {
                Tile t = Vars.world.tileWorld(u.x, u.y);
                if (isMatureRootTile(t)) { u.damage(85f * elapsedSec); applyUnitCorruption(u, 0.45f * elapsedSec); }
                else if (isInfectedFloor(t)) u.damage(45f * elapsedSec);
            }

            UnitCorruptState cst = corruptedUnits.get(u.id);
            if (cst != null && cst.stage >= 3f && u.moving() && !Vars.net.client()) {
                cst.walkRootTimer += elapsedSec;
                if (cst.walkRootTimer >= 0.65f) {
                    cst.walkRootTimer = 0f;
                    Tile t = Vars.world.tileWorld(u.x, u.y);
                    if (t != null && !t.solid() && !isInfectedFloor(t) && canSpreadHere(t)) infectTile(t, 0.2f, false);
                }
            }

            if (cst != null && cst.stage >= 4f && !Vars.net.client() && u.isGrounded()) {
                corruptedUnits.remove(u.id);
                float ux = u.x, uy = u.y, oldHit = u.type.hitSize;
                u.remove();
                if (oldHit >= 12f) spawnInfectedMaceAt(ux, uy);
                else if (countLivingDaggers() < getMaxDaggerCap()) spawnInfectedDaggerAt(ux, uy);
            }
        }
    }

    private static boolean hasLivingAnchorNear(Tile tile) {
        float wx = tile.worldx(), wy = tile.worldy();
        for (int i = 0; i < normalTrees.size; i++) { SpreadTreeBuild t = normalTrees.get(i); if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, Math.max(6.0f * 8f, t.getSpreadRadiusWorld()))) return true; }
        for (int i = 0; i < mainTrees.size; i++) { SpreadMainTreeBuild m = mainTrees.get(i); if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, Math.max(10.0f * 8f, m.getSpreadRadiusWorld()))) return true; }
        for (int i = 0; i < husks.size; i++) {
            InfectedHuskBuild h = husks.get(i);
            if (h != null && h.isValid()) {
                float r = h.block.size == 1 ? 2.6f * 8f : (h.block.size * 0.5f + 3f) * 8f;
                if (Mathf.within(wx, wy, h.x, h.y, r)) return true;
            }
        }
        return false;
    }

    public static boolean isSpaceClearForNormalTree(Tile dest, int minTileGap) {
        float minDst = minTileGap * 8f, wx = dest.worldx(), wy = dest.worldy();
        for (int i = 0; i < normalTrees.size; i++) { SpreadTreeBuild t = normalTrees.get(i); if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, minDst)) return false; }
        for (int i = 0; i < mainTrees.size; i++) { SpreadMainTreeBuild m = mainTrees.get(i); if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, (minTileGap + 3) * 8f)) return false; }
        return true;
    }

    public static boolean isTurretSpaceClear(Tile dest, int minTileGap) {
        float minDst = minTileGap * 8f, wx = dest.worldx(), wy = dest.worldy();
        for (int i = 0; i < turrets.size; i++) { SpreadTurretBuild t = turrets.get(i); if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, minDst)) return false; }
        return true;
    }

    public static boolean isSeedPodSpaceClear(Tile dest, int minTileGap) {
        float minDst = minTileGap * 8f, wx = dest.worldx(), wy = dest.worldy();
        for (int i = 0; i < seedPods.size; i++) { SeedPodBuild p = seedPods.get(i); if (p != null && p.isValid() && Mathf.within(wx, wy, p.x, p.y, minDst)) return false; }
        return true;
    }

    public static boolean isTrapSpaceClear(Tile dest, int minTileGap) {
        float minDst = minTileGap * 8f, wx = dest.worldx(), wy = dest.worldy();
        for (int i = 0; i < trapRoots.size; i++) { TrapRootBuild r = trapRoots.get(i); if (r != null && r.isValid() && Mathf.within(wx, wy, r.x, r.y, minDst)) return false; }
        return true;
    }

    public static boolean isHealRootSpaceClear(Tile dest, int minTileGap) {
        float minDst = minTileGap * 8f, wx = dest.worldx(), wy = dest.worldy();
        for (int i = 0; i < healRoots.size; i++) { HealRootBuild h = healRoots.get(i); if (h != null && h.isValid() && Mathf.within(wx, wy, h.x, h.y, minDst)) return false; }
        return true;
    }

    public static boolean canEvolveMainTree(Tile center, boolean obeyCooldown, boolean obeyTreeGates) {
        if (obeyCooldown && mainTreeKillCooldown > 0f) return false;
        if (mainTrees.size >= MAX_MAIN_TREES) return false;
        if (center == null || center.block() == ModBlocks.spreadMainTree) return false;

        float wx = center.worldx(), wy = center.worldy();
        for (int i = 0; i < mainTrees.size; i++) { SpreadMainTreeBuild m = mainTrees.get(i); if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, 24f * 8f)) return false; }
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
                if (t != null && t != center && t.build instanceof SpreadTreeBuild) t.build.kill();
            }
        }
        center.setNet(ModBlocks.spreadMainTree, SPREAD_TEAM, 0);
        if (center.build instanceof SpreadMainTreeBuild mb) mb.skipEntranceAnim();
        SpreadTreeBlock.spreadGrowEffect.at(center.worldx(), center.worldy());
    }
}
