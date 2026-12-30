package untitledfc.characters.erlking;

import arc.Core;
import arc.audio.Sound;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.IntMap;
import arc.util.Time;
import mindustry.gen.Groups;
import mindustry.gen.MechUnit;
import mindustry.gen.Mechc;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.type.UnitType;
import untitledfc.content.ModSounds;

public class ErlkingUnitType extends UnitType {
    /** High vision range (240 wu = 30 tiles) used to detect enemies and enter Run mode. */
    public float viewRange = 240f;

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
        constructor = MechUnit::create;

        speed = 0.65f;
        hitSize = 14f;
        health = 1200f;
        armor = 6f;
        rotateSpeed = 5.2f;
        fogRadius = 30f;
        omniMovement = true;
        faceTarget = true;
        canAttack = false;

        // Mute vanilla mech step sound so only footstep-1 / footstep-2 play
        stepSound = Sounds.none;
        mechSideSway = 0f;
        mechFrontSway = 0f;
        mechStride = 1.6f;
        mechStepParticles = true;
        outlines = false;
        drawCell = false;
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

        // Supports either erlking-sword.png or Erlking-sword.png
        swordRegion = findAny("sword", "Erlking-sword");

        // Supports either 1swing-1.png or erlking-1swing-1.png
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

        ErlkingAnimState state = animStates.get(unit.id);
        if (state == null) {
            state = new ErlkingAnimState();
            state.prevBodyRot = unit.rotation;
            animStates.put(unit.id, state);
        }

        float dt = Math.max(Time.delta, 0.001f);

        // Combat, Run mode, circling, dashes, and 3-hit M1 combo
        ErlkingCombat.update(this, unit, state, dt);

        // Project velocity into Forward / Right directions for 4-way walk/run animation
        float maxWalkSpd = Math.max(speed, 0.01f);
        float velLen = unit.vel.len();
        float speedRatio = Mathf.clamp(velLen / maxWalkSpd, 0f, 1.4f);
        state.moveBlend = Mathf.lerpDelta(state.moveBlend, Mathf.clamp(speedRatio, 0f, 1f), 0.16f);

        if (velLen > 0.06f) {
            float fCos = Mathf.cosDeg(unit.rotation);
            float fSin = Mathf.sinDeg(unit.rotation);
            float rawFwd = (unit.vel.x * fCos + unit.vel.y * fSin) / velLen;
            float rawRgt = (unit.vel.x * fSin - unit.vel.y * fCos) / velLen;
            state.dirForward = Mathf.lerpDelta(state.dirForward, rawFwd, 0.22f);
            state.dirRight = Mathf.lerpDelta(state.dirRight, rawRgt, 0.22f);
        } else {
            state.dirForward = Mathf.lerpDelta(state.dirForward, 1f, 0.08f);
            state.dirRight = Mathf.lerpDelta(state.dirRight, 0f, 0.12f);
        }

        // Human-paced 4-beat gait clock (~1.55 steps/sec walk, ~2.65 steps/sec run)
        if (state.moveBlend > 0.12f) {
            float prevPhase = state.gaitPhase;
            float stepRate = Mathf.lerp(0.0255f, 0.044f, state.runBlend) * state.moveBlend;
            state.gaitPhase = Mathf.mod(state.gaitPhase + stepRate * dt, 2f);

            // Trigger alternating footstep-1 / footstep-2 on Contact (0.0 or 1.0)
            boolean crossedRightContact = state.gaitPhase < prevPhase;
            boolean crossedLeftContact = prevPhase < 1f && state.gaitPhase >= 1f;
            if ((crossedRightContact || crossedLeftContact) && state.moveBlend > 0.25f) {
                state.footstepToggle = 1 - state.footstepToggle;
                Sound stepSfx = state.footstepToggle == 0 ? ModSounds.footstep1 : ModSounds.footstep2;
                if (stepSfx != Sounds.none) {
                    stepSfx.at(unit.x, unit.y, Mathf.random(0.94f, 1.06f), 0.72f);
                }
            }
        } else {
            // Settle smoothly to neutral standing pose when stopped
            float nearestNeutral = state.gaitPhase < 1f ? 0.5f : 1.5f;
            state.gaitPhase = Mathf.lerpDelta(state.gaitPhase, nearestNeutral, 0.14f);
        }

        // Upper body turn velocity & head stabilization lag
        float dRot = signedAngleDiff(unit.rotation, state.prevBodyRot);
        state.prevBodyRot = unit.rotation;
        float instTurnVel = dRot / dt;
        state.turnVel = Mathf.lerpDelta(state.turnVel, instTurnVel, 0.22f);
        state.headLag = Mathf.clamp(Mathf.lerpDelta(state.headLag, -state.turnVel * 1.8f, 0.18f), -13f, 13f);

        // Scarf cloth spring physics
        float fCos = Mathf.cosDeg(unit.rotation);
        float fSin = Mathf.sinDeg(unit.rotation);
        float forwardVel = (unit.vel.x * fCos + unit.vel.y * fSin) / maxWalkSpd;
        float sideVel = (unit.vel.x * fSin - unit.vel.y * fCos) / maxWalkSpd;

        float targetTailAngle = Mathf.clamp(-state.turnVel * 4.5f - sideVel * 14f, -32f, 32f);
        float springForce = (targetTailAngle - state.tailAngle) * 0.065f;
        state.tailVel = (state.tailVel + springForce * dt) * (float) Math.pow(0.84, dt);
        state.tailAngle = Mathf.clamp(state.tailAngle + state.tailVel * dt, -36f, 36f);

        float targetTrail = Mathf.clamp(forwardVel * (0.55f + 0.35f * state.runBlend), -0.35f, 1.35f);
        state.tailTrail = Mathf.lerpDelta(state.tailTrail, targetTrail, 0.15f);

        // Periodic cleanup of removed units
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
