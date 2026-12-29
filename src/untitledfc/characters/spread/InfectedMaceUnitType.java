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
import mindustry.world.Tile;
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
        public float[] tentProg = new float[2];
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
        hidden = false;
        constructor = MechUnit::create;
        aiController = InfectedMeleeAI::new;

        health = 1850f;
        armor = 5f;
        speed = 0.54f;
        accel = 0.055f;
        drag = 0.05f;
        hitSize = 13f;
        range = 60f;
        rotateSpeed = 4.8f;
        useUnitCap = false;
        drawCell = false;
        createScorch = false;
        createWreck = false;
        deathExplosionEffect = Fx.none;
        deathSound = Sounds.plantBreak;
        stepShake = 0f;
        targetAir = true;
        targetGround = true;
    }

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

    private TextureRegion findUnitSprite(String shortName) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
        return r.found() ? r : Core.atlas.find(shortName);
    }

    private MaceState getState(Unit unit) {
        MaceState st = states.get(unit.id);
        if (st == null) {
            st = new MaceState();
            st.gunOffX = Mathf.randomSeed(unit.id * 11L, -4.5f, 4.5f);
            st.gunOffY = Mathf.randomSeed(unit.id * 17L, -3.5f, 3.5f);
            st.gunTimer = Mathf.random(20f, 50f);
            states.put(unit.id, st);
        }
        return st;
    }

    @Override
    public void update(Unit unit) {
        if (unit.team != SpreadSystem.SPREAD_TEAM) {
            unit.team = SpreadSystem.SPREAD_TEAM;
        }
        super.update(unit);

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

        // Ramming collision damage
        if (st.ramTimer > 0f) st.ramTimer -= dt;
        if (unit.vel.len() > 0.35f && st.ramTimer <= 0f) {
            Unit ramVictim = Units.closestEnemy(unit.team, unit.x, unit.y, hitSize + 6f, u -> u.isGrounded());
            if (ramVictim != null) {
                st.ramTimer = 28f;
                ramVictim.damage(75f);
                ramVictim.vel.add(Tmp.v1.trns(unit.angleTo(ramVictim), 3.4f));
                SpreadSystem.applyUnitCorruption(ramVictim, 0.35f);
                SpreadTreeBlock.spreadDecayEffect.at(ramVictim.x, ramVictim.y);
            }
        }

        // Random Anti-Air Homing Gun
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

        // 2 Alternating Straight Rear Tail-Tentacles with random fire rate!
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
                st.tentCooldown = Mathf.random(14f, 34f); // Random organic fire rate
            }
        }

        for (int i = 0; i < 2; i++) {
            if (st.tentOut[i]) {
                st.tentProg[i] = Math.min(1f, st.tentProg[i] + dt / 8f);
                if (st.tentProg[i] >= 1f) {
                    st.tentOut[i] = false;
                    if (!st.tentHit[i]) {
                        st.tentHit[i] = true;
                        performTentaclePoke(unit, st.tentTargetX[i], st.tentTargetY[i]);
                    }
                }
            } else if (st.tentProg[i] > 0f) {
                st.tentProg[i] = Math.max(0f, st.tentProg[i] - dt / 11f);
            }
        }
    }

    private void performTentaclePoke(Unit unit, float tx, float ty) {
        if (!Vars.net.client()) {
            Units.nearbyEnemies(unit.team, tx, ty, 16f, u -> {
                if (u.isGrounded()) {
                    u.damage(68f);
                    SpreadSystem.applyUnitCorruption(u, 0.35f);
                }
            });
            Tile t = Vars.world.tileWorld(tx, ty);
            if (t != null && t.build != null && t.build.team != unit.team) {
                t.build.damage(68f);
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

        if (antiAirGun.found()) {
            float gx = unit.x + Angles.trnsx(rot, st.gunOffX, st.gunOffY);
            float gy = unit.y + Angles.trnsy(rot, st.gunOffX, st.gunOffY);
            Draw.z(Layer.groundUnit + 0.03f);
            Draw.rect(antiAirGun, gx, gy, st.gunRot - 90f);
        }
        Draw.reset();
    }

    // Connected straight extending tail tentacles (no sideways bending!)
    private void drawRearTentacles(Unit unit, MaceState st) {
        if (!tentacleBase.found() && !tentacleMid.found() && !tentacleEnd.found()) return;

        float rearX = unit.x - Angles.trnsx(unit.rotation, 6.0f);
        float rearY = unit.y - Angles.trnsy(unit.rotation, 6.0f);

        for (int i = 0; i < 2; i++) {
            float p = st.tentProg[i];
            if (p <= 0.02f) continue;

            float fullDist = Mathf.dst(rearX, rearY, st.tentTargetX[i], st.tentTargetY[i]);
            float curDist = Math.max(4f, fullDist * p);
            float ang = Angles.angle(rearX, rearY, st.tentTargetX[i], st.tentTargetY[i]);

            // Slight side offset so Tentacle 1 & 2 connect from left/right sides of the rear
            float sideOff = (i == 0 ? 1.8f : -1.8f);
            float startX = rearX + Angles.trnsx(ang + 90f, sideOff);
            float startY = rearY + Angles.trnsy(ang + 90f, sideOff);

            float segStep = 4.2f; // Tight overlap so 25x25 pieces stay 100% connected!
            int totalSegs = Math.max(2, Mathf.ceil(curDist / segStep));
            float actualStep = curDist / totalSegs;

            Draw.z(Layer.groundUnit + 0.04f);
            for (int s = 0; s < totalSegs; s++) {
                float d = (s + 0.5f) * actualStep;
                float sx = startX + Angles.trnsx(ang, d);
                float sy = startY + Angles.trnsy(ang, d);

                TextureRegion segReg = (s == 0 && tentacleBase.found()) ? tentacleBase
                    : (s == totalSegs - 1 && tentacleEnd.found()) ? tentacleEnd
                    : (tentacleMid.found() ? tentacleMid : tentacleEnd);
                if (!segReg.found()) continue;

                float drawSz = segReg.width * segReg.scl();
                float tailWiggle = Mathf.sin(Time.time + s * 6f + i * 15f, 10f, 4f);
                Draw.rect(segReg, sx, sy, drawSz, drawSz, (ang + tailWiggle) - 135f);
            }
        }
    }
}
