package untitledfc.characters.erlking;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.IntMap;
import arc.util.Time;
import mindustry.Vars;
import mindustry.gen.MechUnit;
import mindustry.gen.Mechc;
import mindustry.gen.Unit;
import mindustry.type.UnitType;

public class ErlkingUnitType extends UnitType {
    // Joint pivots and offsets in world units (1 px = 0.25 world units on a 100x100 sprite).
    // You can fine-tune these numbers anytime to match joint sockets perfectly.
    private static final float SHOULDER_PIVOT_X = 2.25f;
    private static final float SHOULDER_PIVOT_Y = 0.25f;
    private static final float HAND_PIVOT_X = 2.75f;
    private static final float HAND_PIVOT_Y = -0.50f;
    private static final float FOOT_PIVOT_X = 1.25f;
    private static final float FOOT_PIVOT_Y = 0.00f;
    private static final float SCARF_TAIL_PIVOT_X = 0.00f;
    private static final float SCARF_TAIL_PIVOT_Y = -1.25f;

    private final String spritePrefix;
    private final IntMap<AnimState> animStates = new IntMap<>();
    private final AnimState fallbackState = new AnimState();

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

        // Base stats (placeholder until we add his 10 abilities)
        speed = 0.85f;
        hitSize = 14f;
        health = 1200f;
        armor = 6f;
        rotateSpeed = 4.5f;
        omniMovement = true;
        faceTarget = true;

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

        // Fallback icons if there is no combined erlking.png sprite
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

        AnimState state = animStates.get(unit.id);
        if (state == null) {
            state = new AnimState();
            state.prevBodyRot = unit.rotation;
            animStates.put(unit.id, state);
        }

        float dt = Math.max(Time.delta, 0.001f);
        float maxSpd = Math.max(speed, 0.01f);
        float speedRatio = Mathf.clamp(unit.vel.len() / maxSpd, 0f, 1.35f);

        // Smooth blend between idle (0) and walking (1)
        state.moveBlend = Mathf.lerpDelta(state.moveBlend, Mathf.clamp(speedRatio, 0f, 1f), 0.14f);

        // Angular turn speed of the upper body
        float dRot = signedAngleDiff(unit.rotation, state.prevBodyRot);
        state.prevBodyRot = unit.rotation;
        float instTurnVel = dRot / dt;
        state.turnVel = Mathf.lerpDelta(state.turnVel, instTurnVel, 0.22f);

        // Head lags slightly behind sudden torso turns, then catches up
        state.headLag = Mathf.clamp(Mathf.lerpDelta(state.headLag, -state.turnVel * 2.0f, 0.18f), -14f, 14f);

        // Project unit velocity onto facing (forward) and right (sideways) axes
        float fCos = Mathf.cosDeg(unit.rotation);
        float fSin = Mathf.sinDeg(unit.rotation);
        float forwardVel = (unit.vel.x * fCos + unit.vel.y * fSin) / maxSpd;
        float sideVel = (unit.vel.x * fSin - unit.vel.y * fCos) / maxSpd;

        // Cloth spring-damper for the upperScarf-tail
        float targetTailAngle = Mathf.clamp(-state.turnVel * 5.0f - sideVel * 16f, -30f, 30f);
        float springForce = (targetTailAngle - state.tailAngle) * 0.065f;
        state.tailVel = (state.tailVel + springForce * dt) * (float) Math.pow(0.84, dt);
        state.tailAngle = Mathf.clamp(state.tailAngle + state.tailVel * dt, -34f, 34f);

        // Scarf stretches slightly backward when moving forward
        float targetTrail = Mathf.clamp(forwardVel * 0.75f, -0.35f, 1.15f);
        state.tailTrail = Mathf.lerpDelta(state.tailTrail, targetTrail, 0.15f);

