package untitledfc.characters.spread;

import arc.math.Mathf;
import arc.math.geom.Vec2;
import mindustry.entities.Units;
import mindustry.entities.units.AIController;
import mindustry.gen.Building;
import mindustry.gen.Teamc;

public class InfectedMeleeAI extends AIController {
    private static final float AGRO_SCAN_RANGE = 380f; // ~47.5 tiles wide scan
    private Teamc chaseTarget;
    private final Vec2 roamPoint = new Vec2();
    private float roamTimer = 0f;
    private boolean hasRoamPoint = false;

    public boolean isAgro() {
        return chaseTarget != null && !invalid(chaseTarget);
    }

    @Override
    public float prefSpeed() {
        // Calm pace when roaming, fast sprint charge when agro!
        return unit.speed() * (isAgro() ? 1.65f : 0.85f);
    }

    @Override
    public void updateMovement() {
        if (timer.get(timerTarget2, 20f) || invalid(chaseTarget)) {
            chaseTarget = Units.closestTarget(
                unit.team, unit.x, unit.y, AGRO_SCAN_RANGE,
                u -> u.checkTarget(unit.type.targetAir, unit.type.targetGround),
                b -> unit.type.targetGround && b.block.targetable
            );
        }

        if (isAgro()) {
            hasRoamPoint = false;
            moveTo(chaseTarget, 5f, 18f);
            unit.lookAt(chaseTarget);

            // Spawn subtle non-glowing dark smoke trail under the sprite while charging.
            if (unit.moving()) {
                SpreadSystem.spawnDaggerSmoke(unit);
            }
        } else {
            // Calmly roam near the nearest living Nosoi tree.
            roamTimer -= arc.util.Time.delta;
            if (!hasRoamPoint || roamTimer <= 0f || unit.within(roamPoint, 10f)) {
                roamTimer = Mathf.random(90f, 180f);
                Building anchor = SpreadSystem.findNearestTree(unit.x, unit.y);
                float ax = anchor != null ? anchor.x : unit.x;
                float ay = anchor != null ? anchor.y : unit.y;
                roamPoint.set(ax + Mathf.range(56f), ay + Mathf.range(56f));
                hasRoamPoint = true;
            }
            moveTo(roamPoint, 4f, 24f);
            faceMovement();
        }
    }

    @Override
    public Teamc findMainTarget(float x, float y, float range, boolean air, boolean ground) {
        return Units.closestTarget(
            unit.team, x, y, range,
            u -> u.checkTarget(air, ground),
            b -> ground && b.block.targetable
        );
    }
}
