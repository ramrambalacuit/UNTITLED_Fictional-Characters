package untitledfc.characters.erlking;

import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.math.Angles;
import arc.math.Mathf;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.entities.Effect;
import mindustry.entities.Units;
import mindustry.gen.Building;
import mindustry.gen.Healthc;
import mindustry.gen.Sounds;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.graphics.Pal;
import untitledfc.content.ModSounds;
import untitledfc.content.ModStatuses;

/**
 * Handles Erlking Heathcliff's enemy spotting, Run mode, circling, dashes,
 * 3-hit M1 combo (with 2s cooldown backdash), knockback, sparks, and hit sounds.
 */
public final class ErlkingCombat {
    public static final float MELEE_RANGE = 32f;
    public static final float THRUST_RANGE = 42f;
    public static final float APPROACH_DASH_MIN = 44f;
    public static final float APPROACH_DASH_MAX = 96f;
    public static final float CIRCLE_IDEAL_DIST = 28f;

    public static final float M1_SWING_TICKS = 15f;     // ~0.25s per slash
    public static final float M1_THRUST_TICKS = 22f;    // ~0.37s (coil back -> thrust)
    public static final float M1_COMBO_COOLDOWN = 120f; // 2.0 seconds after Hit 3

    public static final float DMG_SWING_1 = 65f;
    public static final float DMG_SWING_2 = 75f;
    public static final float DMG_THRUST_3 = 120f;

    public static final Effect metalSpark = new Effect(18f, e -> {
        Draw.color(Color.white, Pal.lightOrange, Color.valueOf("D92332"), e.fin());
        Lines.stroke(1.4f * e.fout());
        Angles.randLenVectors(e.id, 9, 22f * e.finpow(), e.rotation, 58f, (x, y) -> {
            float ang = Mathf.angle(x, y);
            Lines.lineAngle(e.x + x, e.y + y, ang, 4.5f * e.fout() + 1.5f);
        });
    });

    private ErlkingCombat() {}

    public static void update(ErlkingUnitType type, Unit unit, ErlkingAnimState state, float dt) {
        // Scan for any enemy (unit or building) within high viewRange every ~5 ticks
        state.targetCheckTimer -= dt;
        Teamc enemy = null;
        if (state.targetCheckTimer <= 0f) {
            state.targetCheckTimer = 5f;
            enemy = findEnemy(type, unit, type.viewRange);
            state.isRunning = enemy != null;
        } else if (state.isRunning) {
            enemy = findEnemy(type, unit, type.viewRange);
            if (enemy == null) {
                state.isRunning = false;
            }
        }

        // Apply or immediately remove Run speed boost so Run never gets stuck permanently
        if (ModStatuses.erlkingRun != null) {
            if (state.isRunning) {
                unit.apply(ModStatuses.erlkingRun, 8f);
            } else {
                unit.unapply(ModStatuses.erlkingRun);
            }
        }
        state.runBlend = Mathf.lerpDelta(state.runBlend, state.isRunning ? 1f : 0f, 0.14f);

        // Cooldown & timer ticks
        if (state.approachDashCooldown > 0f) state.approachDashCooldown = Math.max(0f, state.approachDashCooldown - dt);
        if (state.comboCooldown > 0f) state.comboCooldown = Math.max(0f, state.comboCooldown - dt);
        if (state.comboResetTimer > 0f && !state.attackActive) {
            state.comboResetTimer -= dt;
            if (state.comboResetTimer <= 0f) {
                state.comboStep = 0;
            }
        }
        if (state.smearTimer > 0f) {
            state.smearTimer = Math.max(0f, state.smearTimer - dt);
        }

        // Active dash impulse velocity
        if (state.dashTimer > 0f) {
            state.dashTimer = Math.max(0f, state.dashTimer - dt);
            unit.vel.set(state.dashVx, state.dashVy);
        }

        // AI pursuit, circling & approach dash (when not manually controlled by a player)
        if (enemy != null && !unit.isPlayer()) {
            updateCombatAI(type, unit, state, enemy, dt);
        }

        // Trigger & progress 3-hit M1 combo when an enemy is within melee reach
        updateM1Combo(type, unit, state, enemy, dt);
    }

