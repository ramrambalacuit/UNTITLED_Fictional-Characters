package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.IntMap;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.StatusEffects;
import mindustry.entities.Effect;
import mindustry.entities.Fires;
import mindustry.entities.Units;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.bullet.BulletType;
import mindustry.gen.MechUnit;
import mindustry.gen.Mechc;
import mindustry.gen.Sounds;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.type.UnitType;
import untitledfc.content.ModStatuses;

public class InfectedMaceUnitType extends UnitType {
    public TextureRegion customBase;
    public TextureRegion leftLeg;
    public TextureRegion rightLeg;
    public TextureRegion antiAirGun;
    public TextureRegion tentacleBase;
    public TextureRegion tentacleMid;
    public TextureRegion tentacleEnd;

    private final IntMap<MaceState> states = new IntMap<>();

    public static final BulletType antiAirSpore = new BasicBulletType(4.8f, 22f) {{
        width = 7f;
        height = 9f;
        lifetime = 48f;
        homingPower = 0.14f;
        homingRange = 140f;
        collidesAir = true;
        collidesGround = false;
        frontColor = Color.valueOf("b82222");
        backColor = Color.valueOf("3C2B1A");
        trailColor = Color.valueOf("5c0d0d");
        trailWidth = 1.5f;
        trailLength = 5;
        status = ModStatuses.spreadCorruption;
        statusDuration = 120f;
        shootEffect = Fx.none;
        smokeEffect = Fx.none;
        hitEffect = SpreadTreeBlock.spreadDecayEffect;
    }};

    public static class MaceState {
        public float gunOffX, gunOffY, gunRot = 90f, gunTimer;
        public float ramTimer;
        // 2 alternating rear butt-tentacles!
        public float[] tentProg = new float[2];   // 0..1 out, 1..0 back in
        public boolean[] tentOut = new boolean[2];
        public boolean[] tentHit = new boolean[2];
        public float[] tentTargetX = new float[2];
        public float[] tentTargetY = new float[2];
        public int nextTentacle = 0;
        public float tentCooldown = 0f;
    }

    public InfectedMaceUnitType(String name) {
        super(name);
        localizedName = "[#6b0b0b]Infected Mace[]";
        outlineColor = Color.valueOf("3C2B1A");
        hidden = false; // Visible in Unit Spawner for testing!
        constructor = MechUnit::create;
        aiController = InfectedMeleeAI::new;

        health = 1150f;
        armor = 4f;
        speed = 0.54f;
        accel = 0.055f;
        drag = 0.05f;
        hitSize = 13f;
        range = 60f;
        rotateSpeed = 4.8f;
        useUnitCap = false;
        drawCell = false;
        stepShake = 0f;
        targetAir = true;
        targetGround = true;
        deathExplosionEffect = Fx.none;
        deathSound = Sounds.plantBreak;
    }

    @Override
    public void load() {
        super.load();
        TextureRegion body = findUnitSprite("infected-mace");
        if (body.found()) {
            region = body;
            uiIcon = body;
            fullIcon = body;
        } else {
            TextureRegion fallback = Core.atlas.find("mace");
            if (fallback.found()) {
                region = fallback;
                uiIcon = fallback;
                fullIcon = fallback;
            }
        }

        customBase = findUnitSprite("infected-mace-base");
        if (!customBase.found()) customBase = Core.atlas.find("mace-base");

@Override
    public void load() {
        super.load();
        TextureRegion body = findUnitSprite("Infected-mace");
        if (!body.found()) body = findUnitSprite("infected-mace");
        if (body.found()) {
            region = body;
            uiIcon = body;
            fullIcon = body;
        } else {
            TextureRegion fallback = Core.atlas.find("mace");
            if (fallback.found()) {
                region = fallback;
                uiIcon = fallback;
                fullIcon = fallback;
            }
        }

        customBase = findUnitSprite("infected-mace-base");
        if (!customBase.found()) customBase = Core.atlas.find("mace-base");

        leftLeg = findUnitSprite("infected-mace-leg-l");
        if (!leftLeg.found()) leftLeg = Core.atlas.find("mace-leg");

        rightLeg = findUnitSprite("infected-mace-leg-r");
        if (!rightLeg.found()) rightLeg = Core.atlas.find("mace-leg");

        antiAirGun = findUnitSprite("infected-mace-antiAir");
        tentacleBase = findUnitSprite("infected-mace-base-tentacle");
        tentacleMid = findUnitSprite("infected-mace-tentacle");
        tentacleEnd = findUnitSprite("infected-mace-end-tentacle");
}
    }

