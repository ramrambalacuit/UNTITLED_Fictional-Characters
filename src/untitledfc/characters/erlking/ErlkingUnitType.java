package untitledfc.characters.erlking;

import arc.Core;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.IntMap;
import arc.util.Time;
import mindustry.Vars;
import mindustry.entities.Units;
import mindustry.gen.Groups;
import mindustry.gen.MechUnit;
import mindustry.gen.Mechc;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.type.UnitType;
import untitledfc.content.ModStatuses;

public class ErlkingUnitType extends UnitType {
    /** High vision range (in world units; 280 wu = 35 tiles) used to detect enemies and trigger Run mode. */
    public float viewRange = 280f;

    private final String spritePrefix;
    private final IntMap<ErlkingAnimState> animStates = new IntMap<>();
    private final ErlkingAnimState fallbackState = new ErlkingAnimState();
    private int cleanupTick = 0;

    public TextureRegion headRegion;
    public TextureRegion upperScarfRegion;
    public TextureRegion upperScarfTailRegion;
    public TextureRegion lowerScarfRegion;
    public TextureRegion shoulderRegion;
    public TextureRegion bodyRegion;
    public TextureRegion armRegion;
    public TextureRegion handRegion;
    public TextureRegion footRegion;

    public ErlkingUnitType(String name) {
        super(name);
        spritePrefix = Vars.content.transformName("erlking");
        constructor = MechUnit::create;

        // Walk speed is base speed; Run mode applies ModStatuses.erlkingRun (1.90x) when an enemy is seen.
        speed = 0.65f;
        hitSize = 14f;
        health = 1200f;
        armor = 6f;
        rotateSpeed = 4.6f;
        fogRadius = 35f;
        omniMovement = true;
        faceTarget = true;

        // No weapon or attack range yet (will be added when his weapon & abilities are built).
        canAttack = false;

        // Disable vanilla mech sway/cell/outlines so our layered human rig controls everything
        mechSideSway = 0f;
        mechFrontSway = 0f;
        mechStride = 1.6f;
        mechStepParticles = true;
        outlines = false;
        drawCell = false;
    }

    @Override
    public void load() {
        super.load();

        headRegion = findPart("head");
        upperScarfRegion = findPart("upperScarf");
        upperScarfTailRegion = findPart("upperScarf-tail");
        lowerScarfRegion = findPart("lowerScarf");
        shoulderRegion = findPart("shoulder");
        bodyRegion = findPart("body");
        armRegion = findPart("arm");
        handRegion = findPart("hand");
        footRegion = findPart("foot");

        if (!region.found()) region = bodyRegion;
        if (!previewRegion.found()) previewRegion = headRegion;
        if (!fullIcon.found()) fullIcon = headRegion;
        if (!uiIcon.found()) uiIcon = headRegion;
    }

    @Override
    public void loadIcon() {
        super.loadIcon();
        if (!uiIcon.found()) {
            uiIcon = Core.atlas.find(spritePrefix + "-head");
        }
        if (!fullIcon.found()) {
            fullIcon = uiIcon;
        }
    }

    private TextureRegion findPart(String suffix) {
        return Core.atlas.find(spritePrefix + "-" + suffix);
    }

    @Override
    public void update(Unit unit) {
        super.update(unit);

        ErlkingAnimState state = animStates.get(unit.id);
        if (state == null) {
            state = new ErlkingAnimState();
            state.prevBodyRot = unit.rotation;
            animStates.put(unit.id, state);
        }

        float dt = Math.max(Time.delta, 0.001f);

        // Scan for enemies within high viewRange every ~6 ticks (0.1s)
        state.targetCheckTimer -= dt;
        if (state.targetCheckTimer <= 0f) {
            state.targetCheckTimer = 6f;
            Teamc seenEnemy = Units.closestTarget(
                    unit.team,
                    unit.x,
                    unit.y,
                    viewRange,
                    u -> u.checkTarget(targetAir, targetGround),
                    t -> targetGround
            );
            state.isRunning = seenEnemy != null;
        }

        // Apply/refresh sprint status only while an enemy is spotted
        if (state.isRunning && ModStatuses.erlkingRun != null) {
            unit.apply(ModStatuses.erlkingRun, 8f);
        }
        state.runBlend = Mathf.lerpDelta(state.runBlend, state.isRunning ? 1f : 0f, 0.14f);

        // Normalize movement activity against walk speed (smoothly handles walk & run)
        float maxWalkSpd = Math.max(speed, 0.01f);
        float speedRatio = Mathf.clamp(unit.vel.len() / maxWalkSpd, 0f, 1.4f);
        state.moveBlend = Mathf.lerpDelta(state.moveBlend, Mathf.clamp(speedRatio, 0f, 1f), 0.16f);

        // Angular turn speed of the upper body
        float dRot = signedAngleDiff(unit.rotation, state.prevBodyRot);
        state.prevBodyRot = unit.rotation;
        float instTurnVel = dRot / dt;
        state.turnVel = Mathf.lerpDelta(state.turnVel, instTurnVel, 0.22f);

        // Head lags slightly behind sudden torso turns, then catches up
        state.headLag = Mathf.clamp(Mathf.lerpDelta(state.headLag, -state.turnVel * 2.0f, 0.18f), -14f, 14f);

        // Velocity projected onto facing (forward) and right (sideways) axes
        float fCos = Mathf.cosDeg(unit.rotation);
        float fSin = Mathf.sinDeg(unit.rotation);
        float forwardVel = (unit.vel.x * fCos + unit.vel.y * fSin) / maxWalkSpd;
        float sideVel = (unit.vel.x * fSin - unit.vel.y * fCos) / maxWalkSpd;

        // Cloth spring-damper for upperScarf-tail (stronger trail & whip during run)
        float targetTailAngle = Mathf.clamp(-state.turnVel * 5.0f - sideVel * 14f, -32f, 32f);
        float springForce = (targetTailAngle - state.tailAngle) * 0.065f;
        state.tailVel = (state.tailVel + springForce * dt) * (float) Math.pow(0.84, dt);
        state.tailAngle = Mathf.clamp(state.tailAngle + state.tailVel * dt, -36f, 36f);

        float targetTrail = Mathf.clamp(forwardVel * (0.65f + 0.35f * state.runBlend), -0.35f, 1.45f);
        state.tailTrail = Mathf.lerpDelta(state.tailTrail, targetTrail, 0.15f);

        // Periodic cleanup of removed units
        if (animStates.size > 48 && ++cleanupTick >= 180) {
            cleanupTick = 0;
            var iter = animStates.entries();
            while (iter.hasNext()) {
                var entry = iter.next();
                if (Groups.unit.getByID(entry.key) == null) {
                    iter.remove();
                }
            }
        }
    }

    @Override
    public void killed(Unit unit) {
        super.killed(unit);
        animStates.remove(unit.id);
    }

    @Override
    public void drawMech(Mechc mech) {
        // Rendered inside drawBody() so Foot stays on the lowest layer.
    }

    @Override
    public void drawBody(Unit unit) {
        ErlkingAnimState state = animStates.get(unit.id);
        if (state == null) {
            state = fallbackState;
        }
        ErlkingRenderer.draw(this, unit, state);
    }

    private static float signedAngleDiff(float target, float source) {
        return Mathf.mod(target - source + 180f, 360f) - 180f;
    }
}
