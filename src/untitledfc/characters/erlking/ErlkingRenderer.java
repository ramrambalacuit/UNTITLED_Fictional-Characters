package untitledfc.characters.erlking;

import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.gen.Mechc;
import mindustry.gen.Unit;

/**
 * Renders Erlking Heathcliff's 9 body parts + scaled greatsword (under hand) + animated swing smears.
 *
 * Layer order (bottom -> top):
 * Foot -> Sword (when attacking/under hand) -> Hand -> Arm -> Body -> Shoulder
 * -> LowerScarf -> UpperScarf Tail -> UpperScarf -> Head -> Swing Smear VFX.
 */
public final class ErlkingRenderer {
    // Character-space resting joint positions (1 px = 0.25 world units on a 100x100 sprite)
    private static final float SHOULDER_X = 2.00f;
    private static final float SHOULDER_Y = 0.00f;
    private static final float HAND_REST_X = 1.50f;
    private static final float HAND_REST_Y = 2.50f;
    private static final float ARM_REST_LEN = 2.55f;
    private static final float ARM_REST_ANGLE = 101.3f; // atan2(2.50, -0.50) in deg

    private static final float FOOT_PIVOT_X = 1.20f;
    private static final float FOOT_PIVOT_Y = 0.00f;
    private static final float SCARF_TAIL_PIVOT_X = 0.00f;
    private static final float SCARF_TAIL_PIVOT_Y = -1.25f;

    // 130x130 sword scaled down (~0.68x) so it sits proportionally as a massive greatsword
    private static final float SWORD_SCALE = 0.68f;
    private static final float SWORD_GRIP_OFFSET = 7.20f; // Distance along blade from grip to sprite center
    private static final float SMEAR_SCALE = 0.85f;

    private static final Color tmpColor = new Color();

    private ErlkingRenderer() {}

