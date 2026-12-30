package untitledfc.characters.erlking;

import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.entities.Effect;
import mindustry.entities.Units;
import mindustry.gen.Building;
import mindustry.gen.Sounds;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.graphics.Pal;
import untitledfc.content.ModSounds;
import untitledfc.content.ModStatuses;

/**
 * Handles Erlking Heathcliff's 3-hit M1 combo:
 * - Each M1 lasts 1.5s (90 ticks)
 * - 1.0s (60 ticks) pause between M1 #1 -> #2 -> #3
 * - 3.5s (210 ticks) cooldown + backdash after Hit 3 (Thrust)
 * - Micro-dashes, knockback, micro-stun, bright metallic sparks, and normal/fatality sounds.
 */
public final class ErlkingCombat {
    public static final float MELEE_RANGE = 34f;
    public static final float THRUST_RANGE = 46f;

    public static final float M1_DURATION = 90f;        // 1.5 seconds per M1
    public static final float M1_PAUSE = 60f;           // 1.0 second pause between M1s
    public static final float M1_COOLDOWN = 210f;       // 3.5 seconds after final Thrust

    public static final float DMG_SWING_1 = 550f;
    public static final float DMG_SWING_2 = 650f;
    public static final float DMG_THRUST_3 = 1100f;

    public static final Effect metalSpark = new Effect(22f, e -> {
        Draw.color(Color.white, Pal.lightOrange, Color.valueOf("FF4545"), e.fin());
        Lines.stroke(2.2f * e.fout());
        Angles.randLenVectors(e.id, 12, 32f * e.finpow(), e.rotation, 68f, (x, y) -> {
            float ang = Mathf.angle(x, y);
            Lines.lineAngle(e.x + x, e.y + y, ang, 7.5f * e.fout() + 2f);
        });
    });

    private static final Seq<Unit> tempHitUnits = new Seq<>();

    private ErlkingCombat() {}

    public static void update(ErlkingUnitType type, Unit unit, ErlkingAnimState state, float dt) {
        // Apply/remove Run sprint boost cleanly so Run never gets stuck
        if (ModStatuses.erlkingRun != null) {
            if (state.isRunning) {
                unit.apply(ModStatuses.erlkingRun, 8f);
            } else {
                unit.unapply(ModStatuses.erlkingRun);
            }
        }
        state.runBlend = Mathf.lerpDelta(state.runBlend, state.isRunning ? 1f : 0f, 0.14f);

        // Timers
        if (state.approachDashCooldown > 0f) state.approachDashCooldown = Math.max(0f, state.approachDashCooldown - dt);
        if (state.pauseTimer > 0f) state.pauseTimer = Math.max(0f, state.pauseTimer - dt);
        if (state.comboCooldown > 0f) state.comboCooldown = Math.max(0f, state.comboCooldown - dt);
        if (state.smearTimer > 0f) state.smearTimer = Math.max(0f, state.smearTimer - dt);

        if (state.comboResetTimer > 0f && !state.attackActive && state.pauseTimer <= 0f) {
            state.comboResetTimer -= dt;
            if (state.comboResetTimer <= 0f) state.comboStep = 0;
        }

        // Apply active dash impulse
        if (state.dashTimer > 0f) {
            state.dashTimer = Math.max(0f, state.dashTimer - dt);
            unit.vel.set(state.dashVx, state.dashVy);
        }

        Teamc target = findMeleeTarget(type, unit);

        if (state.attackActive) {
            state.attackPhase += dt / M1_DURATION;

            // Hit 3 (Thrust): coils back until 0.36, then micro-dashes forward toward enemy
            if (state.comboStep == 3 && !state.thrustLunged && state.attackPhase >= 0.36f) {
                state.thrustLunged = true;
                float thrustAngle = target != null ? unit.angleTo(target) : unit.rotation;
                unit.lookAt(thrustAngle);
                startDash(state, thrustAngle, 5.8f, 9f);
            }

            // Strike frame (0.44 for slashes, 0.48 for thrust)
            float hitPoint = state.comboStep == 3 ? 0.48f : 0.44f;
            if (!state.hitDealt && state.attackPhase >= hitPoint) {
                state.hitDealt = true;
                performMeleeStrike(unit, state, target);
            }

            if (state.attackPhase >= 1f) {
                state.attackActive = false;
                state.attackPhase = 0f;

                if (state.comboStep >= 3) {
                    // End of 3rd M1: 3.5s cooldown + dash backwards
                    state.comboStep = 0;
                    state.comboCooldown = M1_COOLDOWN;
                    float backAngle = (target != null ? unit.angleTo(target) : unit.rotation) + 180f;
                    startDash(state, backAngle, 5.2f, 11f);
                } else {
                    // 1.0s pause before next M1
                    state.pauseTimer = M1_PAUSE;
                    state.comboResetTimer = 120f;
                }
            }
        } else if (state.comboCooldown <= 0f && state.pauseTimer <= 0f && target != null) {
            startNextM1(unit, state, target);
        }

        float wantCombatStance = (state.attackActive || state.pauseTimer > 0f) ? 1f : 0f;
        state.attackBlend = Mathf.lerpDelta(state.attackBlend, wantCombatStance, 0.18f);
    }

