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
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.Trigger;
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
import untitledfc.content.ModBlocks;
import untitledfc.content.ModStatuses;

public class SpreadSystem {
    public static final Team SPREAD_TEAM = Team.get(7);

    public static final int MAX_NORMAL_TREES = 500;
    public static final int MAX_MAIN_TREES = 5;
    public static final int MAX_INFECTED_FLOORS = 2600;

    public static final Seq<SpreadTreeBuild> normalTrees = new Seq<>();
    public static final Seq<SpreadMainTreeBuild> mainTrees = new Seq<>();

    private static final IntMap<FloorState> floorStates = new IntMap<>();
    private static final IntMap<BuildingWrapState> buildingWraps = new IntMap<>();
    private static final IntMap<UnitWrapState> unitWraps = new IntMap<>();
    private static final IntSeq removeKeys = new IntSeq();
    private static int infectedCount = 0;

    // Music, Heartbeat (0.3s -> 1.2s), and Screen Flash (0.9s -> 2.4s) on 2:50.5 track.
    private static final float SONG_LENGTH_SEC = 170.5f;
    private static final float BEAT_PERIOD_SEC = 2.4f;
    private static final float HEART_START_SEC = 0.3f;
    private static final float HEART_DURATION_SEC = 0.9f; // 0.3s to 1.2s
    private static final float FLASH_START_SEC = 0.9f;
    private static final float FLASH_DURATION_SEC = 1.5f; // 0.9s to 2.4s
    private static final float WARN_RANGE = 240f;

    public static Sound spreadTheme;
    public static final TextureRegion[] wrapSprites = new TextureRegion[4];

    public static float currentFlashAlpha = 0f;
    public static float heartBeatAlpha = 0f;

    private static float songTimer = 0f;
    private static boolean wasAudible = false;
    private static float floorTickTimer = 0f;
    private static float unitTickTimer = 0f;
    private static float spawnSoundCooldown = 0f;

    // 5-box UI SPREAD cascade state
    private static final int CASCADE_COUNT = 5;
    private static final float CASCADE_STEP_SEC = 0.08f;
    private static final float CASCADE_LIFETIME_SEC = 1.2f;
    private static final float[] cascadeOffX = new float[CASCADE_COUNT];
    private static final float[] cascadeOffY = new float[CASCADE_COUNT];
    private static float cascadeTimer = -1f;
    private static Building lastDisplayTree = null;
    private static Building currentDisplayTree = null;

    public static class FloorState {
        public boolean infected;
        public Block oldOverlay;
        public float corruption; // 0.0 -> 0.45 dark red, 0.45 -> 1.0 pure black
        public float healTimer;
        public float cooldown;
        public int variant;
    }

    public static class BuildingWrapState {
        public Building build;
        public float progress; // 0..4 (Stage 1..4)
        public float decayDelay;
    }

    public static class UnitWrapState {
        public Unit unit;
        public int[] order = {0, 1, 2, 3};
        public int stageCount = 1; // 1..4 sprites shown
        public float decayTimer = 0f;
    }

    public static void init() {
        Events.on(WorldLoadEvent.class, e -> resetWorldState());

        Events.on(ClientLoadEvent.class, e -> {
            try {
                if (Vars.tree.resolve("sounds/spread-theme.ogg").exists()) {
                    spreadTheme = Vars.tree.loadSound("spread-theme");
                }
            } catch (Throwable err) {
                Log.err("Failed to load spread-theme.ogg", err);
            }

            for (int i = 0; i < 4; i++) {
                String shortName = "spread-wrap" + (i + 1);
                TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
                wrapSprites[i] = r.found() ? r : Core.atlas.find(shortName);
            }

            // UI overlay ONLY for the 5-box SPREAD cascade on the UI!
            if (Vars.ui != null && Vars.ui.hudGroup != null) {
                Element cascadeLayer = new Element() {
                    @Override
                    public void draw() {
                        if (!Vars.state.isGame()) return;
                        drawCascadeOnUI(width, height);
                        Draw.reset();
                    }
                };
                cascadeLayer.setFillParent(true);
                cascadeLayer.touchable = Touchable.disabled;
                Vars.ui.hudGroup.addChild(cascadeLayer);
            }
        });

        Events.run(Trigger.update, () -> {
            if (!Vars.state.isGame() || Vars.state.isPaused()) {
                currentFlashAlpha = 0f;
                return;
            }

            if (spawnSoundCooldown > 0f) {
                spawnSoundCooldown -= Time.delta / 60f;
            }

            // Runs across the ENTIRE map even off-screen!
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
                updateUnitsAndBlackTiles(elapsedSec);
            }

            if (Vars.headless) return;

            updateMainTreeAudioAndFlash();
            updateCascade();
        });

