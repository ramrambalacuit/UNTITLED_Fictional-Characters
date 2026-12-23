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
import arc.struct.IntMap;
import arc.struct.IntSeq;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.entities.Effect;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.world.Block;
import mindustry.world.Tile;
import untitledfc.content.ModBlocks;
import untitledfc.content.ModStatuses;
import untitledfc.content.ModUnits;

public class SpreadSystem {
    // Custom Nosoi Team
    public static final Team SPREAD_TEAM = Team.get(7);

    public static final int MAX_NORMAL_TREES = 700;
    public static final int MAX_MAIN_TREES = 5;
    public static final int MAX_INFECTED_FLOORS = 2600;
    public static final int MAX_TURRETS = 35;

    public static final Seq<SpreadTreeBlock.SpreadTreeBuild> normalTrees = new Seq<>();
    public static final Seq<SpreadMainTreeBlock.SpreadMainTreeBuild> mainTrees = new Seq<>();
    public static final Seq<SpreadTurretBlock.SpreadTurretBuild> turrets = new Seq<>();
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
    public static boolean isBeating = false; // NEW: Heartbeat spread flag
    public static float forestMultiplier = 1f; // NEW: Scaling damage

    private static float songTimer = 0f;
    private static boolean wasAudible = false;
    private static float mainTreeKillCooldown = 0f;

    // Taunt HDI Arc Data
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

    public static class FloorState {
        public boolean infected;
        public Block oldOverlay;
        public float corruption; // 0 to 1 (1 = 60s mature)
        public float healTimer;
        public float cooldown;
        public int rotIndex;
        public float hp = 100f; // NEW: Root HP
        public float puppeteerProgress = 0f; // NEW: For infecting walls
    }

    public static class RespawnEntry {
        public float x, y;
        public RespawnEntry(float x, float y) { this.x = x; this.y = y; }
    }

    public static void init() {
        // Configure custom team
        SPREAD_TEAM.name = "nosoi";
        SPREAD_TEAM.color.set(Color.valueOf("4a0606"));
        SPREAD_TEAM.data().active = true; // Keep alive as long as buildings/units exist

        Events.on(WorldLoadEvent.class, e -> resetWorldState());

        // Load sounds
        spreadTheme = loadSoundSafe("spread-theme");
        spreadTalk = loadSoundSafe("spread-talk");
        thrustSound = loadSoundSafe("infected-dagger-thrust");
        mainDeathSound = loadSoundSafe("spread-main-death");
    }

    private static Sound loadSoundSafe(String name) {
        try {
            Sound s = Core.app.getAudio("sounds/" + name);
            return s;
        } catch (Exception e) { return null; }
    }

    public static void resetWorldState() {
        floorStates.clear();
        normalTrees.clear();
        mainTrees.clear();
        turrets.clear();
        daggerRespawnQueue.clear();
        infectedCount = 0;
        frameCount = 0;
    }

    // --- SCALING DAMAGE ---
    public static void updateForestMultiplier() {
        if (frameCount % 60 == 0) {
            int power = normalTrees.size + (mainTrees.size * 10);
            forestMultiplier = 1f + (power / 350f);
        }
    }

    // --- ROOT HP & PUPPETEER ---
    public static void damageFloor(Tile t, float dmg) {
        if (t == null) return;
        FloorState st = floorStates.get(t.pos());
        if (st != null && st.infected) {
            st.hp -= dmg;
            if (st.hp <= 0f) {
                clearInfection(t);
            }
        }
    }

    public static void clearInfection(Tile t) {
        if (t == null) return;
        FloorState st = floorStates.get(t.pos());
        if (st != null && st.infected) {
            st.infected = false;
            st.hp = 100f;
            st.cooldown = 15f; // 15s lock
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

    // --- SPREADING LOGIC ---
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
        return st != null && st.infected && st.corruption >= 1.0f; // 60s mature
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
        } else {
            st.healTimer = 0f;
            st.corruption = Math.max(st.corruption, initialCorruption);
        }
        return newlyInfected;
    }

