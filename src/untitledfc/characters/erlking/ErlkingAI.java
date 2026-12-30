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
import mindustry.entities.Units;
import mindustry.gen.Building;
import mindustry.gen.Teamc;
import mindustry.world.Tile;

import static mindustry.Vars.*;

/**
 * Custom melee & RTS AI for Erlking Heathcliff.
 * - Runs ONLY when targeting an enemy (commanded attackTarget or active combat target).
 * - Walks calmly for peaceful move commands.
 * - Uses Mindustry pathfinding around walls, then dashes in and circles randomly left/right.
 */
public class ErlkingAI extends CommandAI {
    private static final float CIRCLE_DISTANCE = 30f;
    private static final float APPROACH_DASH_MIN = 46f;
    private static final float APPROACH_DASH_MAX = 115f;

    private final Vec2 destScratch = new Vec2();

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

        // If given a peaceful move order without an attack target, only engage if in melee danger
        if (targetPos != null) {
            if (timer.get(timerTarget, 12f)) {
                target = Units.closestTarget(unit.team, unit.x, unit.y, ErlkingCombat.MELEE_RANGE + 10f,
                        u -> u.checkTarget(unit.type.targetAir, unit.type.targetGround),
                        t -> unit.type.targetGround);
            }
            if (target != null && invalid(target)) target = null;
            return;
        }

        // Idle or AI team: scan within viewRange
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
            commandQueue.removeAll(e -> e instanceof mindustry.gen.Healthc h && !h.isValid());
        }

        ErlkingAnimState state = unit.type instanceof ErlkingUnitType e ? e.getState(unit) : null;
        float dt = Math.max(Time.delta, 0.001f);

        // Active enemy target = attackTarget (RTS command) or close/spotted combat target
        Teamc combatTarget = attackTarget != null ? attackTarget : target;
        if (state != null) {
            state.isRunning = combatTarget != null;
        }

        // If currently executing a dash burst, let dash velocity drive movement
        if (state != null && state.dashTimer > 0f) {
            if (combatTarget != null) {
                unit.lookAt(unit.angleTo(combatTarget));
            }
            return;
        }

        // 1. RTS Attack command OR active combat target
        if (combatTarget != null) {
            handleCombatMovement(combatTarget, state, dt);
            return;
        }

        // 2. Peaceful move command (Walk mode!)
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

        // 3. AI-controlled wave units with no nearby target walk toward enemy core
        if (unit.team.isAI()) {
            Building core = unit.closestEnemyCore();
            if (core != null) {
                pathfind(Pathfinder.fieldCore, true, true);
                faceMovement();
            }
        }
    }

    private void handleCombatMovement(Teamc combatTarget, ErlkingAnimState state, float dt) {
        destScratch.set(combatTarget);
        if (unit.isGrounded() && combatTarget instanceof Building build && build.tile.solid()) {
            Tile best = build.findClosestEdge(unit, Tile::solid);
            if (best != null) destScratch.set(best);
        }

        float dist = unit.dst(destScratch);
        float angleTo = unit.angleTo(destScratch);
        unit.lookAt(angleTo);

        // Check clear line of sight (same wall check as Mindustry's HugAI)
        boolean blocked = World.raycast(unit.tileX(), unit.tileY(),
                World.toTile(destScratch.x), World.toTile(destScratch.y), (x, y) -> {
                    for (Point2 p : Geometry.d4c) {
                        if (!unit.canPass(x + p.x, y + p.y)) return true;
                    }
                    return false;
                });

        if (blocked || dist > APPROACH_DASH_MAX + 24f) {
            // Pathfind cleanly around walls until close and clear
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

        // Random sideways left/right circling switches
        state.circleSwitchTimer -= dt;
        if (state.circleSwitchTimer <= 0f) {
            state.circleSwitchTimer = Mathf.random(45f, 105f);
            state.circleDir = Mathf.chance(0.75f) ? -state.circleDir : state.circleDir;
        }

        // Short approach dash when closing in on enemy
        if (!state.attackActive && state.approachDashCooldown <= 0f
                && dist >= APPROACH_DASH_MIN && dist <= APPROACH_DASH_MAX) {
            ErlkingCombat.startDash(state, angleTo, 5.4f, 9f);
            state.approachDashCooldown = 85f;
            return;
        }

        // Random left/right circling & spacing
        float spd = unit.speed();
        float moveAngle;
        if (state.attackActive) {
            // Keep tight pressure while swinging
            moveAngle = angleTo + state.circleDir * 42f;
        } else if (dist > CIRCLE_DISTANCE + 10f) {
            // Approach with slight random lateral weave
            moveAngle = angleTo + state.circleDir * 24f;
        } else if (dist < CIRCLE_DISTANCE - 8f && (state.comboCooldown > 0f || state.pauseTimer > 0f)) {
            // Slight space back + random strafe during 1s pause / 3.5s cooldown
            moveAngle = angleTo + 180f - state.circleDir * 45f;
        } else {
            // Pure random left/right circle around enemy
            moveAngle = angleTo + state.circleDir * 85f;
        }

        unit.movePref(Tmp.v1.trns(moveAngle, spd));
    }
}
