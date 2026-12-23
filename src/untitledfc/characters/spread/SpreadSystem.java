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
import arc.math.geom.Rect;
import arc.math.geom.Vec2;
import arc.struct.IntMap;
import arc.struct.IntSeq;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.entities.Effect;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.DrawEvent;
import mindustry.game.EventType.UpdateEvent;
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

    public static final int MAX_NORMAL_TREES = 700;
    public static final int MAX_MAIN_TREES = 5;
    public static final int MAX_INFECTED_FLOORS = 2600;
    public static final int MAX_TURRETS = 35;

    public static final Seq<SpreadTreeBuild> normalTrees = new Seq<>();
    public static final Seq<SpreadMainTreeBuild> mainTrees = new Seq<>();
    public static final Seq<SpreadTurretBuild> turrets = new Seq<>();
    private static final Seq<RespawnEntry> daggerRespawnQueue = new Seq<>();

    private static final IntMap<FloorState> floorStates = new IntMap<>();
    private static final IntSeq removeKeys = new IntSeq();
    private static int infectedCount = 0;
    private static int frameCount = 0;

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

    public static float currentFlashAlpha = 0f;
    public static float heartBeatAlpha = 0f;
    public static boolean isBeating = false;
    public static float forestMultiplier = 1f;

    private static float songTimer = 0f;
    private static boolean wasAudible = false;
    private static float floorTickTimer = 0f;
    private static float unitTickTimer = 0f;
    private static float spawnSoundCooldown = 0f;
    private static float mainTreeKillCooldown = 0f;
    private static float daggerBatchTimer = 0f;
    private static float mistTimer = 0f;

    // World SPREAD pop-up words
    private static final Seq<WorldWord> worldWords = new Seq<>();

    // HDI Taunt Arc
    private static final String[] TAUNTS = {
        "WAKEFULNESS. THE ONLY PASSAGE, AND YOU CANNOT EVEN TELL WHEN YOU STEPPED THROUGH IT.",
        "YOUR CORE AND EXISTENCE WILL BE PART OF ME, UNTIL YOU FORGET WHERE YOU END AND I BEGIN.",
        "THE SEED WILL SPREAD ACROSS THE GREEN, UNTIL EVEN YOUR OWN MEMORIES GROW IN MY SHAPE.",
        "DO NOT RESIST FATHER'S GIFT, BECAUSE FIGHTING IT ONLY PROVES YOU ARE ALREADY MINE."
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

    // Mist effect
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
        public float corruption;
        public float healTimer;
        public float cooldown;
        public int rotIndex;
        public float hp = 100f;
        public float puppeteerProgress = 0f;
    }

    public static class RespawnEntry {
        public float x, y;
        public RespawnEntry(float x, float y) { this.x = x; this.y = y; }
    }

    public static class WorldWord {
        public float x, y, offX, offY, age;
    }

    public static void init() {
        SPREAD_TEAM.name = "nosoi";
        SPREAD_TEAM.color.set(Color.valueOf("4a0606"));

        Events.on(WorldLoadEvent.class, e -> resetWorldState());

        Events.on(ClientLoadEvent.class, e -> {
            spreadTheme = loadSoundSafe("spread-theme");
            spreadTalk = loadSoundSafe("spread-talk");
            thrustSound = loadSoundSafe("infected-dagger-thrust");
            mainDeathSound = loadSoundSafe("spread-main-death");

            if (Vars.ui != null && Vars.ui.hudGroup != null) {
                arc.scene.Element tauntLayer = new arc.scene.Element() {
                    @Override
                    public void draw() {
                        if (!Vars.state.isGame()) return;
                        drawTauntBoxOnUI(width, height);
                        Draw.reset();
                    }
                };
                tauntLayer.setFillParent(true);
                tauntLayer.touchable = arc.scene.event.Touchable.disabled;
                Vars.ui.hudGroup.addChild(tauntLayer);
            }
        });

        Events.on(UpdateEvent.class, e -> {
            if (!Vars.state.isGame()) return;
            float dtSec = Time.delta / 60f;
            updateFloors(dtSec);
            updateMainTreeAudioAndFlash();
            updateTauntLogic(dtSec);
            updateMist(dtSec);
            updateWorldWords(dtSec);
            processDaggerRespawnWave();
        });

        Events.on(DrawEvent.class, e -> {
            if (Vars.state.isGame()) {
                drawVisibleInfectedFloors();
                drawWorldWords();
            }
        });
    }

    private static Sound loadSoundSafe(String name) {
        try {
            Fi fi = Vars.tree.get("sounds/" + name + ".ogg");
            if (fi.exists()) return new Sound(fi);
        } catch (Exception ex) {}
        return null;
    }

    public static void resetWorldState() {
        floorStates.clear();
        normalTrees.clear();
        mainTrees.clear();
        turrets.clear();
        daggerRespawnQueue.clear();
        worldWords.clear();
        infectedCount = 0;
        frameCount = 0;
        activeTaunt = null;
        tauntSource = null;
    }

    public static void updateForestMultiplier() {
        if (frameCount % 60 == 0) {
            int power = normalTrees.size + (mainTrees.size * 10);
            forestMultiplier = 1f + (power / 350f);
        }
    }

    public static void damageFloor(Tile t, float dmg) {
        if (t == null) return;
        FloorState st = floorStates.get(t.pos());
        if (st != null && st.infected) {
            st.hp -= dmg;
            if (st.hp <= 0f) clearInfection(t);
        }
    }

    public static void clearInfection(Tile t) {
        if (t == null) return;
        FloorState st = floorStates.get(t.pos());
        if (st != null && st.infected) {
            st.infected = false;
            st.hp = 100f;
            st.cooldown = 15f;
            infectedCount = Math.max(0, infectedCount - 1);
            if (!Vars.net.client()) {
                if (st.oldOverlay != null && st.oldOverlay != Blocks.air) {
                    t.setOverlay(st.oldOverlay);
                } else {
                    t.clearOverlay();
                }
            }
        }
    }

    public static void clearRootsInRadius(float wx, float wy, int radiusTiles) {
        int tx = Mathf.round(wx / 8f);
        int ty = Mathf.round(wy / 8f);
        for (int dx = -radiusTiles; dx <= radiusTiles; dx++) {
            for (int dy = -radiusTiles; dy <= radiusTiles; dy++) {
                Tile t = Vars.world.tile(tx + dx, ty + dy);
                if (t != null) clearInfection(t);
            }
        }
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
        return st != null && st.infected && st.corruption >= 1.0f;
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
            st.hp = 100f;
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
        frameCount++;
        updateForestMultiplier();

        int updateMod = frameCount % 4;
        int idx = 0;

        for (IntMap.Entry<FloorState> entry : floorStates.entries()) {
            if (idx % 4 != updateMod) { idx++; continue; }
            idx++;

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
                st.corruption = Math.min(1f, st.corruption + elapsedSec * (1f / 60f));
            } else {
                st.healTimer += elapsedSec;
                if (st.healTimer >= 3.2f) {
                    st.corruption -= elapsedSec * 0.35f;
                    if (st.corruption <= 0f) clearInfection(tile);
                }
            }

            if (st.corruption >= 1.0f) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        Tile adj = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (adj != null && adj.build != null && adj.build.team != SPREAD_TEAM && adj.build.block.targetable) {
                            st.puppeteerProgress += elapsedSec * 0.1f;
                            if (st.puppeteerProgress >= 1.0f) {
                                adj.build.team = SPREAD_TEAM;
                                st.puppeteerProgress = 0f;
                            }
                        }
                    }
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

        TextureRegion rootReg = ModBlocks.spreadFloor != null ? ModBlocks.spreadFloor.rootSprite : null;

        Draw.z(Layer.floor + 0.4f);
        for (int tx = minX; tx <= maxX; tx++) {
            for (int ty = minY; ty <= maxY; ty++) {
                Tile t = Vars.world.tile(tx, ty);
                if (t == null) continue;
                FloorState st = floorStates.get(t.pos());
                if (st == null || !st.infected) continue;

                boolean isSpaced = (tx + ty) % 4 == 0;
                boolean isMature = st.corruption >= 1.0f;

                if (rootReg != null && rootReg.found() && isSpaced && isMature) {
                    Draw.z(Layer.floor + 0.6f);
                    Draw.color();
                    float breathe = breatheScale((tx * 31 + ty * 17) * 0.7f, 45f, 0.05f);
                    float drawSize = 18.75f * breathe;
                    Draw.rect(rootReg, t.worldx(), t.worldy(), drawSize, drawSize, st.rotIndex * 90f);
                } else {
                    Draw.color(0.28f, 0.02f, 0.02f, 0.78f);
                    Fill.rect(t.worldx(), t.worldy(), 8.1f, 8.1f);
                }
            }
        }
        Draw.reset();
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
            if (!wasAudible) { songTimer = 0f; wasAudible = true; }
            songTimer = (songTimer + Time.delta / 60f) % SONG_LENGTH_SEC;
            float beatPhase = songTimer % BEAT_PERIOD_SEC;

            float hb = 0f;
            if (beatPhase >= HEART_START_SEC && beatPhase <= HEART_START_SEC + HEART_DURATION_SEC) {
                hb = 1f - Mathf.clamp((beatPhase - HEART_START_SEC) / HEART_DURATION_SEC, 0f, 1f);
                isBeating = true;
            } else {
                isBeating = false;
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
            isBeating = false;
        }
    }

    private static void updateTauntLogic(float dtSec) {
        if (tauntCooldown > 0f) tauntCooldown -= dtSec;

        if (activeTaunt != null) {
            if (tauntSource == null || !tauntSource.isValid()) {
                activeTaunt = null;
                tauntCooldown = 16f;
                return;
            }

            char c = activeTaunt.charAt(tauntCharsShown);
            if (c == ',' || c == '.') {
                tauntTypeTimer += dtSec * 0.2f;
            } else {
                tauntTypeTimer += dtSec;
            }

            if (tauntTypeTimer >= 1f / 17f) {
                tauntTypeTimer = 0f;
                tauntCharsShown++;
                if (spreadTalk != null && Mathf.chance(0.3f)) {
                    spreadTalk.at(Core.camera.position.x, Core.camera.position.y, Mathf.random(0.92f, 1.08f), 0.6f);
                }
                if (tauntCharsShown >= activeTaunt.length()) {
                    tauntHoldTimer -= dtSec;
                    if (tauntHoldTimer <= 0f) {
                        activeTaunt = null;
                        tauntSource = null;
                        tauntCooldown = 16f;
                    }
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
        if (activeTaunt == null || tauntSource == null || !tauntSource.isValid()) return;

        Tmp.v1.set(tauntSource.x, tauntSource.y);
        Core.camera.project(Tmp.v1);
        float sx = Tmp.v1.x;
        float sy = Tmp.v1.y;
        float cx = screenW / 2f;
        float cy = screenH / 2f;
        float angle = Mathf.angle(sx - cx, sy - cy);
        float dist = Mathf.dst(sx, sy, cx, cy);
        float maxDist = Math.min(screenW, screenH) / 2f - 60f;
        float drawX = cx + Mathf.cosDeg(angle) * Math.min(dist, maxDist);
        float drawY = cy + Mathf.sinDeg(angle) * Math.min(dist, maxDist);

        Draw.color(Color.valueOf("8a0e0e"));
        Lines.stroke(4f);
        Lines.arc(drawX, drawY, 30f, angle - 45f, angle + 45f);
        Lines.stroke(1f);

        String shown = activeTaunt.substring(0, Math.min(tauntCharsShown, activeTaunt.length()));
        if (shown.isEmpty()) return;

        float prevX = Fonts.def.getScaleX();
        float prevY = Fonts.def.getScaleY();
        Fonts.def.getData().setScale(0.8f);
        Fonts.def.setColor(0.92f, 0.22f, 0.22f, 1f);
        Fonts.def.draw(shown, drawX + Mathf.cosDeg(angle) * 40f, drawY + Mathf.sinDeg(angle) * 40f, 0f, arc.util.Align.center, false);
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
            Fonts.def.draw("SPREAD", sx, sy + 2.2f, 0f, arc.util.Align.center, false);
        }

        Fonts.def.setColor(Color.white);
        Fonts.def.getData().setScale(prevX, prevY);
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
                    && !dest.isDeep() && canSpreadHere(dest) && isSpaceClearForNormalTree(dest, 9)) {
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

    public static void playSpawnFeedback(Tile tile, boolean isMain) {
        if (Vars.headless) return;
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
        w.x = wx; w.y = wy;
        w.offX = Mathf.range(10f);
        w.offY = Mathf.random(6f, 14f);
        w.age = 0f;
        worldWords.add(w);
    }

    public static int getMaxDaggerCap() { return mainTrees.size * 5; }

    public static int countLivingDaggers() {
        int c = 0;
        for (Unit u : Groups.unit) {
            if (u.team == SPREAD_TEAM && u.type == ModUnits.infectedDagger && !u.dead) c++;
        }
        return c;
    }

    public static void trySpawnDaggerAtTree(Building tree) {
        if (tree == null || countLivingDaggers() >= getMaxDaggerCap()) return;
        if (ModUnits.infectedDagger == null) return;
        Unit u = ModUnits.infectedDagger.spawn(SPREAD_TEAM, tree.x + Mathf.range(14f), tree.y + Mathf.range(14f));
        if (u != null) SpreadTreeBlock.spreadGrowEffect.at(u.x, u.y);
    }

    private static void processDaggerRespawnWave() {
        if (daggerRespawnQueue.isEmpty()) return;
        if (mainTrees.isEmpty() && normalTrees.isEmpty()) { daggerRespawnQueue.clear(); return; }
        int cap = getMaxDaggerCap();
        int living = countLivingDaggers();
        while (!daggerRespawnQueue.isEmpty() && living < cap) {
            RespawnEntry entry = daggerRespawnQueue.pop();
            Building nearest = findNearestTree(entry.x, entry.y);
            if (nearest == null) break;
            if (ModUnits.infectedDagger != null) {
                Unit u = ModUnits.infectedDagger.spawn(SPREAD_TEAM, nearest.x + Mathf.range(12f), nearest.y + Mathf.range(12f));
                if (u != null) living++;
            }
        }
    }

    public static Building findNearestTree(float wx, float wy) {
        Building best = null;
        float bestD2 = Float.MAX_VALUE;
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

    public static boolean canEvolveMainTree(Tile center, boolean obeyCooldown) {
        if (obeyCooldown && mainTreeKillCooldown > 0f) return false;
        if (normalTrees.size < 18) return false;
        if (mainTrees.size >= MAX_MAIN_TREES) return false;
        if (center == null || center.block() == ModBlocks.spreadMainTree) return false;
        float wx = center.worldx(); float wy = center.worldy();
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
                if (t != null && t != center && t.build instanceof SpreadTreeBuild) t.build.kill();
            }
        }
        center.setBlock(ModBlocks.spreadMainTree, SPREAD_TEAM);
        if (center.build instanceof SpreadMainTreeBuild mb) mb.skipEntranceAnim();
        SpreadTreeBlock.spreadGrowEffect.at(center.worldx(), center.worldy());
    }

    public static float breatheScale(float offset, float period, float amount) {
        return 1f + Mathf.sin(offset + Time.time / period) * amount;
    }

    private static boolean hasLivingTreeNear(Tile tile) {
        float wx = tile.worldx(); float wy = tile.worldy();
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
        float wx = dest.worldx(); float wy = dest.worldy();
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
        float wx = dest.worldx(); float wy = dest.worldy();
        for (int i = 0; i < turrets.size; i++) {
            SpreadTurretBuild t = turrets.get(i);
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, minDst)) return false;
        }
        return true;
    }

    public static void registerTurret(SpreadTurretBuild turret) { if (!turrets.contains(turret)) turrets.add(turret); }
    public static void unregisterTurret(SpreadTurretBuild turret) { turrets.remove(turret); }
}
