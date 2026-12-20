package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.EnumSet;
import arc.struct.IntSet;
import arc.util.Eachable;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.StatusEffects;
import mindustry.entities.Fires;
import mindustry.entities.TargetPriority;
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
import mindustry.world.meta.BlockFlag;
import mindustry.world.meta.BuildVisibility;
import untitledfc.characters.spread.SpreadTreeBlock.SpreadTreeBuild;
import untitledfc.content.ModBlocks;

public class SpreadMainTreeBlock extends Block {
    public float baseSpreadInterval = 13f;
    public float damageInterval = 15f;
    public float neighborDamagePerSec = 180f;
    public float unitAuraRange = 72f;
    public float unitAuraDps = 220f;
    public float fireDamageMultiplier = 3f;

    public TextureRegion buttonIcon;
    public TextureRegion mainBranches;
    public TextureRegion heart1;
    public TextureRegion heart2;
    public TextureRegion cage;

    public SpreadMainTreeBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]Nosoi Heart[]";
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
        targetable = true;
        flags = EnumSet.of(BlockFlag.turret);
        priority = TargetPriority.turret;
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

        if (buttonIcon.found()) uiIcon = buttonIcon;
        if (region.found()) fullIcon = region;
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
        private float turretTimer = 0f;
        private float daggerTimer = 0f;

        // Entrance animation: roots -> normal trees -> main tree
        private boolean playEntranceAnim = true;
        private float entranceTimer = 0f;
        private int burstRing = 0;
        private int burstTreesTarget = 3;
        private int burstTreesSpawned = 0;
        private float mainAppearProgress = 0f;

        private boolean tracked = false;
        private boolean killedInCombat = false;
        private float randomAngle = 0f;
        private final IntSet hitIds = new IntSet();

        public void skipEntranceAnim() {
            playEntranceAnim = false;
            mainAppearProgress = 1f;
            burstRing = 99;
        }

        @Override
        public void created() {
            super.created();
            randomAngle = Mathf.random(360f);
            burstTreesTarget = Mathf.random(2, 4);
        }

        @Override
        public void add() {
            super.add();
            SpreadSystem.ensureSpreadTeam(this);
            if (!tracked) {
                tracked = true;
                SpreadSystem.mainTrees.add(this);
            }
            if (!playEntranceAnim) {
                mainAppearProgress = 1f;
            }
            SpreadSystem.infectTile(tile, 0.85f, false);
            SpreadSystem.playSpawnFeedback(tile, true);
        }

        @Override
        public void onDestroyed() {
            super.onDestroyed();
            killedInCombat = true;
            SpreadSystem.onMainTreeKilled(x, y);
        }

        @Override
        public void remove() {
            super.remove();
            if (tracked) {
                tracked = false;
                SpreadSystem.mainTrees.remove(this);
            }
            if (!killedInCombat && Vars.state.isGame()) {
                SpreadSystem.onMainTreeKilled(x, y);
            }
        }

        @Override
        public void updateTile() {
            SpreadSystem.ensureSpreadTeam(this);

            if (Fires.has(tile.x, tile.y)) {
                damage(Time.delta * 2.2f * fireDamageMultiplier);
                if (Mathf.chanceDelta(0.18)) {
                    SpreadTreeBlock.spreadBurnEffect.at(x + Mathf.range(8f), y + Mathf.range(8f));
                }
            }

            // Entrance sequence: 1) Roots creep fast, 2) 2-4 Normal trees fade in, 3) Main Tree appears last
            if (playEntranceAnim) {
                entranceTimer += delta();
                if (burstRing < 7 && entranceTimer >= (burstRing + 1) * 7f) {
                    burstRing++;
                    if (!Vars.net.client()) {
                        runRootRing(burstRing);
                    }
                }
                if (entranceTimer >= 42f && burstTreesSpawned < burstTreesTarget && !Vars.net.client()) {
                    if (trySpawnNormalTreeNearMain(true)) {
                        burstTreesSpawned++;
                    }
                }
                if (entranceTimer >= 85f && mainAppearProgress < 1f) {
                    mainAppearProgress = Math.min(1f, mainAppearProgress + delta() / 65f);
                }
            }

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
            float currentInterval = baseSpreadInterval * (1f + totalTrees / 140f);

            floorTimer += delta();
            if (floorTimer >= currentInterval) {
                floorTimer -= currentInterval;
                if (!Vars.net.client()) {
                    for (int i = 0; i < 4; i++) {
                        int dx = Mathf.random(-9, 9);
                        int dy = Mathf.random(-9, 9);
                        Tile dest = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (dest != null && !SpreadSystem.isInfectedFloor(dest) && SpreadSystem.canSpreadHere(dest)) {
                            SpreadSystem.infectTile(dest, 0.22f, i == 0 && Mathf.chance(0.35f));
                            break;
                        }
                    }
                }
            }

            treeTimer += delta();
            if (treeTimer >= currentInterval * 1.25f) {
                treeTimer -= currentInterval * 1.25f;
                if (!Vars.net.client() && SpreadSystem.normalTrees.size < SpreadSystem.MAX_NORMAL_TREES) {
                    trySpawnNormalTreeNearMain(false);
                }
            }

            turretTimer += delta();
            if (turretTimer >= 240f) {
                turretTimer = 0f;
                if (!Vars.net.client() && SpreadSystem.turrets.size < SpreadSystem.MAX_TURRETS) {
                    trySpawnTurretNearMain();
                }
            }

            daggerTimer += delta();
            if (daggerTimer >= 210f) {
                daggerTimer = 0f;
                if (!Vars.net.client()) {
                    SpreadSystem.trySpawnDaggerAtTree(this);
                }
            }
        }

        private void runRootRing(int ring) {
            boolean soundPlayed = false;
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dy = -ring; dy <= ring; dy++) {
                    if (dx * dx + dy * dy > ring * ring) continue;
                    Tile t = Vars.world.tile(tile.x + dx, tile.y + dy);
                    if (t != null && !SpreadSystem.isInfectedFloor(t) && SpreadSystem.canSpreadHere(t) && Mathf.chance(0.82f)) {
                        SpreadSystem.infectTile(t, 0.45f, !soundPlayed);
                        soundPlayed = true;
                    }
                }
            }
        }

        private boolean trySpawnNormalTreeNearMain(boolean slowFade) {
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
                    if (slowFade && dest.build instanceof SpreadTreeBuild tb) {
                        tb.startSlowAppear();
                    }
                    SpreadTreeBlock.spreadGrowEffect.at(dest.worldx(), dest.worldy());
                    return true;
                }
            }
            return false;
        }

        private void trySpawnTurretNearMain() {
            for (int tries = 0; tries < 4; tries++) {
                int dx = Mathf.random(-5, 5);
                int dy = Mathf.random(-5, 5);
                if (Math.abs(dx) <= 1 && Math.abs(dy) <= 1) continue;

                Tile dest = Vars.world.tile(tile.x + dx, tile.y + dy);
                if (dest != null && dest.block() == Blocks.air && SpreadSystem.isInfectedFloor(dest)
                    && SpreadSystem.isTurretSpaceClear(dest, 3)) {
                    dest.setBlock(ModBlocks.spreadTurret1, SpreadSystem.SPREAD_TEAM);
                    SpreadTreeBlock.spreadGrowEffect.at(dest.worldx(), dest.worldy());
                    return;
                }
            }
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
            if (mainAppearProgress <= 0.01f) return;

            TextureRegion canopy = mainBranches.found() ? mainBranches : region;
            float appearScl = Mathf.lerp(0.2f, 1f, mainAppearProgress);
            float breathe = SpreadSystem.breatheScale(id * 15f, 56f, 0.03f) * appearScl;

            if (canopy.found()) {
                float cw = canopy.width * canopy.scl() * breathe;
                float ch = canopy.height * canopy.scl() * breathe;

                Draw.z(Layer.blockOver);
                Draw.color(0f, 0f, 0f, 0.34f * mainAppearProgress);
                Draw.rect(canopy, x - 9f, y - 9f, cw, ch, randomAngle);

                Draw.z(Layer.power + 3f);
                Draw.color(1f, 1f, 1f, mainAppearProgress);
                Draw.rect(canopy, x, y, cw, ch, randomAngle);
            }

            float beat = SpreadSystem.heartBeatAlpha;
            TextureRegion activeHeart = (beat > 0.35f && heart2.found()) ? heart2 : heart1;

            if (activeHeart.found()) {
                Draw.z(Layer.power + 3.2f);
                float hw = activeHeart.width * activeHeart.scl() * breathe;
                float hh = activeHeart.height * activeHeart.scl() * breathe;

                if (beat > 0.05f) {
                    float echoScale = 1f + (1f - beat) * 0.28f;
                    Draw.color(1f, 0.2f, 0.2f, beat * 0.45f * mainAppearProgress);
                    Draw.rect(activeHeart, x, y, hw * echoScale, hh * echoScale, randomAngle);
                }

                Draw.color(1f, 1f, 1f, mainAppearProgress);
                Draw.rect(activeHeart, x, y, hw, hh, randomAngle);
            }

            if (cage.found()) {
                Draw.z(Layer.power + 3.4f);
                float gw = cage.width * cage.scl() * breathe;
                float gh = cage.height * cage.scl() * breathe;
                Draw.color(1f, 1f, 1f, mainAppearProgress);
                Draw.rect(cage, x, y, gw, gh, randomAngle);
            }

            Draw.reset();
        }
    }
}
