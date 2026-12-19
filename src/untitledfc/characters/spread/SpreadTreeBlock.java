package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.IntSet;
import arc.struct.Seq;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.StatusEffects;
import mindustry.entities.Effect;
import mindustry.entities.Fires;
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

public class SpreadTreeBlock extends Block {
    // Track all living SPREAD trees for fast 500-cap checks and single-source music.
    public static final Seq<SpreadTreeBuild> activeTrees = new Seq<>();
    public static final int maxTrees = 500;

    // 8 surrounding directions (4 sides + 4 corners).
    private static final int[] dirX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] dirY = {-1, -1, -1, 0, 0, 1, 1, 1};

    public float spreadInterval = 30f;        // 30 ticks = 0.5 seconds
    public float damageInterval = 15f;        // Deals neighbor damage 4 times per second
    public float neighborDamagePerSec = 45f;  // Constant damage per second to adjacent buildings
    public float fireDamageMultiplier = 3f;   // 3x damage from fire bullets & fire tiles

    public TextureRegion shadowRegion;

    // Lightweight custom tree effects (safe for Kirin 710A).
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
        size = 1;
        health = 1520;
        solid = true;
        destructible = true;
        update = true;
        breakable = true;
        rebuildable = false;
        expanded = true;
        clipSize = 96f;
        hasShadow = false;
        drawTeamOverlay = true;
        category = Category.effect;
        buildVisibility = BuildVisibility.sandboxOnly;

        breakSound = Sounds.plantBreak;
        destroySound = Sounds.plantBreak;
        destroyEffect = spreadBreakEffect;
        breakEffect = spreadBreakEffect;
    }

    @Override
    public void load() {
        super.load();
        shadowRegion = Core.atlas.find(name + "-shadow");
    }

    public class SpreadTreeBuild extends Building {
        private float spreadTimer = 0f;
        private float damageTimer = 0f;
        private boolean tracked = false;
        private final IntSet hitIds = new IntSet();

        @Override
        public void add() {
            super.add();
            if (!tracked) {
                tracked = true;
                activeTrees.add(this);
            }
        }

        @Override
        public void remove() {
            super.remove();
            if (tracked) {
                tracked = false;
                activeTrees.remove(this);
            }
        }

        @Override
        public void updateTile() {
            // 1. Extra damage if standing on active fire.
            if (Fires.has(tile.x, tile.y)) {
                damage(Time.delta * 1.8f * fireDamageMultiplier);
                if (Mathf.chanceDelta(0.12)) {
                    spreadBurnEffect.at(x + Mathf.range(4f), y + Mathf.range(4f));
                }
            }

            // 2. Constant damage to ANY non-SPREAD building on the 8 surrounding tiles.
            damageTimer += delta();
            if (damageTimer >= damageInterval) {
                damageTimer -= damageInterval;
                float hitDamage = neighborDamagePerSec * (damageInterval / 60f);
                hitIds.clear();

                for (int i = 0; i < 8; i++) {
                    Tile near = Vars.world.tile(tile.x + dirX[i], tile.y + dirY[i]);
                    if (near == null) continue;

                    Building other = near.build;
                    if (other != null && other != this && other.block != block && other.isValid()) {
                        // Avoid hitting the same multi-tile building multiple times in one cycle.
                        if (hitIds.add(other.id)) {
                            other.damage(hitDamage);
                            if (Mathf.chance(0.35f)) {
                                spreadDecayEffect.at(
                                    other.x + Mathf.range(other.block.size * 3f),
                                    other.y + Mathf.range(other.block.size * 3f)
                                );
                            }
                        }
                    }
                }
            }

            // 3. Spread 1 tile around every 0.5 seconds (stops if full or at 500 cap).
            spreadTimer += delta();
            if (spreadTimer >= spreadInterval) {
                spreadTimer -= spreadInterval;
                if (activeTrees.size < maxTrees && !Vars.net.client()) {
                    trySpread();
                }
            }
        }

        private void trySpread() {
            // Collect only valid open spaces among the 8 tiles around this tree.
            int count = 0;
            int[] openIndices = new int[8];

            for (int i = 0; i < 8; i++) {
                Tile target = Vars.world.tile(tile.x + dirX[i], tile.y + dirY[i]);
                if (canSpreadTo(target)) {
                    openIndices[count++] = i;
                }
            }

            // If there is no available space around it, do not spread.
            if (count == 0) return;

            int chosen = openIndices[Mathf.random(count - 1)];
            Tile dest = Vars.world.tile(tile.x + dirX[chosen], tile.y + dirY[chosen]);
            if (canSpreadTo(dest)) {
                dest.setBlock(block, team);
                spreadGrowEffect.at(dest.worldx(), dest.worldy());
            }
        }

        private boolean canSpreadTo(Tile target) {
            if (target == null) return false;
            if (target.block() != Blocks.air) return false;
            if (target.floor() == null || !target.floor().placeableOn) return false;
            return !target.isDeep();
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
            // Soft shadow under the tree (uses spread-tree-shadow.png if you draw one).
            Draw.z(Layer.blockOver);
            if (shadowRegion != null && shadowRegion.found()) {
                Draw.rect(shadowRegion, x - 4f, y - 4f);
            } else {
                Draw.color(0f, 0f, 0f, 0.35f);
                Fill.circle(x - 3f, y - 3f, 11f);
                Draw.color();
            }

            // Draw the tree canopy above blocks & units just like vanilla TreeBlock, with slight sway.
            Draw.z(Layer.power);
            float sway = Mathf.sin(Time.time + id * 17f, 36f, 1.1f);
            Draw.rect(region, x + sway * 0.5f, y);

            drawTeamTop();
            Draw.reset();
        }
    }
}