    private static Teamc findEnemy(ErlkingUnitType type, Unit unit, float range) {
        return Units.closestTarget(
                unit.team,
                unit.x,
                unit.y,
                range,
                u -> u.checkTarget(type.targetAir, type.targetGround),
                t -> type.targetGround
        );
    }

    private static void updateCombatAI(ErlkingUnitType type, Unit unit, ErlkingAnimState state, Teamc enemy, float dt) {
        float dist = unit.dst(enemy);
        float angleTo = unit.angleTo(enemy);
        unit.lookAt(angleTo);

        // Randomly switch circling direction every ~1.1 to 2.1 seconds
        state.circleSwitchTimer -= dt;
        if (state.circleSwitchTimer <= 0f) {
            state.circleSwitchTimer = Mathf.random(65f, 125f);
            state.circleDir = Mathf.chance(0.65f) ? -state.circleDir : state.circleDir;
        }

        // Short gap-closing dash when approaching close range
        if (!state.attackActive && state.dashTimer <= 0f && state.approachDashCooldown <= 0f
                && dist >= APPROACH_DASH_MIN && dist <= APPROACH_DASH_MAX) {
            startDash(state, angleTo, 4.4f, 9f);
            state.approachDashCooldown = 95f;
        }

        // Skip normal AI steering while actively dashing
        if (state.dashTimer > 0f) return;

        float moveSpeed = unit.speed();
        float desiredAngle;
        if (dist > CIRCLE_IDEAL_DIST + 12f) {
            // Chase while weaving slightly sideways
            desiredAngle = angleTo + state.circleDir * 22f;
        } else if (dist < CIRCLE_IDEAL_DIST - 8f && state.comboCooldown > 0f) {
            // Keep spacing while M1 is on 2s cooldown
            desiredAngle = angleTo + 180f + state.circleDir * 35f;
        } else {
            // Circle sideways around the enemy while keeping slight inward pressure
            desiredAngle = angleTo + state.circleDir * 82f;
        }

        Tmp.v1.trns(desiredAngle, moveSpeed);
        unit.moveAt(Tmp.v1);
    }

    private static void updateM1Combo(ErlkingUnitType type, Unit unit, ErlkingAnimState state, Teamc enemy, float dt) {
        if (state.attackActive) {
            float duration = state.comboStep == 3 ? M1_THRUST_TICKS : M1_SWING_TICKS;
            state.attackPhase += dt / duration;

            // Hit 3 (Final M1): starts with a brief backward coil, then thrusts forward at 0.35
            if (state.comboStep == 3 && !state.thrustBackStepped && state.attackPhase >= 0.35f) {
                state.thrustBackStepped = true;
                float lungeAngle = enemy != null ? unit.angleTo(enemy) : unit.rotation;
                unit.rotation = lungeAngle;
                startDash(state, lungeAngle, 5.2f, 8f);
            }

            // Trigger hit + smear effect at peak strike frame
            float hitPoint = state.comboStep == 3 ? 0.48f : 0.42f;
            if (!state.hitDealt && state.attackPhase >= hitPoint) {
                state.hitDealt = true;
                performMeleeStrike(type, unit, state, enemy);
            }

            if (state.attackPhase >= 1f) {
                state.attackActive = false;
                state.attackPhase = 0f;
                state.comboResetTimer = 55f;

                if (state.comboStep >= 3) {
                    // End of 3rd M1: 2-second cooldown + backward dash!
                    state.comboStep = 0;
                    state.comboCooldown = M1_COMBO_COOLDOWN;
                    float backAngle = (enemy != null ? unit.angleTo(enemy) : unit.rotation) + 180f;
                    startDash(state, backAngle, 4.6f, 10f);
                }
            }
        } else if (state.comboCooldown <= 0f) {
            // Check if an enemy is within melee strike distance (supports both AI & player)
            Teamc meleeTarget = (enemy != null && unit.dst(enemy) <= MELEE_RANGE + 8f)
                    ? enemy
                    : findEnemy(type, unit, MELEE_RANGE + 8f);

            if (meleeTarget != null) {
                startNextM1(unit, state, meleeTarget);
            }
        }

        float targetAttackBlend = (state.attackActive || state.comboResetTimer > 20f) ? 1f : 0f;
        state.attackBlend = Mathf.lerpDelta(state.attackBlend, targetAttackBlend, 0.24f);
    }