    public static void draw(ErlkingUnitType type, Unit unit, ErlkingAnimState state) {
        Mechc mech = unit instanceof Mechc m ? m : null;
        float elev = unit.elevation;
        float move = state.moveBlend * (1f - elev);
        float run = state.runBlend;
        float atk = state.attackBlend;

        // 4-beat phase in [0, 2): 0.00 Contact, 0.125 Down, 0.25 Passing, 0.375 Push-off
        float phase = state.gaitPhase;
        float rightStepSin = Mathf.sin(phase * Mathf.PI);

        // Top-down vertical height bob via subtle scale pulse (lowest on Down, highest on Passing)
        float bobWave = -Mathf.cos(phase * Mathf.PI * 2f - 0.55f) * move;
        float bodyScaleBob = 1f + bobWave * Mathf.lerp(0.025f, 0.042f, run);

        float breathRate = Mathf.lerp(0.055f, 0.09f, run);
        float breath = Mathf.sin(Time.time * breathRate + (unit.id % 17) * 0.4f);
        float idleSway = Mathf.sin(Time.time * 0.03f + unit.id) * (1f - move) * (1f - atk);

        // 4-directional movement vectors in character space
        float fwd = state.dirForward;
        float rgt = state.dirRight;

        float legBaseRot = mech != null ? mech.baseRotation() : unit.rotation;
        float bodyRot = unit.rotation;

        // Attack body twist & lean (overrides walk twist cleanly during swings)
        float swingBodyTwist = computeAttackTorsoTwist(state) * atk;
        float walkTwist = (-rightStepSin * Mathf.lerp(4.0f, 7.5f, run) * move) + (rgt * 5.0f * move) + idleSway;
        float torsoTwist = Mathf.lerp(walkTwist, swingBodyTwist, atk);

        // Weight shift side-to-side over standing foot
        float weightShiftX = (-rightStepSin * Mathf.lerp(0.22f, 0.35f, run) + rgt * 0.25f) * move * (1f - atk * 0.6f);
        float walkLeanY = (fwd * Mathf.lerp(0.22f, 0.55f, run)) * move + breath * 0.05f;
        float atkLeanY = computeAttackTorsoLean(state) * atk;
        float torsoShiftY = walkLeanY + atkLeanY;

        // 1. FOOT (bottom-most layer, 4-beat Contact->Down->Passing->Push-off + 4 directions + Mindustry squash)
        drawFeet(type, unit, bodyRot, legBaseRot, phase, fwd, rgt, move, run);

        // Compute Right & Left hand targets + Sword pose (Right-handed walk/run -> Two-handed attack)
        PoseLimbs limbs = computeLimbAndSwordPose(state, rightStepSin, fwd, rgt, move, run, atk, breath, torsoTwist);

        // 2. SWORD (drawn right UNDER hand so hand grips the hilt naturally)
        drawSword(type, unit, bodyRot, limbs.swordCenterX, limbs.swordCenterY, limbs.swordAngle, bodyScaleBob);

        // 3. HAND (Right + Left)
        type.applyColor(unit);
        drawHandAt(type.handRegion, unit, bodyRot, limbs.rightHandX, limbs.rightHandY, limbs.rightHandRot, bodyScaleBob, false);
        drawHandAt(type.handRegion, unit, bodyRot, limbs.leftHandX, limbs.leftHandY, limbs.leftHandRot, bodyScaleBob, true);

        // 4. ARM (connected from Shoulder socket directly to Hand position!)
        drawConnectedArm(type.armRegion, unit, bodyRot,
                SHOULDER_X + weightShiftX * 0.6f, SHOULDER_Y + torsoShiftY,
                limbs.rightHandX, limbs.rightHandY, bodyScaleBob, false);
        drawConnectedArm(type.armRegion, unit, bodyRot,
                -SHOULDER_X + weightShiftX * 0.6f, SHOULDER_Y + torsoShiftY,
                limbs.leftHandX, limbs.leftHandY, bodyScaleBob, true);

        // 5. BODY
        type.applyColor(unit);
        drawPart(type.bodyRegion, unit.x, unit.y, bodyRot,
                weightShiftX, torsoShiftY,
                0f, 0f, torsoTwist, bodyScaleBob, bodyScaleBob, false);

        // 6. SHOULDER (dips on Down, rotates slightly with arm drive)
        float downDip = -Mathf.sin(phase * Mathf.PI * 2f) * 0.14f * move;
        float rightShoulderRot = torsoTwist + (limbs.rightArmDrive * 0.25f);
        float leftShoulderRot = torsoTwist + (limbs.leftArmDrive * 0.25f);
        drawPart(type.shoulderRegion, unit.x, unit.y, bodyRot,
                weightShiftX + breath * 0.04f, torsoShiftY + downDip,
                SHOULDER_X, SHOULDER_Y, rightShoulderRot, bodyScaleBob, bodyScaleBob, false);
        drawPart(type.shoulderRegion, unit.x, unit.y, bodyRot,
                -weightShiftX + breath * 0.04f, torsoShiftY - downDip,
                SHOULDER_X, SHOULDER_Y, -leftShoulderRot, bodyScaleBob, bodyScaleBob, true);

        // 7. LOWERSCARF (hips/waist: shifts weight & rotates toward leading leg)
        float hipTwist = -torsoTwist * 0.55f + rightStepSin * 4.5f * move + rgt * 6.0f * move;
        drawPart(type.lowerScarfRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 1.15f, torsoShiftY * 0.65f,
                0f, 0f, hipTwist, bodyScaleBob, bodyScaleBob, false);

        // 8. UPPERSCARF TAIL (drops on impact, floats back on push-off, trails opposite movement)
        float impactDip = Mathf.sin(phase * Mathf.PI * 2f) * 0.25f * move;
        float waveSpeed = 0.065f + 0.07f * move + 0.06f * run * move;
        float waveAmp = 3.0f + 5.5f * move + 5.0f * run * move;
        float windWave = Mathf.sin(Time.time * waveSpeed + unit.id) * waveAmp;
        float tailRot = torsoTwist * 0.40f + state.tailAngle + windWave;
        drawPart(type.upperScarfTailRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.7f - rgt * 0.45f * move,
                torsoShiftY * 0.5f - state.tailTrail + impactDip,
                SCARF_TAIL_PIVOT_X, SCARF_TAIL_PIVOT_Y, tailRot, bodyScaleBob, bodyScaleBob, false);

        // 9. UPPERSCARF (follows body bob with slight delay, counter-rotates lowerScarf)
        float upperScarfTwist = torsoTwist * 0.60f - hipTwist * 0.20f + state.headLag * 0.25f;
        drawPart(type.upperScarfRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.75f, torsoShiftY * 0.85f + breath * 0.03f,
                0f, 0f, upperScarfTwist, 1f + (bodyScaleBob - 1f) * 0.75f, 1f + (bodyScaleBob - 1f) * 0.75f, false);

        // 10. HEAD (top-most layer: stays level toward aim, subtle delayed bob)
        float headTwist = torsoTwist * 0.20f + state.headLag + idleSway * 1.1f;
        float headBob = 1f + (bodyScaleBob - 1f) * 0.55f;
        drawPart(type.headRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.45f, torsoShiftY * 0.6f,
                0f, 0f, headTwist, headBob, headBob, false);

        // 11. SWING SMEARS (`1swing-1..3`, `2swing-1..3`, `thrust-1..2`)
        drawSwingSmear(type, unit, state);

        Draw.reset();
    }

