package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.EnumSet;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.StatusEffects;
import mindustry.entities.Fires;
import mindustry.entities.TargetPriority;
import mindustry.entities.Units;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.FireBulletType;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.world.Block;
import mindustry.world.meta.BlockFlag;
import mindustry.world.meta.BuildVisibility;
import untitledfc.content.ModStatuses;

public class TrapRootBlock extends Block {
    public float grabRange = 38f;
    public float dragSpeed = 1.45f;
    public float fireDamageMultiplier = 3f;

    public final TextureRegion[] variants = new TextureRegion[2];

    public TrapRootBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]Trap Root[]";
        size = 1;
        health = 700;
        solid = false;
        underBullets = false;
        destructible = true;
        update = true;
        breakable = true;
        rebuildable = false;
        clipSize = 96f;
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
        variants[0] = findSprite("trap-root1");
        variants[1] = findSprite("trap-root2");

        if (variants[0].found()) {
            region = variants[0];
            uiIcon = variants[0];
            fullIcon = variants[0];
        } else {
            TextureRegion fallback = Core.atlas.find("untitled-fictional-characters-spread-floor");
            if (!fallback.found()) fallback = Core.atlas.find("spore-moss1");
            if (fallback.found()) {
                region = fallback;
                uiIcon = fallback;
                fullIcon = fallback;
            }
        }
    }

    private TextureRegion findSprite(String shortName) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
        return r.found() ? r : Core.atlas.find(shortName);
    }

    public class TrapRootBuild extends Building {
        private int rotIndex = 0;
        private int variantIdx = 0;
        private float randomScale = 1f;
        private float interiorCheckTimer = 0f;
        private float revealTimer = 0f;
        private float shrinkProgress = 1f;
        private boolean shrinkingOut = false;
        private Unit caughtUnit = null;
        private boolean fullySwallowed = false;

        @Override
        public void created() {
            super.created();
            rotIndex = Mathf.random(3);
            variantIdx = Mathf.random(1);
            randomScale = Mathf.random(0.75f, 1.00f); // Max 100% actual 48x48 size
        }

        @Override
        public void add() {
            super.add();
            Time.run(1f, () -> {
                if (isValid()) SpreadSystem.ensureSpreadTeam(this);
            });
            SpreadSystem.registerTrapRoot(this);
        }

        @Override
        public void remove() {
            super.remove();
            if (caughtUnit != null) {
                SpreadSystem.releaseTrapCatch(caughtUnit);
                caughtUnit = null;
            }
            SpreadSystem.unregisterTrapRoot(this);
        }

        @Override
        public void damage(float amount) {
            super.damage(amount);
            revealTimer = 5f; // Taking damage reveals hidden Trap Root!
        }

        @Override
        public void updateTile() {
            SpreadSystem.ensureSpreadTeam(this);

            if (revealTimer > 0f) {
                revealTimer -= delta() / 60f;
            }

            if (Fires.has(tile.x, tile.y)) {
                damage(Time.delta * 2.2f * fireDamageMultiplier);
            }

            // Shrinks itself & moves forward if forest swallows it!
            if (shrinkingOut) {
                shrinkProgress -= (delta() / 60f);
                if (shrinkProgress <= 0f) {
                    if (!Vars.net.client()) {
                        SpreadSystem.relocateTrapForward(x, y);
                    }
                    kill();
                }
                return;
            }

            interiorCheckTimer += delta();
            if (interiorCheckTimer >= 90f) {
                interiorCheckTimer = 0f;
                if (caughtUnit == null && SpreadSystem.isInsideHiveInterior(x, y)) {
                    shrinkingOut = true;
                    return;
                }
            }

            if (caughtUnit != null && (!caughtUnit.isAdded() || caughtUnit.dead)) {
                SpreadSystem.releaseTrapCatch(caughtUnit);
                caughtUnit = null;
                fullySwallowed = false;
            }

            if (caughtUnit == null) {
                Unit target = Units.closestEnemy(team, x, y, grabRange,
                    u -> u.isGrounded() && !SpreadSystem.isCaughtByTrap(u));
                if (target != null) {
                    caughtUnit = target;
                    fullySwallowed = false;
                    revealTimer = 4f; // Boom! Becomes fully visible!
                    SpreadSystem.registerTrapCatch(target, this);
                    SpreadSystem.pingTrapCatch(x, y, target);
                }
                return;
            }

            if (caughtUnit.hitSize >= 14f) {
                caughtUnit.apply(ModStatuses.spreadCorruption, 40f);
                caughtUnit.vel.scl(0.55f);
                if (!caughtUnit.within(this, grabRange * 1.4f)) {
                    SpreadSystem.releaseTrapCatch(caughtUnit);
                    caughtUnit = null;
                }
                return;
            }

            if (!fullySwallowed) {
                Tmp.v1.set(x - caughtUnit.x, y - caughtUnit.y);
                float dst = Tmp.v1.len();
                if (dst <= 4.5f) {
                    fullySwallowed = true;
                    SpreadSystem.markTrapSwallowed(caughtUnit);
                } else {
                    Tmp.v1.setLength(dragSpeed * delta());
                    caughtUnit.move(Tmp.v1.x, Tmp.v1.y);
                    caughtUnit.vel.scl(0.25f);
                }
            } else {
                caughtUnit.set(x, y);
                caughtUnit.vel.setZero();
                caughtUnit.apply(ModStatuses.spreadRootTrap, 20f);
                SpreadSystem.pingTrapCatch(x, y, caughtUnit);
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
            TextureRegion chosen = variants[variantIdx].found() ? variants[variantIdx] : region;
            float breathe = SpreadSystem.breatheScale(id * 7f, 40f, 0.04f) * randomScale * Math.max(0f, shrinkProgress);
            float alpha = (caughtUnit != null || revealTimer > 0f) ? 1.0f : 0.16f; // Hidden faint transparency until triggered/damaged!

            Draw.z(Layer.floor + 0.75f);
            if (chosen.found()) {
                float w = (variants[variantIdx].found() ? chosen.width * chosen.scl() : 12f) * breathe;
                float h = (variants[variantIdx].found() ? chosen.height * chosen.scl() : 12f) * breathe;
                if (variants[variantIdx].found()) Draw.color(1f, 1f, 1f, alpha);
                else Draw.color(0.33f, 0.10f, 0.10f, alpha);
                Draw.rect(chosen, x, y, w, h, rotIndex * 90f);
            } else {
                Draw.color(0.24f, 0.17f, 0.10f, alpha);
                Lines.stroke(1.6f);
                Lines.circle(x, y, 5f * breathe);
            }

            if (caughtUnit != null && caughtUnit.isAdded() && !caughtUnit.dead) {
                Draw.z(Layer.groundUnit + 0.07f);
                Draw.color(Color.valueOf("3C2B1A"));
                Lines.stroke(1.8f);
                Lines.line(x, y, caughtUnit.x, caughtUnit.y);
                Draw.color(Color.valueOf("6b0b0b"));
                Lines.stroke(1.0f);
                Lines.line(x + Mathf.range(1.2f), y + Mathf.range(1.2f), caughtUnit.x, caughtUnit.y);
            }
            Draw.reset();
        }
    }
}
