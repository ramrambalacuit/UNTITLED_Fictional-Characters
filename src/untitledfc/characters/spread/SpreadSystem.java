package untitledfc.characters.spread;

import arc.Core;
import arc.Events;
import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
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
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.ui.Fonts;
import mindustry.world.Block;
import mindustry.world.Tile;
import untitledfc.characters.spread.SpreadMainTreeBlock.SpreadMainTreeBuild;
import untitledfc.characters.spread.SpreadTreeBlock.SpreadTreeBuild;
import untitledfc.content.ModBlocks;

public class SpreadSystem {
    // Hidden team separate from Player/Crux/Malis/Neoplasm -> enemy to everyone!
    public static final Team SPREAD_TEAM = Team.get(7);

    public static final int MAX_NORMAL_TREES = 500;
    public static final int MAX_MAIN_TREES = 5;
    public static final int MAX_INFECTED_FLOORS = 2200;

    public static final Seq<SpreadTreeBuild> normalTrees = new Seq<>();
    public static final Seq<SpreadMainTreeBuild> mainTrees = new Seq<>();

    private static final IntMap<FloorState> floorStates = new IntMap<>();
    private static final IntSeq removeKeys = new IntSeq();
    private static int infectedCount = 0;

    // Music & Flash timing: starts 0.9s, stays darkish-red 1.5s (until 2.4s), 2:50.5 track.
    private static final float SONG_LENGTH_SEC = 170.5f;
    private static final float BEAT_PERIOD_SEC = 2.4f;
    private static final float FLASH_START_SEC = 0.9f;
    private static final float FLASH_DURATION_SEC = 1.5f;
    private static final float WARN_RANGE = 240f;

    public static Sound spreadTheme;
    public static float currentFlashAlpha = 0f;
    public static float heartBeatAlpha = 0f; // Synced faint pulse for the Main Tree's heart

    private static float songTimer = 0f;
    private static boolean wasAudible = false;
    private static float floorTickTimer = 0f;

    // 5-box SPREAD cascade state
    private static final int CASCADE_COUNT = 5;
    private static final float CASCADE_STEP_SEC = 0.08f;
    private static final float CASCADE_LIFETIME_SEC = 1.15f;
    private static final float[] cascadeOffX = new float[CASCADE_COUNT];
    private static final float[] cascadeOffY = new float[CASCADE_COUNT];
    private static float cascadeTimer = -1f;
    private static float cascadeOriginWorldX = 0f;
    private static float cascadeOriginWorldY = 0f;
    private static Building lastHoveredTree = null;

    public static class FloorState {
        public boolean infected;
        public Block oldOverlay;
        public float healTimer;
        public float cooldown;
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