    private static void startNextM1(Unit unit, ErlkingAnimState state, Teamc target) {
        state.comboStep = (state.comboStep % 3) + 1;
        state.attackActive = true;
        state.attackPhase = 0f;
        state.hitDealt = false;
        state.thrustBackStepped = false;

        float targetAngle = unit.angleTo(target);
        unit.rotation = targetAngle;

        if (state.comboStep == 1 || state.comboStep == 2) {
            // Micro-dash forward into the slash
            startDash(state, targetAngle, 2.7f, 6f);
        } else {
            // Hit 3 (Thrust): micro-dash BACK first before thrusting forward
            startDash(state, targetAngle + 180f, 3.0f, 6f);
        }
    }

    private static void performMeleeStrike(ErlkingUnitType type, Unit unit, ErlkingAnimState state, Teamc primaryTarget) {
        float strikeAngle = primaryTarget != null ? unit.angleTo(primaryTarget) : unit.rotation;
        unit.rotation = strikeAngle;

        // Spawn animated smear sprite (`1swing-1..3`, `2swing-1..3`, or `thrust-1..2`)
        state.smearType = state.comboStep;
        state.smearDuration = state.comboStep == 3 ? 10f : 11f;
        state.smearTimer = state.smearDuration;
        state.smearWorldRot = strikeAngle;

        boolean isThrust = state.comboStep == 3;
        float reach = isThrust ? THRUST_RANGE : MELEE_RANGE;
        float halfArc = isThrust ? 28f : 72f;
        float damage = switch (state.comboStep) {
            case 2 -> DMG_SWING_2;
            case 3 -> DMG_THRUST_3;
            default -> DMG_SWING_1;
        };
        float knockbackForce = isThrust ? 5.8f : 3.2f;

        boolean hitAny = false;
        boolean killedAny = false;

        // Hit enemy units inside slash arc / thrust corridor
        var hitUnits = GroupsHelper.collectUnits(unit, strikeAngle, reach, halfArc);
        for (int i = 0; i < hitUnits.size; i++) {
            Unit target = hitUnits.get(i);
            boolean wasAlive = !target.dead() && target.health > 0f;
            target.damage(damage);
            hitAny = true;

            // Knockback away from Erlking
            Tmp.v1.trns(unit.angleTo(target), knockbackForce);
            target.impulse(Tmp.v1.x, Tmp.v1.y);

            // Metallic spark at impact point
            metalSpark.at(target.x, target.y, unit.angleTo(target));

            if (wasAlive && (target.dead() || target.health <= 0f)) {
                killedAny = true;
            }
        }

        // Hit enemy buildings in front if within reach
        Building hitBuild = findEnemyBuilding(unit, strikeAngle, reach, halfArc);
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
                sfx.at(unit.x, unit.y, Mathf.random(0.95f, 1.05f), 0.95f);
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

    private static Building findEnemyBuilding(Unit unit, float strikeAngle, float reach, float halfArc) {
        Building closest = mindustry.Vars.indexer.findEnemyTile(unit.team, unit.x, unit.y, reach + 8f, b -> {
            float dst = unit.dst(b) - b.block.size * 4f;
            return dst <= reach && Angles.within(strikeAngle, unit.angleTo(b), halfArc);
        });
        return closest;
    }

    private static void startDash(ErlkingAnimState state, float angleDeg, float speed, float ticks) {
        Tmp.v1.trns(angleDeg, speed);
        state.dashVx = Tmp.v1.x;
        state.dashVy = Tmp.v1.y;
        state.dashTimer = ticks;
    }

    private static final class GroupsHelper {
        private static final arc.struct.Seq<Unit> tempSeq = new arc.struct.Seq<>();

        static arc.struct.Seq<Unit> collectUnits(Unit attacker, float strikeAngle, float reach, float halfArc) {
            tempSeq.clear();
            Units.nearbyEnemies(attacker.team, attacker.x - reach - 16f, attacker.y - reach - 16f,
                    (reach + 16f) * 2f, (reach + 16f) * 2f, u -> {
                        if (u.dead() || !u.targetable(attacker.team)) return;
                        float effectiveDist = attacker.dst(u) - u.hitSize * 0.5f;
                        if (effectiveDist <= reach && Angles.within(strikeAngle, attacker.angleTo(u), halfArc)) {
                            tempSeq.add(u);
                        }
                    });
            return tempSeq;
        }
    }
}
