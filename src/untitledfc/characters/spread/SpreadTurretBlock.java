package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.EnumSet;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.StatusEffects;
import mindustry.entities.Fires;
import mindustry.entities.TargetPriority;
import mindustry.entities.Units;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.FireBulletType;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Sounds;
import mindustry.gen.Teamc;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.meta.BlockFlag;
import mindustry.world.meta.BuildVisibility;
import untitledfc.content.ModStatuses;

public class SpreadTurretBlock extends Block {
    public float range = 15f * 8f;
    public float rotateSpeed = 4.5f;
    public float burstDuration = 300f;    // Shoots 5 seconds
    public float shotInterval = 30f;      // 2 spikes every 0.5s
    public float cooldownDuration = 180f; // 3s cooldown
    public float inaccuracy = 7f;
    public float fireDamageMultiplier = 3f;

    public TextureRegion baseRegion;
    public final TextureRegion[] topVariants = new TextureRegion[3];

    public static final BulletType thornSpike = new BasicBulletType(5.6f, 14f) {{
        width = 7f;
        height = 13f;
        lifetime = 26f;
        pierce = true;
        pierceBuilding = true;
        pierceCap = 3;
        frontColor = Color.valueOf("7a1212");
        backColor = Color.valueOf("3C2B1A");
        trailColor = Color.valueOf("4a100c");
        trailWidth = 1.4f;
        trailLength = 5;
        status = ModStatuses.spreadCorruption;
        statusDuration = 150f;
        shootEffect = Fx.none;
        smokeEffect = Fx.none;
        hitEffect = SpreadTreeBlock.spreadDecayEffect;
        despawnEffect = Fx.none;
    }};

    public SpreadTurretBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]Nosoi Thorn[]";
        size = 1;
        health = 420;
        solid = true;
        destructible = true;
        update = true;
        breakable = true;
        rebuildable = false;
        clipSize = 64f;
        hasShadow = false;
        drawTeamOverlay = false;
        targetable = true;
        flags = EnumSet.of(BlockFlag.turret);
        priority = TargetPriority.turret;
        category = Category.turret;
        buildVisibility = BuildVisibility.hidden;

        breakSound = Sounds.plantBreak;
        destroySound = Sounds.plantBreak;
        destroyEffect = SpreadTreeBlock.spreadBreakEffect;
        breakEffect = SpreadTreeBlock.spreadBreakEffect;
    }

    @Override
    public void load() {
        super.load();
        baseRegion = findSprite("spread-turret1-base");

        for (int i = 0; i < 3; i++) {
            TextureRegion v = findSprite("spread-turret1-" + (i + 1));
            topVariants[i] = v.found() ? v : region;
        }

        if (topVariants[0].found()) {
            uiIcon = topVariants[0];
            fullIcon = topVariants[0];
        }
    }

    private TextureRegion findSprite(String shortName) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
        return r.found() ? r : Core.atlas.find(shortName);
    }

    public class SpreadTurretBuild extends Building {
        private float turretRot = 90f;
        private float activeBurstTime = 0f;
        private float shotTimer = 0f;
        private float cooldownTimer = 0f;
        private float recoilSpring = 0f;
        private float rootCheckTimer = 0f;
        private int topIndex = 0;
        private Teamc target;

        @Override
        public void created() {
            super.created();
            topIndex = Mathf.random(2);
        }

        @Override
        public void add() {
            super.add();
            Time.run(1f, () -> {
                if (isValid()) SpreadSystem.ensureSpreadTeam(this);
            });
            SpreadSystem.registerTurret(this);
        }

        @Override
        public void remove() {
            super.remove();
            SpreadSystem.unregisterTurret(this);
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
            }

            // Dies fast if there are no Nosoi roots near it!
            rootCheckTimer += delta();
            if (rootCheckTimer >= 20f) {
                rootCheckTimer = 0f;
                if (!hasNearbyRoots()) {
                    damage(30f);
                    if (Mathf.chance(0.4f)) {
                        SpreadTreeBlock.spreadDecayEffect.at(x, y);
                    }
                }
            }

            if (recoilSpring > 0f) {
                recoilSpring = Math.max(0f, recoilSpring - delta() / 10f);
            }

            if (cooldownTimer > 0f) {
                cooldownTimer = Math.max(0f, cooldownTimer - delta());
                return;
            }

            if (Units.invalidateTarget(target, team, x, y, range)) {
                target = Units.closestTarget(team, x, y, range, u -> u.isValid(), b -> b.block.targetable);
            }

            if (target != null) {
                float aimAngle = angleTo(target);
                turretRot = Angles.moveToward(turretRot, aimAngle, rotateSpeed * delta());

                if (Angles.within(turretRot, aimAngle, 18f)) {
                    activeBurstTime += delta();
                    shotTimer += delta();

                    if (shotTimer >= shotInterval) {
                        shotTimer -= shotInterval;
                        fireTwoSpikes();
                    }

                    if (activeBurstTime >= burstDuration) {
                        activeBurstTime = 0f;
                        shotTimer = 0f;
                        cooldownTimer = cooldownDuration;
                    }
                }
            } else if (activeBurstTime > 0f) {
                activeBurstTime = 0f;
                shotTimer = 0f;
            }
        }

        private void fireTwoSpikes() {
            recoilSpring = 1f;
            if (!Vars.net.client()) {
                for (int i = 0; i < 2; i++) {
                    float spreadAngle = turretRot + Mathf.range(inaccuracy);
                    Tmp.v1.trns(spreadAngle, 5f);
                    thornSpike.create(this, team, x + Tmp.v1.x, y + Tmp.v1.y, spreadAngle);
                }
            }
            Sounds.plantBreak.at(x, y, 1.35f, 0.35f);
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
            float breathe = SpreadSystem.breatheScale(id * 5f, 48f, 0.04f);

            Draw.z(Layer.turret - 0.1f);
            if (baseRegion.found()) {
                Draw.rect(baseRegion, x, y,
                    baseRegion.width * baseRegion.scl() * breathe,
                    baseRegion.height * baseRegion.scl() * breathe);
            }

            TextureRegion top = topVariants[topIndex].found() ? topVariants[topIndex] : region;
            Draw.z(Layer.turret);
            if (top.found()) {
                float pop = 1f + recoilSpring * 0.18f;
                float jump = recoilSpring * 2.6f;
                float jx = Angles.trnsx(turretRot, jump);
                float jy = Angles.trnsy(turretRot, jump);
                Draw.rect(top, x + jx, y + jy,
                    top.width * top.scl() * breathe * pop,
                    top.height * top.scl() * breathe * pop,
                    turretRot - 90f);
            }
            Draw.reset();
        }
    }
}
