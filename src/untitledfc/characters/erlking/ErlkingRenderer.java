package untitledfc.characters.erlking;

import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.gen.Unit;

public final class ErlkingRenderer {
    private static final float SHOULDER_X = 2.00f;
    private static final float SHOULDER_Y = 0.00f;
    private static final float HAND_REST_X = 1.50f;
    private static final float HAND_REST_Y = 2.50f;
    private static final float ARM_REST_LEN = 2.55f;
    private static final float ARM_REST_ANGLE = 101.3f;

    private static final float FOOT_PIVOT_X = 1.20f;
    private static final float FOOT_PIVOT_Y = 0.00f;
    private static final float SCARF_TAIL_PIVOT_X = 0.00f;
    private static final float SCARF_TAIL_PIVOT_Y = -1.25f;

    private static final float SWORD_SCALE = 0.68f;
    private static final float SWORD_GRIP_OFFSET = 7.20f;

    private static final Color tmpColor = new Color();

    private ErlkingRenderer() {}

    public static void draw(ErlkingUnitType type, Unit unit, ErlkingAnimState state) {
        float elev = unit.elevation;
        float move = state.moveBlend * (1f - elev);
        float run = state.runBlend;
        float atk = state.attackBlend;

        float bodyRot = state.rotInitialized ? state.smoothBodyRot : unit.rotation;
        float phase = state.gaitPhase;
        float rightStepSin = Mathf.sin(phase * Mathf.PI);

        float bobWave = -Mathf.cos(phase * Mathf.PI * 2f - 0.55f) * move;
        float bodyScaleBob = 1f + bobWave * Mathf.lerp(0.016f, 0.028f, run);

        float breath = Mathf.sin(Time.time * 0.045f + (unit.id % 17) * 0.4f);
        float idleSway = Mathf.sin(Time.time * 0.025f + unit.id) * (1f - move) * (1f - atk);

        float fwd = state.dirForward;
        float rgt = state.dirRight;

        float swingBodyTwist = computeAttackTorsoTwist(state) * atk;
        float walkTwist = (-rightStepSin * Mathf.lerp(3.0f, 5.2f, run) * move) + (rgt * 4.0f * move) + idleSway * 0.8f;
        float torsoTwist = Mathf.lerp(walkTwist, swingBodyTwist, atk);

        float weightShiftX = (-rightStepSin * Mathf.lerp(0.16f, 0.25f, run) + rgt * 0.18f) * move * (1f - atk * 0.6f);
        float walkLeanY = (fwd * Mathf.lerp(0.16f, 0.42f, run)) * move + breath * 0.04f;
        float torsoShiftY = walkLeanY + computeAttackTorsoLean(state) * atk;

        drawFeet(type, unit, bodyRot, phase, fwd, rgt, move, run);

        PoseLimbs limbs = computeLimbAndSwordPose(state, rightStepSin, fwd, rgt, move, run, atk, breath, torsoTwist);

        drawSword(type, unit, bodyRot, limbs.swordCenterX, limbs.swordCenterY, limbs.swordAngle, bodyScaleBob);

        type.applyColor(unit);
        drawHandAt(type.handRegion, unit, bodyRot, limbs.rightHandX, limbs.rightHandY, limbs.rightHandRot, bodyScaleBob, false);
        drawHandAt(type.handRegion, unit, bodyRot, limbs.leftHandX, limbs.leftHandY, limbs.leftHandRot, bodyScaleBob, true);

        drawConnectedArm(type.armRegion, unit, bodyRot,
                SHOULDER_X + weightShiftX * 0.6f, SHOULDER_Y + torsoShiftY,
                limbs.rightHandX, limbs.rightHandY, bodyScaleBob, false);
        drawConnectedArm(type.armRegion, unit, bodyRot,
                -SHOULDER_X + weightShiftX * 0.6f, SHOULDER_Y + torsoShiftY,
                limbs.leftHandX, limbs.leftHandY, bodyScaleBob, true);

        type.applyColor(unit);
        drawPart(type.bodyRegion, unit.x, unit.y, bodyRot,
                weightShiftX, torsoShiftY,
                0f, 0f, torsoTwist, bodyScaleBob, bodyScaleBob, false);

        float downDip = -Mathf.sin(phase * Mathf.PI * 2f) * 0.09f * move;
        drawPart(type.shoulderRegion, unit.x, unit.y, bodyRot,
                weightShiftX + breath * 0.03f, torsoShiftY + downDip,
                SHOULDER_X, SHOULDER_Y, torsoTwist + limbs.rightArmDrive * 0.20f, bodyScaleBob, bodyScaleBob, false);
        drawPart(type.shoulderRegion, unit.x, unit.y, bodyRot,
                -weightShiftX + breath * 0.03f, torsoShiftY - downDip,
                SHOULDER_X, SHOULDER_Y, -(torsoTwist + limbs.leftArmDrive * 0.20f), bodyScaleBob, bodyScaleBob, true);

        float hipTwist = -torsoTwist * 0.50f + rightStepSin * 3.2f * move + rgt * 4.5f * move;
        drawPart(type.lowerScarfRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 1.1f, torsoShiftY * 0.6f,
                0f, 0f, hipTwist, bodyScaleBob, bodyScaleBob, false);

        float windSlow = Mathf.sin(Time.time * 0.024f + unit.id * 0.7f) * (3.2f + 2.8f * move);
        float windDetail = Mathf.sin(Time.time * 0.013f - unit.id * 0.3f) * (1.8f + 1.5f * run * move);
        float capeRot = torsoTwist * 0.25f + state.capeAngle + windSlow + windDetail;
        drawPart(type.upperScarfTailRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.6f - rgt * 0.35f * move,
                torsoShiftY * 0.45f - state.capeTrail,
                SCARF_TAIL_PIVOT_X, SCARF_TAIL_PIVOT_Y, capeRot, bodyScaleBob, bodyScaleBob + state.capeTrail * 0.08f, false);

        float upperScarfTwist = torsoTwist * 0.55f - hipTwist * 0.15f + state.headLag * 0.20f;
        drawPart(type.upperScarfRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.7f, torsoShiftY * 0.8f + breath * 0.02f,
                0f, 0f, upperScarfTwist, 1f + (bodyScaleBob - 1f) * 0.75f, 1f + (bodyScaleBob - 1f) * 0.75f, false);

        float headTwist = torsoTwist * 0.18f + state.headLag + idleSway * 0.7f;
        float headBob = 1f + (bodyScaleBob - 1f) * 0.55f;
        drawPart(type.headRegion, unit.x, unit.y, bodyRot,
                weightShiftX * 0.4f, torsoShiftY * 0.55f,
                0f, 0f, headTwist, headBob, headBob, false);

        drawSwingSmear(type, unit, state);
        drawShockWave(type, unit, state);

        Draw.reset();
    }