        // Draw dynamic Dark-Red -> Black ground, breathing root tiles, and building wraps.
        Events.run(Trigger.draw, () -> {
            if (Vars.headless || !Vars.state.isGame()) return;
            drawVisibleInfectedFloors();
            drawBuildingWraps();
            Draw.reset();
        });

        // Draw darkish-red screen flash over the world cleanly.
        Events.run(Trigger.drawOver, () -> {
            if (Vars.headless || !Vars.state.isGame() || currentFlashAlpha <= 0.005f) return;

            Draw.color(0.26f, 0.02f, 0.02f, currentFlashAlpha);
            Fill.rect(Core.camera.position.x, Core.camera.position.y, Core.camera.width + 16f, Core.camera.height + 16f);
            Draw.reset();
        });
    }

    private static void resetWorldState() {
        normalTrees.clear();
        mainTrees.clear();
        floorStates.clear();
        buildingWraps.clear();
        unitWraps.clear();
        removeKeys.clear();
        infectedCount = 0;
        songTimer = 0f;
        currentFlashAlpha = 0f;
        heartBeatAlpha = 0f;
        wasAudible = false;
        floorTickTimer = 0f;
        unitTickTimer = 0f;
        spawnSoundCooldown = 0f;
        cascadeTimer = -1f;
        lastDisplayTree = null;
        currentDisplayTree = null;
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
            Effect.shake(isMain ? 5f : 1.6f, isMain ? 16f : 7f, wx, wy);
        }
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

            // Heartbeat: 0.3s to 1.2s
            float hb = 0f;
            if (beatPhase >= HEART_START_SEC && beatPhase <= HEART_START_SEC + HEART_DURATION_SEC) {
                float ht = (beatPhase - HEART_START_SEC) / HEART_DURATION_SEC;
                hb = 1f - Mathf.clamp(ht, 0f, 1f);
            }
            heartBeatAlpha = hb;

            // Screen Flash: 0.9s to 2.4s (stays 1.5s)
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

    public static void notifyDisplayOpened(Building tree) {
        currentDisplayTree = tree;
    }

    private static void updateCascade() {
        if (cascadeTimer >= 0f) {
            cascadeTimer += Time.delta / 60f;
            if (cascadeTimer >= CASCADE_LIFETIME_SEC) {
                cascadeTimer = -1f;
            }
        }

        Building hovered = currentDisplayTree;
        currentDisplayTree = null;

        if (hovered == null) {
            Tile mouseTile = Vars.world.tileWorld(Core.input.mouseWorldX(), Core.input.mouseWorldY());
            if (mouseTile != null && (mouseTile.build instanceof SpreadTreeBuild || mouseTile.build instanceof SpreadMainTreeBuild)) {
                hovered = mouseTile.build;
            }
        }

        if (hovered != null && hovered != lastDisplayTree) {
            triggerCascadeOnUI();
        }
        lastDisplayTree = hovered;
    }

    public static void triggerCascadeOnUI() {
        cascadeTimer = 0f;
        float baseAngle = Mathf.random(360f);
        float stepDist = Scl.scl(28f);
        for (int i = 0; i < CASCADE_COUNT; i++) {
            float angle = baseAngle + Mathf.range(28f);
            cascadeOffX[i] = Mathf.cosDeg(angle) * stepDist * i + Mathf.range(Scl.scl(6f));
            cascadeOffY[i] = Mathf.sinDeg(angle) * stepDist * i + Mathf.range(Scl.scl(6f));
        }
    }

    private static void drawCascadeOnUI(float screenW, float screenH) {
        if (cascadeTimer < 0f) return;

        // Anchor on the bottom-right info UI area (not under your finger!).
        float anchorX = screenW - Scl.scl(210f);
        float anchorY = Scl.scl(260f);

        float boxW = Scl.scl(108f);
        float boxH = Scl.scl(36f);
        float fadeStart = CASCADE_LIFETIME_SEC - 0.3f;
        float alpha = cascadeTimer > fadeStart
            ? Mathf.clamp(1f - (cascadeTimer - fadeStart) / 0.3f, 0f, 1f)
            : 1f;

        float prevScaleX = Fonts.def.getScaleX();
        float prevScaleY = Fonts.def.getScaleY();
        Fonts.def.getData().setScale(Scl.scl(1.05f));

        for (int i = 0; i < CASCADE_COUNT; i++) {
            if (cascadeTimer < i * CASCADE_STEP_SEC) break;

            float bx = Mathf.clamp(anchorX + cascadeOffX[i], boxW * 0.6f, screenW - boxW * 0.6f);
            float by = Mathf.clamp(anchorY + cascadeOffY[i], boxH * 0.6f, screenH - boxH * 0.6f);

            Draw.color(1f, 1f, 1f, 0.95f * alpha);
            Fill.rect(bx, by, boxW, boxH);

            Draw.color(0.25f, 0.02f, 0.02f, 0.55f * alpha);
            Fill.rect(bx, by - boxH / 2f + 1f, boxW, 2f);

            Fonts.def.setColor(0.35f, 0.03f, 0.03f, alpha);
            Fonts.def.draw("SPREAD", bx, by + Fonts.def.getCapHeight() * 0.5f, 0f, Align.center, false);
        }

        Fonts.def.setColor(Color.white);
        Fonts.def.getData().setScale(prevScaleX, prevScaleY);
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

    public static boolean isFullyBlackTile(Tile tile) {
        if (tile == null) return false;
        FloorState st = floorStates.get(tile.pos());
        return st != null && st.infected && st.corruption >= 0.92f;
    }

    public static boolean infectTile(Tile tile, float initialCorruption, boolean playSound) {
        if (tile == null || tile.floor() == null || !tile.floor().placeableOn || tile.isDeep()) return false;
        if (infectedCount >= MAX_INFECTED_FLOORS) return false;

        int pos = tile.pos();
        FloorState st = floorStates.get(pos);
        if (st != null && st.cooldown > 0f) return false;

        if (st == null) {
            st = new FloorState();
            st.variant = Mathf.randomSeed(pos, 0, 2);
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
            if (playSound) {
                playSpawnFeedback(tile, false);
            }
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
                // Turns dark red -> black VERY FAST near trees!
                st.corruption = Math.min(1f, st.corruption + elapsedSec * 0.45f);
            } else {
                // Outer tiles still slowly darken, unless no tree keeps them alive -> heal.
                st.healTimer += elapsedSec;
                if (st.healTimer >= 3.2f) {
                    st.corruption -= elapsedSec * 0.35f;
                    if (st.corruption <= 0f) {
                        st.infected = false;
                        st.healTimer = 0f;
                        st.corruption = 0f;
                        st.cooldown = 30f; // 30s anti-spread cooldown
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
        int minX = Math.max(0, Mathf.floor((bounds.x - 16f) / 8f));
        int minY = Math.max(0, Mathf.floor((bounds.y - 16f) / 8f));
        int maxX = Math.min(Vars.world.width() - 1, Mathf.ceil((bounds.x + bounds.width + 16f) / 8f));
        int maxY = Math.min(Vars.world.height() - 1, Mathf.ceil((bounds.y + bounds.height + 16f) / 8f));

        TextureRegion[] variants = ModBlocks.spreadFloor != null ? ModBlocks.spreadFloor.variantRegions : null;

        // 1. Dark Red -> Fully Black floor tint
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

        // 2. Breathing roots on top
        if (variants != null && variants.length > 0) {
            Draw.z(Layer.floor + 0.6f);
            Draw.color();
            for (int tx = minX; tx <= maxX; tx++) {
                for (int ty = minY; ty <= maxY; ty++) {
                    Tile t = Vars.world.tile(tx, ty);
                    if (t == null) continue;
                    FloorState st = floorStates.get(t.pos());
                    if (st == null || !st.infected) continue;

                    TextureRegion reg = variants[st.variant % variants.length];
                    if (reg != null && reg.found()) {
                        float scale = breatheScale((tx * 31 + ty * 17) * 0.7f, 45f, 0.06f);
                        Draw.rect(reg, t.worldx(), t.worldy(), 8f * scale, 8f * scale);
                    }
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

            // Stage 1->3 slows down turrets/factories; Stage 4 stops them completely (0% speed)!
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
            // Randomize sprite order without repeating until all 4 are used!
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

    private static void updateUnitsAndBlackTiles(float elapsedSec) {
        for (Unit u : Groups.unit) {
            if (u == null || !u.isAdded() || u.dead || u.team == SPREAD_TEAM) continue;

            // Ground units stepping on fully black tiles take heavy damage + hidden debuff!
            if (u.isGrounded()) {
                Tile t = Vars.world.tileWorld(u.x, u.y);
                if (isFullyBlackTile(t)) {
                    u.damage(140f * elapsedSec);
                    UnitWrapState st = unitWraps.get(u.id);
                    int nextStage = st == null ? 1 : Math.min(4, st.stageCount + (Mathf.chance(0.45f) ? 1 : 0));
                    applyUnitCorruption(u, nextStage);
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

            // If unit escaped off the black ground/trees, wrap slowly decays!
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
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, 4.8f * 8f)) {
                return true;
            }
        }
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, 9.0f * 8f)) {
                return true;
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
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, minDst)) {
                return false;
            }
        }
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, (minTileGap + 3) * 8f)) {
                return false;
            }
        }
        return true;
    }

    public static boolean canEvolveMainTree(Tile center) {
        if (mainTrees.size >= MAX_MAIN_TREES) return false;
        if (center == null || center.block() == ModBlocks.spreadMainTree) return false;

        float wx = center.worldx();
        float wy = center.worldy();
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, 18f * 8f)) {
                return false;
            }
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
}