    @Override
    public void update(Unit unit) {
        // Auto-convert to Nosoi team immediately even when spawned manually from Unit Spawner!
        if (unit.team != SpreadSystem.SPREAD_TEAM) {
            unit.team = SpreadSystem.SPREAD_TEAM;
        }
        super.update(unit);

        // 1.5x Fire weakness for infected units
        boolean onFire = Fires.has(unit.tileX(), unit.tileY())
            || unit.hasEffect(StatusEffects.burning)
            || unit.hasEffect(StatusEffects.melting);
        if (onFire) {
            unit.damageContinuousPierce(Time.delta * 0.45f);
            if (Mathf.chanceDelta(0.15)) {
                SpreadTreeBlock.spreadBurnEffect.at(unit.x + Mathf.range(5f), unit.y + Mathf.range(5f));
            }
        }

        MaceState st = getState(unit);
        float dt = Time.delta;

        // 1. Ramming damage on charge contact (no gun attack when ramming)
        if (st.ramTimer > 0f) st.ramTimer -= dt;
        if (unit.vel.len() > 0.35f && st.ramTimer <= 0f) {
            Unit ramVictim = Units.closestEnemy(unit.team, unit.x, unit.y, hitSize + 6f, u -> u.isGrounded());
            if (ramVictim != null) {
                st.ramTimer = 28f;
                ramVictim.damage(48f);
                ramVictim.vel.add(Tmp.v1.trns(unit.angleTo(ramVictim), 3.2f));
                SpreadSystem.applyUnitCorruption(ramVictim, 0.35f);
                SpreadTreeBlock.spreadDecayEffect.at(ramVictim.x, ramVictim.y);
            }
        }

        // 2. Random Anti-Air Homing Gun with random fire rate
        st.gunTimer -= dt;
        Unit airTarget = Units.closestEnemy(unit.team, unit.x, unit.y, 176f, Unit::isFlying);
        if (airTarget != null) {
            float gx = unit.x + Angles.trnsx(unit.rotation - 90f, st.gunOffX, st.gunOffY);
            float gy = unit.y + Angles.trnsy(unit.rotation - 90f, st.gunOffX, st.gunOffY);
            st.gunRot = Angles.moveToward(st.gunRot, Angles.angle(gx, gy, airTarget.x, airTarget.y), 7f * dt);
            if (st.gunTimer <= 0f) {
                st.gunTimer = Mathf.random(22f, 52f);
                if (!Vars.net.client()) {
                    antiAirSpore.create(unit, unit.team, gx, gy, st.gunRot + Mathf.range(12f));
                }
                Sounds.plantBreak.at(gx, gy, 1.5f, 0.35f);
            }
        } else {
            st.gunRot = Angles.moveToward(st.gunRot, unit.rotation, 3f * dt);
        }

        // 3. Two Alternating Rear Butt-Tentacles (attacks nearby targets even behind the unit!)
        if (st.tentCooldown > 0f) st.tentCooldown -= dt;
        Teamc meleeTarget = Units.closestTarget(unit.team, unit.x, unit.y, 62f,
            u -> u.isGrounded(), b -> b.block.targetable);

        if (meleeTarget != null && st.tentCooldown <= 0f) {
            int idx = st.nextTentacle;
            if (!st.tentOut[idx] && st.tentProg[idx] <= 0.01f) {
                st.tentOut[idx] = true;
                st.tentHit[idx] = false;
                st.tentTargetX[idx] = meleeTarget.x();
                st.tentTargetY[idx] = meleeTarget.y();
                st.nextTentacle = 1 - idx;
                st.tentCooldown = 16f;
            }
        }

        for (int i = 0; i < 2; i++) {
            if (st.tentOut[i]) {
                st.tentProg[i] = Math.min(1f, st.tentProg[i] + dt / 9f); // Fast poke out
                if (st.tentProg[i] >= 1f) {
                    st.tentOut[i] = false;
                    if (!st.tentHit[i]) {
                        st.tentHit[i] = true;
                        performTentaclePoke(unit, st.tentTargetX[i], st.tentTargetY[i]);
                    }
                }
            } else if (st.tentProg[i] > 0f) {
                st.tentProg[i] = Math.max(0f, st.tentProg[i] - dt / 12f); // Contracts back in
            }
        }
    }

    private void performTentaclePoke(Unit unit, float tx, float ty) {
        if (!Vars.net.client()) {
            Units.nearbyEnemies(unit.team, tx, ty, 16f, u -> {
                if (u.isGrounded()) {
                    u.damage(42f);
                    SpreadSystem.applyUnitCorruption(u, 0.35f);
                }
            });
            mindustry.world.Tile t = Vars.world.tileWorld(tx, ty);
            if (t != null && t.build != null && t.build.team != unit.team) {
                t.build.damage(42f);
            }
        }
        SpreadSystem.playThrustSound(tx, ty);
        SpreadTreeBlock.spreadDecayEffect.at(tx, ty);
    }

