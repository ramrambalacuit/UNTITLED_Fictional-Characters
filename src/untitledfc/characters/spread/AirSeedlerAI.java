package untitledfc.characters.spread;

import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.util.Time;
import mindustry.entities.units.AIController;
import mindustry.gen.Building;
import mindustry.gen.Teamc;

public class AirSeedlerAI extends AIController {
    private Teamc scoutTarget;
    private final Vec2 patrolPoint = new Vec2();
    private float patrolTimer = 0f;
    private boolean soaring = false;

    @Override
    public float prefSpeed() {
        // Gliding (calm patrol) = slow & gentle; Soaring (target/raid) = fast rush!
        return unit.speed() * (soaring ? 1.42f : 0.52f);
    }

    @Override
    public void updateMovement() {
        if (SpreadSystem.isAirDiving(unit)) return;

        if (timer.get(timerTarget2, 35f) || invalid(scoutTarget)) {
            if (SpreadSystem.isRaiding(unit)) {
                scoutTarget = SpreadSystem.getRaidTargetForUnit(unit);
            } else {
                scoutTarget = SpreadSystem.findSoftBuildingTarget(unit.x, unit.y);
            }
        }

        if (!invalid(scoutTarget)) {
            soaring = true;
            moveTo(scoutTarget, 2f, 12f);
            if (scoutTarget instanceof Building b && unit.within(b, b.block.size * 4f + 8f)) {
                SpreadSystem.startAirSeedlerDive(unit, b);
            }
            return;
        }

        soaring = false;
        patrolTimer -= Time.delta;
        if (patrolTimer <= 0f || unit.within(patrolPoint, 14f)) {
            patrolTimer = Mathf.random(130f, 220f);
            Building anchor = SpreadSystem.findNearestTree(unit.x, unit.y);
            float ax = anchor != null ? anchor.x : unit.x;
            float ay = anchor != null ? anchor.y : unit.y;
            patrolPoint.set(ax + Mathf.range(90f), ay + Mathf.range(90f));
        }
        moveTo(patrolPoint, 6f, 24f);
    }
}
