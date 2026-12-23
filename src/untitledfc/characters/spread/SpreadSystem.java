package untitledfc.characters.spread;

import arc.Core;
import arc.Events;
import arc.audio.Sound;
import arc.files.Fi;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.math.geom.Position;
import arc.math.geom.Rect;
import arc.math.geom.Vec2;
import arc.scene.Element;
import arc.scene.event.Touchable;
import arc.scene.ui.layout.Scl;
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
import mindustry.game.EventType.BlockDestroyEvent;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.UnitDestroyEvent;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.ui.Fonts;
import mindustry.world.Block;
import mindustry.world.Tile;
import untitledfc.characters.spread.SpreadMainTreeBlock.SpreadMainTreeBuild;
import untitledfc.characters.spread.SpreadTreeBlock.SpreadTreeBuild;
import untitledfc.characters.spread.SpreadTurretBlock.SpreadTurretBuild;
import untitledfc.content.ModBlocks;
import untitledfc.content.ModStatuses;
import untitledfc.content.ModUnits;

public class SpreadSystem {
    public static final Team SPREAD_TEAM = Team.get(7);

    public static final int MAX_NORMAL_TREES = 500;
    public static final int MAX_MAIN_TREES = 5;
    public static final int MAX_INFECTED_FLOORS = 2600;
    public static final int MAX_TURRETS = 35;
    public static final int MAX_SEEDLERS = 10;

    public static final Seq<SpreadTreeBuild> normalTrees = new Seq<>();
    public static final Seq<SpreadMainTreeBuild> mainTrees = new Seq<>();
    public static final Seq<SpreadTurretBuild> turrets = new Seq<>();

    private static final Seq<RespawnEntry> daggerRespawnQueue = new Seq<>();
    private static final IntSet raidingUnitIds = new IntSet();

    private static final IntMap<FloorState> floorStates = new IntMap<>();
    private static final IntSeq floorKeys = new IntSeq();
    private static final IntSeq removeKeys = new IntSeq();
    private static final IntFloatMap unitCorruptionLevel = new IntFloatMap();
    private static final IntSet spawnedStage4TreeUnits = new IntSet();
    private static final IntMap<LatchState> seedlerLatches = new IntMap<>();
    private static final IntMap<IntSeq> hostLatchedMap = new IntMap<>();
    private static int infectedCount = 0;
    private static int frameBucket = 0;

    // Audio, Heartbeat (0.3s -> 1.2s), and Flash (0.9s -> 2.4s)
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

    public static float currentFlashAlpha = 0f;
    public static float heartBeatAlpha = 0f;
    public static boolean isBeating = true;

    private static float songTimer = 0f;
    private static boolean wasAudible = false;
    private static float unitTickTimer = 0f;
    private static float spawnSoundCooldown = 0f;
    private static float mainTreeKillCooldown = 0f;
    private static float daggerBatchTimer = 0f;
    private static float raidCheckTimer = 0f;
    private static float mistTimer = 0f;

    // Hive Mind Defense Alert
    private static final Vec2 defenseAlertPos = new Vec2();
    private static float defenseAlertTimer = 0f;

    // 13 thematic world pop-up words
    private static final String[] WORLD_WORDS = {
        "SPREAD", "SEED", "GROW", "GROWTH", "NOSOI", "ROOTS", "CONSUME",
        "INFECT", "BLIGHT", "WITHER", "DECAY", "HOST", "OBEY"
    };
    private static final Seq<WorldWord> worldWords = new Seq<>();

