package untitledfc.characters.erlking;

import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Geometry;
import arc.math.geom.Point2;
import arc.math.geom.Vec2;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.ai.Pathfinder;
import mindustry.ai.types.CommandAI;
import mindustry.core.World;
import mindustry.entities.Units;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Groups;
import mindustry.gen.Healthc;
import mindustry.gen.Teamc;
import mindustry.world.Tile;

import static mindustry.Vars.*;

/**
 * Custom melee & RTS AI for Erlking Heathcliff.
 * - Runs ONLY when targeting an enemy.
 * - No circling: advances directly, lunges in with 1 main lunge dash, performs combo without dodging,
 *   then backs off to safe spacing during 2.2s cooldown while dodging bullets with 2 charges.
 */
public class ErlkingAI extends CommandAI {
    private static final float SAFE_COOLDOWN_DIST = 62f;
    private static final float LUNGE_MIN_DIST = 44f;
    private static final float LUNGE_MAX_DIST = 115f;
    private static final float BULLET_SCAN_RADIUS = 72f;

    private final Vec2 destScratch = new Vec2();

    public Teamc activeTarget() {
        return attackTarget != null ? attackTarget : target;
    }

    @Override
    public void updateTargeting() {
        ErlkingUnitType type = unit.type instanceof ErlkingUnitType e ? e : null;
        float scanRange = type != null ? type.viewRange : 280f;

        if (attackTarget != null && invalid(attackTarget)) {
            attackTarget = null;
            targetPos = null;
        }

        if (attackTarget != null) {
            target = attackTarget;
            return;
        }

        if (targetPos != null) {
            if (timer.get(timerTarget, 12f)) {
                target = Units.closestTarget(unit.team, unit.x, unit.y, ErlkingCombat.MELEE_RANGE + 10f,
                        u -> u.checkTarget(unit.type.targetAir, unit.type.targetGround),
                        t -> unit.type.targetGround);
            }
            if (target != null && invalid(target)) target = null;
            return;
        }

        if (timer.get(timerTarget, 10f)) {
            target = Units.closestTarget(unit.team, unit.x, unit.y, scanRange,
                    u -> u.checkTarget(unit.type.targetAir, unit.type.targetGround),
                    t -> unit.type.targetGround);
        }
        if (target != null && invalid(target)) {
            target = null;
        }
    }

    @Override
    public void defaultBehavior() {
        updateVisuals();
        updateTargeting();

        if (commandQueue.any()) {
            commandQueue.removeAll(e -> e instanceof Healthc h && !h.isValid());
        }

        ErlkingAnimState state = unit.type instanceof ErlkingUnitType e ? e.getState(unit) : null;
        Teamc combatTarget = activeTarget();

        if (state != null) {
            state.isRunning = combatTarget != null;

            // Let active dash velocity finish cleanly
            if (state.dashTimer > 0f) {
                if (combatTarget != null) {
                    unit.lookAt(unit.angleTo(combatTarget));
                }
                return;
            }

            // Bullet dodging (2 charges): ONLY when NOT actively mid-combo!
            boolean inCombo = state.attackActive || state.pauseTimer > 0f;
            if (!inCombo && tryDodgeIncomingBullet(state)) {
                if (combatTarget != null) unit.lookAt(unit.angleTo(combatTarget));
                return;
            }
        }

        // 1. RTS Attack command or active combat target
        if (combatTarget != null) {
            handleCombatMovement(combatTarget, state);
            return;
        }

        // 2. Peaceful move command (Walk mode)
        if (targetPos != null) {
            destScratch.set(targetPos);
            var res = controlPath.getPathPosition(unit, destScratch, destScratch);
            if (res.move) {
                moveTo(res.dest, 0f, 100f, false, null, destScratch.epsilonEquals(res.dest, 4.1f));
            }
            faceMovement();

            if (unit.within(targetPos, Math.max(5f, unit.hitSize / 2f))) {
                targetPos = null;
                if (commandQueue.size > 0) {
                    var next = commandQueue.remove(0);
                    if (next instanceof Teamc t) commandTarget(t, stopAtTarget);
                    else if (next instanceof Vec2 p) commandPosition(p);
                }
            }
            return;
        }

        // 3. Enemy AI wave units walk toward enemy core until spotting a target
        if (unit.team.isAI()) {
            Building core = unit.closestEnemyCore();
            if (core != null) {
                pathfind(Pathfinder.fieldCore);
                faceMovement();
            }
        }
    }

