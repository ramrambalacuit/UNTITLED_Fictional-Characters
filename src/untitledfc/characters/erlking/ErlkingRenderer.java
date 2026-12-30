package untitledfc.characters.erlking;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.gen.Mechc;
import mindustry.gen.Unit;

/**
 * Handles layered 100x100 sprite rendering and human walk/run biomechanics for Erlking Heathcliff.
 * Layer order (bottom -> top):
 * Foot -> Hand -> Arm -> Body -> Shoulder -> LowerScarf -> UpperScarf Tail -> UpperScarf -> Head.
 */
public final class ErlkingRenderer {
    // Joint pivots in world units (1 px = 0.25 world units on a 100x100 sprite)
    private static final float SHOULDER_PIVOT_X = 2.25f;
    private static final float SHOULDER_PIVOT_Y = 0.25f;
    private static final float HAND_PIVOT_X = 2.75f;
    private static final float HAND_PIVOT_Y = -0.50f;
    private static final float FOOT_PIVOT_X = 1.25f;
    private static final float FOOT_PIVOT_Y = 0.00f;
    private static final float SCARF_TAIL_PIVOT_X = 0.00f;
    private static final float SCARF_TAIL_PIVOT_Y = -1.25f;

    private static final Color tmpColor = new Color();

    private ErlkingRenderer() {}