    private static void drawFeet(ErlkingUnitType type, Unit unit, float bodyRot, float legBaseRot,
                                 float gaitPhase, float fwd, float rgt, float move, float run) {
        // Right leg phase pR in [0, 1); Left leg is half-cycle opposite
        float pR = Mathf.mod(gaitPhase * 0.5f, 1f);
        float pL = Mathf.mod(pR + 0.5f, 1f);

        float rightAmt = footStrideCurve(pR); // +1 Contact .. -1 Toe-off
        float leftAmt = footStrideCurve(pL);

        float rightSquash = footSquashCurve(pR, move);
        float leftSquash = footSquashCurve(pL, move);

        // Direction vector in body space for 4-way stepping (Forward, Back, Left, Right)
        float len = Mathf.len(fwd, rgt);
        float dirX = len > 0.05f ? rgt / len : 0f;
        float dirY = len > 0.05f ? fwd / len : 1f;

        float strideDist = Mathf.lerp(1.05f, 1.55f, run) * move;

        // Draw whichever foot is further back first
        boolean rightFirst = rightAmt <= leftAmt;
        if (rightFirst) {
            drawSingleFoot(type, unit, bodyRot, dirX, dirY, rightAmt * strideDist, rightSquash, move, false);
            drawSingleFoot(type, unit, bodyRot, dirX, dirY, leftAmt * strideDist, leftSquash, move, true);
        } else {
            drawSingleFoot(type, unit, bodyRot, dirX, dirY, leftAmt * strideDist, leftSquash, move, true);
            drawSingleFoot(type, unit, bodyRot, dirX, dirY, rightAmt * strideDist, rightSquash, move, false);
        }
    }

    private static void drawSingleFoot(ErlkingUnitType type, Unit unit, float bodyRot,
                                       float dirX, float dirY, float stepOffset, float ySquash,
                                       float move, boolean mirrorLeft) {
        float backAmount = Mathf.clamp(-stepOffset / 1.5f, 0f, 1f);
        type.applyColor(unit);
        Draw.color(tmpColor.set(Draw.getColor()).lerp(type.mechLegColor, backAmount * 0.50f));

        float stepX = dirX * stepOffset;
        float stepY = dirY * stepOffset;
        float strafeToe = -dirX * 10f * move;
        float rot = (mirrorLeft ? -3.0f : 3.0f) + strafeToe;

        drawPart(type.footRegion, unit.x, unit.y, bodyRot,
                stepX, stepY,
                FOOT_PIVOT_X, FOOT_PIVOT_Y, rot, 1f, ySquash, mirrorLeft);
    }

    /**
     * 4-beat foot stride curve across p in [0, 1):
     * 0.00 Contact (+1.0) -> 0.125 Down (+0.55) -> 0.25 Passing (0.0)
     * -> 0.375 Push-off (-0.85) -> 0.50 Toe-off (-1.0) -> 0.75 Mid-swing (0.0) -> 1.00 Contact (+1.0).
     */
    private static float footStrideCurve(float p) {
        if (p < 0.50f) {
            // Ground stance phase (steady linear roll backward under body)
            return 1f - (p / 0.50f) * 2f;
        } else {
            // Swing phase (tucked quick forward acceleration)
            float t = (p - 0.50f) / 0.50f;
            return -Mathf.cos(t * Mathf.PI);
        }
    }

    /**
     * Mindustry-style height squash on foot during Push-off and Swing.
     */
    private static float footSquashCurve(float p, float move) {
        float raw = 1f;
        if (p >= 0.30f && p < 0.55f) {
            raw = 0.62f;
        } else if (p >= 0.55f && p < 0.85f) {
            raw = 0.74f;
        }
        return Mathf.lerp(1f, raw, move);
    }

