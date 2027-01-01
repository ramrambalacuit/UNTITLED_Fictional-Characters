package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.scene.ui.layout.Table;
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
import mindustry.world.blocks.defense.turrets.Turret;
import mindustry.world.blocks.units.UnitFactory.UnitFactoryBuild;
import mindustry.world.meta.BlockFlag;
import mindustry.world.meta.BuildVisibility;
import untitledfc.characters.spread.SpreadTreeBlock.SpreadTreeBuild;
import untitledfc.content.ModBlocks;

public class SpreadMainTreeBlock extends Block {
    public float baseSpreadInterval = 42f;
    public float treeSpawnInterval = 325f;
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
        health = 25500;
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
        private boolean healedThisBeat = false;

        private boolean playEntranceAnim = true;
        private float entranceTimer = 0f;
        private int burstRing = 0;
        private int burstTreesTarget = 3;
        private int burstTreesSpawned = 0;
        private float mainAppearProgress = 0f;

        private boolean tracked = false;
        private boolean killedInCombat = false;
        private float randomAngle = 0f;
        private float randomScale = 1f;
        private final IntSet hitIds = new IntSet();

        public void skipEntranceAnim() {
            playEntranceAnim = false;
            mainAppearProgress = 1f;
            burstRing = 99;
        }

        public float getSpreadRadiusWorld() {
            return (10.5f * 8f) * Math.max(0.85f, randomScale);
        }

        @Override
        public void created() {
            super.created();
            randomAngle = Mathf.random(360f);
            randomScale = Mathf.random(0.75f, 1.00f);
            burstTreesTarget = Mathf.random(2, 4);
        }

        @Override
        public void add() {
            super.add();
            Time.run(1f, () -> {
                if (isValid()) SpreadSystem.ensureSpreadTeam(this);
            });
            if (!tracked) {
                tracked = true;
                SpreadSystem.mainTrees.add(this);
            }
            if (!playEntranceAnim) {
                mainAppearProgress = 1f;
            }
            SpreadSystem.forceInfectTile(tile, 0.7f, false);
            SpreadSystem.playSpawnFeedback(tile, true);
        }

        @Override
        public void display(Table table) {
            super.display(table);
            table.row();
            table.label(() -> "[#b82525]Daggers: " + SpreadSystem.countLivingDaggers() + " / " + SpreadSystem.getMaxDaggerCap()
                + "  |  Maces: " + SpreadSystem.countLivingMaces() + " / " + SpreadSystem.getMaxMaceCap()
                + "  |  Seedlers: " + SpreadSystem.countLivingSeedlers() + " / " + SpreadSystem.getMaxSeedlerCap() + "[]").padTop(4f);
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
            if (Vars.state.isGame() && !Vars.net.client()) {
                SpreadSystem.clearAndLockRoots(tile.x, tile.y, 6, 30f);
            }
            if (!killedInCombat && Vars.state.isGame()) {
                SpreadSystem.onMainTreeKilled(x, y);
            }
        }