    public static void draw(ErlkingUnitType type, Unit unit, ErlkingAnimState state) {
        Mechc mech = unit instanceof Mechc m ? m : null;
        float elev = unit.elevation;
        float move = state.moveBlend * (1f - elev);
        float run = state.runBlend;

        // Mindustry mech gait phase: sin oscillates [-1, +1] for left/right stride
        float walkRaw = mech != null ? mech.walkExtend(true) : 0f;
        float gaitSin = Mathf.lerp(Mathf.sin(walkRaw, 2f / Mathf.PI, 1f), 0f, elev);
        float gaitCos = Mathf.lerp(Mathf.cos(walkRaw, 2f / Mathf.PI, 1f), 1f, elev);

        // Walk vs Run biomechanical parameters (smoothly blended by runBlend)
        float bounceAmp = Mathf.lerp(0.24f, 0.48f, run);
        float doubleBob = -Mathf.cos(walkRaw * Mathf.PI) * bounceAmp * move;

        float breathRate = Mathf.lerp(0.055f, 0.095f, run);
        float breathAmp = Mathf.lerp(1.0f, 1.5f, run);
        float breath = Mathf.sin(Time.time * breathRate + (unit.id % 17) * 0.4f) * breathAmp;
        float idleSway = Mathf.sin(Time.time * 0.032f + unit.id) * (1f - move);

        // Lower body (feet) aligns with movement direction; upper body faces aim/facing rotation
        float legBaseRot = mech != null ? mech.baseRotation() : unit.rotation;
        float bodyRot = unit.rotation;

        // Walk = upright, relaxed twist; Run = aggressive forward lean & deeper hip/shoulder counter-twist
        float twistAmp = Mathf.lerp(5.0f, 10.5f, run);
        float torsoTwist = -gaitSin * twistAmp * move + idleSway * 1.2f;
        float shiftAmp = Mathf.lerp(0.35f, 0.58f, run);
        float weightShiftX = -gaitSin * shiftAmp * move;
        float leanDist = Mathf.lerp(0.40f, 1.15f, run);
        float forwardLean = leanDist * move + breath * 0.08f + (run * 0.25f * (1f - move));

        // 1. FOOT (lowest layer, mirrored)
        drawFeet(type, unit, legBaseRot, gaitSin, gaitCos, move, run);

        // 2. HAND & 3. ARM (opposite arm-to-leg swing, stronger pump when running)
        float armSwingAmp = Mathf.lerp(14f, 32f, run);
        float wristBendAmp = Mathf.lerp(5f, 14f, run);
        float rightArmSwing = -gaitSin * armSwingAmp * move + breath * 1.6f;
        float leftArmSwing = gaitSin * armSwingAmp * move + breath * 1.6f;

        // Layer 2: Hands
        drawLimbHand(type, unit, bodyRot, torsoTwist, weightShiftX, forwardLean + doubleBob,
                rightArmSwing, -gaitCos * wristBendAmp * move + (run * 6f * move), run, false);
        drawLimbHand(type, unit, bodyRot, torsoTwist, weightShiftX, forwardLean + doubleBob,
                leftArmSwing, gaitCos * wristBendAmp * move + (run * 6f * move), run, true);

        // Layer 3: Arms
        drawLimbArm(type, unit, bodyRot, torsoTwist, weightShiftX, forwardLean + doubleBob,
                rightArmSwing, run, false);
        drawLimbArm(type, unit, bodyRot, torsoTwist, weightShiftX, forwardLean + doubleBob,
                leftArmSwing, run, true);

        // Layer 4: Body
        type.applyColor(unit);
        drawPart(type.bodyRegion, unit.x, unit.y, bodyRot,
                weightShiftX, forwardLean + doubleBob,
                0f, 0f, torsoTwist, false);

        // Layer 5: Shoulder (mirrored, rolls with arm drive & breathing)
        float shoulderRoll = Mathf.lerp(0.24f, 0.34f, run);
        float rightShoulderRot = torsoTwist + rightArmSwing * shoulderRoll;
        float leftShoulderRot = torsoTwist + leftArmSwing * shoulderRoll;
        float shoulderDrop = Mathf.lerp(0.16f, 0.30f, run);

        drawPart(type.shoulderRegion, unit.x, unit.y, bodyRot,
                weightShiftX + breath * 0.06f, forwardLean + doubleBob - gaitSin * shoulderDrop * move,
                SHOULDER_PIVOT_X, SHOULDER_PIVOT_Y, rightShoulderRot, false);
        drawPart(type.shoulderRegion, unit.x, unit.y, bodyRot,
                -weightShiftX + breath * 0.06f, forwardLean + doubleBob + gaitSin * shoulderDrop * move,
                SHOULDER_PIVOT_X, SHOULDER_PIVOT_Y, -leftShoulderRot, true);

        // Layer 6: LowerScarf
        float lowerScarfTwist = torsoTwist * 0.85f + state.tailAngle * 0.10f;
        drawPart(type.lowerScarfRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.9f, forwardLean + doubleBob * 0.9f + breath * 0.05f,
                0f, 0f, lowerScarfTwist, false);

        // Layer 7: UpperScarf Tail (wind wave + sprint whip)
        float waveSpeed = 0.07f + 0.08f * move + 0.06f * run * move;
        float waveAmp = 3.5f + 6.5f * move + 6.0f * run * move;
        float windWave = Mathf.sin(Time.time * waveSpeed + unit.id) * waveAmp;
        float tailRot = torsoTwist * 0.45f + state.tailAngle + windWave;
        drawPart(type.upperScarfTailRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.7f, forwardLean * 0.65f - state.tailTrail + doubleBob * 0.6f,
                SCARF_TAIL_PIVOT_X, SCARF_TAIL_PIVOT_Y, tailRot, false);

        // Layer 8: UpperScarf
        float upperScarfTwist = torsoTwist * 0.55f + state.headLag * 0.25f;
        drawPart(type.upperScarfRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.75f, forwardLean * 0.85f + doubleBob * 0.75f + breath * 0.04f,
                0f, 0f, upperScarfTwist, false);

        // Layer 9: Head (top-most layer, stabilizes gaze against torso twist)
        float headCounter = Mathf.lerp(0.25f, 0.15f, run);
        float headTwist = torsoTwist * headCounter + state.headLag + idleSway * 1.4f;
        drawPart(type.headRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.5f, forwardLean * 0.65f + doubleBob * 0.50f,
                0f, 0f, headTwist, false);

        Draw.reset();
    }