    private static PoseLimbs computeLimbAndSwordPose(ErlkingAnimState state, float rightStepSin,
                                                     float fwd, float rgt, float move, float run,
                                                     float atk, float breath, float torsoTwist) {
        PoseLimbs out = new PoseLimbs();

        // --- A. Walk / Run Pose (Right-handed sword carry, left arm swings naturally) ---
        float armFwdAmp = Mathf.lerp(0.65f, 1.35f, run) * move;
        // Left arm swings opposite left leg (same phase as rightStepSin)
        float leftWalkX = -HAND_REST_X + rgt * 0.25f * move;
        float leftWalkY = HAND_REST_Y + rightStepSin * armFwdAmp + breath * 0.08f;

        // Right arm carries the greatsword calmly at his side/back (shifts less while holding heavy sword)
        float rightWalkX = HAND_REST_X + 0.35f + rgt * 0.15f * move;
        float rightWalkY = HAND_REST_Y - 0.65f - rightStepSin * (armFwdAmp * 0.55f) + breath * 0.06f;

        // Sword angle when walking/running: angled behind-right (-125 deg), tucked back more when running,
        // or angled forward defensively when walking backwards
        float carryAngle = Mathf.lerp(-118f, -142f, run);
        if (fwd < -0.25f) {
            carryAngle = Mathf.lerp(carryAngle, -55f, Math.min(1f, -fwd));
        }
        float walkSwordAngle = carryAngle - rightStepSin * 7f * move + torsoTwist * 0.4f;

        if (atk <= 0.01f) {
            out.rightHandX = rightWalkX;
            out.rightHandY = rightWalkY;
            out.leftHandX = leftWalkX;
            out.leftHandY = leftWalkY;
            out.swordAngle = walkSwordAngle;
            out.rightArmDrive = -rightStepSin * 12f * move;
            out.leftArmDrive = rightStepSin * 12f * move;
        } else {
            // --- B. Two-Handed Combat Pose (Both hands locked onto sword handle!) ---
            float p = Mathf.clamp(state.attackPhase, 0f, 1f);
            float atkGripX;
            float atkGripY;
            float atkBladeAngle;

            if (state.comboStep == 1) {
                // 1swing: wind right (-100 deg) -> fast cleave left (+85 deg)
                float swingT = smoothSlashEase(p);
                atkBladeAngle = Mathf.lerp(-105f, 85f, swingT);
                float arcRad = (atkBladeAngle + 90f) * Mathf.degRad;
                atkGripX = Mathf.cos(arcRad) * -0.9f + Mathf.lerp(1.4f, -1.0f, swingT);
                atkGripY = 2.4f + Mathf.sin(swingT * Mathf.PI) * 1.1f;
            } else if (state.comboStep == 2) {
                // 2swing: wind left (+95 deg) -> fast cleave right (-95 deg)
                float swingT = smoothSlashEase(p);
                atkBladeAngle = Mathf.lerp(95f, -95f, swingT);
                atkGripX = Mathf.lerp(-1.2f, 1.3f, swingT);
                atkGripY = 2.45f + Mathf.sin(swingT * Mathf.PI) * 1.15f;
            } else {
                // 3thrust: 0..0.35 coil back -> 0.35..0.75 explosive forward thrust -> 0.75..1.0 recover
                if (p < 0.35f) {
                    float coil = p / 0.35f;
                    atkBladeAngle = Mathf.lerp(-18f, 0f, coil);
                    atkGripX = Mathf.lerp(0.8f, 0.45f, coil);
                    atkGripY = Mathf.lerp(2.0f, 0.65f, coil);
                } else if (p < 0.75f) {
                    float lunge = Mathf.pow((p - 0.35f) / 0.40f, 0.45f);
                    atkBladeAngle = 0f;
                    atkGripX = Mathf.lerp(0.45f, 0.15f, lunge);
                    atkGripY = Mathf.lerp(0.65f, 4.45f, lunge);
                } else {
                    float rec = (p - 0.75f) / 0.25f;
                    atkBladeAngle = Mathf.lerp(0f, -18f, rec);
                    atkGripX = Mathf.lerp(0.15f, 0.6f, rec);
                    atkGripY = Mathf.lerp(4.45f, 2.6f, rec);
                }
            }

            // Left hand grips the pommel slightly behind right hand along the blade axis
            float bDirX = -Mathf.sinDeg(atkBladeAngle);
            float bDirY = Mathf.cosDeg(atkBladeAngle);
            float atkLeftX = atkGripX - bDirX * 1.15f;
            float atkLeftY = atkGripY - bDirY * 1.15f;

            out.rightHandX = Mathf.lerp(rightWalkX, atkGripX, atk);
            out.rightHandY = Mathf.lerp(rightWalkY, atkGripY, atk);
            out.leftHandX = Mathf.lerp(leftWalkX, atkLeftX, atk);
            out.leftHandY = Mathf.lerp(leftWalkY, atkLeftY, atk);
            out.swordAngle = lerpAngleDeg(walkSwordAngle, atkBladeAngle, atk);
            out.rightArmDrive = out.swordAngle * 0.35f;
            out.leftArmDrive = -out.swordAngle * 0.35f;
        }

        // Sword sprite center sits SWORD_GRIP_OFFSET ahead of Right Hand along swordAngle
        float dirX = -Mathf.sinDeg(out.swordAngle);
        float dirY = Mathf.cosDeg(out.swordAngle);
        out.swordCenterX = out.rightHandX + dirX * SWORD_GRIP_OFFSET;
        out.swordCenterY = out.rightHandY + dirY * SWORD_GRIP_OFFSET;

        // Hand sprite rotation aligns cleanly with shoulder -> hand direction
        out.rightHandRot = Mathf.atan2(out.rightHandY - SHOULDER_Y, out.rightHandX - SHOULDER_X) * Mathf.radDeg - ARM_REST_ANGLE;
        out.leftHandRot = -(Mathf.atan2(out.leftHandY - SHOULDER_Y, out.leftHandX - (-SHOULDER_X)) * Mathf.radDeg - (180f - ARM_REST_ANGLE));

        return out;
    }

