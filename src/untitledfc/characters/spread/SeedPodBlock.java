package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.EnumSet;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.StatusEffects;
import mindustry.entities.Fires;
import mindustry.entities.TargetPriority;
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

public class SeedPodBlock extends Block {
    public float growSeconds = 3f; // 3 seconds to mature egg
    public float fireDamageMultiplier = 3f;

    public SeedPodBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]Nosoi Seed Pod[]";
        size = 1;
        health = 280;
        solid = true;
        destructible = true;
        update = true;
        breakable = true;
        rebuildable = false;
        clipSize = 48f;
        hasShadow = false;
        drawTeamOverlay = false;
        targetable = true;
        flags = EnumSet.of(BlockFlag.turret);
        priority = TargetPriority.turret;
        category = Category.effect;
        buildVisibility = BuildVisibility.hidden;

        breakSound = Sounds.plantBreak;
        destroySound = Sounds.plantBreak;
        destroyEffect = SpreadTreeBlock.spreadBreakEffect;
        breakEffect = SpreadTreeBlock.spreadBreakEffect;
    }

    @Override
    public void load() {
        super.load();
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-seed-pod");
        if (!r.found()) r = Core.atlas.find("seed-pod");
        if (r.found()) {
            region = r;
            uiIcon = r;
            fullIcon = r;
        }
    }

    public class SeedPodBuild extends Building {
        private float growTimer = 0f;
        private boolean readyToHatch = false;
        private float rootCheckTimer = 0f;

        @Override
        public void add() {
            super.add();
            Time.run(1f, () -> {
                if (isValid()) SpreadSystem.ensureSpreadTeam(this);
            });
            SpreadSystem.registerSeedPod(this);
        }

        @Override
        public void remove() {
            super.remove();
            SpreadSystem.unregisterSeedPod(this);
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
                damage(Time.delta * 2.0f * fireDamageMultiplier);
            }

            rootCheckTimer += delta();
            if (rootCheckTimer >= 25f) {
                rootCheckTimer = 0f;
                if (!hasNearbyRoots()) {
                    damage(24f);
                }
            }

            if (!readyToHatch) {
                growTimer += delta() / 60f;
                if (growTimer >= growSeconds) {
                    readyToHatch = true;
                }
            }

            // Egg behavior: waits if Seedler cap is full, hatches 1 SEEDLER and pops!
            if (readyToHatch && !Vars.net.client() && SpreadSystem.canSpawnSeedler()) {
                SpreadSystem.spawnSeedler(x + Mathf.range(3f), y + Mathf.range(3f));
                SpreadTreeBlock.spreadGrowEffect.at(x, y);
                kill();
            }
        }

        private boolean hasNearbyRoots() {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    Tile t = Vars.world.tile(tile.x + dx, tile.y + dy);
                    if (SpreadSystem.isInfectedFloor(t)) return true;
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
            float pulseSpeed = readyToHatch ? 14f : 38f;
            float breathe = SpreadSystem.breatheScale(id * 3f, pulseSpeed, readyToHatch ? 0.14f : 0.08f);
            Draw.z(Layer.blockOver + 0.2f);
            if (region.found() && region != Core.atlas.find("error")) {
                Draw.rect(region, x, y, region.width * region.scl() * breathe, region.height * region.scl() * breathe);
            } else {
                Draw.color(Color.valueOf("3C2B1A"));
                Fill.circle(x, y, 3.6f * breathe);
                Draw.color(readyToHatch ? Color.valueOf("b82222") : Color.valueOf("7a1212"));
                Fill.circle(x, y, (readyToHatch ? 2.8f : 1.8f) * breathe);
            }
            Draw.reset();
        }
    }
}