    private static void drawFeet(ErlkingUnitType type, Unit unit, float bodyRot,
                                 float gaitPhase, float fwd, float rgt, float move, float run) {
        float pR = Mathf.mod(gaitPhase * 0.5f, 1f);
        float pL = Mathf.mod(pR + 0.5f, 1f);

        float rightAmt = footStrideCurve(pR);
        float leftAmt = footStrideCurve(pL);
        float rightSquash = footSquashCurve(pR, move);
        float leftSquash = footSquashCurve(pL, move);

        float len = Mathf.len(fwd, rgt);
        float dirX = len > 0.05f ? rgt / len : 0f;
        float dirY = len > 0.05f ? fwd / len : 1f;
        float strideDist = Mathf.lerp(0.95f, 1.38f, run) * move;

        if (rightAmt <= leftAmt) {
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
        float backAmount = Mathf.clamp(-stepOffset / 1.38f, 0f, 1f);
        type.applyColor(unit);
        Draw.color(tmpColor.set(Draw.getColor()).lerp(type.mechLegColor, backAmount * 0.50f));

        float strafeToe = -dirX * 10f * move;
        float rot = (mirrorLeft ? -3.0f : 3.0f) + strafeToe;
        drawPart(type.footRegion, unit.x, unit.y, bodyRot,
                dirX * stepOffset, dirY * stepOffset,
                FOOT_PIVOT_X, FOOT_PIVOT_Y, rot, 1f, ySquash, mirrorLeft);
    }

    private static float footStrideCurve(float p) {
        if (p < 0.50f) return 1f - (p / 0.50f) * 2f;
        return -Mathf.cos(((p - 0.50f) / 0.50f) * Mathf.PI);
    }

    private static float footSquashCurve(float p, float move) {
        float raw = 1f;
        if (p >= 0.30f && p < 0.55f) raw = 0.62f;
        else if (p >= 0.55f && p < 0.85f) raw = 0.74f;
        return Mathf.lerp(1f, raw, move);
    }

    private static PoseLimbs computeLimbAndSwordPose(ErlkingAnimState state, float rightStepSin,
                                                     float fwd, float rgt, float move, float run,
                                                     float atk, float breath, float torsoTwist) {
        PoseLimbs out = new PoseLimbs();

        float armFwdAmp = Mathf.lerp(0.55f, 1.10f, run) * move;
        float leftWalkX = -HAND_REST_X + rgt * 0.20f * move;
        float leftWalkY = HAND_REST_Y + rightStepSin * armFwdAmp + breath * 0.06f;

        float rightWalkX = HAND_REST_X + 0.35f + rgt * 0.12f * move;
        float rightWalkY = HAND_REST_Y - 0.65f - rightStepSin * (armFwdAmp * 0.45f) + breath * 0.05f;

        float carryAngle = Mathf.lerp(-118f, -142f, run);
        if (fwd < -0.25f) {
            carryAngle = Mathf.lerp(carryAngle, -55f, Math.min(1f, -fwd));
        }
        float walkSwordAngle = carryAngle - rightStepSin * 4.2f * move + torsoTwist * 0.35f;

        if (atk <= 0.01f) {
            out.rightHandX = rightWalkX;
            out.rightHandY = rightWalkY;
            out.leftHandX = leftWalkX;
            out.leftHandY = leftWalkY;
            out.swordAngle = walkSwordAngle;
            out.rightArmDrive = -rightStepSin * 9f * move;
            out.leftArmDrive = rightStepSin * 9f * move;
        } else {
            float p = (state.attackActive || state.activeSkillId != 0) ? Mathf.clamp(state.attackPhase, 0f, 1f) : 0.85f;
            float atkGripX;
            float atkGripY;
            float atkBladeAngle;

            if (state.activeSkillId == ErlkingCombat.SKILL_BEHEADING) {
                if (state.skillPhase == 1) {
                    float t = limbusWindupSlash(p, 0.56f, 0.72f);
                    atkBladeAngle = Mathf.lerp(-115f, 98f, t);
                    atkGripX = Mathf.lerp(1.5f, -1.2f, t);
                    atkGripY = 2.4f + Mathf.sin(t * Mathf.PI) * 1.1f;
                } else {
                    if (p < 0.58f) {
                        float coil = p / 0.58f;
                        atkBladeAngle = Mathf.lerp(-18f, 0f, coil);
                        atkGripX = Mathf.lerp(0.8f, 0.40f, coil);
                        atkGripY = Mathf.lerp(2.0f, 0.45f, coil);
                    } else if (p < 0.74f) {
                        float lunge = Mathf.pow((p - 0.58f) / 0.16f, 0.42f);
                        atkBladeAngle = 0f;
                        atkGripX = Mathf.lerp(0.40f, 0.10f, lunge);
                        atkGripY = Mathf.lerp(0.45f, 4.75f, lunge);
                    } else {
                        float rec = (p - 0.74f) / 0.26f;
                        atkBladeAngle = Mathf.lerp(0f, -18f, rec);
                        atkGripX = Mathf.lerp(0.10f, 0.65f, rec);
                        atkGripY = Mathf.lerp(4.75f, 2.5f, rec);
                    }
                }
            } else if (state.comboStep == 1) {
                float t = limbusWindupSlash(p, 0.52f, 0.72f);
                atkBladeAngle = Mathf.lerp(-105f, 85f, t);
                atkGripX = Mathf.lerp(1.4f, -1.0f, t);
                atkGripY = 2.4f + Mathf.sin(t * Mathf.PI) * 1.0f;
            } else if (state.comboStep == 2) {
                float t = limbusWindupSlash(p, 0.52f, 0.72f);
                atkBladeAngle = Mathf.lerp(95f, -95f, t);
                atkGripX = Mathf.lerp(-1.2f, 1.3f, t);
                atkGripY = 2.45f + Mathf.sin(t * Mathf.PI) * 1.05f;
            } else {
                float windRatio = (ErlkingCombat.GRUNT_DELAY + ErlkingCombat.M1_THRUST_WINDUP) / ErlkingCombat.M1_THRUST_DURATION;
                float snapEnd = windRatio + 0.08f;
                if (p < windRatio) {
                    float coil = Mathf.clamp(p / windRatio, 0f, 1f);
                    atkBladeAngle = Mathf.lerp(-16f, 0f, coil);
                    atkGripX = Mathf.lerp(0.8f, 0.42f, coil);
                    atkGripY = Mathf.lerp(2.0f, 0.50f, coil);
                } else if (p < snapEnd) {
                    float lunge = Mathf.pow((p - windRatio) / (snapEnd - windRatio), 0.42f);
                    atkBladeAngle = 0f;
                    atkGripX = Mathf.lerp(0.42f, 0.12f, lunge);
                    atkGripY = Mathf.lerp(0.50f, 4.65f, lunge);
                } else {
                    float rec = (p - snapEnd) / (1f - snapEnd);
                    atkBladeAngle = Mathf.lerp(0f, -16f, rec);
                    atkGripX = Mathf.lerp(0.12f, 0.65f, rec);
                    atkGripY = Mathf.lerp(4.65f, 2.5f, rec);
                }
            }

            float bDirX = -Mathf.sinDeg(atkBladeAngle);
            float bDirY = Mathf.cosDeg(atkBladeAngle);
            float atkLeftX = atkGripX - bDirX * 1.15f;
            float atkLeftY = atkGripY - bDirY * 1.15f;

            out.rightHandX = Mathf.lerp(rightWalkX, atkGripX, atk);
            out.rightHandY = Mathf.lerp(rightWalkY, atkGripY, atk);
            out.leftHandX = Mathf.lerp(leftWalkX, atkLeftX, atk);
            out.leftHandY = Mathf.lerp(leftWalkY, atkLeftY, atk);
            out.swordAngle = lerpAngleDeg(walkSwordAngle, atkBladeAngle, atk);
            out.rightArmDrive = out.swordAngle * 0.30f;
            out.leftArmDrive = -out.swordAngle * 0.30f;
        }

        float dirX = -Mathf.sinDeg(out.swordAngle);
        float dirY = Mathf.cosDeg(out.swordAngle);
        out.swordCenterX = out.rightHandX + dirX * SWORD_GRIP_OFFSET;
        out.swordCenterY = out.rightHandY + dirY * SWORD_GRIP_OFFSET;

        out.rightHandRot = Mathf.atan2(out.rightHandY - SHOULDER_Y, out.rightHandX - SHOULDER_X) * Mathf.radDeg - ARM_REST_ANGLE;
        out.leftHandRot = -(Mathf.atan2(out.leftHandY - SHOULDER_Y, out.leftHandX - (-SHOULDER_X)) * Mathf.radDeg - (180f - ARM_REST_ANGLE));

        return out;
    }

    private static float limbusWindupSlash(float p, float windEnd, float snapEnd) {
        if (p < windEnd) {
            return (p / windEnd) * 0.08f;
        }
        if (p < snapEnd) {
            float t = (p - windEnd) / (snapEnd - windEnd);
            return 0.08f + 0.84f * (1f - Mathf.pow(1f - t, 3.0f));
        }
        return 0.92f + 0.08f * ((p - snapEnd) / (1f - snapEnd));
    }

    private static float computeAttackTorsoTwist(ErlkingAnimState state) {
        if (state.activeSkillId == ErlkingCombat.SKILL_BEHEADING) {
            if (state.skillPhase == 1) {
                return Mathf.lerp(-20f, 24f, limbusWindupSlash(state.attackPhase, 0.56f, 0.72f));
            }
            return state.attackPhase < 0.58f ? -12f : 11f;
        }
        if (!state.attackActive) return 0f;
        if (state.comboStep == 1) return Mathf.lerp(-16f, 20f, limbusWindupSlash(state.attackPhase, 0.52f, 0.72f));
        if (state.comboStep == 2) return Mathf.lerp(18f, -18f, limbusWindupSlash(state.attackPhase, 0.52f, 0.72f));
        return state.attackPhase < 0.75f ? -10f : 9f;
    }

    private static float computeAttackTorsoLean(ErlkingAnimState state) {
        if (state.activeSkillId == ErlkingCombat.SKILL_BEHEADING) {
            if (state.skillPhase == 2) return state.attackPhase < 0.58f ? -0.55f : 1.05f;
            return Mathf.sin(state.attackPhase * Mathf.PI) * 0.55f;
        }
        if (!state.attackActive) return 0f;
        if (state.comboStep == 3) {
            return state.attackPhase < 0.75f ? -0.45f : 0.95f;
        }
        return Mathf.sin(state.attackPhase * Mathf.PI) * 0.45f;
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

    private static void drawConnectedArm(TextureRegion arm, Unit unit, float bodyRot,
                                         float shX, float shY, float handX, float handY,
                                         float scaleBob, boolean mirrorLeft) {
        if (arm == null || !arm.found()) return;

        float dx = handX - shX;
        float dy = handY - shY;
        float dist = Math.max(0.8f, Mathf.len(dx, dy));
        float stretch = Mathf.clamp(dist / ARM_REST_LEN, 0.72f, 1.45f);

        float worldVecAngle = Mathf.atan2(dy, dx) * Mathf.radDeg;
        float localRot = !mirrorLeft
                ? (worldVecAngle - ARM_REST_ANGLE)
                : -(worldVecAngle - (180f - ARM_REST_ANGLE));

        float px = mirrorLeft ? -shX : shX;
        drawPart(arm, unit.x, unit.y, bodyRot,
                px - SHOULDER_X, shY - SHOULDER_Y,
                SHOULDER_X, SHOULDER_Y, localRot, scaleBob, scaleBob * stretch, mirrorLeft);
    }

    private static void drawSwingSmear(ErlkingUnitType type, Unit unit, ErlkingAnimState state) {
        if (state.smearTimer <= 0f || state.smearType == 0) return;

        float progress = 1f - (state.smearTimer / Math.max(state.smearDuration, 0.01f));
        TextureRegion smear = null;
        float offsetForward = 2.5f;
        float artRotationOffset = 0f;
        float flipX = 1f;

        if (state.smearType == 1) {
            smear = type.swing1Frames[Mathf.clamp((int) (progress * 3f), 0, 2)];
            flipX = -1f;
            artRotationOffset = 145f + Mathf.lerp(-14f, 14f, progress);
        } else if (state.smearType == 2) {
            smear = type.swing2Frames[Mathf.clamp((int) (progress * 3f), 0, 2)];
            flipX = -1f;
            artRotationOffset = 210f + Mathf.lerp(14f, -14f, progress);
        } else if (state.smearType == 3) {
            smear = type.thrust3Region;
            offsetForward = 11f * state.smearScale;
            artRotationOffset = 0f;
        } else if (state.smearType == 4) {
            smear = type.behead1Frames[Mathf.clamp((int) (progress * 3f), 0, 2)];
            offsetForward = 3.5f;
            artRotationOffset = 90f + Mathf.lerp(-16f, 16f, progress);
        }

        if (smear == null || !smear.found()) return;

        float angle = state.smearWorldRot;
        float wx = unit.x + Mathf.cosDeg(angle) * offsetForward;
        float wy = unit.y + Mathf.sinDeg(angle) * offsetForward;

        float drawRot = angle - 90f + artRotationOffset;
        float w = smear.width * smear.scl() * state.smearScale * flipX;
        float h = smear.height * smear.scl() * state.smearScale;
        float fadeAlpha = Mathf.clamp(1.2f - progress * 0.65f, 0.2f, 1f);

        Draw.color(1f, 1f, 1f, fadeAlpha);
        Draw.rect(smear, wx, wy, w, h, drawRot);

        Draw.blend(Blending.additive);
        Draw.color(1f, 0.65f, 0.75f, fadeAlpha * 0.35f);
        Draw.rect(smear, wx, wy, w, h, drawRot);
        Draw.blend();
        Draw.color();
    }

    private static void drawShockWave(ErlkingUnitType type, Unit unit, ErlkingAnimState state) {
        if (state.shockTimer <= 0f) return;

        float progress = 1f - (state.shockTimer / Math.max(state.shockDuration, 0.01f));
        int idx = Mathf.clamp((int) (progress * 2f), 0, 1);
        TextureRegion wave = type.shockWaveFrames[idx];
        if (wave == null || !wave.found()) return;

        float angle = state.shockWorldRot;
        float travel = (9f + progress * 14f) * state.shockScale;
        float wx = unit.x + Mathf.cosDeg(angle) * travel;
        float wy = unit.y + Mathf.sinDeg(angle) * travel;

        float w = wave.width * wave.scl() * state.shockScale * (0.90f + progress * 0.25f);
        float h = wave.height * wave.scl() * state.shockScale * (0.90f + progress * 0.25f);
        float fadeAlpha = Mathf.clamp(1.15f - progress * 0.85f, 0f, 1f);

        Draw.color(1f, 1f, 1f, fadeAlpha);
        Draw.rect(wave, wx, wy, w, h, angle - 90f);

        Draw.blend(Blending.additive);
        Draw.color(1f, 0.65f, 0.80f, fadeAlpha * 0.40f);
        Draw.rect(wave, wx, wy, w, h, angle - 90f);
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
