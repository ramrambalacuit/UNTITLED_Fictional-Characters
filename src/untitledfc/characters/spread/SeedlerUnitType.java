package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.StatusEffects;
import mindustry.entities.Fires;
import mindustry.entities.Leg;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.gen.LegsUnit;
import mindustry.gen.Legsc;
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
    private boolean customLegsLoaded = false;

    public SeedlerUnitType(String name, int legs, boolean hideFromMenu) {
        super(name);
        localizedName = "[#6b0b0b]SEEDLER[]";
        outlineColor = Color.valueOf("3C2B1A");
        hidden = true;
        constructor = LegsUnit::create;
        aiController = InfectedMeleeAI::new;

        health = 80f;
        armor = 0f;
        speed = 0.92f;
        accel = 0.08f; // Organic startup momentum
        drag = 0.06f;
        hitSize = 7f;
        range = 14f;
        rotateSpeed = 8f;
        useUnitCap = false;
        drawCell = false;
        targetAir = false;
        targetGround = true;

        legCount = legs;
        legLength = 7.5f;
        legBaseOffset = 2f;
        legExtension = -2f;
        legMinLength = 0.4f;
        legMaxLength = 1.15f;
        legSpeed = 0.28f;
        legGroupSize = 2;
        rippleScale = 0.08f;

        weapons.add(new Weapon("seedler-bite") {{
            x = 0f;
            y = 0f;
            mirror = false;
            reload = 38f;
            shootCone = 180f;
            shootSound = Sounds.none;
            bullet = new BasicBulletType(3.4f, 6f) {{
                width = 0f;
                height = 0f;
                lifetime = 4f;
                hitSize = 7f;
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
        customLegsLoaded = customLeg.found();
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
        if (!Vars.headless) {
            SpreadTreeBlock.spreadGrowEffect.at(unit.x, unit.y);
            Sounds.plantBreak.at(unit.x, unit.y, 1.15f, 0.5f);
        }
    }

    @Override
    public <T extends Unit & Legsc> void drawLegs(T unit) {
        if (!customLegsLoaded) {
            super.drawLegs(unit);
            return;
        }

        Draw.z(Layer.groundUnit - 0.03f);
        Draw.color();
        for (Leg leg : unit.legs()) {
            Tmp.v1.set(leg.base).sub(unit.x, unit.y).setLength(legBaseOffset).add(unit.x, unit.y);
            drawUpSegment(legRegion, Tmp.v1.x, Tmp.v1.y, leg.joint.x, leg.joint.y);
            drawUpSegment(legBaseRegion, leg.joint.x, leg.joint.y, leg.base.x, leg.base.y);
            if (jointRegion.found()) {
                Draw.rect(jointRegion, leg.joint.x, leg.joint.y);
            }
            if (footRegion.found()) {
                Draw.rect(footRegion, leg.base.x, leg.base.y, Angles.angle(leg.joint.x, leg.joint.y, leg.base.x, leg.base.y) - 90f);
            }
        }
        Draw.reset();
    }

    private void drawUpSegment(TextureRegion reg, float x1, float y1, float x2, float y2) {
        if (!reg.found()) return;
        float len = Mathf.dst(x1, y1, x2, y2);
        if (len < 0.1f) return;
        float ang = Angles.angle(x1, y1, x2, y2) - 90f;
        float w = reg.width * reg.scl();
        Draw.rect(reg, (x1 + x2) * 0.5f, (y1 + y2) * 0.5f, w, len, ang);
    }

    @Override
    public void drawBody(Unit unit) {
        int idx = Mathf.mod(unit.id, 4);
        TextureRegion chosen = bodyVariants[idx].found() ? bodyVariants[idx] : region;

        float spinOffset = Mathf.randomSeed(unit.id, 0f, 360f);
        float drawRot = unit.rotation - 90f + spinOffset * 0.25f;
        float puff = SpreadSystem.breatheScale(unit.id * 9f, 30f, 0.055f);

        drawTentacles(unit);

        Draw.z(Layer.groundUnit + 0.05f);
        if (chosen.found()) {
            Draw.color(Color.white);
            Draw.rect(chosen, unit.x, unit.y,
                chosen.width * chosen.scl() * puff,
                chosen.height * chosen.scl() * puff, drawRot);
        }
        Draw.reset();
    }

    private void drawTentacles(Unit unit) {
        if (!tentacle1.found() && !tentacle2.found()) return;
        Draw.z(Layer.groundUnit + 0.03f);

        Unit latchedHost = SpreadSystem.getLatchedHost(unit);
        if (latchedHost != null && latchedHost.isAdded() && !latchedHost.dead) {
            float ang = unit.angleTo(latchedHost);
            float sx = unit.x + Angles.trnsx(ang, 4f);
            float sy = unit.y + Angles.trnsy(ang, 4f);
            drawJointedTentacle(unit.id, 0, sx, sy, ang, 2);
            return;
        }

        int tentacleCount = Mathf.randomSeed(unit.id + 11, 2, 3);
        int jointCount = Mathf.randomSeed(unit.id + 23, 2, 3);
        for (int t = 0; t < tentacleCount; t++) {
            float baseAng = unit.rotation + (360f / tentacleCount) * t + Mathf.sin(Time.time + unit.id * 3f + t * 20f, 12f, 22f);
            float sx = unit.x + Angles.trnsx(baseAng, 4.5f);
            float sy = unit.y + Angles.trnsy(baseAng, 4.5f);
            drawJointedTentacle(unit.id, t, sx, sy, baseAng, jointCount);
        }
    }

    private void drawJointedTentacle(int seed, int tIndex, float startX, float startY, float ang, int joints) {
        float cx = startX;
        float cy = startY;
        float curAng = ang;

        for (int j = 0; j < joints; j++) {
            boolean pickTwo = Mathf.randomSeed(seed * 17L + tIndex * 7L + j, 0, 1) == 1;
            TextureRegion seg = (pickTwo && tentacle2.found()) ? tentacle2 : (tentacle1.found() ? tentacle1 : tentacle2);
            if (!seg.found()) break;

            float segLen = Math.max(4f, seg.height * seg.scl());
            curAng += Mathf.sin(Time.time + seed + j * 15f + tIndex * 9f, 10f, 14f);
            float nx = cx + Angles.trnsx(curAng, segLen);
            float ny = cy + Angles.trnsy(curAng, segLen);
            Draw.rect(seg, (cx + nx) * 0.5f, (cy + ny) * 0.5f, seg.width * seg.scl(), segLen, curAng - 90f);
            cx = nx;
            cy = ny;
        }
    }
} 
