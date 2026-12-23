package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.IntFloatMap;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.content.Fx;
import mindustry.content.StatusEffects;
import mindustry.entities.Effect;
import mindustry.entities.Fires;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.gen.MechUnit;
import mindustry.gen.Mechc;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import untitledfc.content.ModStatuses;
import untitledfc.content.ModUnits;

public class InfectedDaggerUnitType extends UnitType {
    public TextureRegion customBase;
    public TextureRegion leftLeg;
    public TextureRegion rightLeg;

    // Tracks thrust pull-back -> snap-forward animation per unit ID.
    private final IntFloatMap thrustAnim = new IntFloatMap();
    private final IntFloatMap thrustCooldown = new IntFloatMap();

    public static final Effect thrustStreakEffect = new Effect(16f, e -> {
        Draw.color(Color.valueOf("4a2e22"), Color.valueOf("7a0e0e"), e.fin());
        Lines.stroke(e.fout() * 2.4f);
        for (int i = -1; i <= 1; i++) {
            float ang = e.rotation + i * 11f;
            float len = 10f + e.fin() * 14f;
            Lines.lineAngle(e.x, e.y, ang, len);
        }
    });

    public InfectedDaggerUnitType(String name) {
        super(name);
        localizedName = "[#6b0b0b]Infected Dagger[]";
        constructor = MechUnit::create;
        aiController = InfectedMeleeAI::new;

        health = 320f;
        armor = 2f;
        speed = 0.62f;
        hitSize = 9f;
        range = 16f; // 2-tile melee thrust
        rotateSpeed = 6f;
        drawCell = false;
        stepShake = 0f;
        targetAir = false;
        targetGround = true;

        // Cap fixes: Prevents Mindustry from auto-killing our custom team units
        useUnitCap = false;
        ignoreUnitCap = true;

        weapons.add(new Weapon("nosoi-dagger-body-thrust") {{
            x = 0f;
            y = 0f;
            mirror = false;
            reload = 44f;
            shootCone = 45f;
            shootSound = Sounds.none;
            bullet = new BasicBulletType(4.2f, 38f) {{
                width = 0f;
                height = 0f;
                lifetime = 4.5f;
                hitSize = 10f;
                pierce = true;
                pierceBuilding = true;
                pierceCap = 4;
                status = ModStatuses.spreadCorruption;
                statusDuration = 180f;
                shootEffect = Fx.none;
                smokeEffect = Fx.none;
                despawnEffect = Fx.none;
                hitEffect = SpreadTreeBlock.spreadBreakEffect;
            }};
        }});
    }

    @Override
    public void load() {
        super.load();
        
        // Native death spawn: Spawns 1 Seedler when the Dagger dies.
        // We set it here in load() to ensure ModUnits.seedler is fully initialized first.
        deathExplosionUnit = ModUnits.seedler;

        TextureRegion customBody = findUnitSprite("infected-dagger");
        if (customBody.found()) {
            region = customBody;
            uiIcon = customBody;
            fullIcon = customBody;
        } else {
            TextureRegion fallback = Core.atlas.find("dagger");
            if (fallback.found()) {
                region = fallback;
                uiIcon = fallback;
                fullIcon = fallback;
            }
        }

        customBase = findUnitSprite("infected-dagger-base");
        if (!customBase.found()) customBase = Core.atlas.find("dagger-base");

        leftLeg = findUnitSprite("infected-dagger-leg-l");
        if (!leftLeg.found()) leftLeg = Core.atlas.find("dagger-leg");

        rightLeg = findUnitSprite("infected-dagger-leg-r");
        if (!rightLeg.found()) rightLeg = Core.atlas.find("dagger-leg");

        // Hide weapon arms since spikes are fused into the body sprite.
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

        // 3x Fire weakness
        boolean onFire = Fires.has(unit.tileX(), unit.tileY())
            || unit.hasEffect(StatusEffects.burning)
            || unit.hasEffect(StatusEffects.melting);
        if (onFire) {
            unit.damageContinuousPierce(Time.delta * 1.4f);
            if (Mathf.chanceDelta(0.15)) {
                SpreadTreeBlock.spreadBreakEffect.at(unit.x + Mathf.range(4f), unit.y + Mathf.range(4f));
            }
        }

        float anim = thrustAnim.get(unit.id, 0f);
        if (anim > 0f) {
            anim = Math.max(0f, anim - Time.delta);
            thrustAnim.put(unit.id, anim);
        }

        float cd = thrustCooldown.get(unit.id, 0f);
        if (cd > 0f) {
            cd = Math.max(0f, cd - Time.delta);
            thrustCooldown.put(unit.id, cd);
        }

        if (unit.isShooting && cd <= 0f) {
            thrustCooldown.put(unit.id, 42f);
            thrustAnim.put(unit.id, 14f); // 14 ticks: pull back -> snap forward
            unit.vel.add(Tmp.v1.trns(unit.rotation, 2.7f));
            thrustStreakEffect.at(unit.x, unit.y, unit.rotation);
            SpreadSystem.playThrustSound(unit.x, unit.y);
        }
    }

    @Override
    public void drawMech(Mechc mech) {
        // Custom left/right legs + base are drawn inside drawBody so thrust animation syncs cleanly.
    }

    @Override
    public void drawBody(Unit unit) {
        float rot = unit.rotation - 90f;
        float walkCycle = unit.moving() ? Mathf.sin(Time.time + unit.id * 7f, 4.5f, 3.2f) : 0f;

        // Pull back for first 4 ticks, then snap forward through enemy!
        float anim = thrustAnim.get(unit.id, 0f);
        float thrustOffset = 0f;
        if (anim > 10f) {
            thrustOffset = -2.8f;
        } else if (anim > 0f) {
            thrustOffset = (anim / 10f) * 6.5f;
        }

        float tx = Angles.trnsx(unit.rotation, thrustOffset);
        float ty = Angles.trnsy(unit.rotation, thrustOffset);

        Draw.z(Layer.groundUnit - 0.02f);
        if (leftLeg.found()) {
            float lx = Angles.trnsx(unit.rotation, walkCycle);
            float ly = Angles.trnsy(unit.rotation, walkCycle);
            Draw.rect(leftLeg, unit.x + lx, unit.y + ly, rot);
        }
        if (rightLeg.found()) {
            float rx = Angles.trnsx(unit.rotation, -walkCycle);
            float ry = Angles.trnsy(unit.rotation, -walkCycle);
            Draw.rect(rightLeg, unit.x + rx, unit.y + ry, rot);
        }

        Draw.z(Layer.groundUnit);
        if (customBase.found()) {
            Draw.rect(customBase, unit.x + tx * 0.5f, unit.y + ty * 0.5f, rot);
        }

        if (region.found()) {
            Draw.rect(region, unit.x + tx, unit.y + ty, rot);
        }
        Draw.reset();
    }
}
