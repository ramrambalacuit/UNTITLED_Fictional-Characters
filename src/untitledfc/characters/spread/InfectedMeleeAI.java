package untitledfc.characters.spread;

import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.util.Time;
import mindustry.Vars;
import mindustry.entities.Units;
import mindustry.entities.units.AIController;
import mindustry.entities.units.WeaponMount;
import mindustry.gen.Building;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.world.Tile;
import mindustry.world.blocks.defense.Wall;
import mindustry.world.blocks.environment.StaticWall;
import untitledfc.content.ModUnits;

public class InfectedMeleeAI extends AIController {
    private static final float AGRO_SCAN_RANGE = 340f;
    private static final float DAGGER_SLASH_RANGE = 22f;
    private static final float DAGGER_LUNGE_DIST = 54f;
    private static final float MACE_RAM_RANGE = 26f;

    private static final float[] STEER_ANGLES = {0f, 28f, -28f, 56f, -56f, 88f, -88f, 125f, -125f};

    private float thrustCooldown = 0f;
    private float ramCooldown = 0f;
    private float trailTimer = 0f;
    private float infectPulseTimer = 0f;
    private float stuckTimer = 0f;
    private float slideEscapeTimer = 0f;
    private float lastCheckX = 0f, lastCheckY = 0f;
    private int flankSign = 1;
    private boolean flankInit = false;

    private final Vec2 wanderTarget = new Vec2();
    private float wanderTimer = 0f;
    private boolean hasWanderTarget = false;

    @Override
    public void updateUnit() {
        if (unit == null || unit.dead) return;
        if (!flankInit) {
            flankInit = true;
            flankSign = (unit.id % 2 == 0) ? 1 : -1;
            lastCheckX = unit.x;
            lastCheckY = unit.y;
        }

        float dt = Time.delta / 60f;
        if (thrustCooldown > 0f) thrustCooldown -= dt;
        if (ramCooldown > 0f) ramCooldown -= dt;
        if (slideEscapeTimer > 0f) slideEscapeTimer -= dt;
        if (wanderTimer > 0f) wanderTimer -= dt;

        if (SpreadSystem.isCaughtByTrap(unit)) {
            unit.vel.scl(0.35f);
            return;
        }

        if (isSeedler()) {
            SpreadSystem.updateSeedlerBehavior(unit);
            if (SpreadSystem.getLatchedHost(unit) != null) return;
        } else if (unit.type == ModUnits.infectedDagger) {
            trailTimer += dt;
            if (trailTimer >= 0.12f) {
                trailTimer = 0f;
                SpreadSystem.spawnDaggerSmoke(unit);
            }
        }

        updateMovement();
        updateWeapons();
    }

    private boolean isSeedler() {
        return unit.type == ModUnits.seedler || unit.type == ModUnits.seedler3;
    }

    @Override
    public void updateMovement() {
        if (unit == null) return;

        // 1. Finish prey caught by Trap Roots
        Unit trapPrey = SpreadSystem.getTrapPingTargetNear(unit.x, unit.y, 260f);
        if (trapPrey != null) {
            chaseAndEngage(trapPrey);
            return;
        }

        // 2. Defend nearby friendly trees under attack
        if (SpreadSystem.hasDefenseAlertNear(unit.x, unit.y, 440f)) {
            Vec2 alert = SpreadSystem.getDefenseAlertPos();
            Unit intruder = Units.closestEnemy(unit.team, alert.x, alert.y, 130f, u -> u.isGrounded() || isMace());
            if (intruder != null) {
                chaseAndEngage(intruder);
                return;
            }
            steerSmart(alert.x, alert.y, 24f, null);
            return;
        }

        // 3. Retreat toward healer when injured and not raiding
        if (!SpreadSystem.isRaiding(unit) && unit.health < unit.maxHealth * 0.42f) {
            Building healer = SpreadSystem.findNearestHealer(unit.x, unit.y);
            if (healer != null && !unit.within(healer, 42f)) {
                steerSmart(healer.x, healer.y, 32f, null);
                return;
            }
        }

        // 4. Strategic Hive Raid target (weak spots & low turret coverage)
        if (SpreadSystem.isRaiding(unit)) {
            Teamc raidTarget = SpreadSystem.getRaidTargetForUnit(unit);
            if (raidTarget != null) {
                chaseAndEngage(raidTarget);
                return;
            }
            SpreadSystem.onRaidUnitIdle(unit);
        }

        // 5. Opportunistic smart target scan (avoids killboxes & walls when weak targets exist)
        Teamc smartTarget = findLocalSmartTarget();
        if (smartTarget != null) {
            chaseAndEngage(smartTarget);
            return;
        }

        // 6. Random territory roaming around nearest tree
        patrolNearTree();
    }

