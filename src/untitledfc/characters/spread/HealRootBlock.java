package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.EnumSet;
import arc.util.Time;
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
import mindustry.world.meta.BlockFlag;
import mindustry.world.meta.BuildVisibility;

public class HealRootBlock extends Block {
    public float healRadius = 7.5f * 8f;
    public float fireDamageMultiplier = 3f;

    public final TextureRegion[] rootVariants = new TextureRegion[2];
    public TextureRegion coreRegion;

    public HealRootBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]Healing Root[]";
        size = 1;
        health = 765;
        solid = true;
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
        rootVariants[0] = findSprite("heal-root1");
        rootVariants[1] = findSprite("heal-root2");
        coreRegion = findSprite("heal-root-core");

        if (rootVariants[0].found()) {
            region = rootVariants[0];
            uiIcon = rootVariants[0];
            fullIcon = rootVariants[0];
        }
    }

    private TextureRegion findSprite(String shortName) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
        return r.found() ? r : Core.atlas.find(shortName);
    }

    public class HealRootBuild extends Building {
        private int rotIndex = 0;
        private int variantIdx = 0;
        private float randomScale = 1f;
        private float independentBeatTimer = 0f;
        private float beatPeriod = 1.9f;
        private float pulseAlpha = 0f;

        @Override
        public void created() {
            super.created();
            rotIndex = Mathf.random(3);
            variantIdx = Mathf.random(1);
            randomScale = Mathf.random(0.75f, 1.00f);
            beatPeriod = Mathf.random(1.75f, 2.25f);
            independentBeatTimer = Mathf.random(beatPeriod);
        }

        @Override
        public void add() {
            super.add();
            Time.run(1f, () -> {
                if (isValid()) SpreadSystem.ensureSpreadTeam(this);
            });
            SpreadSystem.registerHealRoot(this);
        }

        @Override
        public void remove() {
            super.remove();
            SpreadSystem.unregisterHealRoot(this);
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

            if (pulseAlpha > 0f) {
                pulseAlpha = Math.max(0f, pulseAlpha - (delta() / 60f) * 1.1f);
            }

            independentBeatTimer += delta() / 60f;
            if (independentBeatTimer >= beatPeriod) {
                independentBeatTimer -= beatPeriod;
                if (SpreadSystem.triggerHealPulse(x, y, healRadius, 95f, 55f)) {
                    pulseAlpha = 1f;
                }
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
            float rot = rotIndex * 90f;
            float beatScale = randomScale * (1f + pulseAlpha * 0.14f);

            TextureRegion rootReg = rootVariants[variantIdx].found() ? rootVariants[variantIdx] : region;
            Draw.z(Layer.blockOver + 0.15f);
            if (rootReg.found()) {
                Draw.color(Color.white); // Outer roots keep their normal colors!
                Draw.rect(rootReg, x, y,
                    rootReg.width * rootReg.scl() * beatScale,
                    rootReg.height * rootReg.scl() * beatScale, rot);
            }

            // ONLY the white core turns black -> crimson red when healing!
            if (coreRegion.found()) {
                Draw.z(Layer.blockOver + 0.2f);
                float cr = Mathf.lerp(0.04f, 0.96f, pulseAlpha);
                float cg = Mathf.lerp(0.04f, 0.08f, pulseAlpha);
                float cb = Mathf.lerp(0.04f, 0.08f, pulseAlpha);
                Draw.color(cr, cg, cb, 1f);
                Draw.rect(coreRegion, x, y,
                    coreRegion.width * coreRegion.scl() * beatScale,
                    coreRegion.height * coreRegion.scl() * beatScale, rot);
            }
            Draw.reset();
        }
    }
}