    private static float smoothSlashEase(float p) {
        // Slight wind-up hold then snappy fast slash
        if (p < 0.22f) {
            return (p / 0.22f) * 0.08f;
        }
        float t = (p - 0.22f) / 0.78f;
        return 0.08f + 0.92f * (1f - Mathf.pow(1f - t, 3f));
    }

    private static float computeAttackTorsoTwist(ErlkingAnimState state) {
        if (!state.attackActive) return 0f;
        float t = smoothSlashEase(state.attackPhase);
        return switch (state.comboStep) {
            case 1 -> Mathf.lerp(-18f, 22f, t);
            case 2 -> Mathf.lerp(20f, -20f, t);
            case 3 -> state.attackPhase < 0.35f ? -12f : 10f;
            default -> 0f;
        };
    }

    private static float computeAttackTorsoLean(ErlkingAnimState state) {
        if (!state.attackActive) return 0f;
        if (state.comboStep == 3) {
            return state.attackPhase < 0.35f ? -0.45f : 0.95f;
        }
        return Mathf.sin(state.attackPhase * Mathf.PI) * 0.55f;
    }

    private static void drawSword(ErlkingUnitType type, Unit unit, float bodyRot,
                                  float centerX, float centerY, float swordAngle, float scaleBob) {
        TextureRegion sword = type.swordRegion;
        if (sword == null || !sword.found()) return;

        type.applyColor(unit);
        float baseAngle = bodyRot - 90f;
        float bCos = Mathf.cosDeg(baseAngle);
        float bSin = Mathf.sinDeg(baseAngle);
        float wx = unit.x + (centerX * bCos - centerY * bSin);
        float wy = unit.y + (centerX * bSin + centerY * bCos);

        float w = sword.width * sword.scl() * SWORD_SCALE * scaleBob;
        float h = sword.height * sword.scl() * SWORD_SCALE * scaleBob;
        // PNG sword points diagonally up-left (+45 deg from +Y), so subtract 45f
        Draw.rect(sword, wx, wy, w, h, baseAngle + swordAngle - 45f);
    }

    private static void drawHandAt(TextureRegion hand, Unit unit, float bodyRot,
                                   float handX, float handY, float handRot, float scaleBob, boolean mirrorLeft) {
        if (hand == null || !hand.found()) return;
        float lx = mirrorLeft ? -handX : handX;
        drawPart(hand, unit.x, unit.y, bodyRot,
                lx - HAND_REST_X, handY - HAND_REST_Y,
                HAND_REST_X, HAND_REST_Y, handRot, scaleBob, scaleBob, mirrorLeft);
    }

