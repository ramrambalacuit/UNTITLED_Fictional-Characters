package untitledfc.characters.spread;

import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.util.Time;
import mindustry.Vars;
import mindustry.entities.Units;
import mindustry.entities.units.AIController;
import mindustry.gen.Building;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.world.Tile;
import mindustry.world.blocks.defense.Wall;
import mindustry.world.blocks.environment.StaticWall;
import untitledfc.content.ModUnits;

public class InfectedMeleeAI extends AIController {
    private static final float AGRO_SCAN_RANGE = 320f;
    private static final float[] STEER_ANGLES = {0f, 28f, -28f, 56f, -56f, 88f, -88f, 125f, -125f};

    private Teamc chaseTarget;
    private Building blockingWall;
    private final Vec2 roamPoint = new Vec2();
    private float roamTimer = 0f;
    private boolean hasRoamPoint = false;

    private float stuckTimer = 0f;
    private float slideEscapeTimer = 0f;
    private float lastCheckX = 0f, lastCheckY = 0f;
    private int flankSign = 1;
    private boolean flankInit = false;

    private static final Vec2 tmpSep = new Vec2();
    private static final Vec2 tmpMove = new Vec2();

    public boolean isAgro() {
        return SpreadSystem.isRaiding(unit) || (chaseTarget != null && !invalid(chaseTarget));
    }

    @Override
    public float prefSpeed() {
        return unit.speed() * (isAgro() ? 1.65f : 0.85f);
    }

