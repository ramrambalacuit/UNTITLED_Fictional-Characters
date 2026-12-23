package untitledfc.characters.spread;

import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.util.Time;
import mindustry.Vars;
import mindustry.entities.Units;
import mindustry.entities.units.AIController;
import mindustry.gen.Building;
import mindustry.gen.Teamc;
import mindustry.world.blocks.storage.CoreBlock.CoreBuild;

public class InfectedMeleeAI extends AIController {
    private static final float AGRO_SCAN_RANGE = 260f;
    private Teamc chaseTarget;
    private final Vec2 roamPoint = new Vec2();
    private float roamTimer = 0f;
    private boolean hasRoamPoint = false;

    public boolean isAgro() {
        return SpreadSystem.isRaiding(unit) || (chaseTarget != null && !invalid(chaseTarget));
    }

    @Override
    public float prefSpeed() {
        return unit.speed() * (isAgro() ? 1.65f : 0.85f);
    }

    @Override
    public void updateMovement() {
        boolean raiding = SpreadSystem.isRaiding(unit);

        // 1. Base Raid (No retreat — rushes enemy Core or nearest target!)
        if (raiding) {
            if (timer.get(timerTarget2, 20f) || invalid(chaseTarget)) {
                CoreBuild enemyCore = Vars.state.teams.closestEnemyCore(unit.x, unit.y, unit.team);
                Teamc closeThreat = Units.closestTarget(
                    unit.team, unit.x, unit.y, 110f,
                    u -> u.checkTarget(unit.type.targetAir, unit.type.targetGround),
                    b -> unit.type.targetGround && b.block.targetable
                );
                chaseTarget = closeThreat != null ? closeThreat : enemyCore;
                if (chaseTarget == null) {
                    chaseTarget = Units.closestTarget(
                        unit.team, unit.x, unit.y, 1200f,
                        u -> u.checkTarget(unit.type.targetAir, unit.type.targetGround),
                        b -> unit.type.targetGround && b.block.targetable
                    );
                }
            }
            if (!invalid(chaseTarget)) {
                moveTo(chaseTarget, 5f, 18f);
                unit.lookAt(chaseTarget);
                if (unit.moving()) SpreadSystem.spawnDaggerSmoke(unit);
            }
            return;
        }

        // 2. Scan for nearby enemies
        if (timer.get(timerTarget2, 20f) || invalid(chaseTarget)) {
            chaseTarget = Units.closestTarget(
                unit.team, unit.x, unit.y, AGRO_SCAN_RANGE,
                u -> u.checkTarget(unit.type.targetAir, unit.type.targetGround),
                b -> unit.type.targetGround && b.block.targetable
            );
        }

        if (!invalid(chaseTarget)) {
            hasRoamPoint = false;
            moveTo(chaseTarget, 5f, 18f);
            unit.lookAt(chaseTarget);
            if (unit.moving()) SpreadSystem.spawnDaggerSmoke(unit);
            return;
        }

        // 3. Hive Mind Defense (only if NOT raiding!)
        if (SpreadSystem.hasDefenseAlertNear(unit.x, unit.y, 260f)) {
            moveTo(SpreadSystem.getDefenseAlertPos(), 8f, 20f);
            faceMovement();
            if (unit.moving()) SpreadSystem.spawnDaggerSmoke(unit);
            return;
        }

        // 4. Calmly roam near nearest living Nosoi tree
        roamTimer -= Time.delta;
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

    @Override
    public Teamc findMainTarget(float x, float y, float range, boolean air, boolean ground) {
        return Units.closestTarget(
            unit.team, x, y, range,
            u -> u.checkTarget(air, ground),
            b -> ground && b.block.targetable
        );
    }
}