    // HDI Arc Undertale Taunts (0.6x speed, punctuation pause)
    private static final String[] TAUNTS = {
        "SPREAD.",
        "THE TREE WILL GROW.",
        "DO YOU HEAR IT?",
        "PLANT THE SEED.",
        "YOUR WALLS ARE MINE.",
        "IT HURTS WHEN YOU BURN IT...",
        "NOSOI REMEMBERS."
    };
    private static float tauntDelayTimer = -1f;
    private static float tauntCooldown = 0f;
    private static String activeTaunt = null;
    private static int tauntCharsShown = 0;
    private static float tauntTypeTimer = 0f;
    private static float tauntHoldTimer = 0f;
    private static float tauntAudioFade = 0f;
    private static SpreadMainTreeBuild tauntSource = null;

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
        public float ageSec = 0f;       // 0 -> 60s maturity
        public float corruption = 0f;   // 0 -> 1.0 (dark red -> black)
        public float healTimer = 0f;
        public float cooldown = 0f;
        public float puppeteer = 0f;
        public int rotIndex = 0;
        public boolean isLargeSlot = false;
        public boolean triedTurret = false;
    }

    public static class LatchState {
        public Unit host;
        public float offX, offY;
        public float timer = 0f; // 0 -> 30s
    }

    public static class RespawnEntry {
        public float x, y;
        public RespawnEntry(float x, float y) { this.x = x; this.y = y; }
    }

    public static class WorldWord {
        public float x, y, offX, offY, age, scale;
        public String text;
        public Color color;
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

            if (Vars.ui != null && Vars.ui.hudGroup != null) {
                Element tauntLayer = new Element() {
                    @Override
                    public void draw() {
                        if (!Vars.state.isGame()) return;
                        drawTauntHDIArc(width, height);
                        Draw.reset();
                    }
                };
                tauntLayer.setFillParent(true);
                tauntLayer.touchable = Touchable.disabled;
                Vars.ui.hudGroup.addChild(tauntLayer);
            }
        });

        Events.on(UnitDestroyEvent.class, e -> {
            if (!Vars.state.isGame() || e.unit == null) return;
            Unit u = e.unit;

            raidingUnitIds.remove(u.id);
            unitCorruptionLevel.remove(u.id, 0f);
            spawnedStage4TreeUnits.remove(u.id);

            if (u.type == ModUnits.seedler || u.type == ModUnits.seedler3) {
                onSeedlerRemoved(u);
                return;
            }

            if (u.type == ModUnits.infectedDagger && u.team == SPREAD_TEAM) {
                onInfectedDaggerKilled(u);
                return;
            }

            if (u.team == SPREAD_TEAM || Vars.net.client()) return;

            Tile t = Vars.world.tileWorld(u.x, u.y);
            boolean onOrNearSpread = isInfectedFloor(t) || findNearestTreeInRange(u.x, u.y, 88f) != null;
            if (!onOrNearSpread) return;

            // Tier 4-5 unit death -> spawns a Main Heart Tree (skips 60s kill cooldown!)
            if (u.type.health >= 3500f || u.type.hitSize >= 24f) {
                triggerSculkEdgeWave(t, 4, false, true);
                return;
            }

            // 25% chance to rise as Infected Dagger ONLY if below cap (never spawns past 5/MainTree!)
            if (Mathf.chance(0.25f) && countLivingDaggers() < getMaxDaggerCap()) {
                spawnInfectedDaggerAt(u.x, u.y);
            }

            triggerSculkEdgeWave(t, 3, false, false);
        });

        Events.on(BlockDestroyEvent.class, e -> {
            if (!Vars.state.isGame() || Vars.net.client() || e.tile == null) return;
            if (e.tile.build != null && e.tile.build.team == SPREAD_TEAM) return;
            if (isInfectedFloor(e.tile) || findNearestTreeInRange(e.tile.worldx(), e.tile.worldy(), 72f) != null) {
                triggerSculkEdgeWave(e.tile, 3, false, false);
            }
        });

        Events.run(Trigger.update, () -> {
            if (!Vars.state.isGame() || Vars.state.isPaused()) {
                currentFlashAlpha = 0f;
                return;
            }

            float dtSec = Time.delta / 60f;
            if (spawnSoundCooldown > 0f) spawnSoundCooldown -= dtSec;
            if (mainTreeKillCooldown > 0f) mainTreeKillCooldown -= dtSec;
            if (defenseAlertTimer > 0f) defenseAlertTimer -= dtSec;

            // Keep team alive while any Nosoi structures/roots/units exist
            if (!normalTrees.isEmpty() || !mainTrees.isEmpty() || infectedCount > 0) {
                Vars.state.teams.updateActive(SPREAD_TEAM);
            }

            // 15-second batch respawn wave + random Base Raid check
            if (!Vars.net.client()) {
                daggerBatchTimer += dtSec;
                if (daggerBatchTimer >= 15f) {
                    daggerBatchTimer = 0f;
                    processDaggerRespawnWave();
                }

                raidCheckTimer += dtSec;
                if (raidCheckTimer >= 18f) {
                    raidCheckTimer = 0f;
                    tryLaunchBaseRaid();
                }
            }

            // Frame-throttled floor updates (25% per frame -> 4 frames per full cycle)
            updateFloorsThrottled();

            unitTickTimer += Time.delta;
            if (unitTickTimer >= 12f) {
                float elapsedSec = unitTickTimer / 60f;
                unitTickTimer = 0f;
                updateUnitsAndRoots(elapsedSec);
            }

            if (Vars.headless) return;

            updateMainTreeAudioAndFlash();
            updateTauntLogic(dtSec);
            updateMist(dtSec);
            updateWorldWords(dtSec);
        });

        Events.run(Trigger.draw, () -> {
            if (Vars.headless || !Vars.state.isGame()) return;
            drawVisibleInfectedFloors();
            drawCorruptedUnitRoots();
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
            Fi f = Vars.tree.get("sounds/" + name + ".ogg");
            if (f != null && f.exists()) {
                return Vars.tree.loadSound(name);
            }
        } catch (Throwable err) {
            Log.err("Failed to load sound: " + name, err);
        }
        return null;
    }

    private static void resetWorldState() {
        normalTrees.clear();
        mainTrees.clear();
        turrets.clear();
        daggerRespawnQueue.clear();
        raidingUnitIds.clear();
        floorStates.clear();
        floorKeys.clear();
        removeKeys.clear();
        unitCorruptionLevel.clear();
        spawnedStage4TreeUnits.clear();
        seedlerLatches.clear();
        hostLatchedMap.clear();
        worldWords.clear();
        infectedCount = 0;
        frameBucket = 0;
        songTimer = 0f;
        currentFlashAlpha = 0f;
        heartBeatAlpha = 0f;
        isBeating = true;
        wasAudible = false;
        unitTickTimer = 0f;
        spawnSoundCooldown = 0f;
        mainTreeKillCooldown = 0f;
        daggerBatchTimer = 0f;
        raidCheckTimer = 0f;
        mistTimer = 0f;
        defenseAlertTimer = 0f;
        tauntDelayTimer = -1f;
        tauntCooldown = 0f;
        tauntAudioFade = 0f;
        activeTaunt = null;
        tauntSource = null;
    }

    public static void ensureSpreadTeam(Building b) {
        if (b == null) return;
        if (b.team != SPREAD_TEAM) {
            b.changeTeam(SPREAD_TEAM);
            Vars.state.teams.updateActive(SPREAD_TEAM);
            Vars.state.teams.updateTeamStats();
        }
    }

    public static float getForestMultiplier() {
        return 1f + Math.min(1.5f, (normalTrees.size + mainTrees.size * 5) / 60f);
    }

    public static void registerTurret(SpreadTurretBuild t) {
        if (!turrets.contains(t, true)) turrets.add(t);
    }

    public static void unregisterTurret(SpreadTurretBuild t) {
        turrets.remove(t, true);
    }

    public static void reportTreeAttacked(float x, float y) {
        defenseAlertPos.set(x, y);
        defenseAlertTimer = 10f;
    }

    public static boolean hasDefenseAlertNear(float x, float y, float range) {
        return defenseAlertTimer > 0f && Mathf.within(x, y, defenseAlertPos.x, defenseAlertPos.y, range);
    }

    public static Position getDefenseAlertPos() {
        return defenseAlertPos;
    }

    public static boolean isRaiding(Unit u) {
        return u != null && raidingUnitIds.contains(u.id);
    }

    private static void tryLaunchBaseRaid() {
        int cap = getMaxDaggerCap();
        if (cap < 5 || countLivingDaggers() < cap) return;
        if (!Mathf.chance(0.35f)) return;

        Seq<Unit> ready = new Seq<>();
        for (Unit u : Groups.unit) {
            if (u.team == SPREAD_TEAM && u.type == ModUnits.infectedDagger && !u.dead && !isRaiding(u)) {
                ready.add(u);
            }
        }
        // Keep 1-2 guards back; send the rest with no retreat!
        int guardsToKeep = Math.min(2, Math.max(1, ready.size / 4));
        for (int i = 0; i < ready.size - guardsToKeep; i++) {
            raidingUnitIds.add(ready.get(i).id);
        }
    }

    public static void onMainTreeKilled(float x, float y) {
        mainTreeKillCooldown = 60f;
        if (tauntSource != null && !tauntSource.isValid()) {
            activeTaunt = null;
            tauntSource = null;
        }
        if (!Vars.headless) {
            if (mainDeathSound != null) mainDeathSound.at(x, y);
            else Sounds.plantBreak.at(x, y, 0.7f, 1f);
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
            Sounds.plantBreak.at(wx, wy, isMain ? 0.85f : 1.05f, isMain ? 0.9f : 0.45f);
            spawnSoundCooldown = isMain ? 0f : 0.14f;
        }

        if (Mathf.within(Core.camera.position.x, Core.camera.position.y, wx, wy, 420f)) {
            Effect.shake(isMain ? 5f : 1.4f, isMain ? 16f : 6f, wx, wy);
        }
    }

    public static void playThrustSound(float x, float y) {
        if (Vars.headless) return;
        if (thrustSound != null) thrustSound.at(x, y);
        else Sounds.plantBreak.at(x, y, 1.4f, 0.55f);
    }

    public static void spawnDaggerSmoke(Unit unit) {
        if (Vars.headless || !Mathf.chanceDelta(0.35)) return;
        daggerSmokeEffect.at(unit.x + Mathf.range(3f), unit.y + Mathf.range(3f));
    }

    public static void spawnWorldSpreadWord(float wx, float wy) {
        if (Vars.headless || worldWords.size > 12) return;
        WorldWord w = new WorldWord();
        w.x = wx;
        w.y = wy;
        w.offX = Mathf.range(12f);
        w.offY = Mathf.random(6f, 14f);
        w.age = 0f;
        w.scale = Mathf.random(0.22f, 0.34f);
        w.text = WORLD_WORDS[Mathf.random(WORLD_WORDS.length - 1)];
        w.color = Mathf.chance(0.5) ? Color.valueOf("7a0e0e") : Color.valueOf("3C2B1A");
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

        for (int i = 0; i < worldWords.size; i++) {
            WorldWord w = worldWords.get(i);
            float alpha = 1f - Mathf.clamp(w.age / 1.1f, 0f, 1f);
            float sx = w.x + w.offX + Mathf.range(0.7f);
            float sy = w.y + w.offY + w.age * 10f;

            Fonts.def.getData().setScale(w.scale);
            Draw.color(1f, 1f, 1f, 0.9f * alpha);
            Fill.rect(sx, sy, w.text.length() * 4.5f + 6f, 9f);
            Fonts.def.setColor(w.color.r, w.color.g, w.color.b, alpha);
            Fonts.def.draw(w.text, sx, sy + 2.2f, 0f, Align.center, false);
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
            isBeating = true;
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

            boolean beatWindow = beatPhase >= HEART_START_SEC && beatPhase <= HEART_START_SEC + HEART_DURATION_SEC;
            isBeating = beatWindow;
            heartBeatAlpha = beatWindow ? 1f - Mathf.clamp((beatPhase - HEART_START_SEC) / HEART_DURATION_SEC, 0f, 1f) : 0f;

            float flash = 0f;
            if (beatPhase >= FLASH_START_SEC) {
                float ft = (beatPhase - FLASH_START_SEC) / FLASH_DURATION_SEC;
                flash = 1f - Mathf.pow(Mathf.clamp(ft, 0f, 1f), 1.6f);
            }
            currentFlashAlpha = flash * maxProx * 0.78f;

            if (spreadTheme != null) {
                Vars.control.sound.loop(spreadTheme, maxProx * 0.75f);
            }
        } else {
            wasAudible = false;
            songTimer = 0f;
            currentFlashAlpha = 0f;
            heartBeatAlpha = 0f;
            isBeating = true;
        }
    }

    private static void updateTauntLogic(float dtSec) {
        if (tauntCooldown > 0f) tauntCooldown -= dtSec;

        if (activeTaunt != null) {
            if (tauntSource == null || !tauntSource.isValid()) {
                activeTaunt = null;
                tauntSource = null;
                return;
            }

            if (tauntCharsShown < activeTaunt.length()) {
                tauntTypeTimer += dtSec;
                char nextChar = activeTaunt.charAt(tauntCharsShown);
                float delay = (nextChar == '.' || nextChar == ',') ? 0.22f : (1f / 17f); // 0.6x speed + punctuation pause
                if (tauntTypeTimer >= delay) {
                    tauntTypeTimer = 0f;
                    tauntCharsShown++;
                    if (spreadTalk != null && nextChar != ' ') {
                        spreadTalk.at(Core.camera.position.x, Core.camera.position.y, Mathf.random(0.92f, 1.08f), 0.6f);
                    }
                }
            } else {
                tauntHoldTimer -= dtSec;
                tauntAudioFade = Math.max(0f, tauntHoldTimer / 0.5f);
                if (tauntHoldTimer <= 0f) {
                    activeTaunt = null;
                    tauntSource = null;
                    tauntCooldown = 16f;
                }
            }
            return;
        }

        if (tauntCooldown > 0f || mainTrees.isEmpty()) return;

        float refX = Vars.player != null && Vars.player.unit() != null ? Vars.player.unit().x : Core.camera.position.x;
        float refY = Vars.player != null && Vars.player.unit() != null ? Vars.player.unit().y : Core.camera.position.y;

        SpreadMainTreeBuild nearestMain = null;
        float bestDst = 190f;
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid()) {
                float d = Mathf.dst(refX, refY, m.x, m.y);
                if (d < bestDst) { bestDst = d; nearestMain = m; }
            }
        }

        if (nearestMain != null) {
            if (tauntDelayTimer < 0f) {
                tauntDelayTimer = 0.7f;
            } else {
                tauntDelayTimer -= dtSec;
                if (tauntDelayTimer <= 0f) {
                    tauntDelayTimer = -1f;
                    tauntSource = nearestMain;
                    activeTaunt = TAUNTS[Mathf.random(TAUNTS.length - 1)];
                    tauntCharsShown = 0;
                    tauntTypeTimer = 0f;
                    tauntHoldTimer = 2.0f;
                    tauntAudioFade = 1f;
                }
            }
        } else {
            tauntDelayTimer = -1f;
        }
    }

    private static void drawTauntHDIArc(float screenW, float screenH) {
        if (activeTaunt == null || tauntSource == null || !tauntSource.isValid()) return;
        String shown = activeTaunt.substring(0, Math.min(tauntCharsShown, activeTaunt.length()));
        if (shown.isEmpty()) return;

        float cx = screenW * 0.5f;
        float cy = screenH * 0.5f;

        Tmp.v1.set(tauntSource.x, tauntSource.y);
        Core.camera.project(Tmp.v1);
        float dirAngle = Mathf.angle(Tmp.v1.x - cx, Tmp.v1.y - cy);

        float arcRadius = Math.min(screenW, screenH) * 0.34f;
        float fade = tauntCharsShown >= activeTaunt.length() ? Mathf.clamp(tauntHoldTimer / 0.5f, 0f, 1f) : 1f;

        // Red 1/4-circle HDI arc pointing toward the Main Heart Tree
        Draw.color(0.75f, 0.08f, 0.08f, 0.85f * fade);
        Lines.stroke(Scl.scl(3.5f));
        Lines.arc(cx, cy, arcRadius, 0.25f, dirAngle - 45f);

        float tx = cx + Mathf.cosDeg(dirAngle) * (arcRadius + Scl.scl(26f));
        float ty = cy + Mathf.sinDeg(dirAngle) * (arcRadius + Scl.scl(26f));
        tx = Mathf.clamp(tx, Scl.scl(130f), screenW - Scl.scl(130f));
        ty = Mathf.clamp(ty, Scl.scl(40f), screenH - Scl.scl(40f));

        float shakeX = Mathf.range(Scl.scl(2.2f));
        float shakeY = Mathf.range(Scl.scl(2.2f));

        float prevX = Fonts.def.getScaleX();
        float prevY = Fonts.def.getScaleY();
        Fonts.def.getData().setScale(Scl.scl(1.05f));
        Fonts.def.setColor(0.92f, 0.2f, 0.2f, fade);
        Fonts.def.draw(shown, tx + shakeX, ty + Fonts.def.getCapHeight() * 0.5f + shakeY, 0f, Align.center, false);
        Fonts.def.setColor(Color.white);
        Fonts.def.getData().setScale(prevX, prevY);
    }

    private static void updateMist(float dtSec) {
        mistTimer += dtSec;
        if (mistTimer < 0.22f) return;
        mistTimer = 0f;

        if (!mainTrees.isEmpty()) {
            SpreadMainTreeBuild m = mainTrees.random();
            if (m != null && m.isValid()) nosoiMistEffect.at(m.x + Mathf.range(56f), m.y + Mathf.range(56f));
        }
        if (!normalTrees.isEmpty()) {
            SpreadTreeBuild t = normalTrees.random();
            if (t != null && t.isValid()) nosoiMistEffect.at(t.x + Mathf.range(36f), t.y + Mathf.range(36f));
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
                    infectTile(t, 0.2f, dx == 0 && dy == 0);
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

    public static void trySpawnDaggerAtTree(Building tree) {
        if (tree == null || countLivingDaggers() >= getMaxDaggerCap()) return;
        spawnInfectedDaggerAt(tree.x + Mathf.range(14f), tree.y + Mathf.range(14f));
    }

    private static void spawnInfectedDaggerAt(float wx, float wy) {
        if (ModUnits.infectedDagger == null || countLivingDaggers() >= getMaxDaggerCap()) return;
        Unit u = ModUnits.infectedDagger.spawn(SPREAD_TEAM, wx, wy);
        if (u != null) SpreadTreeBlock.spreadGrowEffect.at(wx, wy);
    }

    public static void onInfectedDaggerKilled(Unit u) {
        if (u == null || Vars.net.client()) return;
        if (!mainTrees.isEmpty() || !normalTrees.isEmpty()) {
            daggerRespawnQueue.add(new RespawnEntry(u.x, u.y));
        }

        // Spawn 1 to 2 randomized 3/4-leg Seedlers on death!
        int count = Mathf.random(1, 2);
        for (int i = 0; i < count; i++) {
            spawnRandomSeedler(u.x + Mathf.range(8f), u.y + Mathf.range(8f));
        }
    }

    public static void spawnRandomSeedler(float wx, float wy) {
        if (Vars.net.client()) return;
        int seedlerCount = 0;
        for (Unit u : Groups.unit) {
            if (u.team == SPREAD_TEAM && (u.type == ModUnits.seedler || u.type == ModUnits.seedler3) && !u.dead) {
                seedlerCount++;
            }
        }
        if (seedlerCount >= MAX_SEEDLERS) return;

        mindustry.type.UnitType chosen = Mathf.chance(0.5) ? ModUnits.seedler : ModUnits.seedler3;
        if (chosen != null) {
            chosen.spawn(SPREAD_TEAM, wx, wy);
        }
    }

    private static void processDaggerRespawnWave() {
        if (daggerRespawnQueue.isEmpty()) return;
        if (mainTrees.isEmpty() && normalTrees.isEmpty()) {
            daggerRespawnQueue.clear();
            return;
        }

        int cap = getMaxDaggerCap();
        int living = countLivingDaggers();

        while (!daggerRespawnQueue.isEmpty() && living < cap) {
            RespawnEntry entry = daggerRespawnQueue.pop();
            Building nearest = findNearestTree(entry.x, entry.y);
            if (nearest == null) break;
            spawnInfectedDaggerAt(nearest.x + Mathf.range(12f), nearest.y + Mathf.range(12f));
            living++;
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

    // --- Seedler HL2 Headcrab Latching + 30s Damage Math + Pack Flankers ---
    public static void updateSeedlerBehavior(Unit seedler) {
        if (seedler == null || seedler.dead) return;
        float dtSec = Time.delta / 60f;

        LatchState ls = seedlerLatches.get(seedler.id);
        if (ls != null) {
            if (ls.host == null || !ls.host.isAdded() || ls.host.dead) {
                unlatchSeedler(seedler.id, ls);
                return;
            }

            // Stick right onto host body
            seedler.set(ls.host.x + ls.offX, ls.host.y + ls.offY);
            seedler.vel.setZero();
            seedler.lookAt(ls.host);

            // 30-second latch math: ~1.5% maxHP/sec + 4 flat dps (~45% HP over 30s alone -> needs multiple!)
            float dps = ls.host.maxHealth * 0.015f + 4f;
            ls.host.damage(dps * dtSec);
            applyUnitCorruption(ls.host, 3f);

            ls.timer += dtSec;
            // Self-damage over 30 seconds until dead!
            seedler.damagePierce((seedler.maxHealth / 30f) * dtSec);
            if (ls.timer >= 30f || seedler.dead) {
                unlatchSeedler(seedler.id, ls);
                seedler.kill();
            }
            return;
        }

        // Try to latch onto an enemy unit within range (respecting Tier caps: T1=1, T2=3, T3=5, T4=8, T5=10!)
        Unit target = Units.closestEnemy(seedler.team, seedler.x, seedler.y, 120f, u -> u.isValid() && !u.isFlying());
        if (target == null) return;

        int cap = getLatchCapForUnit(target);
        IntSeq latchedList = hostLatchedMap.get(target.id);
        int currentLatched = latchedList == null ? 0 : latchedList.size;

        if (currentLatched < cap) {
            if (seedler.within(target, target.hitSize + 8f)) {
                latchSeedlerToHost(seedler, target);
            }
        } else {
            // Host is full -> Pack Hunter flanker! Find nearest unlatched enemy instead!
            Unit uncrowded = Units.closestEnemy(seedler.team, seedler.x, seedler.y, 180f, u -> {
                if (!u.isValid() || u.isFlying()) return false;
                IntSeq list = hostLatchedMap.get(u.id);
                return (list == null ? 0 : list.size) < getLatchCapForUnit(u);
            });
            if (uncrowded != null) {
                seedler.moveAt(Tmp.v1.set(uncrowded).sub(seedler).setLength(seedler.speed() * 1.15f));
                seedler.lookAt(uncrowded);
            } else if (seedler.within(target, target.hitSize + 14f)) {
                // No other enemies -> circle around crowded host and plant roots!
                Tile tileUnder = Vars.world.tileWorld(target.x, target.y);
                if (tileUnder != null && canSpreadHere(tileUnder)) {
                    infectTile(tileUnder, 0.25f, false);
                }
            }
        }
    }

    private static int getLatchCapForUnit(Unit u) {
        if (u.hitSize < 12f) return 1;  // Tier 1: only 1
        if (u.hitSize < 17f) return 3;  // Tier 2
        if (u.hitSize < 22f) return 5;  // Tier 3
        if (u.hitSize < 28f) return 8;  // Tier 4
        return 10;                      // Tier 5: surrounded by 10
    }

    private static void latchSeedlerToHost(Unit seedler, Unit host) {
        LatchState ls = new LatchState();
        ls.host = host;
        float ang = Mathf.random(360f);
        float dist = Math.max(3f, host.hitSize * 0.45f);
        ls.offX = Mathf.cosDeg(ang) * dist;
        ls.offY = Mathf.sinDeg(ang) * dist;
        seedlerLatches.put(seedler.id, ls);

        IntSeq list = hostLatchedMap.get(host.id);
        if (list == null) {
            list = new IntSeq();
            hostLatchedMap.put(host.id, list);
        }
        list.add(seedler.id);
    }

    private static void unlatchSeedler(int seedlerId, LatchState ls) {
        seedlerLatches.remove(seedlerId);
        if (ls != null && ls.host != null) {
            IntSeq list = hostLatchedMap.get(ls.host.id);
            if (list != null) {
                list.removeValue(seedlerId);
                if (list.isEmpty()) hostLatchedMap.remove(ls.host.id);
            }
        }
    }

    public static void onSeedlerRemoved(Unit seedler) {
        if (seedler == null) return;
        LatchState ls = seedlerLatches.get(seedler.id);
        if (ls != null) unlatchSeedler(seedler.id, ls);
    }

    // --- Floor Infection, Root HP, 32->75 60s Growth, & Puppeteer ---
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
            // Only ~1 in 4 spaced tiles enlarges all the way to 75x75 (prevents stacking!)
            st.isLargeSlot = (tile.x % 2 == 0) && (tile.y % 2 == 0);
            floorStates.put(pos, st);
            floorKeys.add(pos);
        }

        boolean newlyInfected = !st.infected;
        if (newlyInfected) {
            st.infected = true;
            st.hp = 100f;
            st.ageSec = 0f;
            st.healTimer = 0f;
            st.puppeteer = 0f;
            st.triedTurret = false;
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

    public static void clearAndLockRoots(int cx, int cy, int radius, float lockSec) {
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
                    st.isLargeSlot = (tile.x % 2 == 0) && (tile.y % 2 == 0);
                    floorStates.put(pos, st);
                    floorKeys.add(pos);
                }
                if (st.infected) {
                    st.infected = false;
                    infectedCount = Math.max(0, infectedCount - 1);
                    if (st.oldOverlay != null && st.oldOverlay != Blocks.air) tile.setOverlay(st.oldOverlay);
                    else tile.clearOverlay();
                }
                st.ageSec = 0f;
                st.corruption = 0f;
                st.cooldown = Math.max(st.cooldown, lockSec);
            }
        }
    }

    private static void updateFloorsThrottled() {
        if (floorKeys.isEmpty()) return;
        frameBucket = (frameBucket + 1) % 4;
        float elapsedSec = (Time.delta * 4f) / 60f;
        removeKeys.clear();

        for (int i = frameBucket; i < floorKeys.size; i += 4) {
            int pos = floorKeys.get(i);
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

            if (hasLivingTreeNear(tile)) {
                st.healTimer = 0f;
                st.ageSec = Math.min(60f, st.ageSec + elapsedSec);
                st.corruption = Math.min(1f, st.corruption + elapsedSec * 0.28f);

                // At 60s mature root: 50% chance to spawn spaced Tier 1 Turret + Puppeteer adjacent buildings!
                if (st.ageSec >= 60f) {
                    if (!st.triedTurret && st.isLargeSlot && !Vars.net.client()) {
                        st.triedTurret = true;
                        if (Mathf.chance(0.5f) && turrets.size < MAX_TURRETS
                            && tile.block() == Blocks.air && isTurretSpaceClear(tile, 4)) {
                            tile.setBlock(ModBlocks.spreadTurret1, SPREAD_TEAM);
                            SpreadTreeBlock.spreadGrowEffect.at(tile.worldx(), tile.worldy());
                        }
                    }
                    runPuppeteerCheck(tile, st, elapsedSec);
                }
            } else {
                st.healTimer += elapsedSec;
                if (st.healTimer >= 1.5f) {
                    st.corruption -= elapsedSec * 0.5f;
                    if (st.corruption <= 0f) {
                        st.infected = false;
                        st.ageSec = 0f;
                        st.healTimer = 0f;
                        st.cooldown = 30f;
                        infectedCount = Math.max(0, infectedCount - 1);
                        if (!Vars.net.client()) {
                            if (st.oldOverlay != null && st.oldOverlay != Blocks.air) tile.setOverlay(st.oldOverlay);
                            else tile.clearOverlay();
                        }
                    }
                }
            }
        }

        for (int i = 0; i < removeKeys.size; i++) {
            int k = removeKeys.get(i);
            floorStates.remove(k);
            floorKeys.removeValue(k);
        }
    }

    private static void runPuppeteerCheck(Tile tile, FloorState st, float elapsedSec) {
        if (Vars.net.client()) return;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                Tile near = Vars.world.tile(tile.x + dx, tile.y + dy);
                if (near == null || near.build == null) continue;
                Building b = near.build;
                if (b.team != SPREAD_TEAM && b.block.size <= 3 && !(b.block instanceof mindustry.world.blocks.storage.CoreBlock)) {
                    st.puppeteer += elapsedSec * 0.14f;
                    if (st.puppeteer >= 1f) {
                        st.puppeteer = 0f;
                        b.changeTeam(SPREAD_TEAM);
                        Vars.state.teams.updateActive(SPREAD_TEAM);
                        SpreadTreeBlock.spreadGrowEffect.at(b.x, b.y);
                    }
                    return;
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

        // 1. Dark Red -> Fully Black ground
        Draw.z(Layer.floor + 0.4f);
        for (int tx = minX; tx <= maxX; tx++) {
            for (int ty = minY; ty <= maxY; ty++) {
                Tile t = Vars.world.tile(tx, ty);
                if (t == null) continue;
                FloorState st = floorStates.get(t.pos());
                if (st == null || !st.infected) continue;

                float c = st.corruption;
                if (c <= 0.45f) {
                    Draw.color(0.28f, 0.02f, 0.02f, (c / 0.45f) * 0.78f);
                } else {
                    float blackT = (c - 0.45f) / 0.55f;
                    Draw.color(Mathf.lerp(0.28f, 0f, blackT), Mathf.lerp(0.02f, 0f, blackT), Mathf.lerp(0.02f, 0f, blackT), Mathf.lerp(0.78f, 1f, blackT));
                }
                Fill.rect(t.worldx(), t.worldy(), 8.1f, 8.1f);
            }
        }

        // 2. 75x75 roots: normal tiles stay 32x32 (8f), spaced tiles grow 32 -> 75 over 60s!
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

                    float targetSize = st.isLargeSlot ? Mathf.lerp(8f, 18.75f, st.ageSec / 60f) : 8f;
                    float breathe = breatheScale((tx * 31 + ty * 17) * 0.7f, 45f, 0.05f);
                    Draw.rect(rootReg, t.worldx(), t.worldy(), targetSize * breathe, targetSize * breathe, st.rotIndex * 90f);
                }
            }
        }
    }

    public static void applyUnitCorruption(Unit unit, float addAmount) {
        if (unit == null || !unit.isAdded() || unit.dead || unit.team == SPREAD_TEAM) return;
        unit.apply(ModStatuses.spreadCorruption, 60f * 4.5f);

        float cur = Math.min(4f, unitCorruptionLevel.get(unit.id, 0f) + addAmount);
        unitCorruptionLevel.put(unit.id, cur);

        // Stage 4 on Tier 2-3 units spawns a Normal Tree (pushing to open edge if inside!)
        if (cur >= 4f && unit.type.health >= 350f && unit.type.health < 3500f && !spawnedStage4TreeUnits.contains(unit.id)) {
            spawnedStage4TreeUnits.add(unit.id);
            if (!Vars.net.client()) {
                Tile dest = Vars.world.tileWorld(unit.x, unit.y);
                if (dest != null && !isSpaceClearForNormalTree(dest, 5)) {
                    dest = findNearestUninfectedEdge(dest, 10);
                }
                if (dest != null && dest.block() == Blocks.air && dest.floor() != null
                    && dest.floor().placeableOn && !dest.isDeep() && canSpreadHere(dest)
                    && normalTrees.size < MAX_NORMAL_TREES) {
                    dest.setBlock(ModBlocks.spreadTree, SPREAD_TEAM);
                    SpreadTreeBlock.spreadGrowEffect.at(dest.worldx(), dest.worldy());
                }
            }
        }
    }

    private static void updateUnitsAndRoots(float elapsedSec) {
        for (Unit u : Groups.unit) {
            if (u == null || !u.isAdded() || u.dead || u.team == SPREAD_TEAM) continue;

            if (u.isGrounded()) {
                Tile t = Vars.world.tileWorld(u.x, u.y);
                if (isMatureRootTile(t)) {
                    u.damage(130f * elapsedSec);
                    u.apply(ModStatuses.spreadRootTrap, 40f);
                    applyUnitCorruption(u, elapsedSec * 1.1f);
                } else if (isInfectedFloor(t)) {
                    u.damage(45f * elapsedSec);
                }
            }

            // Stage 3-4 corrupted units trail roots while walking!
            float lvl = unitCorruptionLevel.get(u.id, 0f);
            if (lvl >= 3f && u.moving() && u.isGrounded() && !Vars.net.client()) {
                Tile under = Vars.world.tileWorld(u.x, u.y);
                if (under != null && canSpreadHere(under) && Mathf.chance(0.45f)) {
                    infectTile(under, 0.25f, false);
                }
            }

            // Decay corruption slowly when escaping off roots
            if (lvl > 0f && !u.hasEffect(ModStatuses.spreadCorruption)) {
                lvl = Math.max(0f, lvl - elapsedSec * 0.6f);
                if (lvl <= 0f) unitCorruptionLevel.remove(u.id, 0f);
                else unitCorruptionLevel.put(u.id, lvl);
            }
        }
    }

    private static void drawCorruptedUnitRoots() {
        TextureRegion rootReg = ModBlocks.spreadFloor != null ? ModBlocks.spreadFloor.rootSprite : null;
        if (rootReg == null || !rootReg.found()) return;

        Draw.z(Layer.groundUnit + 0.03f);
        for (Unit u : Groups.unit) {
            if (u == null || u.dead || !u.hasEffect(ModStatuses.spreadCorruption)) continue;
            float lvl = unitCorruptionLevel.get(u.id, 1f);
            float scl = Math.max(6f, u.hitSize * 1.1f) * Mathf.clamp(lvl / 3f, 0.4f, 1.1f);
            Draw.color(0.24f, 0.16f, 0.10f, 0.75f);
            Draw.rect(rootReg, u.x, u.y, scl, scl, (u.id % 4) * 90f);
        }
        Draw.color();
    }

    private static boolean hasLivingTreeNear(Tile tile) {
        float wx = tile.worldx();
        float wy = tile.worldy();
        for (int i = 0; i < normalTrees.size; i++) {
            SpreadTreeBuild t = normalTrees.get(i);
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, 4.8f * 8f)) return true;
        }
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, 9.0f * 8f)) return true;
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

    public static boolean canEvolveMainTree(Tile center, boolean obeyCooldown) {
        if (obeyCooldown && mainTreeKillCooldown > 0f) return false;
        if (normalTrees.size < 18 || mainTrees.size >= MAX_MAIN_TREES) return false;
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
