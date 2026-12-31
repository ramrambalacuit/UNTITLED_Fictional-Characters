package untitledfc.characters.erlking;

import arc.audio.Sound;
import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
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
import untitledfc.content.ModSounds;
import untitledfc.content.ModStatuses;

public final class ErlkingCombat {
    public static final float MELEE_RANGE = 32f;
    public static final float THRUST_RANGE = 46f;
    public static final float BEHEAD_SLASH_RANGE = 40f;
    public static final float BEHEAD_THRUST_RANGE = 54f;

    public static final float GRUNT_DELAY = 18f;
    public static final float M1_SLASH_DURATION = 33f;
    public static final float M1_THRUST_WINDUP = 54f;
    public static final float M1_THRUST_DURATION = 88f;
    public static final float M1_PAUSE = 17f;
    public static final float M1_COOLDOWN = 132f;

    public static final float BEHEAD_ATK1_DURATION = 58f;
    public static final float BEHEAD_ATK2_DURATION = 64f;

    public static final float DMG_SWING_1 = 950f;
    public static final float DMG_SWING_2 = 1150f;
    public static final float DMG_THRUST_3 = 1850f;
    public static final float DMG_BEHEAD_1 = 2600f;
    public static final float DMG_BEHEAD_2 = 3800f;

    public static final int SKILL_BEHEADING = 1;

    public static final Effect hitSlashEffect = new Effect(14f, e -> {
        if (!(e.data instanceof ErlkingUnitType type)) return;
        TextureRegion r = e.fin() < 0.5f ? type.hitFrames[0] : type.hitFrames[1];
        if (r == null || !r.found()) return;

        float scl = 0.90f + e.fin() * 0.25f;
        float alpha = Mathf.clamp(1.25f - e.fin(), 0f, 1f);
        float w = r.width * r.scl() * scl;
        float h = r.height * r.scl() * scl;

        Draw.color(1f, 1f, 1f, alpha);
        Draw.rect(r, e.x, e.y, w, h, e.rotation);

        Draw.blend(Blending.additive);
        Draw.color(1f, 0.72f, 0.82f, alpha * 0.45f);
        Draw.rect(r, e.x, e.y, w, h, e.rotation);
        Draw.blend();
        Draw.color();
    });

