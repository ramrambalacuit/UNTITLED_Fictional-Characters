package untitledfc.characters.spread;

import untitledfc.content.ModStatuses;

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
import mindustry.world.meta.BlockFlag;
import mindustry.world.meta.BuildVisibility;
import untitledfc.content.ModBlocks;

public class SpreadTreeBlock extends Block {
    public float baseSpreadInterval = 14f;
    public float damageInterval = 15f;
    public float neighborDamagePerSec = 90f;
    public float unitAuraRange = 44f;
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

    public static final Effect spreadBreakEffect = new Effect(28f, e -> {
        Draw.color(Color.valueOf("4a2e22"), Color.valueOf("1c120f"), e.fin());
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
        }
    }

    public class SpreadTreeBuild extends Building {
        private float spreadTimer = 0f;
        private float floorSpreadTimer = 0f;
        private float damageTimer = 0f;
        private boolean tracked = false;
        private float randomAngle = 0f;
        private boolean useSecondSprite = false;

        @Override
        public void created() {
            super.created();
            randomAngle = Mathf.random(360f);
            useSecondSprite = Mathf.chance(0.5);
        }

        @Override
        public void add() {
            super.add();
            // Auto-Target Fix: Change team AFTER placement indexing
            Time.run(1f, () -> {
                if (isValid()) changeTeam(SpreadSystem.SPREAD_TEAM);
            });
            
            if (!tracked) {
                tracked = true;
                SpreadSystem.normalTrees.add(this);
            }
            SpreadSystem.infectTile(tile, 0.7f, false);
        }

        @Override
        public void remove() {
            super.remove();
            if (tracked) {
                tracked = false;
                SpreadSystem.normalTrees.remove(this);
            }
            // Instant root clear on death
            SpreadSystem.clearRootsInRadius(x, y, 4);
        }

        @Override
        public void updateTile() {
            if (Fires.has(tile.x, tile.y)) {
                damage(Time.delta * 1.8f * fireDamageMultiplier);
            }

            // Scaling Damage Aura
            damageTimer += Time.delta;
            if (damageTimer >= damageInterval) {
                damageTimer -= damageInterval;
                float sec = damageInterval / 60f;
                float scaledDps = unitAuraDps * SpreadSystem.forestMultiplier;
                float hitDamage = scaledDps * sec;
                
                Units.nearbyEnemies(SpreadSystem.SPREAD_TEAM, x, y, unitAuraRange, u -> {
                    if (u.within(x, y, unitAuraRange)) {
                        u.damage(hitDamage);
                        u.apply(ModStatuses.spreadCorruption, 60f * 4.5f);
                    }
                });
            }

            // Heartbeat Spread Check
            if (!SpreadSystem.isBeating) return;

            int totalTrees = SpreadSystem.normalTrees.size + SpreadSystem.mainTrees.size * 10;
            float sizeSlowdown = 1f + (totalTrees / 130f);
            float currentInterval = baseSpreadInterval * sizeSlowdown;

            floorSpreadTimer += Time.delta;
            if (floorSpreadTimer >= currentInterval) {
                floorSpreadTimer -= currentInterval;
                if (!Vars.net.client()) {
                    for (int i = 0; i < 3; i++) {
                        int dx = Mathf.random(-4, 4);
                        int dy = Mathf.random(-4, 4);
                        Tile target = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (target != null && !SpreadSystem.isInfectedFloor(target) && SpreadSystem.canSpreadHere(target)) {
                            SpreadSystem.infectTile(target, 0.14f, false);
                        }
                    }
                }
            }

            spreadTimer += Time.delta;
            if (spreadTimer >= currentInterval * 1.35f) {
                spreadTimer -= currentInterval * 1.35f;
                if (!Vars.net.client() && SpreadSystem.normalTrees.size < SpreadSystem.MAX_NORMAL_TREES) {
                    for (int tries = 0; tries < 6; tries++) {
                        int dx = Mathf.random(-treeTileSpacing - 2, treeTileSpacing + 2);
                        int dy = Mathf.random(-treeTileSpacing - 2, treeTileSpacing + 2);
                        if (Math.abs(dx) < treeTileSpacing && Math.abs(dy) < treeTileSpacing) continue;

                        Tile dest = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (dest != null && dest.block() == Blocks.air && dest.floor() != null && dest.floor().placeableOn && !dest.isDeep()
                            && SpreadSystem.canSpreadHere(dest) && SpreadSystem.isInfectedFloor(dest) && SpreadSystem.isSpaceClearForNormalTree(dest, treeTileSpacing)) {
                            dest.setBlock(block, SpreadSystem.SPREAD_TEAM);
                            spreadGrowEffect.at(dest.worldx(), dest.worldy());
                            return;
                        }
                    }
                }
            }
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

            Draw.z(Layer.power + 2f);
            Draw.color(1f, 1f, 1f, 1f);
            Draw.rect(chosen, x, y, w, h, randomAngle);
            Draw.reset();
        }
    }
}
