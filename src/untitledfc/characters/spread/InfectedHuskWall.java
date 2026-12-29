package untitledfc.characters.spread;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.StatusEffects;
import mindustry.entities.Fires;
import mindustry.entities.Units;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.FireBulletType;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Sounds;
import mindustry.gen.Teamc;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.world.Block;
import mindustry.world.meta.BuildVisibility;
import untitledfc.content.ModBlocks;

public class InfectedHuskWall extends Block {
    public float fireDamageMultiplier = 3f;

    public InfectedHuskWall(String name, int wallSize) {
        super(name);
        localizedName = "[#6b0b0b]Infected Structure[]";
        size = wallSize;
        health = wallSize * 400; // Overwritten by original building's exact maxHealth upon capture!
        solid = true;
        destructible = true;
        update = true;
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
        public boolean hasMiniTurret = false;
        public boolean spawnedTree = false;
        public int miniTopIndex = 0;
        public float miniOffX = 0f, miniOffY = 0f, miniRot = 90f, miniFireTimer = 0f;
        private float rootGrowTimer = 0f;

        @Override
        public void add() {
            super.add();
            Time.run(1f, () -> {
                if (isValid()) SpreadSystem.ensureSpreadTeam(this);
            });
            SpreadSystem.registerHusk(this);
        }

        @Override
        public void remove() {
            super.remove();
            SpreadSystem.unregisterHusk(this);
        }

        @Override
        public void updateTile() {
            SpreadSystem.ensureSpreadTeam(this);

            if (Fires.has(tile.x, tile.y)) {
                damage(Time.delta * 2.0f * fireDamageMultiplier);
            }

            if (!Vars.net.client()) {
                rootGrowTimer += delta() / 60f;
                if (rootGrowTimer >= 1.6f) {
                    rootGrowTimer = 0f;
                    SpreadSystem.growRootsAroundBuilding(this);
                }
            }

            if (hasMiniTurret) {
                miniFireTimer += delta() / 60f;
                float tx = x + miniOffX;
                float ty = y + miniOffY;
                Teamc target = Units.closestTarget(SpreadSystem.SPREAD_TEAM, tx, ty, 88f, u -> u.isValid(), ob -> ob.block.targetable);
                if (target != null) {
                    miniRot = Angles.moveToward(miniRot, Angles.angle(tx, ty, target.x(), target.y()), 6f * delta());
                    if (miniFireTimer >= 0.7f && !Vars.net.client()) {
                        miniFireTimer = 0f;
                        SpreadSystem.miniTurretSpike.create(this, SpreadSystem.SPREAD_TEAM, tx, ty, miniRot + Mathf.range(6f));
                    }
                }
            }
        }

        @Override
        public boolean collision(Bullet other) {
            boolean hit = super.collision(other);
            if (hit && other != null && isValid() && isFireBullet(other.type())) {
                damage(other.damage() * other.type().buildingDamage(other) * (fireDamageMultiplier - 1f));
                SpreadTreeBlock.spreadBurnEffect.at(other.x, other.y);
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
            Draw.color(0.14f, 0.06f, 0.05f, 1f);
            Fill.rect(x, y, sz, sz);

            TextureRegion rootReg = ModBlocks.spreadFloor != null ? ModBlocks.spreadFloor.rootSprite : null;
            if (rootReg != null && rootReg.found()) {
                Draw.z(Layer.blockOver + 0.1f);
                Draw.color(Color.white);
                Draw.rect(rootReg, x, y, sz, sz, (id % 4) * 90f);
            }

            if (hasMiniTurret) {
                TextureRegion mini = SpreadSystem.turretMiniTops[miniTopIndex];
                if (mini != null && mini.found()) {
                    Draw.z(Layer.turret + 0.2f);
                    Draw.color(Color.white);
                    Draw.rect(mini, x + miniOffX, y + miniOffY, 7f, 7f, miniRot - 90f);
                }
            }
            Draw.reset();
        }
    }
}
