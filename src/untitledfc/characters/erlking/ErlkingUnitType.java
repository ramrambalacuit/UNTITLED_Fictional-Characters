package untitledfc.characters.erlking;

import arc.Core;
import arc.audio.Sound;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.IntMap;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.gen.Groups;
import mindustry.gen.MechUnit;
import mindustry.gen.Mechc;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import untitledfc.content.ModSounds;
import untitledfc.content.ModStatuses;

public class ErlkingUnitType extends UnitType {
    public float viewRange = 280f;

    private final IntMap<ErlkingAnimState> animStates = new IntMap<>();
    private final ErlkingAnimState fallbackState = new ErlkingAnimState();
    private int cleanupTick = 0;

    public TextureRegion headRegion;
    public TextureRegion upperScarfRegion;
    public TextureRegion upperScarfTailRegion;
    public TextureRegion lowerScarfRegion;
    public TextureRegion shoulderRegion;
    public TextureRegion bodyRegion;
    public TextureRegion armRegion;
    public TextureRegion handRegion;
    public TextureRegion footRegion;
    public TextureRegion swordRegion;

    public final TextureRegion[] swing1Frames = new TextureRegion[3];
    public final TextureRegion[] swing2Frames = new TextureRegion[3];
    public final TextureRegion[] thrustFrames = new TextureRegion[2];

    public ErlkingUnitType(String name) {
        super(name);
        localizedName = "Erlking";
        constructor = MechUnit::create;
        controller = u -> new ErlkingAI();

        // Heavy boss stats, 1x1 hitbox (8 wu = 1 tile)
        health = 50000f;
        armor = 35f;
        speed = 0.55f;
        hitSize = 8f;
        rotateSpeed = 5.2f;
        fogRadius = 35f;
        range = ErlkingCombat.THRUST_RANGE;
        maxRange = ErlkingCombat.THRUST_RANGE;

        omniMovement = true;
        faceTarget = true;
        canAttack = true;
        autoFindTarget = true;

        // Blood death + dead.ogg (no mech explosion sparks, wreck, or scorch)
        stepSound = Sounds.none;
        deathSound = Sounds.none;
        deathExplosionEffect = Fx.none;
        createScorch = false;
        createWreck = false;
        mechStepParticles = false;

        mechSideSway = 0f;
        mechFrontSway = 0f;
        mechStride = 1.6f;
        outlines = false;
        drawCell = false;

        ModSounds.init();
    }

    @Override
    public void init() {
        super.init();

        for (StatusEffect s : Vars.content.statusEffects()) {
            if (s != null && s != ModStatuses.erlkingRun) {
                immunities.add(s);
            }
        }
    }

    @Override
    public void load() {
        super.load();
        ModSounds.load();

        headRegion = findPart("head");
        upperScarfRegion = findPart("upperScarf");
        upperScarfTailRegion = findPart("upperScarf-tail");
        lowerScarfRegion = findPart("lowerScarf");
        shoulderRegion = findPart("shoulder");
        bodyRegion = findPart("body");
        armRegion = findPart("arm");
        handRegion = findPart("hand");
        footRegion = findPart("foot");
        swordRegion = findAny("sword", "Erlking-sword");

        for (int i = 0; i < 3; i++) {
            swing1Frames[i] = findAny("1swing-" + (i + 1), "1swing-" + (i + 1));
            swing2Frames[i] = findAny("2swing-" + (i + 1), "2swing-" + (i + 1));
        }
        for (int i = 0; i < 2; i++) {
            thrustFrames[i] = findAny("thrust-" + (i + 1), "thrust-" + (i + 1));
        }

        if (missing(region)) region = bodyRegion;
        if (missing(previewRegion)) previewRegion = headRegion;
        if (missing(fullIcon)) fullIcon = headRegion;
        if (missing(uiIcon)) uiIcon = headRegion;
    }

    @Override
    public void loadIcon() {
        super.loadIcon();

        if (missing(uiIcon)) {
            uiIcon = Core.atlas.find(name + "-head");
        }
        if (missing(fullIcon)) {
            fullIcon = uiIcon;
        }
    }

    public ErlkingAnimState getState(Unit unit) {
        ErlkingAnimState state = animStates.get(unit.id);
        if (state == null) {
            state = new ErlkingAnimState();
            state.smoothBodyRot = unit.rotation;
            state.rotInitialized = true;
            animStates.put(unit.id, state);
        }
        return state;
    }

    private TextureRegion findPart(String suffix) {
        return Core.atlas.find(name + "-" + suffix);
    }

    private TextureRegion findAny(String unitSuffix, String rawName) {
        TextureRegion r = Core.atlas.find(name + "-" + unitSuffix);
        if (r != null && r.found()) return r;

        String modPrefix = name.endsWith("-erlking")
                ? name.substring(0, name.length() - "erlking".length())
                : "";
        if (!modPrefix.isEmpty()) {
            r = Core.atlas.find(modPrefix + rawName);
            if (r != null && r.found()) return r;
        }
        return Core.atlas.find(rawName);
    }

    private static boolean missing(TextureRegion region) {
        return region == null || !region.found();
    }