    private void patrolNearTree() {
        Building tree = SpreadSystem.findNearestTree(unit.x, unit.y);
        float anchorX = tree != null ? tree.x : unit.x;
        float anchorY = tree != null ? tree.y : unit.y;

        if (!hasWanderTarget || wanderTimer <= 0f || unit.within(wanderTarget.x, wanderTarget.y, 12f)) {
            boolean picked = false;
            for (int tries = 0; tries < 6; tries++) {
                float ang = Mathf.random(360f);
                float dst = Mathf.random(44f, 145f);
                float wx = anchorX + Angles.trnsx(ang, dst);
                float wy = anchorY + Angles.trnsy(ang, dst);
                Tile tile = Vars.world.tileWorld(wx, wy);
                if (tile != null && !tile.solid() && !tile.isDeep() && !SpreadSystem.isKillzoneAt(wx, wy)) {
                    wanderTarget.set(wx, wy);
                    picked = true;
                    break;
                }
            }
            if (!picked) {
                wanderTarget.set(anchorX + Mathf.range(48f), anchorY + Mathf.range(48f));
            }
            hasWanderTarget = true;
            wanderTimer = Mathf.random(2.4f, 4.8f);
        }

        if (!unit.within(wanderTarget.x, wanderTarget.y, 12f)) {
            steerSmart(wanderTarget.x, wanderTarget.y, 10f, null);
        } else {
            unit.vel.scl(0.8f);
        }
    }

    private Teamc findLocalSmartTarget() {
        Building weak = SpreadSystem.findWeakSpotBuilding(unit.x, unit.y, AGRO_SCAN_RANGE + 80f, Mathf.mod(unit.id, 2));

        if (isSeedler()) {
            Unit closeHost = Units.closestEnemy(unit.team, unit.x, unit.y, 96f,
                u -> u.isGrounded() && SpreadSystem.canAcceptMoreSeedlers(u) && !SpreadSystem.isKillzoneAt(u.x, u.y));
            if (closeHost != null) return closeHost;
            if (weak != null) return weak;
        }

        Unit nearUnit = Units.closestEnemy(unit.team, unit.x, unit.y, AGRO_SCAN_RANGE, u -> {
            if (!u.isGrounded()) return false;
            return isMace() || !SpreadSystem.isKillzoneAt(u.x, u.y);
        });

        if (nearUnit != null && weak != null) {
            float uScore = 45f - unit.dst(nearUnit) * 0.14f - SpreadSystem.getDangerAt(nearUnit.x, nearUnit.y) * 18f;
            float bScore = 52f - unit.dst(weak) * 0.10f - SpreadSystem.getDangerAt(weak.x, weak.y) * 20f;
            return uScore > bScore ? nearUnit : weak;
        }
        return nearUnit != null ? nearUnit : weak;
    }

    private boolean isMace() {
        return unit.type == ModUnits.infectedMace;
    }