        // Periodic cleanup of removed units so the map stays small
        if (animStates.size > 48 && ((int) Time.time) % 180 == 0) {
            var iter = animStates.entries();
            while (iter.hasNext()) {
                var entry = iter.next();
                if (Vars.Groups.unit.getByID(entry.key) == null) {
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
        // Handled inside drawBody() so Feet stay cleanly on the lowest layer.
    }

    @Override
    public void drawBody(Unit unit) {
        AnimState state = animStates.get(unit.id);
        if (state == null) {
            state = fallbackState;
        }

        Mechc mech = unit instanceof Mechc m ? m : null;
        float elev = unit.elevation;
        float move = state.moveBlend * (1f - elev);

        // Mindustry mech gait phase: sin oscillates [-1, +1] left/right step
        float walkRaw = mech != null ? mech.walkExtend(true) : 0f;
        float gaitSin = Mathf.lerp(Mathf.sin(walkRaw, 2f / Mathf.PI, 1f), 0f, elev);
        float gaitCos = Mathf.lerp(Mathf.cos(walkRaw, 2f / Mathf.PI, 1f), 1f, elev);
        float doubleBob = -Mathf.cos(walkRaw * Mathf.PI) * 0.28f * move;

        // Subtle idle breathing (even when standing still)
        float breathTime = Time.time * 0.055f + (unit.id % 17) * 0.4f;
        float breath = Mathf.sin(breathTime);
        float idleSway = Mathf.sin(Time.time * 0.032f + unit.id) * (1f - move);

        // Lower body (feet) faces movement direction; upper body faces aim rotation
        float legBaseRot = mech != null ? mech.baseRotation() : unit.rotation;
        float bodyRot = unit.rotation;

        // Human upper-body walk biomechanics
        float torsoTwist = -gaitSin * 5.5f * move + idleSway * 1.2f;
        float weightShiftX = -gaitSin * 0.40f * move;
        float forwardLean = 0.45f * move + breath * 0.08f;

        // 1. FOOT (bottom-most layer, mirrored)
        drawFeet(unit, legBaseRot, gaitSin, gaitCos, move);

        // 2. HAND & 3. ARM (opposite arm-leg swing, mirrored)
        // Right side (+1) swings opposite right leg (+gaitSin -> -armPhase)
        float rightArmSwing = -gaitSin * 15f * move + breath * 1.8f;
        float leftArmSwing = gaitSin * 15f * move + breath * 1.8f;

        // Layer 2: Hands (inherit shoulder pivot + arm swing + wrist bend)
        drawLimbHand(unit, bodyRot, torsoTwist, weightShiftX, forwardLean + doubleBob, rightArmSwing, -gaitCos * 6f * move, false);
        drawLimbHand(unit, bodyRot, torsoTwist, weightShiftX, forwardLean + doubleBob, leftArmSwing, gaitCos * 6f * move, true);

        // Layer 3: Arms
        drawLimbArm(unit, bodyRot, torsoTwist, weightShiftX, forwardLean + doubleBob, rightArmSwing, false);
        drawLimbArm(unit, bodyRot, torsoTwist, weightShiftX, forwardLean + doubleBob, leftArmSwing, true);

        // Layer 4: Body
        applyColor(unit);
        drawPart(bodyRegion, unit.x, unit.y, bodyRot,
                weightShiftX, forwardLean + doubleBob,
                0f, 0f, torsoTwist, false);

        // Layer 5: Shoulder (mirrored, rolls slightly with arm swing + breathing)
        float rightShoulderRot = torsoTwist + rightArmSwing * 0.25f;
        float leftShoulderRot = torsoTwist + leftArmSwing * 0.25f;
        drawPart(shoulderRegion, unit.x, unit.y, bodyRot,
                weightShiftX + breath * 0.06f, forwardLean + doubleBob - gaitSin * 0.18f * move,
                SHOULDER_PIVOT_X, SHOULDER_PIVOT_Y, rightShoulderRot, false);
        drawPart(shoulderRegion, unit.x, unit.y, bodyRot,
                -weightShiftX + breath * 0.06f, forwardLean + doubleBob + gaitSin * 0.18f * move,
                SHOULDER_PIVOT_X, SHOULDER_PIVOT_Y, -leftShoulderRot, true);

        // Layer 6: LowerScarf (lags slightly behind torso twist)
        float lowerScarfTwist = torsoTwist * 0.85f + state.tailAngle * 0.10f;
        drawPart(lowerScarfRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.9f, forwardLean + doubleBob * 0.9f + breath * 0.05f,
                0f, 0f, lowerScarfTwist, false);

        // Layer 7: UpperScarf Tail (cloth wind ripple + turn whip)
        float windWave = Mathf.sin(Time.time * (0.07f + 0.10f * move) + unit.id) * (3.5f + 8.5f * move);
        float tailRot = torsoTwist * 0.45f + state.tailAngle + windWave;
        drawPart(upperScarfTailRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.7f, forwardLean * 0.7f - state.tailTrail + doubleBob * 0.6f,
                SCARF_TAIL_PIVOT_X, SCARF_TAIL_PIVOT_Y, tailRot, false);

        // Layer 8: UpperScarf (blends between torso and head rotation)
        float upperScarfTwist = torsoTwist * 0.55f + state.headLag * 0.25f;
        drawPart(upperScarfRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.75f, forwardLean * 0.85f + doubleBob * 0.75f + breath * 0.04f,
                0f, 0f, upperScarfTwist, false);

        // Layer 9: Head (top-most layer, stabilizes against torso twist)
        float headTwist = torsoTwist * 0.25f + state.headLag + idleSway * 1.4f;
        drawPart(headRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.5f, forwardLean * 0.6f + doubleBob * 0.55f,
                0f, 0f, headTwist, false);

        Draw.reset();
    }

    private void drawFeet(Unit unit, float legBaseRot, float gaitSin, float gaitCos, float move) {
        // Right foot (+1) and Left foot (-1) stride opposite each other
        float strideLen = 2.4f * move;
        float rightStep = gaitSin * strideLen;
        float leftStep = -gaitSin * strideLen;

        // Draw the trailing foot first so the forward-stepping foot renders cleanly on top
        boolean rightFirst = rightStep <= leftStep;
        drawSingleFoot(unit, legBaseRot, rightFirst ? rightStep : leftStep, gaitCos, move, !rightFirst);
        drawSingleFoot(unit, legBaseRot, rightFirst ? leftStep : rightStep, -gaitCos, move, rightFirst);
    }

    private void drawSingleFoot(Unit unit, float legBaseRot, float stepY, float stepLiftCos, float move, boolean mirrorLeft) {
        // Slight darkening when foot is behind the body for top-down depth
        float backAmount = Mathf.clamp(-stepY / 2.4f, 0f, 1f);
        applyColor(unit);
        Draw.color(TmpColor.set(Draw.getColor()).lerp(mechLegColor, backAmount * 0.55f));

        // Subtle outward toe angle + step swing
        float toeOut = 3.5f;
        float stepRot = (stepY * 2.2f) + toeOut + stepLiftCos * 2.0f * move;
        drawPart(footRegion, unit.x, unit.y, legBaseRot,
                0f, stepY,
                FOOT_PIVOT_X, FOOT_PIVOT_Y, mirrorLeft ? -stepRot : stepRot, mirrorLeft);
    }

    private void drawLimbArm(Unit unit, float bodyRot, float torsoTwist, float shiftX, float shiftY, float armSwing, boolean mirrorLeft) {
        applyColor(unit);
        float rot = torsoTwist + armSwing;
        // Slight elbow forward reach when arm swings forward
        float reachY = Mathf.max(0f, armSwing) * 0.03f;
        drawPart(armRegion, unit.x, unit.y, bodyRot,
                mirrorLeft ? -shiftX : shiftX, shiftY + reachY,
                SHOULDER_PIVOT_X, SHOULDER_PIVOT_Y, mirrorLeft ? -rot : rot, mirrorLeft);
    }

    private void drawLimbHand(Unit unit, float bodyRot, float torsoTwist, float shiftX, float shiftY, float armSwing, float wristLag, boolean mirrorLeft) {
        applyColor(unit);
        // Hand rotates with the shoulder/arm, plus extra wrist/forearm bend
        float armRot = torsoTwist + armSwing;
        float handRot = armRot + wristLag;
        float reachY = Mathf.max(0f, armSwing) * 0.045f;

        // First compute shoulder swing offset of the hand pivot
        float rad = (mirrorLeft ? -armRot : armRot) * Mathf.degRad;
        float px = mirrorLeft ? -SHOULDER_PIVOT_X : SHOULDER_PIVOT_X;
        float hx = mirrorLeft ? -HAND_PIVOT_X : HAND_PIVOT_X;
        float dx = hx - px;
        float dy = HAND_PIVOT_Y - SHOULDER_PIVOT_Y;
        float swungPivotX = px + dx * Mathf.cos(rad) - dy * Mathf.sin(rad);
        float swungPivotY = SHOULDER_PIVOT_Y + dx * Mathf.sin(rad) + dy * Mathf.cos(rad);

        drawPart(handRegion, unit.x, unit.y, bodyRot,
                (mirrorLeft ? -shiftX : shiftX) + (swungPivotX - hx),
                shiftY + reachY + (swungPivotY - HAND_PIVOT_Y),
                HAND_PIVOT_X, HAND_PIVOT_Y, mirrorLeft ? -handRot : handRot, mirrorLeft);
    }

    /**
     * Draws a 100x100 sprite rotated around a character-local pivot (pivotX, pivotY),
     * then shifted by (localX, localY), with optional horizontal mirroring across the spine.
     */
    private void drawPart(TextureRegion region, float unitX, float unitY, float bodyRot,
                          float localX, float localY, float pivotX, float pivotY,
                          float localRot, boolean mirrorX) {
        if (region == null || !region.found()) return;

        float px = mirrorX ? -pivotX : pivotX;
        float lx = mirrorX ? -localX : localX;
        float rot = mirrorX ? -localRot : localRot;

        float cos = Mathf.cosDeg(rot);
        float sin = Mathf.sinDeg(rot);
        float dx = -px;
        float dy = -pivotY;
        float cx = px + (dx * cos - dy * sin) + lx;
        float cy = pivotY + (dx * sin + dy * cos) + localY;

        float baseAngle = bodyRot - 90f;
        float bCos = Mathf.cosDeg(baseAngle);
        float bSin = Mathf.sinDeg(baseAngle);
        float wx = unitX + (cx * bCos - cy * bSin);
        float wy = unitY + (cx * bSin + cy * bCos);

        Draw.xscl = mirrorX ? -1f : 1f;
        Draw.rect(region, wx, wy, baseAngle + rot);
        Draw.xscl = 1f;
    }

    private static float signedAngleDiff(float target, float source) {
        return Mathf.mod(target - source + 180f, 360f) - 180f;
    }

    private static final Color TmpColor = new Color();

    private static class AnimState {
        float prevBodyRot;
        float turnVel;
        float moveBlend;
        float headLag;
        float tailAngle;
        float tailVel;
        float tailTrail;
    }
}