    /**
     * Rotates and stretches `armRegion` from Shoulder socket directly to Hand position so limbs stay connected.
     */
    private static void drawConnectedArm(TextureRegion arm, Unit unit, float bodyRot,
                                         float shX, float shY, float handX, float handY,
                                         float scaleBob, boolean mirrorLeft) {
        if (arm == null || !arm.found()) return;

        float dx = handX - shX;
        float dy = handY - shY;
        float dist = Math.max(0.8f, Mathf.len(dx, dy));
        float stretch = Mathf.clamp(dist / ARM_REST_LEN, 0.72f, 1.45f);

        float worldVecAngle = Mathf.atan2(dy, dx) * Mathf.radDeg;
        float localRot;
        if (!mirrorLeft) {
            localRot = worldVecAngle - ARM_REST_ANGLE;
        } else {
            // Mirrored rest angle points from (-2.0, 0.0) to (-1.5, +2.5) -> +78.7 deg
            localRot = -(worldVecAngle - (180f - ARM_REST_ANGLE));
        }

        float px = mirrorLeft ? -shX : shX;
        drawPart(arm, unit.x, unit.y, bodyRot,
                px - SHOULDER_X, shY - SHOULDER_Y,
                SHOULDER_X, SHOULDER_Y, localRot, scaleBob, scaleBob * stretch, mirrorLeft);
    }

    private static void drawSwingSmear(ErlkingUnitType type, Unit unit, ErlkingAnimState state) {
        if (state.smearTimer <= 0f || state.smearType == 0) return;

        float progress = 1f - (state.smearTimer / Math.max(state.smearDuration, 0.01f));
        TextureRegion smear = null;
        float offsetForward = 4.5f;

        if (state.smearType == 1) {
            int idx = Mathf.clamp((int) (progress * 3f), 0, 2);
            smear = type.swing1Frames[idx];
        } else if (state.smearType == 2) {
            int idx = Mathf.clamp((int) (progress * 3f), 0, 2);
            smear = type.swing2Frames[idx];
        } else if (state.smearType == 3) {
            int idx = Mathf.clamp((int) (progress * 2f), 0, 1);
            smear = type.thrustFrames[idx];
            offsetForward = 9.0f;
        }

        if (smear == null || !smear.found()) return;

        float angle = state.smearWorldRot;
        float fx = Mathf.cosDeg(angle);
        float fy = Mathf.sinDeg(angle);
        float wx = unit.x + fx * offsetForward;
        float wy = unit.y + fy * offsetForward;

        float w = smear.width * smear.scl() * SMEAR_SCALE;
        float h = smear.height * smear.scl() * SMEAR_SCALE;
        float fadeAlpha = Mathf.clamp(1.2f - progress * 0.65f, 0.2f, 1f);

        Draw.color(1f, 1f, 1f, fadeAlpha);
        Draw.rect(smear, wx, wy, w, h, angle - 90f);

        // Subtle additive glow pass so dark slashes pop
        Draw.blend(Blending.additive);
        Draw.color(1f, 0.65f, 0.75f, fadeAlpha * 0.35f);
        Draw.rect(smear, wx, wy, w, h, angle - 90f);
        Draw.blend();
        Draw.color();
    }

    private static void drawPart(TextureRegion region, float unitX, float unitY, float bodyRot,
                                 float localX, float localY, float pivotX, float pivotY,
                                 float localRot, float scaleX, float scaleY, boolean mirrorX) {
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

        float w = region.width * region.scl() * scaleX * (mirrorX ? -1f : 1f);
        float h = region.height * region.scl() * scaleY;
        Draw.rect(region, wx, wy, w, h, baseAngle + rot);
    }

    private static float lerpAngleDeg(float from, float to, float t) {
        float diff = Mathf.mod(to - from + 180f, 360f) - 180f;
        return from + diff * t;
    }

    private static final class PoseLimbs {
        float rightHandX, rightHandY, rightHandRot;
        float leftHandX, leftHandY, leftHandRot;
        float swordCenterX, swordCenterY, swordAngle;
        float rightArmDrive, leftArmDrive;
    }
}
