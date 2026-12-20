package untitledfc.characters.spread;

import arc.Core;
import arc.Events;
import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.math.geom.Rect;
import arc.scene.Element;
import arc.scene.event.Touchable;
import arc.scene.ui.layout.Scl;
import arc.struct.IntMap;
import arc.struct.IntSeq;
import arc.struct.Seq;
import arc.util.Align;
import arc.util.Log;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.entities.Effect;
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

    public static final Seq<SpreadTreeBuild> normalTrees = new Seq<>();
    public static final Seq<SpreadMainTreeBuild> mainTrees = new Seq<>();
    public static final Seq<SpreadTurretBuild> turrets = new Seq<>();
    private static final Seq<RespawnEntry> daggerRespawnQueue = new Seq<>();

    private static final IntMap<FloorState> floorStates = new IntMap<>();
    private static final IntMap<BuildingWrapState> buildingWraps = new IntMap<>();
    private static final IntMap<UnitWrapState> unitWraps = new IntMap<>();
    private static final IntSeq removeKeys = new IntSeq();
    private static int infectedCount = 0;

    // Audio & Flash timing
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
    public static final TextureRegion[] wrapSprites = new TextureRegion[4];

    public static float currentFlashAlpha = 0f;
    public static float heartBeatAlpha = 0f;

    private static float songTimer = 0f;
    private static boolean wasAudible = false;
    private static float floorTickTimer = 0f;
    private static float unitTickTimer = 0f;
    private static float spawnSoundCooldown = 0f;
    private static float mainTreeKillCooldown = 0f;
    private static float daggerBatchTimer = 0f;
    private static float mistTimer = 0f;

    // World SPREAD pop-up words when trees spawn
    private static final Seq<WorldWord> worldWords = new Seq<>();

    // Undertale directional shaking taunt box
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
    private static float tauntDirX = 0f;
    private static float tauntDirY = 0f;
    private static SpreadMainTreeBuild tauntSource = null;

    // Non-glowing natural dark mist effect
    public static final Effect nosoiMistEffect = new Effect(110f, e -> {
        Draw.color(0.16f, 0.02f, 0.02f, e.fout() * 0.24f);
        Fill.circle(e.x + e.fin() * 10f, e.y + e.fin() * 5f, 7f + e.fin() * 10f);
    }).layer(Layer.weather - 1f);

    // Non-glowing smoke trail under charging Infected Dagger
    public static final Effect daggerSmokeEffect = new Effect(24f, e -> {
        Draw.color(0.14f, 0.10f, 0.09f, e.fout() * 0.45f);
        Fill.circle(e.x, e.y, 2.2f + e.fin() * 2.8f);
    }).layer(Layer.groundUnit - 0.1f);

    public static class FloorState {
        public boolean infected;
        public Block oldOverlay;
        public float corruption;
        public float healTimer;
        public float cooldown;
        public int rotIndex; // 0, 1, 2, 3 -> 0, 90, 180, 270 deg
    }

    public static class BuildingWrapState {
        public Building build;
        public float progress;
        public float decayDelay;
    }

    public static class UnitWrapState {
        public Unit unit;
        public int[] order = {0, 1, 2, 3};
        public int stageCount = 1;
        public float decayTimer = 0f;
    }

    public static class RespawnEntry {
        public float x, y;
        public RespawnEntry(float x, float y) { this.x = x; this.y = y; }
    }

    public static class WorldWord {
        public float x, y, offX, offY, age;
    }

    public static void init() {
        Events.on(WorldLoadEvent.class, e -> resetWorldState());

        Events.on(ClientLoadEvent.class, e -> {
            spreadTheme = loadSoundSafe("spread-theme");
            spreadTalk = loadSoundSafe("spread-talk");
            thrustSound = loadSoundSafe("infected-dagger-thrust");
            mainDeathSound = loadSoundSafe("spread-main-death");

            for (int i = 0; i < 4; i++) {
                String shortName = "spread-wrap" + (i + 1);
                TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
                wrapSprites[i] = r.found() ? r : Core.atlas.find(shortName);
            }

            if (Vars.ui != null && Vars.ui.hudGroup != null) {
                Element tauntLayer = new Element() {
                    @Override
                    public void draw() {
                        if (!Vars.state.isGame()) return;
                        drawTauntBoxOnUI(width, height);
                        Draw.reset();
                    }
                };
                tauntLayer.setFillParent(true);
                tauntLayer.touchable = Touchable.disabled;
                Vars.ui.hudGroup.addChild(tauntLayer);
            }
        });

        // Sculk Death-Spread + 25% Infected Dagger Conversion + Batch Respawn Queue
        Events.on(UnitDestroyEvent.class, e -> {
            if (!Vars.state.isGame() || e.unit == null) return;
            Unit u = e.unit;

            if (u.type == ModUnits.infectedDagger && u.team == SPREAD_TEAM) {
                if (!mainTrees.isEmpty() || !normalTrees.isEmpty()) {
                    daggerRespawnQueue.add(new RespawnEntry(u.x, u.y));
                }
                return;
            }

            if (u.team == SPREAD_TEAM || Vars.net.client()) return;

            Tile t = Vars.world.tileWorld(u.x, u.y);
            boolean onOrNearSpread = isInfectedFloor(t) || findNearestTreeInRange(u.x, u.y, 88f) != null;
            if (!onOrNearSpread) return;

            // Tier 4-5 unit death -> spawns a Main Tree (skipping 60s cooldown!)
            if (u.type.health >= 3500f || u.type.hitSize >= 24f) {
                triggerSculkEdgeWave(t, 4, true, true);
                return;
            }

            // 25% chance to rise as Infected Dagger on/near roots
            if (Mathf.chance(0.25f) && countLivingDaggers() < getMaxDaggerCap()) {
                spawnInfectedDaggerAt(u.x, u.y);
            }

            triggerSculkEdgeWave(t, 3, true, false);
        });

        Events.on(BlockDestroyEvent.class, e -> {
            if (!Vars.state.isGame() || Vars.net.client() || e.tile == null) return;
            if (e.tile.build != null && e.tile.build.team == SPREAD_TEAM) return;
            if (isInfectedFloor(e.tile) || findNearestTreeInRange(e.tile.worldx(), e.tile.worldy(), 72f) != null) {
                triggerSculkEdgeWave(e.tile, 3, true, false);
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

            // 15-second Infected Dagger batch respawn wave
            if (!Vars.net.client()) {
                daggerBatchTimer += dtSec;
                if (daggerBatchTimer >= 15f) {
                    daggerBatchTimer = 0f;
                    processDaggerRespawnWave();
                }
            }

            floorTickTimer += Time.delta;
            if (floorTickTimer >= 15f) {
                float elapsedSec = floorTickTimer / 60f;
                floorTickTimer = 0f;
                updateFloors(elapsedSec);
                updateBuildingWraps(elapsedSec);
            }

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
            drawBuildingWraps();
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

    private static void resetWorldState() {
        normalTrees.clear();
        mainTrees.clear();
        turrets.clear();
        daggerRespawnQueue.clear();
        floorStates.clear();
        buildingWraps.clear();
        unitWraps.clear();
        removeKeys.clear();
        worldWords.clear();
        infectedCount = 0;
        songTimer = 0f;
        currentFlashAlpha = 0f;
        heartBeatAlpha = 0f;
        wasAudible = false;
        floorTickTimer = 0f;
        unitTickTimer = 0f;
        spawnSoundCooldown = 0f;
        mainTreeKillCooldown = 0f;
        daggerBatchTimer = 0f;
        mistTimer = 0f;
        tauntDelayTimer = -1f;
        tauntCooldown = 0f;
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

    public static void registerTurret(SpreadTurretBuild t) {
        if (!turrets.contains(t, true)) turrets.add(t);
    }

    public static void unregisterTurret(SpreadTurretBuild t) {
        turrets.remove(t, true);
    }

    public static void onMainTreeKilled(float x, float y) {
        mainTreeKillCooldown = 60f;
        if (!Vars.headless) {
            if (mainDeathSound != null) {
                mainDeathSound.at(x, y);
            } else {
                Sounds.plantBreak.at(x, y, 0.7f, 1f);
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
            Sounds.plantBreak.at(wx, wy, isMain ? 0.85f : 1.05f, isMain ? 0.9f : 0.45f);
            spawnSoundCooldown = isMain ? 0f : 0.14f;
        }

        if (Mathf.within(Core.camera.position.x, Core.camera.position.y, wx, wy, 420f)) {
            Effect.shake(isMain ? 5f : 1.5f, isMain ? 16f : 6f, wx, wy);
        }
    }

    public static void playThrustSound(float x, float y) {
        if (Vars.headless) return;
        if (thrustSound != null) {
            thrustSound.at(x, y);
        } else {
            Sounds.plantBreak.at(x, y, 1.4f, 0.55f);
        }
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
        w.offX = Mathf.range(10f);
        w.offY = Mathf.random(6f, 14f);
        w.age = 0f;
        worldWords.add(w);
    }

    private static void updateWorldWords(float dtSec) {
        for (int i = worldWords.size - 1; i >= 0; i--) {
            WorldWord w = worldWords.get(i);
            w.age += dtSec;
            if (w.age >= 1.1f) {
                worldWords.remove(i);
            }
        }
    }

    private static void drawWorldWords() {
        if (worldWords.isEmpty()) return;
        Draw.z(Layer.flyingUnit + 2f);
        float prevX = Fonts.def.getScaleX();
        float prevY = Fonts.def.getScaleY();
        Fonts.def.getData().setScale(0.26f);

        for (int i = 0; i < worldWords.size; i++) {
            WorldWord w = worldWords.get(i);
            float alpha = 1f - Mathf.clamp(w.age / 1.1f, 0f, 1f);
            float sx = w.x + w.offX + Mathf.range(0.6f);
            float sy = w.y + w.offY + w.age * 10f;

            Draw.color(1f, 1f, 1f, 0.9f * alpha);
            Fill.rect(sx, sy, 28f, 9f);
            Fonts.def.setColor(0.38f, 0.03f, 0.03f, alpha);
            Fonts.def.draw("SPREAD", sx, sy + 2.2f, 0f, Align.center, false);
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

            float hb = 0f;
            if (beatPhase >= HEART_START_SEC && beatPhase <= HEART_START_SEC + HEART_DURATION_SEC) {
                hb = 1f - Mathf.clamp((beatPhase - HEART_START_SEC) / HEART_DURATION_SEC, 0f, 1f);
            }
            heartBeatAlpha = hb;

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
        }
    }

    private static void updateTauntLogic(float dtSec) {
        if (tauntCooldown > 0f) tauntCooldown -= dtSec;

        if (activeTaunt != null) {
            if (tauntCharsShown < activeTaunt.length()) {
                tauntTypeTimer += dtSec;
                // 0.6x typing speed (~17 chars/sec)
                if (tauntTypeTimer >= 1f / 17f) {
                    tauntTypeTimer = 0f;
                    tauntCharsShown++;
                    if (spreadTalk != null) {
                        spreadTalk.at(Core.camera.position.x, Core.camera.position.y, Mathf.random(0.92f, 1.08f), 0.6f);
                    }
                }
            } else {
                tauntHoldTimer -= dtSec;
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
        float bestDst = 190f; // ~24 tiles range
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid()) {
                float d = Mathf.dst(refX, refY, m.x, m.y);
                if (d < bestDst) {
                    bestDst = d;
                    nearestMain = m;
                }
            }
        }

        if (nearestMain != null) {
            if (tauntDelayTimer < 0f) {
                tauntDelayTimer = 0.7f; // Wait briefly before talking
            } else {
                tauntDelayTimer -= dtSec;
                if (tauntDelayTimer <= 0f) {
                    tauntDelayTimer = -1f;
                    tauntSource = nearestMain;
                    float ang = Mathf.angle(nearestMain.x - refX, nearestMain.y - refY);
                    tauntDirX = Mathf.cosDeg(ang);
                    tauntDirY = Mathf.sinDeg(ang);
                    activeTaunt = TAUNTS[Mathf.random(TAUNTS.length - 1)];
                    tauntCharsShown = 0;
                    tauntTypeTimer = 0f;
                    tauntHoldTimer = 2.0f;
                }
            }
        } else {
            tauntDelayTimer = -1f;
        }
    }

    private static void drawTauntBoxOnUI(float screenW, float screenH) {
        if (activeTaunt == null) return;

        String shown = activeTaunt.substring(0, Math.min(tauntCharsShown, activeTaunt.length()));
        if (shown.isEmpty()) return;

        float bx = screenW * 0.5f + tauntDirX * screenW * 0.25f;
        float by = screenH * 0.5f + tauntDirY * screenH * 0.25f;

        if (tauntSource != null && tauntSource.isValid()) {
            Tmp.v1.set(tauntSource.x, tauntSource.y);
            Core.camera.project(Tmp.v1);
            bx = Mathf.lerp(Tmp.v1.x, bx, 0.35f);
            by = Mathf.lerp(Tmp.v1.y, by, 0.35f);
        }

        float boxW = Scl.scl(290f);
        float boxH = Scl.scl(48f);
        bx = Mathf.clamp(bx, boxW * 0.55f, screenW - boxW * 0.55f);
        by = Mathf.clamp(by, boxH * 0.7f, screenH - boxH * 0.7f);

        float shakeX = Mathf.range(Scl.scl(2.2f));
        float shakeY = Mathf.range(Scl.scl(2.2f));

        Draw.color(0.05f, 0.01f, 0.01f, 0.88f);
        Fill.rect(bx, by, boxW, boxH);
        Draw.color(0.48f, 0.05f, 0.05f, 0.95f);
        Lines.stroke(Scl.scl(2f));
        Lines.rect(bx - boxW / 2f, by - boxH / 2f, boxW, boxH);

        float prevX = Fonts.def.getScaleX();
        float prevY = Fonts.def.getScaleY();
        Fonts.def.getData().setScale(Scl.scl(1.0f));
        Fonts.def.setColor(0.92f, 0.22f, 0.22f, 1f);
        Fonts.def.draw(shown, bx + shakeX, by + Fonts.def.getCapHeight() * 0.5f + shakeY, 0f, Align.center, false);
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

        // If killed deep inside infected ground, push outward to the nearest open edge!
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
                    infectTile(t, 0.3f, dx == 0 && dy == 0);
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
        if (ModUnits.infectedDagger == null) return;
        Unit u = ModUnits.infectedDagger.spawn(SPREAD_TEAM, wx, wy);
        if (u != null) {
            SpreadTreeBlock.spreadGrowEffect.at(wx, wy);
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
        return st != null && st.infected && st.corruption >= 0.85f;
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
            floorStates.put(pos, st);
        }

        boolean newlyInfected = !st.infected;
        if (newlyInfected) {
            st.infected = true;
            st.healTimer = 0f;
            st.corruption = Mathf.clamp(initialCorruption, 0.05f, 1f);
            st.oldOverlay = tile.overlay() == ModBlocks.spreadFloor ? Blocks.air : tile.overlay();
            infectedCount++;
            if (!Vars.net.client()) {
                tile.setOverlay(ModBlocks.spreadFloor);
            }
            if (playSound) playSpawnFeedback(tile, false);
        } else {
            st.healTimer = 0f;
            st.corruption = Math.max(st.corruption, initialCorruption);
        }
        return newlyInfected;
    }

    private static void updateFloors(float elapsedSec) {
        if (floorStates.isEmpty()) return;
        removeKeys.clear();

        for (IntMap.Entry<FloorState> entry : floorStates.entries()) {
            int pos = entry.key;
            FloorState st = entry.value;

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

            boolean nearTree = hasLivingTreeNear(tile);
            if (nearTree) {
                st.healTimer = 0f;
                st.corruption = Math.min(1f, st.corruption + elapsedSec * 0.45f);
            } else {
                st.healTimer += elapsedSec;
                if (st.healTimer >= 3.2f) {
                    st.corruption -= elapsedSec * 0.35f;
                    if (st.corruption <= 0f) {
                        st.infected = false;
                        st.healTimer = 0f;
                        st.corruption = 0f;
                        st.cooldown = 30f;
                        infectedCount = Math.max(0, infectedCount - 1);

                        if (!Vars.net.client()) {
                            if (st.oldOverlay != null && st.oldOverlay != Blocks.air) {
                                tile.setOverlay(st.oldOverlay);
                            } else {
                                tile.clearOverlay();
                            }
                        }
                    }
                } else {
                    st.corruption = Math.min(1f, st.corruption + elapsedSec * 0.12f);
                }
            }
        }

        for (int i = 0; i < removeKeys.size; i++) {
            floorStates.remove(removeKeys.get(i));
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
                    float redT = c / 0.45f;
                    Draw.color(0.28f, 0.02f, 0.02f, redT * 0.78f);
                } else {
                    float blackT = (c - 0.45f) / 0.55f;
                    float r = Mathf.lerp(0.28f, 0f, blackT);
                    float g = Mathf.lerp(0.02f, 0f, blackT);
                    float a = Mathf.lerp(0.78f, 1f, blackT);
                    Draw.color(r, g, g, a);
                }
                Fill.rect(t.worldx(), t.worldy(), 8.1f, 8.1f);
            }
        }

        // 2. Single 75x75 root sprite: 4-way rotation (0, 90, 180, 270), grows 1x1 -> 2x2+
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

                    float growth = Mathf.lerp(8f, 18.75f, st.corruption); // 1 tile -> full 75px (2.34 tiles)
                    float breathe = breatheScale((tx * 31 + ty * 17) * 0.7f, 45f, 0.05f);
                    float drawSize = growth * breathe;
                    Draw.rect(rootReg, t.worldx(), t.worldy(), drawSize, drawSize, st.rotIndex * 90f);
                }
            }
        }
    }

    public static void infectBuilding(Building other, float amount) {
        if (other == null || !other.isValid() || other.team == SPREAD_TEAM) return;
        BuildingWrapState st = buildingWraps.get(other.id);
        if (st == null) {
            st = new BuildingWrapState();
            st.build = other;
            buildingWraps.put(other.id, st);
        }
        st.progress = Math.min(4f, st.progress + amount);
        st.decayDelay = 1.6f;
    }

    private static void updateBuildingWraps(float elapsedSec) {
        if (buildingWraps.isEmpty()) return;
        removeKeys.clear();

        for (IntMap.Entry<BuildingWrapState> entry : buildingWraps.entries()) {
            BuildingWrapState st = entry.value;
            Building b = st.build;

            if (b == null || !b.isValid()) {
                removeKeys.add(entry.key);
                continue;
            }

            st.decayDelay -= elapsedSec;
            if (st.decayDelay <= 0f) {
                st.progress -= elapsedSec * 0.55f;
                if (st.progress <= 0f) {
                    removeKeys.add(entry.key);
                    continue;
                }
            }

            int stage = Mathf.clamp(Mathf.ceil(st.progress), 1, 4);
            float slowScl = stage >= 4 ? 0f : (1f - stage * 0.25f);
            b.applySlowdown(slowScl, 30f);

            if (stage >= 4) {
                b.damage(25f * elapsedSec);
            }
        }

        for (int i = 0; i < removeKeys.size; i++) {
            buildingWraps.remove(removeKeys.get(i));
        }
    }

    private static void drawBuildingWraps() {
        if (buildingWraps.isEmpty()) return;
        Draw.z(Layer.power + 0.5f);

        for (IntMap.Entry<BuildingWrapState> entry : buildingWraps.entries()) {
            BuildingWrapState st = entry.value;
            Building b = st.build;
            if (b == null || !b.isValid() || st.progress <= 0.05f) continue;

            int stage = Mathf.clamp(Mathf.ceil(st.progress), 1, 4);
            TextureRegion reg = wrapSprites[stage - 1];
            float sizePx = b.block.size * 8f * breatheScale(b.id * 9f, 48f, 0.05f);

            if (reg != null && reg.found()) {
                float dark = 1f - (stage - 1) * 0.22f;
                Draw.color(dark, dark * 0.65f, dark * 0.65f, 0.92f);
                Draw.rect(reg, b.x, b.y, sizePx, sizePx);
            } else {
                Draw.color(0.22f, 0.02f, 0.02f, 0.7f);
                Lines.stroke(1.4f);
                Lines.rect(b.x - sizePx / 2f, b.y - sizePx / 2f, sizePx, sizePx);
            }
        }
    }

    public static void applyUnitCorruption(Unit unit, int minStages) {
        if (unit == null || !unit.isAdded() || unit.dead || unit.team == SPREAD_TEAM) return;

        unit.apply(ModStatuses.spreadCorruption, 60f * 4.5f);
        UnitWrapState st = unitWraps.get(unit.id);
        if (st == null) {
            st = new UnitWrapState();
            st.unit = unit;
            for (int i = 3; i > 0; i--) {
                int j = Mathf.random(i);
                int tmp = st.order[i];
                st.order[i] = st.order[j];
                st.order[j] = tmp;
            }
            st.stageCount = Mathf.clamp(minStages, 1, 4);
            unitWraps.put(unit.id, st);
        } else {
            st.stageCount = Math.max(st.stageCount, Mathf.clamp(minStages, 1, 4));
        }
        st.decayTimer = 1.4f;
    }

    private static void updateUnitsAndRoots(float elapsedSec) {
        for (Unit u : Groups.unit) {
            if (u == null || !u.isAdded() || u.dead || u.team == SPREAD_TEAM) continue;

            if (u.isGrounded()) {
                Tile t = Vars.world.tileWorld(u.x, u.y);
                if (isMatureRootTile(t)) {
                    // Mature 2x2 roots trap/slow heavily + high damage!
                    u.damage(130f * elapsedSec);
                    u.apply(ModStatuses.spreadRootTrap, 40f);
                    UnitWrapState st = unitWraps.get(u.id);
                    int nextStage = st == null ? 1 : Math.min(4, st.stageCount + (Mathf.chance(0.45f) ? 1 : 0));
                    applyUnitCorruption(u, nextStage);
                } else if (isInfectedFloor(t)) {
                    // Normal fresh roots deal damage.
                    u.damage(45f * elapsedSec);
                }
            }
        }

        if (unitWraps.isEmpty()) return;
        removeKeys.clear();

        for (IntMap.Entry<UnitWrapState> entry : unitWraps.entries()) {
            UnitWrapState st = entry.value;
            Unit u = st.unit;

            if (u == null || !u.isAdded() || u.dead || !u.hasEffect(ModStatuses.spreadCorruption)) {
                removeKeys.add(entry.key);
                continue;
            }

            st.decayTimer -= elapsedSec;
            if (st.decayTimer <= 0f) {
                st.decayTimer = 1.1f;
                st.stageCount--;
                if (st.stageCount <= 0) {
                    u.unapply(ModStatuses.spreadCorruption);
                    removeKeys.add(entry.key);
                }
            }
        }

        for (int i = 0; i < removeKeys.size; i++) {
            unitWraps.remove(removeKeys.get(i));
        }
    }

    public static void drawUnitWraps(Unit unit) {
        UnitWrapState st = unitWraps.get(unit.id);
        if (st == null) return;

        float sizePx = Math.max(18f, unit.hitSize * 1.45f) * breatheScale(unit.id * 7f, 44f, 0.06f);
        for (int i = 0; i < st.stageCount; i++) {
            TextureRegion reg = wrapSprites[st.order[i]];
            if (reg != null && reg.found()) {
                Draw.color(1f, 0.85f, 0.85f, 0.9f);
                Draw.rect(reg, unit.x, unit.y, sizePx, sizePx, i * 45f);
            }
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