    private static void drawFeet(ErlkingUnitType type, Unit unit, float legBaseRot,
                                 float gaitSin, float gaitCos, float move, float run) {
        float strideLen = Mathf.lerp(2.2f, 3.1f, run) * move;
        float rightStep = gaitSin * strideLen;
        float leftStep = -gaitSin * strideLen;

        // Draw trailing foot first so the forward-stepping foot renders cleanly above it
        boolean rightFirst = rightStep <= leftStep;
        drawSingleFoot(type, unit, legBaseRot, rightFirst ? rightStep : leftStep, gaitCos, move, run, !rightFirst);
        drawSingleFoot(type, unit, legBaseRot, rightFirst ? leftStep : rightStep, -gaitCos, move, run, rightFirst);
    }

    private static void drawSingleFoot(ErlkingUnitType type, Unit unit, float legBaseRot,
                                       float stepY, float stepLiftCos, float move, float run, boolean mirrorLeft) {
        float maxStride = Mathf.lerp(2.2f, 3.1f, run);
        float backAmount = Mathf.clamp(-stepY / Math.max(maxStride, 0.1f), 0f, 1f);

        type.applyColor(unit);
        Draw.color(tmpColor.set(Draw.getColor()).lerp(type.mechLegColor, backAmount * 0.55f));

        float toeOut = Mathf.lerp(3.5f, 2.0f, run);
        float stepRot = (stepY * 2.2f) + toeOut + stepLiftCos * (2.0f + 1.5f * run) * move;
        drawPart(type.footRegion, unit.x, unit.y, legBaseRot,
                0f, stepY,
                FOOT_PIVOT_X, FOOT_PIVOT_Y, mirrorLeft ? -stepRot : stepRot, mirrorLeft);
    }

    private static void drawLimbArm(ErlkingUnitType type, Unit unit, float bodyRot, float torsoTwist,
                                    float shiftX, float shiftY, float armSwing, float run, boolean mirrorLeft) {
        type.applyColor(unit);
        float rot = torsoTwist + armSwing;
        float reachY = Math.max(0f, armSwing) * Mathf.lerp(0.025f, 0.042f, run);
        drawPart(type.armRegion, unit.x, unit.y, bodyRot,
                mirrorLeft ? -shiftX : shiftX, shiftY + reachY,
                SHOULDER_PIVOT_X, SHOULDER_PIVOT_Y, mirrorLeft ? -rot : rot, mirrorLeft);
    }

    private static void drawLimbHand(ErlkingUnitType type, Unit unit, float bodyRot, float torsoTwist,
                                     float shiftX, float shiftY, float armSwing, float wristLag,
                                     float run, boolean mirrorLeft) {
        type.applyColor(unit);
        float armRot = torsoTwist + armSwing;
        float handRot = armRot + wristLag;
        float reachY = Math.max(0f, armSwing) * Mathf.lerp(0.035f, 0.055f, run);

        float rad = (mirrorLeft ? -armRot : armRot) * Mathf.degRad;
        float px = mirrorLeft ? -SHOULDER_PIVOT_X : SHOULDER_PIVOT_X;
        float hx = mirrorLeft ? -HAND_PIVOT_X : HAND_PIVOT_X;
        float dx = hx - px;
        float dy = HAND_PIVOT_Y - SHOULDER_PIVOT_Y;
        float swungPivotX = px + dx * Mathf.cos(rad) - dy * Mathf.sin(rad);
        float swungPivotY = SHOULDER_PIVOT_Y + dx * Mathf.sin(rad) + dy * Mathf.cos(rad);

        drawPart(type.handRegion, unit.x, unit.y, bodyRot,
                (mirrorLeft ? -shiftX : shiftX) + (swungPivotX - hx),
                shiftY + reachY + (swungPivotY - HAND_PIVOT_Y),
                HAND_PIVOT_X, HAND_PIVOT_Y, mirrorLeft ? -handRot : handRot, mirrorLeft);
    }

    /**
     * Draws a 100x100 sprite rotated around a character-local pivot (pivotX, pivotY),
     * then shifted by (localX, localY), with optional horizontal mirroring across the spine.
     */
    private static void drawPart(TextureRegion region, float unitX, float unitY, float bodyRot,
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
}
