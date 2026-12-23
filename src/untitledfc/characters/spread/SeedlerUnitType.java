package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.content.Fx;
import mindustry.content.StatusEffects;
import mindustry.entities.Fires;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.gen.LegsUnit;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import untitledfc.content.ModStatuses;

public class SeedlerUnitType extends UnitType {
    public final TextureRegion[] bodyVariants = new TextureRegion[4];
    public TextureRegion tentacle1;
    public TextureRegion tentacle2;

    public SeedlerUnitType(String name, int legs, boolean hideFromMenu) {
        super(name);
        localizedName = "[#6b0b0b]SEEDLER[]";
        constructor = LegsUnit::create;
        aiController = InfectedMeleeAI::new;

        hidden = hideFromMenu;
        health = 50f;
        armor = 0f;
        speed = 0.92f;
        hitSize = 7f;
        range = 14f;
        rotateSpeed = 8f;
        useUnitCap = false;
        drawCell = false;
        targetAir = false;
        targetGround = true;

        // Spider leg calibration (~24-32px sprites)
        outlineColor = Color.valueOf("3C2B1A");
legCount = legs;
legLength = 9.5f;
legBaseOffset = 2.0f; // Tucked inside 32x32 body so zero gaps
legExtension = -2.5f;
legMinLength = 0.25f;
legMaxLength = 1.15f;
legPairOffset = 0.3f;
legSpeed = 0.28f;
legGroupSize = 2;
rippleScale = 0.1f;

        weapons.add(new Weapon("seedler-bite") {{
            x = 0f;
            y = 0f;
            mirror = false;
            reload = 36f;
            shootCone = 360f;
            shootSound = Sounds.none;
            bullet = new BasicBulletType(3.5f, 8f) {{
                width = 0f;
                height = 0f;
                lifetime = 5f;
                hitSize = 8f;
                status = ModStatuses.spreadCorruption;
                statusDuration = 180f;
                shootEffect = Fx.none;
                smokeEffect = Fx.none;
                hitEffect = SpreadTreeBlock.spreadDecayEffect;
                despawnEffect = Fx.none;
            }};
        }});
    }

    @Override
    public void load() {
        super.load();
        for (int i = 0; i < 4; i++) {
            bodyVariants[i] = findUnitSprite("seedler" + (i + 1));
        }
        if (bodyVariants[0].found()) {
            region = bodyVariants[0];
            uiIcon = bodyVariants[0];
            fullIcon = bodyVariants[0];
        } else {
            TextureRegion fallback = Core.atlas.find("atrax");
            if (fallback.found()) {
                region = fallback;
                uiIcon = fallback;
                fullIcon = fallback;
            }
        }

        TextureRegion customLeg = findUnitSprite("seedler-leg");
        legRegion = customLeg.found() ? customLeg : Core.atlas.find("atrax-leg");

        TextureRegion customBase = findUnitSprite("seedler-leg-base");
        legBaseRegion = customBase.found() ? customBase : Core.atlas.find("atrax-leg-base");

        TextureRegion customJoint = findUnitSprite("seedler-joint");
        jointRegion = customJoint.found() ? customJoint : Core.atlas.find("atrax-joint");

        TextureRegion customFoot = findUnitSprite("seedler-foot");
        footRegion = customFoot.found() ? customFoot : Core.atlas.find("atrax-foot");

        tentacle1 = findUnitSprite("tentacle1");
        tentacle2 = findUnitSprite("tentacle2");

        for (Weapon w : weapons) {
            w.region = Core.atlas.find("clear");
        }
    }

    private TextureRegion findUnitSprite(String shortName) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
        return r.found() ? r : Core.atlas.find(shortName);
    }

    @Override
    public void update(Unit unit) {
        super.update(unit);

        boolean onFire = Fires.has(unit.tileX(), unit.tileY())
            || unit.hasEffect(StatusEffects.burning)
            || unit.hasEffect(StatusEffects.melting);
        if (onFire) {
            unit.damageContinuousPierce(Time.delta * 1.1f);
        }

        SpreadSystem.updateSeedlerBehavior(unit);
    }

    @Override
    public void killed(Unit unit) {
        super.killed(unit);
        SpreadSystem.onSeedlerRemoved(unit);
    }

    @Override
    public void drawBody(Unit unit) {
        int idx = Mathf.mod(unit.id, 4);
        TextureRegion chosen = bodyVariants[idx].found() ? bodyVariants[idx] : region;

        float spinOffset = Mathf.randomSeed(unit.id, 0f, 360f);
        float drawRot = unit.rotation - 90f + spinOffset * 0.25f;

        Draw.z(Layer.groundUnit + 0.05f);
        if (tentacle1.found()) {
            float sway = Mathf.sin(Time.time + unit.id * 5f, 9f, 20f);
            Draw.rect(tentacle1, unit.x, unit.y, drawRot + sway);
        }
        if (tentacle2.found()) {
            float sway = Mathf.cos(Time.time + unit.id * 5f, 9f, 20f);
            Draw.rect(tentacle2, unit.x, unit.y, drawRot + sway);
        }

        if (chosen.found()) {
            Draw.color(Color.white);
            Draw.rect(chosen, unit.x, unit.y, drawRot);
        }
        Draw.reset();
    }
}
