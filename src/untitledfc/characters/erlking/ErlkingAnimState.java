package untitledfc.characters.erlking;

/**
 * Per-unit animation, AI spacing, dash, and combat state for Erlking Heathcliff.
 */
public class ErlkingAnimState {
    // Combat target & Run mode (only runs when targeting an enemy)
    public boolean isRunning;
    public float runBlend;

    // 4-beat human gait clock: [0, 2) where 0.0 = Right Contact, 1.0 = Left Contact
    public float gaitPhase = 0.5f;
    public float moveBlend;
    public int footstepToggle = 0;

    // 4-directional locomotion weights in character space
    public float dirForward = 1f;
    public float dirRight = 0f;

    // Smoothed visual rotation & inertia (prevents sword/cape jitter on turns)
    public float smoothBodyRot;
    public boolean rotInitialized;
    public float turnVel;
    public float headLag;

    // Smooth wind-pulled cape state for upperScarf-tail
    public float capeAngle;
    public float capeTrail;

    // Random left/right circling around target
    public float circleDir = 1f;
    public float circleSwitchTimer = 60f;

    // Dashes
    public float dashTimer;
    public float dashVx;
    public float dashVy;
    public float approachDashCooldown;

    // 3-hit M1 combo: 1.5s per M1, 1.0s pause between hits, 3.5s cooldown after Hit 3
    public int comboStep = 0;
    public boolean attackActive;
    public float attackPhase;
    public float pauseTimer;        // 1.0s (60 ticks) pause between M1 #1->#2 and #2->#3
    public float comboCooldown;     // 3.5s (210 ticks) cooldown after M1 #3
    public float comboResetTimer;
    public boolean hitDealt;
    public boolean thrustLunged;
    public float attackBlend;

    // Animated smear sprite state
    public int smearType;
    public float smearTimer;
    public float smearDuration;
    public float smearWorldRot;
}