    private static Teamc findMeleeTarget(ErlkingUnitType type, Unit unit) {
        if (unit.controller() instanceof ErlkingAI ai) {
            Teamc preferred = ai.attackTarget != null ? ai.attackTarget : ai.target;
            if (preferred != null && withinReach(unit, preferred, MELEE_RANGE + 14f)) {
                return preferred;
            }
        }
        return Units.closestTarget(unit.team, unit.x, unit.y, MELEE_RANGE + 14f,
                u -> u.checkTarget(type.targetAir, type.targetGround) && withinReach(unit, u, MELEE_RANGE + 10f),
                t -> type.targetGround && withinReach(unit, t, MELEE_RANGE + 10f));
    }

    private static boolean withinReach(Unit attacker, Teamc target, float reach) {
        float extra = target instanceof Unit u ? u.hitSize * 0.5f
                : target instanceof Building b ? b.block.size * 4f : 0f;
        return attacker.dst(target) - extra <= reach;
    }

    private static void startNextM1(Unit unit, ErlkingAnimState state, Teamc target) {
        state.comboStep = (state.comboStep % 3) + 1;
        state.attackActive = true;
        state.attackPhase = 0f;
        state.hitDealt = false;
        state.thrustLunged = false;

        float angleTo = unit.angleTo(target);
        unit.lookAt(angleTo);

        if (state.comboStep == 1 || state.comboStep == 2) {
            startDash(state, angleTo, 3.0f, 7f);
        } else {
            // Final M1: micro-dash BACK first before thrusting forward
            startDash(state, angleTo + 180f, 3.4f, 8f);
        }
    }

    private static void performMeleeStrike(Unit unit, ErlkingAnimState state, Teamc primaryTarget) {
        float strikeAngle = primaryTarget != null ? unit.angleTo(primaryTarget) : unit.rotation;

        // Animated smear sprite
        state.smearType = state.comboStep;
        state.smearDuration = state.comboStep == 3 ? 12f : 13f;
        state.smearTimer = state.smearDuration;
        state.smearWorldRot = strikeAngle;

        boolean isThrust = state.comboStep == 3;
        float reach = isThrust ? THRUST_RANGE : MELEE_RANGE;
        float halfArc = isThrust ? 42f : 85f;
        float damage = switch (state.comboStep) {
            case 2 -> DMG_SWING_2;
            case 3 -> DMG_THRUST_3;
            default -> DMG_SWING_1;
        };
        float knockbackForce = isThrust ? 7.2f : 4.2f;

        boolean hitAny = false;
        boolean killedAny = false;

        tempHitUnits.clear();
        Units.nearbyEnemies(unit.team, unit.x - reach - 24f, unit.y - reach - 24f,
                (reach + 24f) * 2f, (reach + 24f) * 2f, u -> {
                    if (u.dead() || !u.targetable(unit.team)) return;
                    if (withinReach(unit, u, reach) && Angles.within(strikeAngle, unit.angleTo(u), halfArc)) {
                        tempHitUnits.add(u);
                    }
                });

        for (int i = 0; i < tempHitUnits.size; i++) {
            Unit target = tempHitUnits.get(i);
            boolean wasAlive = !target.dead() && target.health > 0f;
            target.damage(damage);
            hitAny = true;

            // Knockback + brief micro-stun
            Tmp.v1.trns(unit.angleTo(target), knockbackForce);
            target.impulse(Tmp.v1.x, Tmp.v1.y);
            if (ModStatuses.erlkingMicroStun != null && !target.dead()) {
                target.apply(ModStatuses.erlkingMicroStun, 14f);
            }

            metalSpark.at(target.x, target.y, unit.angleTo(target));
            if (wasAlive && (target.dead() || target.health <= 0f)) {
                killedAny = true;
            }
        }

        Building hitBuild = Vars.indexer.findEnemyTile(unit.team, unit.x, unit.y, reach + 16f, b ->
                withinReach(unit, b, reach) && Angles.within(strikeAngle, unit.angleTo(b), halfArc));
        if (hitBuild != null) {
            boolean wasAlive = !hitBuild.dead() && hitBuild.health > 0f;
            hitBuild.damage(damage);
            hitAny = true;
            metalSpark.at(hitBuild.x, hitBuild.y, unit.angleTo(hitBuild));
            if (wasAlive && (hitBuild.dead() || hitBuild.health <= 0f)) {
                killedAny = true;
            }
        }

        if (hitAny) {
            Sound sfx = pickHitSound(state.comboStep, killedAny);
            if (sfx != Sounds.none) {
                sfx.at(unit.x, unit.y, Mathf.random(0.95f, 1.05f), 1.0f);
            }
        }
    }

    private static Sound pickHitSound(int comboStep, boolean fatality) {
        if (fatality) {
            return switch (comboStep) {
                case 2 -> ModSounds.swing2D;
                case 3 -> ModSounds.thrust3D;
                default -> ModSounds.swing1D;
            };
        }
        return switch (comboStep) {
            case 2 -> ModSounds.swing2;
            case 3 -> ModSounds.thrust3;
            default -> ModSounds.swing1;
        };
    }

    public static void startDash(ErlkingAnimState state, float angleDeg, float speed, float ticks) {
        Tmp.v1.trns(angleDeg, speed);
        state.dashVx = Tmp.v1.x;
        state.dashVy = Tmp.v1.y;
        state.dashTimer = ticks;
    }
}
