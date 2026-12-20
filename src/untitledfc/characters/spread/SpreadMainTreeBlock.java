package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.scene.ui.layout.Table;
import arc.struct.IntSet;
import arc.util.Eachable;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.StatusEffects;
import mindustry.entities.Fires;
import mindustry.entities.Units;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.FireBulletType;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Sounds;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.meta.BuildVisibility;
import untitledfc.content.ModBlocks;

public class SpreadMainTreeBlock extends Block {
    public float baseSpreadInterval = 16f;
    public float damageInterval = 15f;
    public float neighborDamagePerSec = 180f;
    public float unitAuraRange = 72f;         // ~9 tiles air + ground aura
    public float unitAuraDps = 220f;
    public float fireDamageMultiplier = 3f;

    public TextureRegion buttonIcon;
    public TextureRegion mainBranches;
    public TextureRegion heart1;
    public TextureRegion heart2;
    public TextureRegion cage;

    public SpreadMainTreeBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]SPREAD HEART[]";
        size = 2;
        health = 18000;
        solid = true;
        destructible = true;
        update = true;
        breakable = true;
        rebuildable = false;
        clipSize = 680f;
        hasShadow = false;
        drawTeamOverlay = false;
        category = Category.effect;
        buildVisibility = BuildVisibility.sandboxOnly;

        breakSound = Sounds.plantBreak;
        destroySound = Sounds.plantBreak;
        destroyEffect = SpreadTreeBlock.spreadBreakEffect;
        breakEffect = SpreadTreeBlock.spreadBreakEffect;
    }

    @Override
    public void load() {
        super.load();
        buttonIcon = findSprite("spread-main-icon");
        mainBranches = findSprite("spread-main-branches");
        heart1 = findSprite("spread-main-heart1");
        heart2 = findSprite("spread-main-heart2");
        cage = findSprite("spread-main-cage");

        if (buttonIcon.found()) {
            uiIcon = buttonIcon;
        }
        if (region.found()) {
            fullIcon = region;
        }
    }

    private TextureRegion findSprite(String shortName) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
        return r.found() ? r : Core.atlas.find(shortName);
    }

    @Override
    public void drawPlace(int x, int y, int rotation, boolean valid) {
        super.drawPlace(x, y, rotation, valid);
        TextureRegion holo = region.found() ? region : mainBranches;
        if (holo.found()) {
            Draw.color(valid ? Color.white : Color.scarlet, 0.55f);
            Draw.rect(holo, x * Vars.tilesize + offset, y * Vars.tilesize + offset);
            Draw.color();
        }
    }

    @Override
    public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
        TextureRegion holo = region.found() ? region : mainBranches;
        if (holo.found()) {
            Draw.rect(holo, plan.drawx(), plan.drawy());
        } else {
            super.drawPlanRegion(plan, list);
        }
    }

    public class SpreadMainTreeBuild extends Building {
        private float floorTimer = 0f;
        private float treeTimer = 0f;
        private float damageTimer = 0f;
        private float burstTimer = 0f;
        private int burstStep = 0;
        private int burstTreesTarget = 3;
        private int burstTreesSpawned = 0;
        private boolean tracked = false;
        private float randomAngle = 0f;
        private final IntSet hitIds = new IntSet();

        @Override
        public void created() {
            super.created();
            randomAngle = Mathf.random(360f);
            burstTreesTarget = Mathf.random(2, 4); // Spawns 2 to 4 normal trees in opening burst
        }

        @Override
        public void add() {
            super.add();
            if (team != SpreadSystem.SPREAD_TEAM) {
                changeTeam(SpreadSystem.SPREAD_TEAM);
            }
            if (!tracked) {
                tracked = true;
                SpreadSystem.mainTrees.add(this);
            }
            SpreadSystem.infectTile(tile, 0.85f, false);
            SpreadSystem.playSpawnFeedback(tile, true);
        }

        @Override
        public void remove() {
            super.remove();
            if (tracked) {
                tracked = false;
                SpreadSystem.mainTrees.remove(this);
            }
        }

        @Override
        public void display(Table table) {
            super.display(table);
            SpreadSystem.notifyDisplayOpened(this);
        }

        @Override
        public void updateTile() {
            if (team != SpreadSystem.SPREAD_TEAM) {
                changeTeam(SpreadSystem.SPREAD_TEAM);
            }

            if (Fires.has(tile.x, tile.y)) {
                damage(Time.delta * 2.2f * fireDamageMultiplier);
                if (Mathf.chanceDelta(0.18)) {
                    SpreadTreeBlock.spreadBurnEffect.at(x + Mathf.range(8f), y + Mathf.range(8f));
                }
            }

            // Fast opening root wave animation + 2 to 4 normal trees!
            if (burstStep < 8) {
                burstTimer += delta();
                if (burstTimer >= 8f) {
                    burstTimer = 0f;
                    burstStep++;
                    if (!Vars.net.client()) {
                        runOpeningBurstRing(burstStep);
                    }
                }
            }

            // Damage + wrap nearby buildings + air/ground unit aura
            damageTimer += delta();
            if (damageTimer >= damageInterval) {
                damageTimer -= damageInterval;
                float sec = damageInterval / 60f;
                float hitDamage = neighborDamagePerSec * sec;
                hitIds.clear();

                for (int dx = -2; dx <= 3; dx++) {
                    for (int dy = -2; dy <= 3; dy++) {
                        Tile near = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (near == null) continue;
                        Building other = near.build;
                        if (other != null && other != this && other.team != SpreadSystem.SPREAD_TEAM && other.isValid()) {
                            if (hitIds.add(other.id)) {
                                boolean touching = dx >= -1 && dx <= 2 && dy >= -1 && dy <= 2;
                                other.damage(touching ? hitDamage : hitDamage * 0.5f);
                                SpreadSystem.infectBuilding(other, touching ? 0.55f : 0.25f);
                            }
                        }
                    }
                }

                Units.nearbyEnemies(SpreadSystem.SPREAD_TEAM, x, y, unitAuraRange, u -> {
                    if (u.within(x, y, unitAuraRange)) {
                        u.damage(unitAuraDps * sec);
                        SpreadSystem.applyUnitCorruption(u, 2);
                    }
                });
            }

            int totalTrees = SpreadSystem.normalTrees.size + SpreadSystem.mainTrees.size * 10;
            float currentInterval = baseSpreadInterval * (1f + totalTrees / 120f);

            floorTimer += delta();
            if (floorTimer >= currentInterval) {
                floorTimer -= currentInterval;
                if (!Vars.net.client()) {
                    for (int i = 0; i < 3; i++) {
                        int dx = Mathf.random(-8, 8);
                        int dy = Mathf.random(-8, 8);
                        Tile dest = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (dest != null && !SpreadSystem.isInfectedFloor(dest) && SpreadSystem.canSpreadHere(dest)) {
                            SpreadSystem.infectTile(dest, 0.2f, i == 0 && Mathf.chance(0.35f));
                            break;
                        }
                    }
                }
            }

            treeTimer += delta();
            if (treeTimer >= currentInterval * 1.25f) {
                treeTimer -= currentInterval * 1.25f;
                if (!Vars.net.client() && SpreadSystem.normalTrees.size < SpreadSystem.MAX_NORMAL_TREES) {
                    trySpawnNormalTreeNearMain();
                }
            }
        }

        private void runOpeningBurstRing(int ring) {
            boolean soundPlayed = false;
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dy = -ring; dy <= ring; dy++) {
                    if (dx * dx + dy * dy > ring * ring) continue;
                    Tile t = Vars.world.tile(tile.x + dx, tile.y + dy);
                    if (t != null && !SpreadSystem.isInfectedFloor(t) && SpreadSystem.canSpreadHere(t) && Mathf.chance(0.8f)) {
                        SpreadSystem.infectTile(t, 0.45f, !soundPlayed);
                        soundPlayed = true;
                    }
                }
            }

            if (ring >= 4 && burstTreesSpawned < burstTreesTarget && SpreadSystem.normalTrees.size < SpreadSystem.MAX_NORMAL_TREES) {
                if (trySpawnNormalTreeNearMain()) {
                    burstTreesSpawned++;
                }
            }
        }

        private boolean trySpawnNormalTreeNearMain() {
            for (int tries = 0; tries < 6; tries++) {
                int dx = Mathf.random(-9, 9);
                int dy = Mathf.random(-9, 9);
                if (Math.abs(dx) < 5 && Math.abs(dy) < 5) continue;

                Tile dest = Vars.world.tile(tile.x + dx, tile.y + dy);
                if (dest != null
                    && dest.block() == Blocks.air
                    && dest.floor() != null && dest.floor().placeableOn && !dest.isDeep()
                    && SpreadSystem.canSpreadHere(dest)
                    && SpreadSystem.isInfectedFloor(dest)
                    && SpreadSystem.isSpaceClearForNormalTree(dest, 5)) {
                    dest.setBlock(ModBlocks.spreadTree, SpreadSystem.SPREAD_TEAM);
                    SpreadTreeBlock.spreadGrowEffect.at(dest.worldx(), dest.worldy());
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean collision(Bullet other) {
            boolean hit = super.collision(other);
            if (hit && other != null && isValid() && isFireBullet(other.type())) {
                float extra = other.damage() * other.type().buildingDamage(other) * (fireDamageMultiplier - 1f);
                damage(extra);
                SpreadTreeBlock.spreadBurnEffect.at(other.x, other.y);
            }
            return hit;
        }

        private boolean isFireBullet(BulletType type) {
            if (type == null) return false;
            return type instanceof FireBulletType
                || type.incendAmount > 0
                || type.status == StatusEffects.burning
                || type.status == StatusEffects.melting;
        }

        @Override
        public void draw() {
            TextureRegion canopy = mainBranches.found() ? mainBranches : region;
            float breathe = SpreadSystem.breatheScale(id * 15f, 56f, 0.03f);

            if (canopy.found()) {
                float cw = canopy.width * canopy.scl() * breathe;
                float ch = canopy.height * canopy.scl() * breathe;

                Draw.z(Layer.blockOver);
                Draw.color(0f, 0f, 0f, 0.34f);
                Draw.rect(canopy, x - 9f, y - 9f, cw, ch, randomAngle);
                Draw.color();

                Draw.z(Layer.power + 3f);
                Draw.rect(canopy, x, y, cw, ch, randomAngle);
            }

            // Heartbeat 0.3s -> 1.2s with faint pulse echo
            float beat = SpreadSystem.heartBeatAlpha;
            TextureRegion activeHeart = (beat > 0.35f && heart2.found()) ? heart2 : heart1;

            if (activeHeart.found()) {
                Draw.z(Layer.power + 3.2f);
                float hw = activeHeart.width * activeHeart.scl() * breathe;
                float hh = activeHeart.height * activeHeart.scl() * breathe;

                if (beat > 0.05f) {
                    float echoScale = 1f + (1f - beat) * 0.28f;
                    Draw.color(1f, 0.2f, 0.2f, beat * 0.45f);
                    Draw.rect(activeHeart, x, y, hw * echoScale, hh * echoScale, randomAngle);
                    Draw.color();
                }

                Draw.rect(activeHeart, x, y, hw, hh, randomAngle);
            }

            if (cage.found()) {
                Draw.z(Layer.power + 3.4f);
                float gw = cage.width * cage.scl() * breathe;
                float gh = cage.height * cage.scl() * breathe;
                Draw.rect(cage, x, y, gw, gh, randomAngle);
            }

            Draw.reset();
        }
    }
}
