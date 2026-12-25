package untitledfc.characters.spread;

import arc.Core;
import arc.Events;
import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.GlyphLayout;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Rect;
import arc.math.geom.Vec2;
import arc.scene.Element;
import arc.scene.event.Touchable;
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
import mindustry.entities.Effect;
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
import mindustry.gen.Groups;
import mindustry.gen.Sounds;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.ui.Fonts;
import mindustry.world.Block;
import mindustry.world.Tile;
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

    // Hive Mind Defense Alert
    private static final Vec2 defenseAlertPos = new Vec2();
    private static float defenseAlertTimer = 0f;

    // World Pop-up Words (5 canon words + random display)
    private static final String[] WORLD_WORD_LIST = {"SEED", "WAKEFULNESS", "SPREAD", "NOSOI", "DECAY"};
    private static final Seq<WorldWord> worldWords = new Seq<>();

    // Floating Eye + Glitch Rectangles + 50% Stretched 1-Word Taunt Flash
    private static final String[] TAUNT_WORDS = {"SEED", "WAKEFULNESS", "SPREAD", "NOSOI", "DECAY"};
    private static final GlyphLayout tauntLayout = new GlyphLayout();
    private static boolean eyeExists = false;
    private static float eyeWorldX = 0f;
    private static float eyeWorldY = 0f;
    private static float eyeLifetime = 0f;     // Max 30s
    private static float eyeLookCharge = 0f;   // 0..4s on screen
    private static boolean eyeChargePlaying = false;
    private static float eyeSpawnTimer = 14f;
    private static float eyeHideGlitchTimer = 0f; // Brief cover-up & clear phase
    private static boolean eyeHiddenUnderRects = false;
    private static String flashedWord = null;
    private static float flashedWordTimer = 0f;
    private static final Seq<GlitchRect> glitchRects = new Seq<>();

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
        public float ageSec;       // 0..60s for 32->75 growth & maturity
        public float corruption;   // 0..1 dark red -> pure black
        public float healTimer;
        public float cooldown;
        public int rotIndex;
        public boolean bigRootTile;
        public float puppeteerProgress;
    }

    public static class PuppetState {
        public Building build;
        public boolean hasMiniTurret;
        public int miniTopIndex;
        public float miniOffX, miniOffY, miniRot, miniFireTimer;
        public float factorySpawnTimer;
    }

    public static class UnitCorruptState {
        public float stage; // 1..4
        public float walkRootTimer;
    }

    public static class SeedlerLatchState {
        public Unit seedler;
        public Unit host;
        public float offsetAng;
        public float lifeRemaining; // 30s drain timer
    }

    public static class WorldWord {
        public String text;
        public float x, y, offX, offY, age;
    }

    public static class GlitchRect {
        public float nx, ny, nw, nh, life;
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
                        drawEyeAndGlitchOnScreen(width, height);
                        drawStretchedWordTaunt(width, height);
                        Draw.reset();
                    }
                };
                hudOverlay.setFillParent(true);
                hudOverlay.touchable = Touchable.disabled;
                Vars.ui.hudGroup.addChild(hudOverlay);
            }
        });

        // Sculk Death-Spread + 25% Infected Dagger Conversion + T2-T3 Stage 4 Tree Spawn
        Events.on(UnitDestroyEvent.class, e -> {
            if (!Vars.state.isGame() || e.unit == null) return;
            Unit u = e.unit;
            UnitCorruptState cst = corruptedUnits.remove(u.id);
            raidingUnitIds.remove(u.id);
            seedlerLatches.remove(u.id);

            if (u.team == SPREAD_TEAM || Vars.net.client()) return;

            Tile t = Vars.world.tileWorld(u.x, u.y);
            boolean onOrNearSpread = isInfectedFloor(t) || findNearestTreeInRange(u.x, u.y, 88f) != null;
            if (!onOrNearSpread) return;

            // T4-T5 unit death -> spawns Main Heart Tree (skipping 60s cooldown!)
            if (u.type.health >= 3500f || u.type.hitSize >= 24f) {
                triggerSculkEdgeWave(t, 4, true, true);
                return;
            }

            // T2-T3 corrupted at Stage 3-4 -> spawns a Normal Tree (edge-pushed if inside!)
            if (cst != null && cst.stage >= 3.5f && u.type.hitSize >= 12f) {
                triggerSculkEdgeWave(t, 3, true, false);
                return;
            }

            // 25% chance to rise as Infected Dagger (strictly stops at 5 per Main Tree!)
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

            // Keep Nosoi team active while trees/roots/units exist
            if (infectedCount > 0 || !mainTrees.isEmpty() || !normalTrees.isEmpty()) {
                Vars.state.teams.updateActive(SPREAD_TEAM);
            }

            if (!Vars.net.client()) {
                raidCheckTimer += dtSec;
                if (raidCheckTimer >= 12f) {
                    raidCheckTimer = 0f;
                    maybeLaunchBaseRaid();
                }
            }

            floorTickTimer += Time.delta;
            if (floorTickTimer >= 6f) {
                float elapsedSec = floorTickTimer / 60f;
                floorTickTimer = 0f;
                updateFloorsThrottled(elapsedSec * 4f);
                updatePuppeteeredBuildings(elapsedSec);
            }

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
            drawPuppeteeredOverlays();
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
        raidingUnitIds.clear();
        removeKeys.clear();
        worldWords.clear();
        glitchRects.clear();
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
        eyeExists = false;
        eyeLifetime = 0f;
        eyeLookCharge = 0f;
        eyeSpawnTimer = 14f;
        eyeHideGlitchTimer = 0f;
        eyeHiddenUnderRects = false;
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

    private static void maybeLaunchBaseRaid() {
        int cap = getMaxDaggerCap();
        if (cap <= 0) return;

        Seq<Unit> readyDaggers = new Seq<>();
        for (Unit u : Groups.unit) {
            if (u.team == SPREAD_TEAM && u.type == ModUnits.infectedDagger && !u.dead && !raidingUnitIds.contains(u.id)) {
                readyDaggers.add(u);
            }
        }

        // Wait until unit cap is full, then random chance to raid (leaves 1-2 guards behind!)
        if (readyDaggers.size >= cap && Mathf.chance(0.45f)) {
            int keepGuards = Math.min(2, readyDaggers.size - 1);
            for (int i = keepGuards; i < readyDaggers.size; i++) {
                raidingUnitIds.add(readyDaggers.get(i).id);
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
        float prevX = Fonts.def.getScaleX();
        float prevY = Fonts.def.getScaleY();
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

        // Update transient glitch rectangles
        for (int i = glitchRects.size - 1; i >= 0; i--) {
            GlitchRect r = glitchRects.get(i);
            r.life -= dtSec;
            if (r.life <= 0f) glitchRects.remove(i);
        }

        if (mainTrees.isEmpty()) {
            eyeExists = false;
            eyeLookCharge = 0f;
            audioDuckMult = 1f;
            stopEyeChargeSound();
            return;
        }

        // Spawn 1 Eye in the world near a Main Tree if none exists
        if (!eyeExists && eyeHideGlitchTimer <= 0f) {
            eyeSpawnTimer -= dtSec;
            if (eyeSpawnTimer <= 0f) {
                SpreadMainTreeBuild m = mainTrees.random();
                if (m != null && m.isValid()) {
                    eyeExists = true;
                    eyeWorldX = m.x + Mathf.range(160f);
                    eyeWorldY = m.y + Mathf.range(160f);
                    eyeLifetime = 30f;
                    eyeLookCharge = 0f;
                    eyeHiddenUnderRects = false;
                    eyeSpawnTimer = Mathf.random(18f, 28f);
                }
            }
        }

        // Brief post-4s cover-up phase before rectangles disappear
        if (eyeHideGlitchTimer > 0f) {
            eyeHideGlitchTimer -= dtSec;
            if (eyeHideGlitchTimer <= 0f) {
                eyeHiddenUnderRects = false;
                audioDuckMult = 1f;
            }
            return;
        }

        if (!eyeExists) {
            audioDuckMult = 1f;
            stopEyeChargeSound();
            return;
        }

        eyeLifetime -= dtSec;
        if (eyeLifetime <= 0f) {
            eyeExists = false;
            eyeLookCharge = 0f;
            audioDuckMult = 1f;
            stopEyeChargeSound();
            return;
        }

        Rect screen = Core.camera.bounds(Tmp.r1);
        boolean onScreen = screen.contains(eyeWorldX, eyeWorldY);

        if (onScreen) {
            eyeLookCharge += dtSec;
            audioDuckMult = Mathf.lerp(0.5f, 0.15f, Mathf.clamp(eyeLookCharge / 4f, 0f, 1f));

            if (!eyeChargePlaying && eyeChargeSound != null) {
                eyeChargeSound.loop(0.85f);
                eyeChargePlaying = true;
            }

            // Spawn rapidly flickering rectangles, intensifying over the 4s charge!
            float intensity = Mathf.clamp(eyeLookCharge / 4f, 0f, 1f);
            int spawnCap = 12 + Mathf.round(intensity * 28f);
            if (glitchRects.size < spawnCap && Mathf.chance(0.55f + intensity * 0.4f)) {
                spawnGlitchRect(intensity > 0.72f);
            }

            if (eyeLookCharge >= 4f) {
                // Finished 4s -> cover Eye with dense rectangles, hide Eye unseen, play taunt + flash stretched word!
                for (int i = 0; i < 16; i++) spawnGlitchRect(true);
                eyeExists = false;
                eyeLookCharge = 0f;
                eyeHiddenUnderRects = true;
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
            // Moved screen away -> reset 4s timer and stop charge sound, Eye stays up to 30s!
            eyeLookCharge = 0f;
            audioDuckMult = 1f;
            stopEyeChargeSound();
        }
    }

    private static void spawnGlitchRect(boolean nearCenter) {
        GlitchRect r = new GlitchRect();
        if (nearCenter) {
            r.nx = 0.5f + Mathf.range(0.22f);
            r.ny = 0.5f + Mathf.range(0.22f);
            r.nw = Mathf.random(0.06f, 0.22f);
            r.nh = Mathf.random(0.04f, 0.16f);
        } else {
            r.nx = Mathf.random(0.05f, 0.95f);
            r.ny = Mathf.random(0.05f, 0.95f);
            r.nw = Mathf.random(0.04f, 0.16f);
            r.nh = Mathf.random(0.02f, 0.10f);
        }
        r.life = Mathf.random(0.08f, 0.22f);
        r.darkRed = Mathf.chance(0.45f);
        glitchRects.add(r);
    }

    private static void drawEyeAndGlitchOnScreen(float screenW, float screenH) {
        // 1. Background glitch rectangles behind the Eye
        for (int i = 0; i < glitchRects.size; i++) {
            GlitchRect r = glitchRects.get(i);
            Draw.color(r.darkRed ? 0.32f : 0.03f, 0.01f, 0.01f, 0.88f);
            Fill.rect(r.nx * screenW, r.ny * screenH, r.nw * screenW, r.nh * screenH);
        }

        // 2. Eye follows your SCREEN while visible on your screen (or when waiting!)
        if (eyeExists && !eyeHiddenUnderRects && eyeLookCharge > 0f) {
            float eyeSize = Math.min(screenW, screenH) * 0.22f;
            int frameIdx = Mathf.floor(Time.time / 5f) % 2;
            float cx = screenW * 0.5f + Mathf.range(eyeSize * 0.03f);
            float cy = screenH * 0.5f + Mathf.range(eyeSize * 0.03f);

            TextureRegion fReg = eyeFrame[frameIdx] != null && eyeFrame[frameIdx].found() ? eyeFrame[frameIdx] : eyeFrame[0];
            TextureRegion pReg = eyePupil[frameIdx] != null && eyePupil[frameIdx].found() ? eyePupil[frameIdx] : eyePupil[0];

            Draw.color(Color.white);
            if (fReg != null && fReg.found()) {
                Draw.rect(fReg, cx, cy, eyeSize, eyeSize);
            }
            if (pReg != null && pReg.found()) {
                Draw.rect(pReg, cx, cy, eyeSize, eyeSize);
            }

            // Extra cover rectangles right over the eye in the final 0.5s of the 4s charge
            if (eyeLookCharge > 3.5f) {
                for (int c = 0; c < 6; c++) {
                    Draw.color(0.05f, 0.01f, 0.01f, 0.9f);
                    Fill.rect(cx + Mathf.range(eyeSize * 0.3f), cy + Mathf.range(eyeSize * 0.3f), eyeSize * 0.55f, eyeSize * 0.35f);
                }
            }
        }
    }

    private static void drawStretchedWordTaunt(float screenW, float screenH) {
        if (flashedWord == null || flashedWordTimer <= 0f) return;

        float prevX = Fonts.def.getScaleX();
        float prevY = Fonts.def.getScaleY();

        // Measure base size with scale 1, then stretch to 82% width x 58% height on ANY device!
        Fonts.def.getData().setScale(1f, 1f);
        tauntLayout.setText(Fonts.def, flashedWord);
        float baseW = Math.max(1f, tauntLayout.width);
        float baseH = Math.max(1f, tauntLayout.height);

        float scaleX = (screenW * 0.82f) / baseW;
        float scaleY = (screenH * 0.58f) / baseH; // Vertically stretched across entire screen!
        Fonts.def.getData().setScale(scaleX, scaleY);

        float alpha = 0.5f * Mathf.clamp(flashedWordTimer / 0.3f, 0f, 1f); // 50% transparent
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

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                if (dx * dx + dy * dy > radius * radius) continue;
                Tile t = Vars.world.tile(waveOrigin.x + dx, waveOrigin.y + dy);
                if (t != null && canSpreadHere(t)) {
                    infectTile(t, 0.25f, dx == 0 && dy == 0);
                }
            }
        }

        if (spawnMainTree && mainTrees.size < MAX_MAIN_TREES) {
            if (waveOrigin.block() == Blocks.air && waveOrigin.floor() != null && waveOrigin.floor().placeableOn && !waveOrigin.isDeep()) {
                evolveIntoMainTree(waveOrigin);
                return;
            }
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
        return mainTrees.isEmpty() ? 10 : 10 + (mainTrees.size - 1) * 5;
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

    // HL2 Headcrab latching + 30s drain math + flanker handling
    public static int getHostLatchCap(Unit host) {
        if (host.hitSize < 12f) return 1; // Tier 1 = max 1 latched
        if (host.hitSize < 18f) return 3;
        if (host.hitSize < 24f) return 5;
        if (host.hitSize < 32f) return 8;
        return 10;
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
            // Sticks right onto the host body
            float dist = Math.max(2f, st.host.hitSize * 0.55f);
            seedler.set(st.host.x + Angles.trnsx(st.offsetAng, dist), st.host.y + Angles.trnsy(st.offsetAng, dist));
            seedler.rotation = seedler.angleTo(st.host);
            seedler.vel.setZero();

            // 30s balance drain: ~1.5% max HP/sec + 4 flat dps (takes multiple Seedlers to kill!)
            float drainDps = st.host.maxHealth * 0.015f + 4f;
            st.host.damage(drainDps * dt);
            applyUnitCorruption(st.host, 2.5f * dt);

            if (st.lifeRemaining <= 0f) {
                seedlerLatches.remove(seedler.id);
                seedler.kill();
            }
            return;
        }

        // Try latching onto nearby open grounded enemy!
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
            // Crowded host nearby -> spread roots under ground while waiting!
            Tile t = Vars.world.tileWorld(seedler.x, seedler.y);
            if (t != null && !isInfectedFloor(t) && canSpreadHere(t) && Mathf.chanceDelta(0.05)) {
                infectTile(t, 0.1f, false);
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
        if (tile == null || tile.floor() == null || !tile.floor().placeableOn || tile.isDeep()) return false;
        if (infectedCount >= MAX_INFECTED_FLOORS) return false;

        int pos = tile.pos();
        FloorState st = floorStates.get(pos);
        if (st != null && st.cooldown > 0f) return false;

        if (st == null) {
            st = new FloorState();
            st.rotIndex = Mathf.randomSeed(pos, 0, 3);
            st.bigRootTile = (Mathf.mod(tile.x + tile.y * 2, 4) == 0); // Spaced-out so no stacking!
            floorStates.put(pos, st);
            floorKeys.add(pos);
        }

        boolean newlyInfected = !st.infected;
        if (newlyInfected) {
            st.infected = true;
            st.healTimer = 0f;
            st.ageSec = 0f;
            st.corruption = Mathf.clamp(initialCorruption, 0.05f, 1f);
            st.oldOverlay = tile.overlay() == ModBlocks.spreadFloor ? Blocks.air : tile.overlay();
            infectedCount++;
            if (!Vars.net.client()) tile.setOverlay(ModBlocks.spreadFloor);
            if (playSound) playSpawnFeedback(tile, false);
        } else {
            st.healTimer = 0f;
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

        // Frame throttling (25% of tiles per update tick for Kirin 710A!).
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

            st.ageSec = Math.min(60f, st.ageSec + elapsedSec);
            boolean nearTree = hasLivingTreeNear(tile);
            if (nearTree) {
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

            // Outer-edge root creeping until another tree spawns!
            if (!Vars.net.client() && st.ageSec >= 2.5f && Mathf.chance(0.06f)) {
                int dir = Mathf.random(7);
                Tile next = Vars.world.tile(tile.x + dirX[dir], tile.y + dirY[dir]);
                if (next != null && !isInfectedFloor(next) && canSpreadHere(next)) {
                    infectTile(next, 0.08f, false);
                }
            }

            // Mature 60s roots -> 50% chance for Tier 1 Turret or Seed Pod + Puppeteer adjacent walls/factories/turrets!
            if (!Vars.net.client() && st.ageSec >= 60f) {
                if (tile.block() == Blocks.air && Mathf.chance(0.015f)) {
                    if (turrets.size < MAX_TURRETS && Mathf.chance(0.5f) && isTurretSpaceClear(tile, 3)) {
                        tile.setBlock(ModBlocks.spreadTurret1, SPREAD_TEAM);
                    } else if (seedPods.size < MAX_SEED_PODS && isSeedPodSpaceClear(tile, 3)) {
                        tile.setBlock(ModBlocks.seedPod, SPREAD_TEAM);
                    }
                }

                // Puppeteer neighboring buildings
                for (int i = 0; i < 4; i++) {
                    Tile n = Vars.world.tile(tile.x + dirX[i * 2 + 1], tile.y + dirY[i * 2 + 1]);
                    if (n == null || n.build == null || n.build.team == SPREAD_TEAM) continue;
                    st.puppeteerProgress += elapsedSec * 0.08f;
                    if (st.puppeteerProgress >= 1f) {
                        st.puppeteerProgress = 0f;
                        captureBuilding(n.build);
                    }
                    break;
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
        // 1x1 buildings = 0% turret chance; 2x2+ small chance for mini turret on an edge!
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

            // Original turrets/factories stay static & off!
            b.applySlowdown(0f, 20f);

            // Infected Ground Factory spawns Infected Daggers!
            if (!Vars.net.client() && b instanceof UnitFactoryBuild) {
                ps.factorySpawnTimer += elapsedSec;
                if (ps.factorySpawnTimer >= 8f) {
                    ps.factorySpawnTimer = 0f;
                    if (countLivingDaggers() < getMaxDaggerCap()) {
                        spawnInfectedDaggerAt(b.x + Mathf.range(10f), b.y + Mathf.range(10f));
                    }
                }
            }

            // Mini edge-turret on 2x2+ Puppeteered buildings shoots small wooden splinters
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

    private static void drawPuppeteeredOverlays() {
        if (puppetBuildings.isEmpty()) return;
        TextureRegion rootReg = ModBlocks.spreadFloor != null ? ModBlocks.spreadFloor.rootSprite : null;

        for (IntMap.Entry<PuppetState> entry : puppetBuildings.entries()) {
            PuppetState ps = entry.value;
            Building b = ps.build;
            if (b == null || !b.isValid()) continue;

            float sizePx = b.block.size * 8f;
            // Darken building (not pitch black so still recognizable) + roots on top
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

        // 1. Curved 200x200 spread-ground tinted dark red -> pure black (slightly larger than root!)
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

        // 2. 200x200 roots on top: 32x32 (8f) normally, spaced-out tiles grow up to 75x75 (18.75f) over 60s!
        TextureRegion rootReg = ModBlocks.spreadFloor != null ? ModBlocks.spreadFloor.rootSprite : null;
        if (rootReg != null && rootReg.found()) {
            Draw.z(Layer.floor + 0.6f);
            Draw.color();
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
                    u.damage(115f * elapsedSec);
                    u.apply(ModStatuses.spreadRootTrap, 40f);
                    applyUnitCorruption(u, 0.45f * elapsedSec);
                } else if (isInfectedFloor(t)) {
                    u.damage(45f * elapsedSec);
                }
            }

            // Stage 3-4 corrupted units trail roots while walking!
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

    private static boolean hasLivingTreeNear(Tile tile) {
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

    public static boolean canEvolveMainTree(Tile center, boolean obeyCooldown) {
        if (obeyCooldown && mainTreeKillCooldown > 0f) return false;
        if (normalTrees.size < 18) return false;
        if (mainTrees.size >= MAX_MAIN_TREES) return false;
        if (center == null || center.block() == ModBlocks.spreadMainTree) return false;

        float wx = center.worldx();
        float wy = center.worldy();
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, 24f * 8f)) return false;
        }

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