    private void chaseAndEngage(Teamc target) {
        if (target == null) return;
        float dist = unit.dst(target);

        if (unit.type == ModUnits.infectedDagger) {
            if (dist <= DAGGER_LUNGE_DIST && dist > 16f && thrustCooldown <= 0f) {
                thrustCooldown = 2.6f;
                float ang = unit.angleTo(target);
                unit.vel.add(Angles.trnsx(ang, 3.2f), Angles.trnsy(ang, 3.2f));
                SpreadSystem.playThrustSound(unit.x, unit.y);
            }
            if (dist <= DAGGER_SLASH_RANGE) {
                if (target instanceof Unit tu && !tu.dead) {
                    tu.damage(26f * (Time.delta / 60f));
                    SpreadSystem.applyUnitCorruption(tu, 0.25f * (Time.delta / 60f));
                } else if (target instanceof Building tb && tb.isValid()) {
                    tb.damage(22f * (Time.delta / 60f));
                    SpreadSystem.addBuildingInfection(tb, 0.9f * (Time.delta / 60f));
                }
            }
        } else if (isMace()) {
            if (dist <= MACE_RAM_RANGE && ramCooldown <= 0f) {
                ramCooldown = 1.15f;
                float ang = unit.angleTo(target);
                if (target instanceof Unit tu && !tu.dead) {
                    tu.damage(75f);
                    tu.vel.add(Angles.trnsx(ang, 2.8f), Angles.trnsy(ang, 2.8f));
                    SpreadSystem.applyUnitCorruption(tu, 0.6f);
                } else if (target instanceof Building tb && tb.isValid()) {
                    tb.damage(95f);
                    SpreadSystem.addBuildingInfection(tb, 1.8f);
                }
            }
        } else if (isSeedler() && target instanceof Building tb && tb.isValid() && dist <= 22f + tb.block.size * 4f) {
            infectPulseTimer += Time.delta / 60f;
            if (infectPulseTimer >= 0.25f) {
                SpreadSystem.seedlerInfectBuilding(tb, infectPulseTimer);
                infectPulseTimer = 0f;
            }
            unit.vel.scl(0.75f);
            unit.rotation = Angles.moveToward(unit.rotation, unit.angleTo(tb), unit.type.rotateSpeed * Time.delta);
            return;
        }

        float stopDist = target instanceof Building b ? (b.block.size * 4f + 8f) : 12f;
        steerSmart(target.x(), target.y(), stopDist, target);
    }

    private void steerSmart(float goalX, float goalY, float stopDist, Teamc goalTarget) {
        float distToGoal = Mathf.dst(unit.x, unit.y, goalX, goalY);
        if (distToGoal <= stopDist) {
            unit.rotation = Angles.moveToward(unit.rotation, Angles.angle(unit.x, unit.y, goalX, goalY), unit.type.rotateSpeed * Time.delta);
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

        float baseAng = Angles.angle(unit.x, unit.y, goalX, goalY);
        float dangerWeight = isSeedler() ? 220f : (isMace() ? 65f : 165f);
        float turretWeight = isSeedler() ? 185f : (isMace() ? 50f : 130f);
        float wallWeight = isMace() ? 130f : 420f;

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
            if (isMace() || SpreadSystem.countTurretsNear(directBlocker.x, directBlocker.y, 72f) <= 1) {
                chaseAndEngage(directBlocker);
                return;
            }
        }

        Vec2 sep = TmpVec.setZero();
        Units.nearby(unit.team, unit.x, unit.y, 16f, ally -> {
            if (ally != unit && !ally.dead && ally.isGrounded()) {
                float d = Math.max(2f, unit.dst(ally));
                float push = (16f - d) / 16f;
                sep.add((unit.x - ally.x) / d * push, (unit.y - ally.y) / d * push);
            }
        });

        float moveX = Angles.trnsx(bestAng, unit.speed()) + sep.x * 0.35f;
        float moveY = Angles.trnsy(bestAng, unit.speed()) + sep.y * 0.35f;
        unit.movePref(TmpMove.set(moveX, moveY));
        unit.rotation = Angles.moveToward(unit.rotation, Angles.angle(moveX, moveY), unit.type.rotateSpeed * Time.delta);

        if (!Vars.net.client() && Mathf.chanceDelta(0.015)) {
            Tile cur = Vars.world.tileWorld(unit.x, unit.y);
            if (cur != null && !cur.solid() && !SpreadSystem.isInfectedFloor(cur) && SpreadSystem.canSpreadHere(cur)) {
                SpreadSystem.infectTile(cur, 0.16f, false);
            }
        }
    }

    @Override
    public void updateWeapons() {
        if (unit == null || !unit.hasWeapons()) return;

        if (isMace()) {
            Unit airTarget = Units.closestEnemy(unit.team, unit.x, unit.y, 140f, u -> !u.isGrounded());
            if (airTarget != null) {
                unit.aim(airTarget);
                for (WeaponMount mount : unit.mounts) {
                    mount.aimX = airTarget.x;
                    mount.aimY = airTarget.y;
                    mount.shoot = true;
                }
                return;
            }
        }

        for (WeaponMount mount : unit.mounts) {
            mount.shoot = false;
        }
    }

    private static final Vec2 TmpVec = new Vec2();
    private static final Vec2 TmpMove = new Vec2();
}