    public static final Effect bloodDeath = new Effect(75f, e -> {
        Draw.z(Layer.scorch);
        Draw.color(Color.valueOf("4A070B"), Color.valueOf("240204"), e.fin());
        Draw.alpha(0.85f * (1f - e.fin() * 0.65f));
        Angles.randLenVectors(e.id + 1, 5, 10f * e.finpow(), (x, y) -> {
            Fill.circle(e.x + x, e.y + y, 4.5f * Mathf.clamp(e.fin() * 4f, 0.2f, 1f));
        });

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

        if (state.pauseTimer > 0f) state.pauseTimer = Math.max(0f, state.pauseTimer - dt);
        if (state.comboCooldown > 0f) state.comboCooldown = Math.max(0f, state.comboCooldown - dt);
        if (state.smearTimer > 0f) state.smearTimer = Math.max(0f, state.smearTimer - dt);
        if (state.shockTimer > 0f) state.shockTimer = Math.max(0f, state.shockTimer - dt);

        if (state.comboResetTimer > 0f && !state.attackActive && state.pauseTimer <= 0f && state.activeSkillId == 0) {
            state.comboResetTimer -= dt;
            if (state.comboResetTimer <= 0f) state.comboStep = 0;
        }

        if (state.dashTimer > 0f) {
            state.dashTimer = Math.max(0f, state.dashTimer - dt);
            unit.vel.set(state.dashVx, state.dashVy);
        }

        if (state.hitStopTimer > 0f) {
            state.hitStopTimer = Math.max(0f, state.hitStopTimer - dt);
            unit.vel.scl(0.35f);
            return;
        }

        Teamc target = findMeleeTarget(type, unit);

        if (state.activeSkillId == SKILL_BEHEADING) {
            updateBeheading(type, unit, state, target, dt);
            state.attackBlend = Mathf.lerpDelta(state.attackBlend, 1f, 0.28f);
            return;
        }

        if (state.attackActive) {
            updateActiveM1(type, unit, state, target, dt);
        } else if (state.comboCooldown <= 0f && state.pauseTimer <= 0f && target != null) {
            if (state.pendingAbilityRoll) {
                state.pendingAbilityRoll = false;
                if (Mathf.chance(0.50f)) {
                    startNextRouletteSkill(unit, state, target);
                    state.attackBlend = Mathf.lerpDelta(state.attackBlend, 1f, 0.24f);
                    return;
                }
            }
            startNextM1(unit, state, target);
        }

        float wantCombatStance = (state.attackActive || state.pauseTimer > 0f || state.activeSkillId != 0) ? 1f : 0f;
        state.attackBlend = Mathf.lerpDelta(state.attackBlend, wantCombatStance, 0.24f);
    }

    private static void updateActiveM1(ErlkingUnitType type, Unit unit, ErlkingAnimState state, Teamc target, float dt) {
        if (state.comboStep == 3) {
            float elapsed = state.attackPhase * M1_THRUST_DURATION + dt;
            state.attackPhase = elapsed / M1_THRUST_DURATION;

            if (!state.windupSoundPlayed && elapsed >= GRUNT_DELAY) {
                state.windupSoundPlayed = true;
                if (ModSounds.thrust3Windup != Sounds.none) {
                    ModSounds.thrust3Windup.at(unit.x, unit.y, 1f, 1.0f);
                }
            }

            float thrustStartTime = GRUNT_DELAY + M1_THRUST_WINDUP;
            if (!state.thrustLunged && elapsed >= thrustStartTime) {
                state.thrustLunged = true;
                float thrustAngle = target != null ? unit.angleTo(target) : unit.rotation;
                unit.lookAt(thrustAngle);
                startDash(state, thrustAngle, 6.0f, 9f);

                state.smearType = 3;
                state.smearScale = 0.78f;
                state.smearDuration = 9f;
                state.smearTimer = 9f;
                state.smearWorldRot = thrustAngle;

                state.shockScale = 0.80f;
                state.shockDuration = 12f;
                state.shockTimer = 12f;
                state.shockWorldRot = thrustAngle;
            }

            if (!state.hitDealt && elapsed >= thrustStartTime + 3f) {
                state.hitDealt = true;
                performStrike(type, unit, state, target, THRUST_RANGE, 44f, DMG_THRUST_3, 7.2f, 3, true);
            }

            if (state.attackPhase >= 1f) {
                state.attackActive = false;
                state.attackPhase = 0f;
                state.comboStep = 0;
                state.comboCooldown = M1_COOLDOWN;
                state.pendingAbilityRoll = true;
                float backAngle = (target != null ? unit.angleTo(target) : unit.rotation) + 180f;
                startDash(state, backAngle, 5.6f, 11f);
            }
            return;
        }

        float elapsed = state.attackPhase * M1_SLASH_DURATION + dt;
        state.attackPhase = elapsed / M1_SLASH_DURATION;

        if (!state.swingSoundPlayed && elapsed >= GRUNT_DELAY) {
            state.swingSoundPlayed = true;
            float strikeAngle = target != null ? unit.angleTo(target) : unit.rotation;
            state.smearType = state.comboStep;
            state.smearScale = 1.0f;
            state.smearDuration = 11f;
            state.smearTimer = 11f;
            state.smearWorldRot = strikeAngle;
        }

        if (!state.hitDealt && elapsed >= GRUNT_DELAY + 3f) {
            state.hitDealt = true;
            float dmg = state.comboStep == 2 ? DMG_SWING_2 : DMG_SWING_1;
            performStrike(type, unit, state, target, MELEE_RANGE, 85f, dmg, 4.2f, state.comboStep, true);
        }

        if (state.attackPhase >= 1f) {
            state.attackActive = false;
            state.attackPhase = 0f;
            state.pauseTimer = M1_PAUSE;
            state.comboResetTimer = 90f;
        }
    }

    private static void startNextRouletteSkill(Unit unit, ErlkingAnimState state, Teamc target) {
        if (state.skillBag.isEmpty()) {
            state.skillBag.add(SKILL_BEHEADING);
            state.skillBag.shuffle();
        }
        int skillId = state.skillBag.pop();

        if (skillId == SKILL_BEHEADING) {
            state.activeSkillId = SKILL_BEHEADING;
            state.skillPhase = 1;
            state.skillTimer = 0f;
            state.skillHitDealt = false;
            state.skillLunged = false;
            state.comboStep = 0;

            float angleTo = unit.angleTo(target);
            unit.lookAt(angleTo);
            startDash(state, angleTo, 4.2f, 8f);
            if (ModSounds.behead1 != Sounds.none) {
                ModSounds.behead1.at(unit.x, unit.y, 1f, 1.0f);
            }
        }
    }

    private static void updateBeheading(ErlkingUnitType type, Unit unit, ErlkingAnimState state, Teamc target, float dt) {
        state.skillTimer += dt;
        float aimAngle = target != null ? unit.angleTo(target) : unit.rotation;
        unit.lookAt(aimAngle);

        if (state.skillPhase == 1) {
            float p = Mathf.clamp(state.skillTimer / BEHEAD_ATK1_DURATION, 0f, 1f);
            state.attackPhase = p;

            if (!state.skillLunged && p >= 0.56f) {
                state.skillLunged = true;
                startDash(state, aimAngle, 3.8f, 7f);

                state.smearType = 4;
                state.smearScale = 1.20f;
                state.smearDuration = 13f;
                state.smearTimer = 13f;
                state.smearWorldRot = aimAngle;
            }

            if (!state.skillHitDealt && p >= 0.62f) {
                state.skillHitDealt = true;
                performStrike(type, unit, state, target, BEHEAD_SLASH_RANGE, 95f, DMG_BEHEAD_1, 5.5f, 0, false);
            }

            if (p >= 1f) {
                state.skillPhase = 2;
                state.skillTimer = 0f;
                state.skillHitDealt = false;
                state.skillLunged = false;
                if (ModSounds.behead2 != Sounds.none) {
                    ModSounds.behead2.at(unit.x, unit.y, 1f, 1.0f);
                }
            }
        } else {
            float p = Mathf.clamp(state.skillTimer / BEHEAD_ATK2_DURATION, 0f, 1f);
            state.attackPhase = p;

            if (!state.skillLunged && p >= 0.58f) {
                state.skillLunged = true;
                startDash(state, aimAngle, 6.8f, 10f);

                state.smearType = 3;
                state.smearScale = 1.18f;
                state.smearDuration = 12f;
                state.smearTimer = 12f;
                state.smearWorldRot = aimAngle;

                state.shockScale = 1.22f;
                state.shockDuration = 15f;
                state.shockTimer = 15f;
                state.shockWorldRot = aimAngle;
            }

            if (!state.skillHitDealt && p >= 0.64f) {
                state.skillHitDealt = true;
                performStrike(type, unit, state, target, BEHEAD_THRUST_RANGE, 50f, DMG_BEHEAD_2, 8.8f, 0, false);
            }

            if (p >= 1f) {
                state.activeSkillId = 0;
                state.skillPhase = 0;
                state.skillTimer = 0f;
                state.attackPhase = 0f;
                state.comboStep = 0;
                state.comboCooldown = 0f;
                state.pauseTimer = 0f;
            }
        }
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
        state.windupSoundPlayed = false;
        state.thrustLunged = false;
        state.swingSoundPlayed = false;

        float angleTo = unit.angleTo(target);
        unit.lookAt(angleTo);

        Sound grunt = switch (state.comboStep) {
            case 2 -> ModSounds.grunt2;
            case 3 -> ModSounds.grunt3;
            default -> ModSounds.grunt1;
        };
        if (grunt != Sounds.none) {
            grunt.at(unit.x, unit.y, Mathf.random(0.96f, 1.04f), 0.95f);
        }

        if (state.comboStep == 1 || state.comboStep == 2) {
            startDash(state, angleTo, 2.8f, 6f);
        } else {
            startDash(state, angleTo + 180f, 3.2f, 7f);
        }
    }

    private static void performStrike(ErlkingUnitType type, Unit unit, ErlkingAnimState state, Teamc primaryTarget,
                                      float reach, float halfArc, float damage, float knockbackForce,
                                      int m1SoundStep, boolean playHitSound) {
        float strikeAngle = primaryTarget != null ? unit.angleTo(primaryTarget) : unit.rotation;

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

            Tmp.v1.trns(unit.angleTo(target), knockbackForce);
            target.impulse(Tmp.v1.x, Tmp.v1.y);
            if (!target.dead()) {
                if (ModStatuses.erlkingMicroStun != null) target.apply(ModStatuses.erlkingMicroStun, 14f);
                if (ModStatuses.erlkingSlow != null) target.apply(ModStatuses.erlkingSlow, 108f);
            }

            hitSlashEffect.at(target.x, target.y, Mathf.random(360f), type);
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
            hitSlashEffect.at(hitBuild.x, hitBuild.y, Mathf.random(360f), type);
            if (wasAlive && (hitBuild.dead() || hitBuild.health <= 0f)) {
                killedAny = true;
            }
        }

        if (hitAny) {
            state.hitStopTimer = 2.5f;
            if (playHitSound) {
                Sound sfx = pickHitSound(m1SoundStep, killedAny);
                if (sfx != Sounds.none) {
                    sfx.at(unit.x, unit.y, Mathf.random(0.95f, 1.05f), 1.0f);
                }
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
