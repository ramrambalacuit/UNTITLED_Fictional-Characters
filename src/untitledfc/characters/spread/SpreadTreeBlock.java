package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.EnumSet;
import arc.struct.IntSet;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.StatusEffects;
import mindustry.entities.Effect;
import mindustry.entities.Fires;
import mindustry.entities.TargetPriority;
import mindustry.entities.Units;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.FireBulletType;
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

public class SpreadTreeBlock extends Block {
    private static final int[] dirX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] dirY = {-1, -1, -1, 0, 0, 1, 1, 1};

    public float baseSpreadInterval = 22f;
    public float treeSpawnInterval = 185f;
    public float damageInterval = 15f;
    public float neighborDamagePerSec = 95f;
    public float unitAuraRange = 46f;
    public float unitAuraDps = 125f;
    public float fireDamageMultiplier = 3f;

    public TextureRegion branches1;
    public TextureRegion branches2;
    public int treeTileSpacing = 6;

    public static final Effect spreadGrowEffect = new Effect(24f, e -> {
        Draw.color(Color.valueOf("3C2B1A"), Color.valueOf("1b100e"), e.fin());
        Angles.randLenVectors(e.id, 6, 3f + e.fin() * 10f, (vx, vy) -> {
            Fill.circle(e.x + vx, e.y + vy, e.fout() * 2.4f);
        });
    });

    public static final Effect spreadDecayEffect = new Effect(18f, e -> {
        Draw.color(Color.valueOf("6d2424"), Color.black, e.fin());
        Lines.stroke(e.fout() * 1.6f);
        Angles.randLenVectors(e.id, 3, 2f + e.fin() * 7f, (vx, vy) -> {
            Lines.lineAngle(e.x + vx, e.y + vy, Mathf.angle(vx, vy), e.fout() * 4f);
        });
    });

    public static final Effect spreadBurnEffect = new Effect(20f, e -> {
        Draw.color(Color.valueOf("ff9c3b"), Color.valueOf("d6331f"), e.fin());
        Angles.randLenVectors(e.id, 5, 3f + e.fin() * 9f, (vx, vy) -> {
            Fill.circle(e.x + vx, e.y + vy, e.fout() * 2.2f);
        });
    });

    public static final Effect spreadBreakEffect = new Effect(28f, e -> {
        Draw.color(Color.valueOf("3C2B1A"), Color.valueOf("1c120f"), e.fin());
        Angles.randLenVectors(e.id, 8, 4f + e.fin() * 14f, (vx, vy) -> {
            Fill.circle(e.x + vx, e.y + vy, e.fout() * 3f);
        });
    });

    public SpreadTreeBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]Nosoi[]";
        size = 1;
        health = 2500;
        solid = true;
        destructible = true;
        update = true;
        breakable = true;
        rebuildable = false;
        clipSize = 360f;
        hasShadow = false;
        drawTeamOverlay = false;
        targetable = true;
        flags = EnumSet.of(BlockFlag.turret);
        priority = TargetPriority.turret;
        category = Category.effect;
        buildVisibility = BuildVisibility.hidden;

        breakSound = Sounds.plantBreak;
        destroySound = Sounds.plantBreak;
        destroyEffect = spreadBreakEffect;
        breakEffect = spreadBreakEffect;
    }

    @Override
    public void load() {
        super.load();
        branches1 = Core.atlas.find("untitled-fictional-characters-branches1");
        if (!branches1.found()) branches1 = Core.atlas.find("branches1");

        branches2 = Core.atlas.find("untitled-fictional-characters-branches2");
        if (!branches2.found()) branches2 = Core.atlas.find("branches2");

        if (branches1.found()) {
            float spriteTiles = branches1.width / 32f;
            treeTileSpacing = Mathf.clamp(Mathf.round(spriteTiles * 0.6f), 4, 9);
            uiIcon = branches1;
            fullIcon = branches1;
        }
    }

    @Override
    public TextureRegion[] icons() {
        if (branches1 != null && branches1.found()) return new TextureRegion[]{branches1};
        return super.icons();
    }

    public class SpreadTreeBuild extends Building {
        private float spreadTimer = 0f;
        private float floorSpreadTimer = 0f;
        private float damageTimer = 0f;
        private float spawnInProgress = 1f;
        private boolean tracked = false;
        private float randomAngle = 0f;
        private float randomScale = 1f;
        private boolean useSecondSprite = false;
        private final IntSet hitIds = new IntSet();

        public void startSlowAppear() {
            spawnInProgress = 0f;
        }

        public float getSpreadRadiusWorld() {
            return (5.2f * 8f) * randomScale + 12f;
        }

        @Override
        public void created() {
            super.created();
            randomAngle = Mathf.random(360f);
            randomScale = Mathf.random(0.60f, 1.00f);
            useSecondSprite = Mathf.chance(0.5);
        }

        @Override
        public void add() {
            super.add();
            Time.run(1f, () -> {
                if (isValid()) SpreadSystem.ensureSpreadTeam(this);
            });
            if (!tracked) {
                tracked = true;
                SpreadSystem.normalTrees.add(this);
            }
            SpreadSystem.infectTile(tile, 0.35f, false);
            SpreadSystem.playSpawnFeedback(tile, false);
            SpreadSystem.spawnWorldSpreadWord(x, y);
        }

        @Override
        public void remove() {
            super.remove();
            if (tracked) {
                tracked = false;
                SpreadSystem.normalTrees.remove(this);
            }
            if (Vars.state.isGame() && !Vars.net.client()) {
                SpreadSystem.clearAndLockRoots(tile.x, tile.y, 2, 30f);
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

            if (spawnInProgress < 1f) {
                spawnInProgress = Math.min(1f, spawnInProgress + delta() / 70f);
            }

            if (Fires.has(tile.x, tile.y)) {
                damage(Time.delta * 1.8f * fireDamageMultiplier);
                if (Mathf.chanceDelta(0.12)) {
                    spreadBurnEffect.at(x + Mathf.range(4f), y + Mathf.range(4f));
                }
            }

            damageTimer += delta();
            if (damageTimer >= damageInterval) {
                damageTimer -= damageInterval;
                float sec = damageInterval / 60f;
                float hitDamage = neighborDamagePerSec * sec;
                hitIds.clear();

                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        Tile near = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (near == null) continue;

                        Building other = near.build;
                        if (other != null && other != this && other.team != SpreadSystem.SPREAD_TEAM && other.isValid()) {
                            // Do not melt turrets/factories so Puppeteer can hijack them!
                            if (!(other.block instanceof Turret) && !(other instanceof UnitFactoryBuild)) {
                                if (hitIds.add(other.id)) {
                                    other.damage(hitDamage);
                                }
                            }
                        }
                    }
                }

                Units.nearbyEnemies(SpreadSystem.SPREAD_TEAM, x, y, unitAuraRange, u -> {
                    if (u.within(x, y, unitAuraRange)) {
                        u.damage(unitAuraDps * sec);
                        SpreadSystem.applyUnitCorruption(u, 0.25f * sec);
                    }
                });
            }

            int totalTrees = SpreadSystem.normalTrees.size + SpreadSystem.mainTrees.size * 12;
            float sizeSlowdown = 1f + (totalTrees / 70f);
            float beatBoost = SpreadSystem.isBeating ? 1.75f : 1f;

            floorSpreadTimer += delta() * beatBoost;
            if (floorSpreadTimer >= baseSpreadInterval * sizeSlowdown) {
                floorSpreadTimer -= baseSpreadInterval * sizeSlowdown;
                if (!Vars.net.client()) {
                    spreadFloorEdge(3);
                }
            }

            spreadTimer += delta() * beatBoost;
            if (spreadTimer >= treeSpawnInterval * sizeSlowdown) {
                spreadTimer -= treeSpawnInterval * sizeSlowdown;
                if (!Vars.net.client()) {
                    trySpreadTreeOrEvolve();
                }
            }
        }

        private void spreadFloorEdge(int attempts) {
            float maxR = getSpreadRadiusWorld();
            for (int n = 0; n < attempts; n++) {
                int dx = Mathf.random(-6, 6);
                int dy = Mathf.random(-6, 6);
                if (dx == 0 && dy == 0) continue;

                Tile target = Vars.world.tile(tile.x + dx, tile.y + dy);
                if (target != null && !SpreadSystem.isInfectedFloor(target) && SpreadSystem.canSpreadHere(target)
                    && Mathf.within(x, y, target.worldx(), target.worldy(), maxR)) {
                    if ((Math.abs(dx) <= 1 && Math.abs(dy) <= 1) || hasInfectedNeighbor(target)) {
                        SpreadSystem.infectTile(target, 0.08f, Mathf.chance(0.25f));
                        return;
                    }
                }
            }
        }

        private boolean hasInfectedNeighbor(Tile t) {
            for (int i = 0; i < 8; i++) {
                Tile n = Vars.world.tile(t.x + dirX[i], t.y + dirY[i]);
                if (SpreadSystem.isInfectedFloor(n)) return true;
            }
            return false;
        }

        private void trySpreadTreeOrEvolve() {
            if (Mathf.chance(0.025f) && SpreadSystem.canEvolveMainTree(tile, true, true)) {
                SpreadSystem.evolveIntoMainTree(tile);
                return;
            }

            if (SpreadSystem.normalTrees.size >= SpreadSystem.MAX_NORMAL_TREES) return;

            for (int tries = 0; tries < 6; tries++) {
                int dx = Mathf.random(-treeTileSpacing - 3, treeTileSpacing + 3);
                int dy = Mathf.random(-treeTileSpacing - 3, treeTileSpacing + 3);
                if (Math.abs(dx) < treeTileSpacing && Math.abs(dy) < treeTileSpacing) continue;

                Tile dest = Vars.world.tile(tile.x + dx, tile.y + dy);
                if (dest != null
                    && dest.block() == Blocks.air
                    && dest.floor() != null && dest.floor().placeableOn && !dest.isDeep()
                    && SpreadSystem.canSpreadHere(dest)
                    && SpreadSystem.isInfectedFloor(dest)
                    && SpreadSystem.isSpaceClearForNormalTree(dest, treeTileSpacing)) {
                    dest.setBlock(block, SpreadSystem.SPREAD_TEAM);
                    spreadGrowEffect.at(dest.worldx(), dest.worldy());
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
                spreadBurnEffect.at(other.x, other.y);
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
            TextureRegion chosen = useSecondSprite && branches2.found() ? branches2 : (branches1.found() ? branches1 : region);
            float scale = SpreadSystem.breatheScale(id * 11f, 52f, 0.035f) * randomScale * Mathf.lerp(0.25f, 1f, spawnInProgress);
            float w = chosen.width * chosen.scl() * scale;
            float h = chosen.height * chosen.scl() * scale;

            Draw.z(Layer.blockOver);
            Draw.color(0f, 0f, 0f, 0.28f * spawnInProgress);
            Draw.rect(chosen, x - 6f, y - 6f, w, h, randomAngle);

            Draw.z(Layer.power + 2f);
            Draw.color(1f, 1f, 1f, spawnInProgress);
            Draw.rect(chosen, x, y, w, h, randomAngle);
            Draw.reset();
        }
    }
}