        @Override
        public void damage(float amount) {
            super.damage(amount);
            SpreadSystem.reportTreeAttacked(x, y);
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

            if (SpreadSystem.isBeating) {
                if (!healedThisBeat) {
                    healedThisBeat = true;
                    SpreadSystem.triggerHealPulse(x, y, 11f * 8f, 180f, 80f);
                }
            } else {
                healedThisBeat = false;
            }

            if (playEntranceAnim) {
                entranceTimer += delta();
                if (burstRing < 7 && entranceTimer >= burstRing * 6f) {
                    burstRing++;
                    if (!Vars.net.client()) runRootRing(burstRing);
                }
                if (entranceTimer >= 40f && burstTreesSpawned < burstTreesTarget && !Vars.net.client()) {
                    if (trySpawnNormalTreeNearMain(true)) burstTreesSpawned++;
                }
                if (entranceTimer >= 75f && mainAppearProgress < 1f) {
                    mainAppearProgress = Math.min(1f, mainAppearProgress + delta() / 60f);
                }
            }

            damageTimer += delta();
            if (damageTimer >= damageInterval) {
                damageTimer -= damageInterval;
                float sec = damageInterval / 60f;
                float hitDamage = neighborDamagePerSec * sec;
                hitIds.clear();

                for (int dx = -1; dx <= 2; dx++) {
                    for (int dy = -1; dy <= 2; dy++) {
                        Tile near = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (near == null) continue;
                        Building other = near.build;
                        if (other != null && other != this && other.team != SpreadSystem.SPREAD_TEAM && other.isValid()) {
                            SpreadSystem.addBuildingInfection(other, sec * 2.2f);
                            if (!(other.block instanceof Turret) && !(other instanceof UnitFactoryBuild)) {
                                if (hitIds.add(other.id)) other.damage(hitDamage);
                            }
                        }
                    }
                }

                Units.nearbyEnemies(SpreadSystem.SPREAD_TEAM, x, y, unitAuraRange, u -> {
                    if (u.within(x, y, unitAuraRange)) {
                        u.damage(unitAuraDps * sec);
                        SpreadSystem.applyUnitCorruption(u, 0.4f * sec);
                    }
                });
            }

            // Fixed steady spread speed
            floorTimer += delta();
            if (floorTimer >= baseSpreadInterval) {
                floorTimer -= baseSpreadInterval;
                if (!Vars.net.client()) {
                    float maxR = getSpreadRadiusWorld();
                    int rTiles = Mathf.ceil(maxR / 8f);
                    for (int i = 0; i < 8; i++) {
                        int dx = Mathf.random(-rTiles, rTiles);
                        int dy = Mathf.random(-rTiles, rTiles);
                        Tile dest = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (dest != null && !SpreadSystem.isInfectedFloor(dest) && SpreadSystem.canSpreadHere(dest)
                            && Mathf.within(x, y, dest.worldx(), dest.worldy(), maxR)) {
                            SpreadSystem.infectTile(dest, 0.16f, i == 0 && Mathf.chance(0.35f));
                            break;
                        }
                    }
                }
            }

            treeTimer += delta();
            if (treeTimer >= treeSpawnInterval) {
                treeTimer -= treeSpawnInterval;
                if (!Vars.net.client() && SpreadSystem.normalTrees.size < SpreadSystem.MAX_NORMAL_TREES) {
                    trySpawnNormalTreeNearMain(false);
                }
            }
        }

        private void runRootRing(int ring) {
            boolean soundPlayed = false;
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dy = -ring; dy <= ring; dy++) {
                    if (dx * dx + dy * dy > ring * ring) continue;
                    Tile t = Vars.world.tile(tile.x + dx, tile.y + dy);
                    if (t != null && !SpreadSystem.isInfectedFloor(t) && SpreadSystem.canSpreadHere(t) && Mathf.chance(0.85f)) {
                        SpreadSystem.forceInfectTile(t, 0.35f, !soundPlayed);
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
                    dest.setNet(ModBlocks.spreadTree, SpreadSystem.SPREAD_TEAM, 0);
                    if (slowFade && dest.build instanceof SpreadTreeBuild tb) {
                        tb.startSlowAppear();
                    }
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
            if (mainAppearProgress <= 0.01f) return;

            TextureRegion canopy = mainBranches.found() ? mainBranches : region;
            float appearScl = Mathf.lerp(0.2f, 1f, mainAppearProgress) * randomScale;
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
                    // Solid silhouette of the heart pulses outward on each beat
                    Draw.color(1f, 1f, 1f, beat * 0.6f * mainAppearProgress);
                    Draw.mixcol(Color.valueOf("ff2a2a"), 1f);
                    Draw.rect(activeHeart, x, y, hw * echoScale, hh * echoScale, randomAngle);
                    Draw.mixcol();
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