    @Override
    public void killed(Unit unit) {
        super.killed(unit);
        states.remove(unit.id);
        if (!Vars.headless) {
            SpreadTreeBlock.spreadGrowEffect.at(unit.x, unit.y);
            Sounds.plantBreak.at(unit.x, unit.y, 0.9f, 0.7f);
        }
    }

    @Override
    public void drawMech(Mechc mech) {
    }

    @Override
    public void drawBody(Unit unit) {
        MaceState st = getState(unit);
        float rot = unit.rotation - 90f;
        float walkCycle = unit.moving() ? Mathf.sin(Time.time + unit.id * 7f, 5.2f, 3.8f) : 0f;
        float puff = SpreadSystem.breatheScale(unit.id * 11f, 38f, 0.045f);

        // Draw rear alternating tentacles behind/reaching toward targets!
        drawRearTentacles(unit, st);

        Draw.z(Layer.groundUnit - 0.02f);
        if (leftLeg.found()) {
            Draw.rect(leftLeg, unit.x + Angles.trnsx(unit.rotation, walkCycle), unit.y + Angles.trnsy(unit.rotation, walkCycle), rot);
        }
        if (rightLeg.found()) {
            Draw.rect(rightLeg, unit.x + Angles.trnsx(unit.rotation, -walkCycle), unit.y + Angles.trnsy(unit.rotation, -walkCycle), rot);
        }

        Draw.z(Layer.groundUnit);
        if (customBase.found()) {
            Draw.rect(customBase, unit.x, unit.y,
                customBase.width * customBase.scl() * puff, customBase.height * customBase.scl() * puff, rot);
        }
        if (region.found()) {
            Draw.rect(region, unit.x, unit.y,
                region.width * region.scl() * puff, region.height * region.scl() * puff, rot);
        }

        // Random anti-air organic gun pod
        if (antiAirGun.found()) {
            float gx = unit.x + Angles.trnsx(rot, st.gunOffX, st.gunOffY);
            float gy = unit.y + Angles.trnsy(rot, st.gunOffX, st.gunOffY);
            Draw.z(Layer.groundUnit + 0.03f);
            Draw.rect(antiAirGun, gx, gy, st.gunRot - 90f);
        }
        Draw.reset();
    }

    private void drawRearTentacles(Unit unit, MaceState st) {
        if (!tentacleBase.found() && !tentacleMid.found() && !tentacleEnd.found()) return;

        // Starts at the rear/butt of Infected Mace!
        float rearX = unit.x - Angles.trnsx(unit.rotation, 6.5f);
        float rearY = unit.y - Angles.trnsy(unit.rotation, 6.5f);

        for (int i = 0; i < 2; i++) {
            float p = st.tentProg[i];
            if (p <= 0.02f) continue;

            float tipX = Mathf.lerp(rearX, st.tentTargetX[i], p);
            float tipY = Mathf.lerp(rearY, st.tentTargetY[i], p);
            float dist = Mathf.dst(rearX, rearY, tipX, tipY);
            float ang = Angles.angle(rearX, rearY, tipX, tipY);
            float sideCurve = (i == 0 ? 1f : -1f) * Mathf.sin(p * Mathf.pi) * 6.5f;

            // Stacked segments: 1 Base + 4 repeating Middle segments + 1 End poker!
            int midCount = 4;
            int totalSegs = midCount + 2;
            Draw.z(Layer.groundUnit + 0.04f);

            for (int s = 0; s < totalSegs; s++) {
                float f0 = (float) s / totalSegs;
                float f1 = (float) (s + 1) / totalSegs;
                float c0 = Mathf.sin(f0 * Mathf.pi) * sideCurve;
                float c1 = Mathf.sin(f1 * Mathf.pi) * sideCurve;

                float x0 = Mathf.lerp(rearX, tipX, f0) + Angles.trnsx(ang + 90f, c0);
                float y0 = Mathf.lerp(rearY, tipY, f0) + Angles.trnsy(ang + 90f, c0);
                float x1 = Mathf.lerp(rearX, tipX, f1) + Angles.trnsx(ang + 90f, c1);
                float y1 = Mathf.lerp(rearY, tipY, f1) + Angles.trnsy(ang + 90f, c1);

                TextureRegion segReg = (s == 0 && tentacleBase.found()) ? tentacleBase
                    : (s == totalSegs - 1 && tentacleEnd.found()) ? tentacleEnd
                    : (tentacleMid.found() ? tentacleMid : tentacleEnd);
                if (!segReg.found()) continue;

                // All 3 sprites point diagonally top-left (~135 deg), so ang - 135f aims straight!
                float segAng = Angles.angle(x0, y0, x1, y1) - 135f;
                float segLen = Math.max(3f, Mathf.dst(x0, y0, x1, y1) * 1.25f);
                Draw.rect(segReg, (x0 + x1) * 0.5f, (y0 + y1) * 0.5f, segLen, segLen, segAng);
            }
        }
    }
}