            // Add a click-through HUD layer for the red flash + 5-box SPREAD cascade.
            if (Vars.ui != null && Vars.ui.hudGroup != null) {
                Element overlay = new Element() {
                    @Override
                    public void draw() {
                        if (!Vars.state.isGame()) return;

                        if (currentFlashAlpha > 0.005f) {
                            Draw.color(0.26f, 0.02f, 0.02f, currentFlashAlpha);
                            Fill.rect(x + width / 2f, y + height / 2f, width, height);
                        }

                        drawCascade();
                        Draw.reset();
                    }
                };
                overlay.setFillParent(true);
                overlay.touchable = Touchable.disabled;
                Vars.ui.hudGroup.addChild(overlay);
            }
        });

        Events.run(Trigger.update, () -> {
            if (!Vars.state.isGame() || Vars.state.isPaused()) {
                currentFlashAlpha = 0f;
                return;
            }

            // 1. Update floor healing & 30s anti-spread cooldown (runs twice per second).
            floorTickTimer += Time.delta;
            if (floorTickTimer >= 30f) {
                float elapsedSec = floorTickTimer / 60f;
                floorTickTimer = 0f;
                updateFloors(elapsedSec);
            }

            if (Vars.headless) return;

            // 2. Main-Tree-only music + 1.5s darkish-red flash + synced heartbeat.
            updateMainTreeAudioAndFlash();

            // 3. Hover/selection cascade trigger + timer.
            updateCascade();
        });
    }

    private static void resetWorldState() {
        normalTrees.clear();
        mainTrees.clear();
        floorStates.clear();
        removeKeys.clear();
        infectedCount = 0;
        songTimer = 0f;
        currentFlashAlpha = 0f;
        heartBeatAlpha = 0f;
        wasAudible = false;
        floorTickTimer = 0f;
        cascadeTimer = -1f;
        lastHoveredTree = null;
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

            float pulse = 0f;
            if (beatPhase >= FLASH_START_SEC) {
                float t = (beatPhase - FLASH_START_SEC) / FLASH_DURATION_SEC;
                // Holds darkish-red strongly at start, then fades smoothly back on by 2.4s.
                pulse = 1f - Mathf.pow(Mathf.clamp(t, 0f, 1f), 1.6f);
            }

            currentFlashAlpha = pulse * maxProx * 0.78f;
            heartBeatAlpha = pulse;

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

    private static void updateCascade() {
        if (cascadeTimer >= 0f) {
            cascadeTimer += Time.delta / 60f;
            if (cascadeTimer >= CASCADE_LIFETIME_SEC) {
                cascadeTimer = -1f;
            }
        }

        // Trigger on mouse/pointer hover OR tapping a SPREAD tree.
        Building hovered = null;
        if (Vars.control != null && Vars.control.input != null) {
            if (Vars.control.input.selectedBlock() instanceof SpreadTreeBuild ||
                Vars.control.input.selectedBlock() instanceof SpreadMainTreeBuild) {
                hovered = Vars.control.input.selectedBlock();
            }
        }

        if (hovered == null) {
            Tmp.v1.set(Core.input.mouseWorldX(), Core.input.mouseWorldY());
            Tile mouseTile = Vars.world.tileWorld(Tmp.v1.x, Tmp.v1.y);
            if (mouseTile != null && (mouseTile.build instanceof SpreadTreeBuild || mouseTile.build instanceof SpreadMainTreeBuild)) {
                hovered = mouseTile.build;
            }
        }

        if (hovered != null && hovered != lastHoveredTree) {
            triggerCascade(hovered.x, hovered.y);
        }
        lastHoveredTree = hovered;
    }

    public static void triggerCascade(float worldX, float worldY) {
        cascadeOriginWorldX = worldX;
        cascadeOriginWorldY = worldY;
        cascadeTimer = 0f;

        // Pick a random direction angle per cascade, fanning 5 boxes smoothly outward.
        float baseAngle = Mathf.random(360f);
        float stepDist = Scl.scl(28f);
        for (int i = 0; i < CASCADE_COUNT; i++) {
            float angle = baseAngle + Mathf.range(24f);
            cascadeOffX[i] = Mathf.cosDeg(angle) * stepDist * i + Mathf.range(Scl.scl(6f));
            cascadeOffY[i] = Mathf.sinDeg(angle) * stepDist * i + Mathf.range(Scl.scl(6f));
        }
    }

    private static void drawCascade() {
        if (cascadeTimer < 0f) return;

        Tmp.v1.set(cascadeOriginWorldX, cascadeOriginWorldY);
        Core.camera.project(Tmp.v1);
        float originX = Tmp.v1.x;
        float originY = Tmp.v1.y;

        float boxW = Scl.scl(108f);
        float boxH = Scl.scl(38f);
        float fadeStart = CASCADE_LIFETIME_SEC - 0.3f;
        float alpha = cascadeTimer > fadeStart
            ? Mathf.clamp(1f - (cascadeTimer - fadeStart) / 0.3f, 0f, 1f)
            : 1f;

        float prevScaleX = Fonts.def.getScaleX();
        float prevScaleY = Fonts.def.getScaleY();
        Fonts.def.getData().setScale(Scl.scl(1.1f));

        for (int i = 0; i < CASCADE_COUNT; i++) {
            float appearTime = i * CASCADE_STEP_SEC;
            if (cascadeTimer < appearTime) break;

            float bx = originX + cascadeOffX[i];
            float by = originY + cascadeOffY[i];

            Draw.color(1f, 1f, 1f, 0.94f * alpha);
            Fill.rect(bx, by, boxW, boxH);

            Draw.color(0.25f, 0.02f, 0.02f, 0.5f * alpha);
            Fill.rect(bx, by - boxH / 2f + 1f, boxW, 2f);

            Fonts.def.setColor(0.32f, 0.03f, 0.03f, alpha);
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

    public static void infectTile(Tile tile) {
        if (tile == null || tile.floor() == null || !tile.floor().placeableOn || tile.isDeep()) return;
        if (infectedCount >= MAX_INFECTED_FLOORS) return;

        int pos = tile.pos();
        FloorState st = floorStates.get(pos);
        if (st != null && st.cooldown > 0f) return;

        if (st == null) {
            st = new FloorState();
            floorStates.put(pos, st);
        }

        if (!st.infected) {
            st.infected = true;
            st.healTimer = 0f;
            st.oldOverlay = tile.overlay() == ModBlocks.spreadFloor ? Blocks.air : tile.overlay();
            infectedCount++;
            if (!Vars.net.client()) {
                tile.setOverlay(ModBlocks.spreadFloor);
            }
        } else {
            st.healTimer = 0f;
        }
    }

    public static void infectRadius(Tile center, int radius) {
        if (center == null) return;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                if (dx * dx + dy * dy > radius * radius) continue;
                Tile t = Vars.world.tile(center.x + dx, center.y + dy);
                if (t != null && Mathf.chance(0.85f)) {
                    infectTile(t);
                }
            }
        }
    }

    private static void updateFloors(float elapsedSec) {
        if (floorStates.isEmpty()) return;
        removeKeys.clear();

        for (IntMap.Entry<FloorState> entry : floorStates.entries()) {
            int pos = entry.key;
            FloorState st = entry.value;

            if (!st.infected) {
                st.cooldown -= elapsedSec;
                if (st.cooldown <= 0f) {
                    removeKeys.add(pos);
                }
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
            } else {
                // No living tree nearby -> slowly turns back to original floor tile.
                st.healTimer += elapsedSec;
                if (st.healTimer >= 3.5f) {
                    st.infected = false;
                    st.healTimer = 0f;
                    st.cooldown = 30f; // 30-second anti-spread cooldown
                    infectedCount = Math.max(0, infectedCount - 1);

                    if (!Vars.net.client()) {
                        if (st.oldOverlay != null && st.oldOverlay != Blocks.air) {
                            tile.setOverlay(st.oldOverlay);
                        } else {
                            tile.clearOverlay();
                        }
                    }
                }
            }
        }

        for (int i = 0; i < removeKeys.size; i++) {
            floorStates.remove(removeKeys.get(i));
        }
    }

    private static boolean hasLivingTreeNear(Tile tile) {
        float wx = tile.worldx();
        float wy = tile.worldy();

        for (int i = 0; i < normalTrees.size; i++) {
            SpreadTreeBuild t = normalTrees.get(i);
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, 4.5f * 8f)) {
                return true;
            }
        }
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, 8.5f * 8f)) {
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

        // Main Trees must be at least 18 tiles apart from each other.
        float wx = center.worldx();
        float wy = center.worldy();
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, 18f * 8f)) {
                return false;
            }
        }

        // Needs a big enough infected open area (no enemy/solid non-spread blocks in 5x5).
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
