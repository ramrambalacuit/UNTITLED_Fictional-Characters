package untitledfc.characters.erlking;

import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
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
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import untitledfc.content.ModSounds;
import untitledfc.content.ModStatuses;

/**
 * Handles Erlking Heathcliff's 3-hit M1 combo, slowness, micro-stun, knockback, sparks, and blood death VFX.
 * - Each M1 lasts 0.55s (33 ticks)
 * - 0.28s (17 ticks) pause between M1 #1 -> #2 -> #3
 * - 2.2s (132 ticks) cooldown + safe-distance backdash after Hit 3 (Thrust)
 */
public final class ErlkingCombat {
    public static final float MELEE_RANGE = 32f;
    public static final float THRUST_RANGE = 44f;

    public static final float M1_DURATION = 33f;        // 0.55s per M1
    public static final float M1_PAUSE = 17f;           // 0.28s pause between M1s
    public static final float M1_COOLDOWN = 132f;       // 2.2s cooldown after Hit 3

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

    public static final Effect bloodDeath = new Effect(75f, e -> {
        // Dark crimson blood puddle expanding on the ground
        Draw.z(Layer.scorch);
        Draw.color(Color.valueOf("4A070B"), Color.valueOf("240204"), e.fin());
        Draw.alpha(0.85f * (1f - e.fin() * 0.65f));
        Angles.randLenVectors(e.id + 1, 5, 10f * e.finpow(), (x, y) -> {
            Fill.circle(e.x + x, e.y + y, 4.5f * Mathf.clamp(e.fin() * 4f, 0.2f, 1f));
        });

        // Bursting blood droplets
        Draw.z(Layer.effect);
        Draw.color(Color.valueOf("9C111B"), Color.valueOf("3A0408"), e.fin());
        Draw.alpha(e.fout());
        Angles.randLenVectors(e.id, 16, 26f * e.finpow(), (x, y) -> {
            Fill.circle(e.x + x, e.y + y, 2.4f * e.fout() + 0.5f);
        });
        Draw.reset();
    });

    private static final Seq<Unit> tempHitUnits = new Seq<>();

    private ErlkingCombat() {}

    public static void update(ErlkingUnitType type, Unit unit, ErlkingAnimState state, float dt) {
        if (ModStatuses.erlkingRun != null) {
            if (state.isRunning) {
                unit.apply(ModStatuses.erlkingRun, 8f);
            } else {
                unit.unapply(ModStatuses.erlkingRun);
            }
        }
        state.runBlend = Mathf.lerpDelta(state.runBlend, state.isRunning ? 1f : 0f, 0.14f);

        // Dodge & lunge timers
        if (state.dodgeGapTimer > 0f) state.dodgeGapTimer = Math.max(0f, state.dodgeGapTimer - dt);
        if (state.lungeCooldown > 0f) state.lungeCooldown = Math.max(0f, state.lungeCooldown - dt);
        if (state.dodgeCharges < 2) {
            state.dodgeRechargeTimer += dt;
            if (state.dodgeRechargeTimer >= 150f) {
                state.dodgeRechargeTimer = 0f;
                state.dodgeCharges++;
            }
        } else {
            state.dodgeRechargeTimer = 0f;
        }

        // Combo & smear timers
        if (state.pauseTimer > 0f) state.pauseTimer = Math.max(0f, state.pauseTimer - dt);
        if (state.comboCooldown > 0f) state.comboCooldown = Math.max(0f, state.comboCooldown - dt);
        if (state.smearTimer > 0f) state.smearTimer = Math.max(0f, state.smearTimer - dt);

        if (state.comboResetTimer > 0f && !state.attackActive && state.pauseTimer <= 0f) {
            state.comboResetTimer -= dt;
            if (state.comboResetTimer <= 0f) state.comboStep = 0;
        }

        if (state.dashTimer > 0f) {
            state.dashTimer = Math.max(0f, state.dashTimer - dt);
            unit.vel.set(state.dashVx, state.dashVy);
        }

        Teamc target = findMeleeTarget(type, unit);

        if (state.attackActive) {
            state.attackPhase += dt / M1_DURATION;

            // Hit 3 (Thrust): coils back until 0.35, then thrusts forward toward enemy
            if (state.comboStep == 3 && !state.thrustLunged && state.attackPhase >= 0.35f) {
                state.thrustLunged = true;
                float thrustAngle = target != null ? unit.angleTo(target) : unit.rotation;
                unit.lookAt(thrustAngle);
                startDash(state, thrustAngle, 5.6f, 8f);
            }

            float hitPoint = state.comboStep == 3 ? 0.46f : 0.42f;
            if (!state.hitDealt && state.attackPhase >= hitPoint) {
                state.hitDealt = true;
                performMeleeStrike(unit, state, target);
            }

            if (state.attackPhase >= 1f) {
                state.attackActive = false;
                state.attackPhase = 0f;

                if (state.comboStep >= 3) {
                    // End of 3rd M1: 2.2s cooldown + backdash to safe distance
                    state.comboStep = 0;
                    state.comboCooldown = M1_COOLDOWN;
                    float backAngle = (target != null ? unit.angleTo(target) : unit.rotation) + 180f;
                    startDash(state, backAngle, 5.6f, 11f);
                } else {
                    state.pauseTimer = M1_PAUSE;
                    state.comboResetTimer = 90f;
                }
            }
        } else if (state.comboCooldown <= 0f && state.pauseTimer <= 0f && target != null) {
            startNextM1(unit, state, target);
        }

        float wantCombatStance = (state.attackActive || state.pauseTimer > 0f) ? 1f : 0f;
        state.attackBlend = Mathf.lerpDelta(state.attackBlend, wantCombatStance, 0.24f);
    }

    private static Teamc findMeleeTarget(ErlkingUnitType type, Unit unit) {
        if (unit.controller() instanceof ErlkingAI ai) {
            Teamc preferred = ai.activeTarget();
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
            startDash(state, angleTo, 2.8f, 6f);
        } else {
            // Final M1: micro-dash BACK first before thrusting forward
            startDash(state, angleTo + 180f, 3.2f, 7f);
        }
    }

    private static void performMeleeStrike(Unit unit, ErlkingAnimState state, Teamc primaryTarget) {
        float strikeAngle = primaryTarget != null ? unit.angleTo(primaryTarget) : unit.rotation;

        state.smearType = state.comboStep;
        state.smearDuration = state.comboStep == 3 ? 10f : 11f;
        state.smearTimer = state.smearDuration;
        state.smearWorldRot = strikeAngle;

        boolean isThrust = state.comboStep == 3;
        float reach = isThrust ? THRUST_RANGE : MELEE_RANGE;
        float halfArc = isThrust ? 44f : 85f;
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

            // Knockback + micro-stun + 45% Slowness
            Tmp.v1.trns(unit.angleTo(target), knockbackForce);
            target.impulse(Tmp.v1.x, Tmp.v1.y);
            if (!target.dead()) {
                if (ModStatuses.erlkingMicroStun != null) target.apply(ModStatuses.erlkingMicroStun, 14f);
                if (ModStatuses.erlkingSlow != null) target.apply(ModStatuses.erlkingSlow, 108f);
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