    @Override
    public void updateMovement() {
        if (!flankInit && unit != null) {
            flankInit = true;
            flankSign = (unit.id % 2 == 0) ? 1 : -1;
            lastCheckX = unit.x;
            lastCheckY = unit.y;
        }
        if (SpreadSystem.getLatchedHost(unit) != null) return;

        boolean isSeedler = unit.type instanceof SeedlerUnitType;
        boolean raiding = SpreadSystem.isRaiding(unit);

        // 1. Smart Raid (NO retreat — never retreats even at low HP!)
        if (raiding) {
            if (timer.get(timerTarget2, 20f) || invalid(chaseTarget)) {
                if (isSeedler) {
                    Unit openHost = Units.closestEnemy(unit.team, unit.x, unit.y, 120f,
                        u -> u.isGrounded() && SpreadSystem.canAcceptMoreSeedlers(u) && !SpreadSystem.isKillzoneAt(u.x, u.y));
                    chaseTarget = openHost != null ? openHost : SpreadSystem.getRaidTargetForUnit(unit);
                } else {
                    Teamc closeThreat = Units.closestTarget(
                        unit.team, unit.x, unit.y, 96f,
                        u -> u.checkTarget(unit.type.targetAir, unit.type.targetGround)
                            && (unit.type == ModUnits.infectedMace || !SpreadSystem.isKillzoneAt(u.x, u.y)),
                        b -> unit.type.targetGround && b.block.targetable
                            && !(b.block instanceof Wall) && !SpreadSystem.isKillzoneAt(b.x, b.y)
                    );
                    chaseTarget = closeThreat != null ? closeThreat : SpreadSystem.getRaidTargetForUnit(unit);
                }
                refreshBlockingWall(chaseTarget);
            }

            if (!invalid(chaseTarget)) {
                moveTowardTarget(chaseTarget);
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
                steerSmart(healer.x, healer.y, 14f, null);
                faceMovement();
                return;
            }
        }

        // 3. Trap Root "fishing rod" ping -> Seedlers & guards rush to neutralize caught prey!
        Unit caughtPrey = SpreadSystem.getTrapPingTargetNear(unit.x, unit.y, 260f);
        if (caughtPrey != null && !caughtPrey.dead) {
            if (timer.get(timerTarget2, 20f)) refreshBlockingWall(caughtPrey);
            moveTowardTarget(caughtPrey);
            if (unit.moving() && !isSeedler) SpreadSystem.spawnDaggerSmoke(unit);
            return;
        }

        // 4. Scan for nearby weak-spot enemies (avoiding traps & walls)
        if (timer.get(timerTarget2, 20f) || invalid(chaseTarget)) {
            if (isSeedler) {
                Unit openHost = Units.closestEnemy(unit.team, unit.x, unit.y, AGRO_SCAN_RANGE,
                    u -> u.isGrounded() && SpreadSystem.canAcceptMoreSeedlers(u) && !SpreadSystem.isKillzoneAt(u.x, u.y));
                Building weakB = SpreadSystem.findWeakSpotBuilding(unit.x, unit.y, AGRO_SCAN_RANGE + 80f, Mathf.mod(unit.id, 2));
                chaseTarget = openHost != null ? openHost : weakB;
            } else {
                Unit nearUnit = Units.closestEnemy(unit.team, unit.x, unit.y, AGRO_SCAN_RANGE,
                    u -> u.checkTarget(unit.type.targetAir, unit.type.targetGround)
                        && (unit.type == ModUnits.infectedMace || !SpreadSystem.isKillzoneAt(u.x, u.y)));
                Building weakB = SpreadSystem.findWeakSpotBuilding(unit.x, unit.y, AGRO_SCAN_RANGE + 80f, Mathf.mod(unit.id, 2));
                if (nearUnit != null && weakB != null) {
                    float uScore = 45f - unit.dst(nearUnit) * 0.14f - SpreadSystem.getDangerAt(nearUnit.x, nearUnit.y) * 18f;
                    float bScore = 52f - unit.dst(weakB) * 0.10f - SpreadSystem.getDangerAt(weakB.x, weakB.y) * 20f;
                    chaseTarget = uScore > bScore ? nearUnit : weakB;
                } else {
                    chaseTarget = nearUnit != null ? nearUnit : weakB;
                }
            }
            refreshBlockingWall(chaseTarget);
        }

        if (!invalid(chaseTarget)) {
            hasRoamPoint = false;
            moveTowardTarget(chaseTarget);
            if (unit.moving() && !isSeedler) SpreadSystem.spawnDaggerSmoke(unit);

            if (isSeedler && chaseTarget instanceof Building b && unit.within(b, b.block.size * 4f + 10f)) {
                SpreadSystem.seedlerInfectBuilding(b, Time.delta / 60f);
            }
            return;
        }

        // 5. Hive Mind Defense (non-raiding guards only)
        if (!isSeedler && SpreadSystem.hasDefenseAlertNear(unit.x, unit.y, 260f)) {
            Vec2 alert = SpreadSystem.getDefenseAlertPos();
            steerSmart(alert.x, alert.y, 8f, null);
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

    private void refreshBlockingWall(Teamc target) {
        blockingWall = null;
        if (target == null || invalid(target)) return;
        Building found = findBlockingWall(target.x(), target.y());
        if (found != null && found != target) {
            blockingWall = found;
        }
    }

    private void moveTowardTarget(Teamc target) {
        float stopDist = target instanceof Building b ? (b.block.size * 4f + 5f) : 5f;
        steerSmart(target.x(), target.y(), stopDist, target);
    }

    private void steerSmart(float goalX, float goalY, float stopDist, Teamc goalTarget) {
        float dist = Mathf.dst(unit.x, unit.y, goalX, goalY);
        if (dist <= stopDist) {
            unit.lookAt(goalX, goalY);
            return;
        }

        stuckTimer += Time.delta / 60f;
        if (stuckTimer >= 0.85f) {
            stuckTimer = 0f;
            if (Mathf.within(unit.x, unit.y, lastCheckX, lastCheckY, 3.5f)) {
                flankSign = -flankSign;
                slideEscapeTimer = 0.75f;
            }
            lastCheckX = unit.x;
            lastCheckY = unit.y;
        }

        boolean isSeedler = unit.type instanceof SeedlerUnitType;
        boolean isMace = unit.type == ModUnits.infectedMace;

        float baseAng = Angles.angle(unit.x, unit.y, goalX, goalY);
        float dangerWeight = isSeedler ? 220f : (isMace ? 65f : 165f);
        float turretWeight = isSeedler ? 185f : (isMace ? 50f : 130f);
        float wallWeight = isMace ? 130f : 420f;

        float bestAng = baseAng;
        float bestScore = -Float.MAX_VALUE;
        Building directBlocker = null;

        for (int i = 0; i < STEER_ANGLES.length; i++) {
            float offset = STEER_ANGLES[i] * flankSign;
            if (slideEscapeTimer > 0f && Math.abs(STEER_ANGLES[i]) < 40f) {
                offset = (STEER_ANGLES[i] + 75f) * flankSign;
            }
            float ang = baseAng + offset;

            float score = (1f - Angles.angleDist(ang, baseAng) / 180f) * 95f;
            boolean blockedTerrain = false;
            Building hitBuilding = null;

            for (int step = 1; step <= 3; step++) {
                float probeDist = step * 16f;
                float px = unit.x + Angles.trnsx(ang, probeDist);
                float py = unit.y + Angles.trnsy(ang, probeDist);
                Tile t = Vars.world.tileWorld(px, py);
                if (t == null || t.isDeep() || (t.solid() && t.build == null) || (t.block() instanceof StaticWall)) {
                    blockedTerrain = true;
                    break;
                }
                if (t.build != null && t.build.team != unit.team && t.build.block.solid) {
                    if (goalTarget instanceof Building gb && t.build == gb) break;
                    hitBuilding = t.build;
                    break;
                }
            }

            if (blockedTerrain) {
                score -= 900f;
            } else if (hitBuilding != null) {
                if (i == 0) directBlocker = hitBuilding;
                int guardTurrets = SpreadSystem.countTurretsNear(hitBuilding.x, hitBuilding.y, 76f);
                score -= wallWeight + guardTurrets * 140f;
                if (hitBuilding.block instanceof Wall) score -= 90f;
            }

            float lookX = unit.x + Angles.trnsx(ang, 44f);
            float lookY = unit.y + Angles.trnsy(ang, 44f);
            score -= SpreadSystem.getDangerAt(lookX, lookY) * dangerWeight;
            score -= SpreadSystem.countTurretsNear(lookX, lookY, 68f) * turretWeight;

            if (score > bestScore) {
                bestScore = score;
                bestAng = ang;
            }
        }

        if (bestScore < -320f && directBlocker != null && directBlocker.isValid()) {
            if (isMace || SpreadSystem.countTurretsNear(directBlocker.x, directBlocker.y, 72f) <= 1) {
                blockingWall = directBlocker;
                moveTo(directBlocker, 4f, 16f);
                unit.lookAt(directBlocker);
                return;
            }
        }

        tmpSep.setZero();
        Units.nearby(unit.team, unit.x, unit.y, 16f, ally -> {
            if (ally != unit && !ally.dead && ally.isGrounded()) {
                float d = Math.max(2f, unit.dst(ally));
                float push = (16f - d) / 16f;
                tmpSep.add((unit.x - ally.x) / d * push, (unit.y - ally.y) / d * push);
            }
        });

        float spd = prefSpeed();
        float mx = Angles.trnsx(bestAng, spd) + tmpSep.x * 0.35f;
        float my = Angles.trnsy(bestAng, spd) + tmpSep.y * 0.35f;
        unit.movePref(tmpMove.set(mx, my));
        faceMovement();
    }

    private Building findBlockingWall(float tx, float ty) {
        Building[] found = {null};
        Vars.world.raycastEachWorld(unit.x, unit.y, tx, ty, (cx, cy) -> {
            Tile t = Vars.world.tile(cx, cy);
            if (t != null && t.build != null && t.build.team != unit.team && t.build.block.targetable) {
                found[0] = t.build;
                return true;
            }
            return false;
        });
        return found[0];
    }

    @Override
    public Teamc findMainTarget(float x, float y, float range, boolean air, boolean ground) {
        if (blockingWall != null && blockingWall.isValid() && blockingWall.team != unit.team
            && unit.within(blockingWall, range + blockingWall.block.size * 4f)) {
            return blockingWall;
        }
        return Units.closestTarget(
            unit.team, x, y, range,
            u -> u.checkTarget(air, ground) && (unit.type == ModUnits.infectedMace || !SpreadSystem.isKillzoneAt(u.x, u.y)),
            b -> ground && b.block.targetable && !(b.block instanceof Wall) && !SpreadSystem.isKillzoneAt(b.x, b.y)
        );
    }
}