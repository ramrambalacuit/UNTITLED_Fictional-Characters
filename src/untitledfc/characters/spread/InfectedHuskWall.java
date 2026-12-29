package untitledfc.characters.spread;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import mindustry.content.StatusEffects;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.FireBulletType;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Sounds;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.world.Block;
import mindustry.world.meta.BuildVisibility;
import untitledfc.content.ModBlocks;

// Dead static husk replacing Surge/Phase/Shield walls when captured (0% lightning/reflection!)
public class InfectedHuskWall extends Block {
    public InfectedHuskWall(String name, int wallSize) {
        super(name);
        localizedName = "[#6b0b0b]Infected Wall[]";
        size = wallSize;
        health = wallSize == 1 ? 800 : 3200;
        solid = true;
        destructible = true;
        breakable = true;
        rebuildable = false;
        drawTeamOverlay = false;
        targetable = true;
        category = Category.defense;
        buildVisibility = BuildVisibility.hidden;
        breakSound = Sounds.plantBreak;
        destroySound = Sounds.plantBreak;
        destroyEffect = SpreadTreeBlock.spreadBreakEffect;
        breakEffect = SpreadTreeBlock.spreadBreakEffect;
    }

    public class InfectedHuskBuild extends Building {
        public float rootGrowTimer = 0f;

        @Override
        public void updateTile() {
            SpreadSystem.ensureSpreadTeam(this);
            rootGrowTimer += delta() / 60f;
            if (rootGrowTimer >= 1.6f) {
                rootGrowTimer = 0f;
                SpreadSystem.growRootsAroundBuilding(this);
            }
        }

        @Override
        public boolean collision(Bullet other) {
            boolean hit = super.collision(other);
            if (hit && other != null && isValid() && isFireBullet(other.type())) {
                damage(other.damage() * other.type().buildingDamage(other) * 2f);
            }
            return hit;
        }

        private boolean isFireBullet(BulletType type) {
            if (type == null) return false;
            return type instanceof FireBulletType || type.incendAmount > 0
                || type.status == StatusEffects.burning || type.status == StatusEffects.melting;
        }

        @Override
        public void draw() {
            float sz = block.size * 8f;
            Draw.z(Layer.block);
            Draw.color(0.16f, 0.08f, 0.07f, 1f);
            Fill.rect(x, y, sz, sz);

            TextureRegion rootReg = ModBlocks.spreadFloor != null ? ModBlocks.spreadFloor.rootSprite : null;
            if (rootReg != null && rootReg.found()) {
                Draw.z(Layer.blockOver + 0.1f);
                Draw.color(Color.white);
                Draw.rect(rootReg, x, y, sz, sz, (id % 4) * 90f);
            }
            Draw.reset();
        }
    }
}