    @Override
    public void update(Unit unit) {
        super.update(unit);
        ModSounds.load();

        ErlkingAnimState state = getState(unit);
        float dt = Math.max(Time.delta, 0.001f);

        if (unit.isPlayer()) {
            state.isRunning = unit.isShooting();
        }

        ErlkingCombat.update(this, unit, state, dt);

        // Smooth visual body rotation
        float prevVisualRot = state.smoothBodyRot;
        state.smoothBodyRot = Angles.moveToward(state.smoothBodyRot, unit.rotation, 9.5f * dt);
        float dRot = signedAngleDiff(state.smoothBodyRot, prevVisualRot);
        state.turnVel = Mathf.lerpDelta(state.turnVel, dRot / dt, 0.12f);
        state.headLag = Mathf.clamp(Mathf.lerpDelta(state.headLag, -state.turnVel * 1.4f, 0.12f), -10f, 10f);

        // 4-way movement direction
        float maxWalkSpd = Math.max(speed, 0.01f);
        float velLen = unit.vel.len();
        float speedRatio = Mathf.clamp(velLen / maxWalkSpd, 0f, 1.4f);
        state.moveBlend = Mathf.lerpDelta(state.moveBlend, Mathf.clamp(speedRatio, 0f, 1f), 0.16f);

        if (velLen > 0.05f) {
            float fCos = Mathf.cosDeg(state.smoothBodyRot);
            float fSin = Mathf.sinDeg(state.smoothBodyRot);
            float rawFwd = (unit.vel.x * fCos + unit.vel.y * fSin) / velLen;
            float rawRgt = (unit.vel.x * fSin - unit.vel.y * fCos) / velLen;
            state.dirForward = Mathf.lerpDelta(state.dirForward, rawFwd, 0.16f);
            state.dirRight = Mathf.lerpDelta(state.dirRight, rawRgt, 0.16f);
        } else {
            state.dirForward = Mathf.lerpDelta(state.dirForward, 1f, 0.08f);
            state.dirRight = Mathf.lerpDelta(state.dirRight, 0f, 0.10f);
        }

        // Frequent crisp human footsteps (~2.6 steps/s walk, ~3.9 steps/s run)
        if (state.moveBlend > 0.10f) {
            float prevPhase = state.gaitPhase;
            float stepRate = Mathf.lerp(0.044f, 0.066f, state.runBlend) * Mathf.lerp(0.70f, 1f, state.moveBlend);
            state.gaitPhase = Mathf.mod(state.gaitPhase + stepRate * dt, 2f);

            boolean crossedRightContact = state.gaitPhase < prevPhase;
            boolean crossedLeftContact = prevPhase < 1f && state.gaitPhase >= 1f;
            if ((crossedRightContact || crossedLeftContact) && state.moveBlend > 0.20f) {
                state.footstepToggle = 1 - state.footstepToggle;
                Sound stepSfx = state.footstepToggle == 0 ? ModSounds.footstep1 : ModSounds.footstep2;
                if (stepSfx != Sounds.none) {
                    stepSfx.at(unit.x, unit.y, Mathf.random(0.94f, 1.06f), 0.82f);
                }
            }
        } else {
            float nearestNeutral = state.gaitPhase < 1f ? 0.5f : 1.5f;
            state.gaitPhase = Mathf.lerpDelta(state.gaitPhase, nearestNeutral, 0.12f);
        }

        // Smooth wind-pulled cape
        float fCos = Mathf.cosDeg(state.smoothBodyRot);
        float fSin = Mathf.sinDeg(state.smoothBodyRot);
        float forwardVel = (unit.vel.x * fCos + unit.vel.y * fSin) / maxWalkSpd;
        float sideVel = (unit.vel.x * fSin - unit.vel.y * fCos) / maxWalkSpd;

        float targetCapeAngle = Mathf.clamp(-state.turnVel * 1.4f - sideVel * 9.5f, -24f, 24f);
        state.capeAngle = Mathf.lerpDelta(state.capeAngle, targetCapeAngle, 0.07f);

        float targetCapeTrail = Mathf.clamp(forwardVel * (0.45f + 0.30f * state.runBlend), -0.25f, 1.25f);
        state.capeTrail = Mathf.lerpDelta(state.capeTrail, targetCapeTrail, 0.08f);

        if (animStates.size > 48 && ++cleanupTick >= 180) {
            cleanupTick = 0;
            var iter = animStates.entries();
            while (iter.hasNext()) {
                var entry = iter.next();
                if (Groups.unit.getByID(entry.key) == null) {
                    iter.remove();
                }
            }
        }
    }

    @Override
    public void killed(Unit unit) {
        super.killed(unit);
        ErlkingCombat.bloodDeath.at(unit.x, unit.y);
        if (ModSounds.dead != Sounds.none) {
            ModSounds.dead.at(unit.x, unit.y, 1f, 1.0f);
        }
        animStates.remove(unit.id);
    }

    @Override
    public void drawMech(Mechc mech) {
        // Rendered inside drawBody() so Foot stays on the lowest layer.
    }

    @Override
    public void drawBody(Unit unit) {
        ErlkingAnimState state = animStates.get(unit.id);
        if (state == null) {
            state = fallbackState;
        }
        ErlkingRenderer.draw(this, unit, state);
    }

    private static float signedAngleDiff(float target, float source) {
        return Mathf.mod(target - source + 180f, 360f) - 180f;
    }
}
