package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.IntFloatMap;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.StatusEffects;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.gen.UnitEntity;
import mindustry.graphics.Layer;
import mindustry.type.UnitType;

public class SeedlerAirUnitType extends UnitType {
    public final TextureRegion[] balloonVariants = new TextureRegion[2];
    private final IntFloatMap hatchGrow = new IntFloatMap();

    public SeedlerAirUnitType(String name) {
        super(name);
        localizedName = "[#6b0b0b]SEEDLER[]";
        outlineColor = Color.valueOf("3C2B1A");
        hidden = true;
        flying = true;
        lowAltitude = true;
        omniMovement = true; // Drifts smoothly without turning around
        rotateSpeed = 0f;
        engineSize = 0f;
        constructor = UnitEntity::create;
        aiController = AirSeedlerAI::new;

        health = 70f;
        armor = 0f;
        speed = 0.95f;
        accel = 0.03f;
        drag = 0.025f;
        hitSize = 9f;
        range = 16f;
        useUnitCap = false;
        drawCell = false;
        createScorch = false;
        createWreck = false;
        deathExplosionEffect = Fx.none;
        deathSound = Sounds.plantBreak;
        targetAir = false;
        targetGround = true;
    }

    @Override
    public void load() {
        super.load();
        balloonVariants[0] = findUnitSprite("seedler-air1");
        balloonVariants[1] = findUnitSprite("seedler-air2");

        if (balloonVariants[0].found()) {
            region = balloonVariants[0];
            uiIcon = balloonVariants[0];
            fullIcon = balloonVariants[0];
        } else {
            TextureRegion fallback = Core.atlas.find("flare");
            if (fallback.found()) {
                region = fallback;
                uiIcon = fallback;
                fullIcon = fallback;
            }
        }
    }

    private TextureRegion findUnitSprite(String shortName) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
        return r.found() ? r : Core.atlas.find(shortName);
    }

    @Override
    public void update(Unit unit) {
        super.update(unit);

        float grow = hatchGrow.get(unit.id, 0.15f);
        if (grow < 1f) {
            grow = Math.min(1f, grow + Time.delta / 75f);
            hatchGrow.put(unit.id, grow);
        }

        if (unit.vel.len() > 0.08f && Mathf.chanceDelta(0.45)) {
            SpreadSystem.spawnBalloonTrail(unit);
        }

        if (unit.hasEffect(StatusEffects.burning) || unit.hasEffect(StatusEffects.melting)) {
            unit.damageContinuousPierce(Time.delta * 1.15f);
        }

        SpreadSystem.updateAirSeedlerDive(unit);
    }

    @Override
    public void killed(Unit unit) {
        super.killed(unit);
        hatchGrow.remove(unit.id, 0f);
        SpreadSystem.onAirSeedlerDestroyed(unit);
        if (!Vars.headless) {
            Sounds.plantBreak.at(unit.x, unit.y, 1.0f, 0.55f);
        }
    }

    @Override
    public void drawBody(Unit unit) {
        int idx = Mathf.mod(unit.id, 2);
        TextureRegion chosen = balloonVariants[idx].found() ? balloonVariants[idx] : region;
        if (!chosen.found()) return;

        float grow = hatchGrow.get(unit.id, 1f);
        float diveProg = SpreadSystem.getAirDiveProgress(unit);
        float rndScl = Mathf.randomSeed(unit.id + 5, 0.75f, 1.00f);

        float bobY = (1f - diveProg) * Mathf.sin(Time.time + unit.id * 9f, 24f, 2.2f);
        float puff = SpreadSystem.breatheScale(unit.id * 11f, 32f, 0.06f);
        float diveScl = Mathf.lerp(1f, 0.48f, diveProg);

        // Neutral gentle left/right balloon tilt (no forced front/back turning!)
        float gentleSwayRot = Mathf.sin(Time.time + unit.id * 17f, 48f, 14f);

        float w = chosen.width * chosen.scl() * rndScl * grow * puff * diveScl;
        float h = chosen.height * chosen.scl() * rndScl * grow * puff * diveScl;

        Draw.z(Layer.flyingUnit);
        Draw.color(Color.white);
        Draw.rect(chosen, unit.x, unit.y + bobY, w, h, gentleSwayRot);
        Draw.reset();
    }
}