    private void handleCombatMovement(Teamc combatTarget, ErlkingAnimState state) {
        destScratch.set(combatTarget);
        if (unit.isGrounded() && combatTarget instanceof Building build && build.tile.solid()) {
            Tile best = build.findClosestEdge(unit, Tile::solid);
            if (best != null) destScratch.set(best);
        }

        float dist = unit.dst(destScratch);
        float angleTo = unit.angleTo(destScratch);
        unit.lookAt(angleTo);

        boolean blocked = World.raycast(unit.tileX(), unit.tileY(),
                World.toTile(destScratch.x), World.toTile(destScratch.y), (x, y) -> {
                    for (Point2 p : Geometry.d4c) {
                        if (!unit.canPass(x + p.x, y + p.y)) return true;
                    }
                    return false;
                });

        if (blocked || dist > LUNGE_MAX_DIST + 20f) {
            var res = controlPath.getPathPosition(unit, destScratch, destScratch);
            if (res.move) {
                unit.movePref(Tmp.v1.trns(unit.angleTo(res.dest), unit.speed()));
            }
            return;
        }

        if (state == null) {
            unit.movePref(Tmp.v1.trns(angleTo, unit.speed()));
            return;
        }

        // During 2.2s post-combo cooldown: stay back at safe distance & dodge bullets (no circling!)
        if (state.comboCooldown > 0f) {
            if (dist < SAFE_COOLDOWN_DIST - 8f) {
                unit.movePref(Tmp.v1.trns(angleTo + 180f, unit.speed()));
            } else if (dist > SAFE_COOLDOWN_DIST + 16f) {
                unit.movePref(Tmp.v1.trns(angleTo, unit.speed() * 0.7f));
            } else {
                unit.vel.scl(0.82f);
            }
            return;
        }

        // Main lunge dash (1 charge) to close gap & lunge through toward the enemy
        if (!state.attackActive && state.pauseTimer <= 0f && state.lungeCooldown <= 0f
                && dist >= LUNGE_MIN_DIST && dist <= LUNGE_MAX_DIST) {
            ErlkingCombat.startDash(state, angleTo, 6.2f, 10f);
            state.lungeCooldown = 165f;
            return;
        }

        // Direct advance / close hold (no circling)
        if (dist > ErlkingCombat.MELEE_RANGE - 6f) {
            unit.movePref(Tmp.v1.trns(angleTo, unit.speed()));
        } else {
            unit.vel.scl(0.80f);
        }
    }

    private boolean tryDodgeIncomingBullet(ErlkingAnimState state) {
        if (state.dodgeCharges <= 0 || state.dodgeGapTimer > 0f) return false;

        final Bullet[] threat = {null};
        final float[] bestDist = {BULLET_SCAN_RADIUS};

        Groups.bullet.intersect(
                unit.x - BULLET_SCAN_RADIUS, unit.y - BULLET_SCAN_RADIUS,
                BULLET_SCAN_RADIUS * 2f, BULLET_SCAN_RADIUS * 2f,
                b -> {
                    if (b.team == unit.team || b.damage <= 0f) return;
                    float spd = b.vel.len();
                    if (spd < 0.25f) return;

                    float dx = unit.x - b.x;
                    float dy = unit.y - b.y;
                    float bDirX = b.vel.x / spd;
                    float bDirY = b.vel.y / spd;

                    // Bullet must be moving toward Erlking
                    float forwardProj = dx * bDirX + dy * bDirY;
                    if (forwardProj <= 0f || forwardProj > BULLET_SCAN_RADIUS) return;

                    // Perpendicular miss distance
                    float perpDist = Math.abs(dx * (-bDirY) + dy * bDirX);
                    if (perpDist <= unit.hitSize + b.hitSize + 12f) {
                        float dst = unit.dst(b);
                        if (dst < bestDist[0]) {
                            bestDist[0] = dst;
                            threat[0] = b;
                        }
                    }
                });

        if (threat[0] == null) return false;

        Bullet b = threat[0];
        float bAngle = b.vel.angle();
        // Pick the sideways direction away from bullet center line, avoiding walls
        float dx = unit.x - b.x;
        float dy = unit.y - b.y;
        float cross = b.vel.x * dy - b.vel.y * dx;
        float preferredSide = cross >= 0f ? bAngle + 90f : bAngle - 90f;
        float altSide = cross >= 0f ? bAngle - 90f : bAngle + 90f;

        float dodgeAngle = isClearStep(preferredSide, 20f) ? preferredSide
                : isClearStep(altSide, 20f) ? altSide : preferredSide;

        state.dodgeCharges--;
        state.dodgeGapTimer = 26f;
        ErlkingCombat.startDash(state, dodgeAngle, 5.0f, 8f);
        return true;
    }

    private boolean isClearStep(float angleDeg, float checkDist) {
        float nx = unit.x + Angles.trnsx(angleDeg, checkDist);
        float ny = unit.y + Angles.trnsy(angleDeg, checkDist);
        return !world.solid(World.toTile(nx), World.toTile(ny));
    }
}
