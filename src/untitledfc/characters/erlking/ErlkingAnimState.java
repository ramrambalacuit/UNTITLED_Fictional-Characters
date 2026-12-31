package untitledfc.characters.erlking;

/**
 * Per-unit animation, bullet-dodge, lunge, and combat state for Erlking Heathcliff.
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

    // Smoothed visual rotation & inertia
    public float smoothBodyRot;
    public boolean rotInitialized;
    public float turnVel;
    public float headLag;

    // Smooth wind-pulled cape state for upperScarf-tail
    public float capeAngle;
    public float capeTrail;

    // Dashes: 2 bullet-dodge charges + 1 main lunge dash
    public int dodgeCharges = 2;
    public float dodgeRechargeTimer; // Recharges 1 charge every ~2.5s
    public float dodgeGapTimer;      // Brief lock so both charges aren't burned on 1 bullet
    public float lungeCooldown;      // Cooldown on main forward lunge dash
    public float dashTimer;
    public float dashVx;
    public float dashVy;

    // 3-hit M1 combo: 0.55s per M1, 0.28s pause between hits, 2.2s cooldown after Hit 3
    public int comboStep = 0;
    public boolean attackActive;
    public float attackPhase;
    public float pauseTimer;
    public float comboCooldown;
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
