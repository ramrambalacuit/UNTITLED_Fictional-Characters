package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.scene.ui.layout.Table;
import arc.struct.IntSet;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.StatusEffects;
import mindustry.entities.Effect;
import mindustry.entities.Fires;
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
import mindustry.world.meta.BuildVisibility;
import untitledfc.content.ModBlocks;

public class SpreadTreeBlock extends Block {
    private static final int[] dirX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] dirY = {-1, -1, -1, 0, 0, 1, 1, 1};

    public float baseSpreadInterval = 18f;    // Fast base spread (0.3s), slows gently as forest grows
    public float damageInterval = 15f;
    public float neighborDamagePerSec = 90f;
    public float unitAuraRange = 44f;         // ~5.5 tiles air + ground aura
    public float unitAuraDps = 120f;
    public float fireDamageMultiplier = 3f;

    public TextureRegion branches1;
    public TextureRegion branches2;
    public int treeTileSpacing = 6;

    public static final Effect spreadGrowEffect = new Effect(24f, e -> {
        Draw.color(Color.valueOf("3b241d"), Color.valueOf("1b100e"), e.fin());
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
        Draw.color(Color.valueOf("4a2e22"), Color.valueOf("1c120f"), e.fin());
        Angles.randLenVectors(e.id, 8, 4f + e.fin() * 14f, (vx, vy) -> {
            Fill.circle(e.x + vx, e.y + vy, e.fout() * 3f);
        });
    });

    public SpreadTreeBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]SPREAD[]";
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
        category = Category.effect;
        buildVisibility = BuildVisibility.hidden; // Hidden from build menu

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
        private boolean tracked = false;
        private float randomAngle = 0f;
        private boolean useSecondSprite = false;
        private final IntSet hitIds = new IntSet();

        @Override
        public void created() {
            super.created();
            randomAngle = Mathf.random(360f);
            useSecondSprite = Mathf.chance(0.5);
        }

        @Override
        public void add() {
            super.add();
            if (team != SpreadSystem.SPREAD_TEAM) {
                changeTeam(SpreadSystem.SPREAD_TEAM);
            }
            if (!tracked) {
                tracked = true;
                SpreadSystem.normalTrees.add(this);
            }
            SpreadSystem.infectTile(tile, 0.7f, false);
            SpreadSystem.playSpawnFeedback(tile, false);
        }

        @Override
        public void remove() {
            super.remove();
            if (tracked) {
                tracked = false;
                SpreadSystem.normalTrees.remove(this);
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
                damage(Time.delta * 1.8f * fireDamageMultiplier);
                if (Mathf.chanceDelta(0.12)) {
                    spreadBurnEffect.at(x + Mathf.range(4f), y + Mathf.range(4f));
                }
            }

            // Damage + wrap nearby buildings AND damage nearby air/ground units.
            damageTimer += delta();
            if (damageTimer >= damageInterval) {
                damageTimer -= damageInterval;
                float sec = damageInterval / 60f;
                float hitDamage = neighborDamagePerSec * sec;
                hitIds.clear();

                for (int dx = -2; dx <= 2; dx++) {
                    for (int dy = -2; dy <= 2; dy++) {
                        Tile near = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (near == null) continue;

                        Building other = near.build;
                        if (other != null && other != this && other.team != SpreadSystem.SPREAD_TEAM && other.isValid()) {
                            if (hitIds.add(other.id)) {
                                boolean touching = Math.abs(dx) <= 1 && Math.abs(dy) <= 1;
                                other.damage(touching ? hitDamage : hitDamage * 0.45f);
                                SpreadSystem.infectBuilding(other, touching ? 0.35f : 0.18f);
                                if (Mathf.chance(0.3f)) {
                                    spreadDecayEffect.at(
                                        other.x + Mathf.range(other.block.size * 3f),
                                        other.y + Mathf.range(other.block.size * 3f)
                                    );
                                }
                            }
                        }
                    }
                }

                // Air + ground enemy unit aura damage
                Units.nearbyEnemies(SpreadSystem.SPREAD_TEAM, x, y, unitAuraRange, u -> {
                    if (u.within(x, y, unitAuraRange)) {
                        u.damage(unitAuraDps * sec);
                        SpreadSystem.applyUnitCorruption(u, 1);
                    }
                });
            }

            int totalTrees = SpreadSystem.normalTrees.size + SpreadSystem.mainTrees.size * 10;
            float sizeSlowdown = 1f + (totalTrees / 110f);
            float currentInterval = baseSpreadInterval * sizeSlowdown;

            floorSpreadTimer += delta();
            if (floorSpreadTimer >= currentInterval) {
                floorSpreadTimer -= currentInterval;
                if (!Vars.net.client()) {
                    spreadFloorEdge(2);
                }
            }

            spreadTimer += delta();
            if (spreadTimer >= currentInterval * 1.4f) {
                spreadTimer -= currentInterval * 1.4f;
                if (!Vars.net.client()) {
                    trySpreadTreeOrEvolve();
                }
            }
        }

        private void spreadFloorEdge(int attempts) {
            for (int n = 0; n < attempts; n++) {
                int dx = Mathf.random(-4, 4);
                int dy = Mathf.random(-4, 4);
                if (dx == 0 && dy == 0) continue;

                Tile target = Vars.world.tile(tile.x + dx, tile.y + dy);
                if (target != null && !SpreadSystem.isInfectedFloor(target) && SpreadSystem.canSpreadHere(target)) {
                    if ((Math.abs(dx) <= 1 && Math.abs(dy) <= 1) || hasInfectedNeighbor(target)) {
                        SpreadSystem.infectTile(target, 0.12f, Mathf.chance(0.25f));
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
            if (Mathf.chance(0.08f) && SpreadSystem.canEvolveMainTree(tile)) {
                evolveIntoMainTree();
                return;
            }

            if (SpreadSystem.normalTrees.size >= SpreadSystem.MAX_NORMAL_TREES) return;

            for (int tries = 0; tries < 6; tries++) {
                int dx = Mathf.random(-treeTileSpacing - 2, treeTileSpacing + 2);
                int dy = Mathf.random(-treeTileSpacing - 2, treeTileSpacing + 2);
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

        private void evolveIntoMainTree() {
            Tile center = tile;
            for (int dx = -4; dx <= 4; dx++) {
                for (int dy = -4; dy <= 4; dy++) {
                    Tile t = Vars.world.tile(center.x + dx, center.y + dy);
                    if (t != null && t != center && t.build instanceof SpreadTreeBuild) {
                        t.build.kill();
                    }
                }
            }
            center.setBlock(ModBlocks.spreadMainTree, SpreadSystem.SPREAD_TEAM);
            spreadGrowEffect.at(center.worldx(), center.worldy());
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
            float scale = SpreadSystem.breatheScale(id * 11f, 52f, 0.035f);
            float w = chosen.width * chosen.scl() * scale;
            float h = chosen.height * chosen.scl() * scale;

            Draw.z(Layer.blockOver);
            Draw.color(0f, 0f, 0f, 0.28f);
            Draw.rect(chosen, x - 6f, y - 6f, w, h, randomAngle);
            Draw.color();

            Draw.z(Layer.power + 2f);
            Draw.rect(chosen, x, y, w, h, randomAngle);
            Draw.reset();
        }
    }
}