    // Optimized: Only update 1/4 of floors per frame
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
                // Grow to mature over 60 seconds
                st.corruption = Math.min(1f, st.corruption + elapsedSec * (1f / 60f));
            } else {
                st.healTimer += elapsedSec;
                if (st.healTimer >= 3.2f) {
                    st.corruption -= elapsedSec * 0.35f;
                    if (st.corruption <= 0f) clearInfection(tile);
                }
            }

            // Puppeteer: Infect adjacent walls
            if (st.corruption >= 1.0f) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        Tile adj = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (adj != null && adj.build != null && adj.build.team != SPREAD_TEAM && adj.build.block.targetable) {
                            st.puppeteerProgress += elapsedSec * 0.1f; // Takes ~10s to infect
                            if (st.puppeteerProgress >= 1.0f) {
                                adj.build.team = SPREAD_TEAM;
                                st.puppeteerProgress = 0f;
                                // Spawn small trees on the infected building
                                for(int i=0; i<Mathf.random(1, 3); i++) {
                                    // Logic to spawn small tree visual would go here
                                }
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

    // --- DRAWING ---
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

                // Anti-stacking: Only draw 75x75 if spaced out AND mature
                boolean isSpaced = (tx + ty) % 4 == 0;
                boolean isMature = st.corruption >= 1.0f;

                if (rootReg != null && rootReg.found() && isSpaced && isMature) {
                    Draw.z(Layer.floor + 0.6f);
                    Draw.color();
                    float breathe = breatheScale((tx * 31 + ty * 17) * 0.7f, 45f, 0.05f);
                    float drawSize = 18.75f * breathe; // 75px
                    Draw.rect(rootReg, t.worldx(), t.worldy(), drawSize, drawSize, st.rotIndex * 90f);
                } else {
                    // Draw 32x32 base color
                    Draw.color(0.28f, 0.02f, 0.02f, 0.78f);
                    Fill.rect(t.worldx(), t.worldy(), 8.1f, 8.1f);
                }
            }
        }
        Draw.reset();
    }

    // --- AUDIO & HEARTBEAT ---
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
            SpreadMainTreeBlock.SpreadMainTreeBuild main = mainTrees.get(i);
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
                isBeating = true; // SPREAD ONLY ON BEAT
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

    // --- TAUNT HDI ARC ---
    private static void updateTauntLogic(float dtSec) {
        if (tauntCooldown > 0f) tauntCooldown -= dtSec;

        if (activeTaunt != null) {
            char c = activeTaunt.charAt(tauntCharsShown);
            if (c == ',' || c == '.') {
                // Pause logic handled by not incrementing timer briefly
                tauntTypeTimer += dtSec * 0.2f; // Slow down at punctuation
            } else {
                tauntTypeTimer += dtSec;
            }

            if (tauntTypeTimer >= 1f / 17f) {
                tauntTypeTimer = 0f;
                tauntCharsShown++;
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

        SpreadMainTreeBlock.SpreadMainTreeBuild nearestMain = null;
        float bestDst = 190f;
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBlock.SpreadMainTreeBuild m = mainTrees.get(i);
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

    // --- UTILS ---
    public static float breatheScale(float offset, float period, float amount) {
        return 1f + Mathf.sin(offset + Time.time / period) * amount;
    }

    private static boolean hasLivingTreeNear(Tile tile) {
        float wx = tile.worldx();
        float wy = tile.worldy();
        for (int i = 0; i < normalTrees.size; i++) {
            SpreadTreeBlock.SpreadTreeBuild t = normalTrees.get(i);
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, 4.8f * 8f)) return true;
        }
        for (int i = 0; i < mainTrees.size; i++) {
            SpreadMainTreeBlock.SpreadMainTreeBuild m = mainTrees.get(i);
            if (m != null && m.isValid() && Mathf.within(wx, wy, m.x, m.y, 9.0f * 8f)) return true;
        }
        return false;
    }

    public static boolean isSpaceClearForNormalTree(Tile dest, int minTileGap) {
        float minDst = minTileGap * 8f;
        float wx = dest.worldx();
        float wy = dest.worldy();
        for (int i = 0; i < normalTrees.size; i++) {
            SpreadTreeBlock.SpreadTreeBuild t = normalTrees.get(i);
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, minDst)) return false;
        }
        return true;
    }

    public static boolean isTurretSpaceClear(Tile dest, int minTileGap) {
        float minDst = minTileGap * 8f;
        float wx = dest.worldx();
        float wy = dest.worldy();
        for (int i = 0; i < turrets.size; i++) {
            SpreadTurretBlock.SpreadTurretBuild t = turrets.get(i);
            if (t != null && t.isValid() && Mathf.within(wx, wy, t.x, t.y, minDst)) return false;
        }
        return true;
    }
}
