package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.IntFloatMap;
import arc.util.Time;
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
        constructor = UnitEntity::create;
        aiController = AirSeedlerAI::new;

        health = 70f;
        armor = 0f;
        speed = 1.12f;
        accel = 0.032f; // Starts slow, smoothly catches up speed
        drag = 0.025f;  // Smooth balloon glide
        hitSize = 9f;
        range = 16f;
        rotateSpeed = 4.5f;
        useUnitCap = false;
        drawCell = false;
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

        // Slow grow on hatch up to 48x48px!
        float grow = hatchGrow.get(unit.id, 0.15f);
        if (grow < 1f) {
            grow = Math.min(1f, grow + Time.delta / 75f);
            hatchGrow.put(unit.id, grow);
        }

        // Seed Pod smoke trail while gliding!
        if (unit.moving() && Mathf.chanceDelta(0.45)) {
            SpreadSystem.spawnBalloonTrail(unit);
        }

        // 3x Fire weakness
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
        if (!mindustry.Vars.headless) {
            SpreadTreeBlock.spreadGrowEffect.at(unit.x, unit.y);
            Sounds.plantBreak.at(unit.x, unit.y, 1.15f, 0.5f);
        }
    }

    @Override
    public void drawBody(Unit unit) {
        int idx = Mathf.mod(unit.id, 2);
        TextureRegion chosen = balloonVariants[idx].found() ? balloonVariants[idx] : region;
        if (!chosen.found()) return;

        float grow = hatchGrow.get(unit.id, 1f);
        float diveProg = SpreadSystem.getAirDiveProgress(unit);

        // Alive idle bob + puff/deflate breathing!
        float bobY = (1f - diveProg) * Mathf.sin(Time.time + unit.id * 9f, 22f, 2.2f);
        float puff = SpreadSystem.breatheScale(unit.id * 11f, 32f, 0.07f);
        float diveScl = Mathf.lerp(1f, 0.48f, diveProg); // Shrinks downward during suicide dive!

        // 4-way facing rotation
        float snapRot = Math.round(unit.rotation / 90f) * 90f - 90f;

        float w = chosen.width * chosen.scl() * grow * puff * diveScl;
        float h = chosen.height * chosen.scl() * grow * puff * diveScl;

        Draw.z(Layer.flyingUnit);
        Draw.color(Color.white);
        Draw.rect(chosen, unit.x, unit.y + bobY, w, h, snapRot);
        Draw.reset();
    }
}
