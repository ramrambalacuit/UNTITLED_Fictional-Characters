package untitledfc.characters.spread;

import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.util.Time;
import mindustry.entities.Units;
import mindustry.entities.units.AIController;
import mindustry.gen.Building;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;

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
        if (SpreadSystem.getLatchedHost(unit) != null) return;

        boolean isSeedler = unit.type instanceof SeedlerUnitType;
        boolean raiding = SpreadSystem.isRaiding(unit);

        // 1. Smart Raid (NO retreat — never retreats even at low HP!)
        if (raiding) {
            if (timer.get(timerTarget2, 20f) || invalid(chaseTarget)) {
                if (isSeedler) {
                    Unit openHost = Units.closestEnemy(unit.team, unit.x, unit.y, 120f,
                        u -> u.isGrounded() && SpreadSystem.canAcceptMoreSeedlers(u));
                    chaseTarget = openHost != null ? openHost : SpreadSystem.getRaidTargetForUnit(unit);
                } else {
                    Teamc closeThreat = Units.closestTarget(
                        unit.team, unit.x, unit.y, 96f,
                        u -> u.checkTarget(unit.type.targetAir, unit.type.targetGround),
                        b -> unit.type.targetGround && b.block.targetable
                    );
                    chaseTarget = closeThreat != null ? closeThreat : SpreadSystem.getRaidTargetForUnit(unit);
                }
            }

            if (!invalid(chaseTarget)) {
                moveTo(chaseTarget, 5f, 18f);
                unit.lookAt(chaseTarget);
                if (unit.moving() && !isSeedler) SpreadSystem.spawnDaggerSmoke(unit);

                if (isSeedler && chaseTarget instanceof Building b && unit.within(b, b.block.size * 4f + 10f)) {
                    SpreadSystem.seedlerInfectBuilding(b, Time.delta / 60f);
                }
            } else {
                SpreadSystem.onRaidUnitIdle(unit);
            }
            return;
        }

        // 2. Injured non-raiding guards retreat to Main Heart / Healing Root to heal!
        if (!isSeedler && unit.health < unit.maxHealth * 0.45f) {
            Building healer = SpreadSystem.findNearestHealer(unit.x, unit.y);
            if (healer != null) {
                moveTo(healer, 14f, 20f);
                faceMovement();
                return;
            }
        }

        // 3. Trap Root "fishing rod" ping -> Seedlers & guards rush to neutralize caught prey!
        Unit caughtPrey = SpreadSystem.getTrapPingTargetNear(unit.x, unit.y, 260f);
        if (caughtPrey != null && !caughtPrey.dead) {
            moveTo(caughtPrey, 4f, 16f);
            unit.lookAt(caughtPrey);
            if (unit.moving() && !isSeedler) SpreadSystem.spawnDaggerSmoke(unit);
            return;
        }

        // 4. Scan for nearby enemies
        if (timer.get(timerTarget2, 20f) || invalid(chaseTarget)) {
            if (isSeedler) {
                Unit openHost = Units.closestEnemy(unit.team, unit.x, unit.y, AGRO_SCAN_RANGE,
                    u -> u.isGrounded() && SpreadSystem.canAcceptMoreSeedlers(u));
                chaseTarget = openHost != null ? openHost : Units.closestTarget(
                    unit.team, unit.x, unit.y, AGRO_SCAN_RANGE,
                    u -> u.checkTarget(unit.type.targetAir, unit.type.targetGround),
                    b -> unit.type.targetGround && b.block.targetable
                );
            } else {
                chaseTarget = Units.closestTarget(
                    unit.team, unit.x, unit.y, AGRO_SCAN_RANGE,
                    u -> u.checkTarget(unit.type.targetAir, unit.type.targetGround),
                    b -> unit.type.targetGround && b.block.targetable
                );
            }
        }

        if (!invalid(chaseTarget)) {
            hasRoamPoint = false;
            moveTo(chaseTarget, 5f, 18f);
            unit.lookAt(chaseTarget);
            if (unit.moving() && !isSeedler) SpreadSystem.spawnDaggerSmoke(unit);

            if (isSeedler && chaseTarget instanceof Building b && unit.within(b, b.block.size * 4f + 10f)) {
                SpreadSystem.seedlerInfectBuilding(b, Time.delta / 60f);
            }
            return;
        }

        // 5. Hive Mind Defense (non-raiding guards only)
        if (!isSeedler && SpreadSystem.hasDefenseAlertNear(unit.x, unit.y, 260f)) {
            moveTo(SpreadSystem.getDefenseAlertPos(), 8f, 20f);
            faceMovement();
            if (unit.moving()) SpreadSystem.spawnDaggerSmoke(unit);
            return;
        }

        // 6. Calmly roam near nearest living Nosoi tree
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
