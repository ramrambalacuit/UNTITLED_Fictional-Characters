package untitledfc.characters.erlking;

/**
 * Per-unit locomotion, combat, dash, and smear animation state for Erlking Heathcliff.
 */
public class ErlkingAnimState {
    // Enemy spotting / run toggle
    public boolean isRunning;
    public float runBlend;          // 0 = walk, 1 = sprint
    public float targetCheckTimer;

    // 4-beat human gait clock: [0, 2) where [0,1) is Right cycle, [1,2) is Left cycle.
    // Contact occurs at 0.0 (Right) and 1.0 (Left).
    public float gaitPhase = 0.5f;
    public float moveBlend;         // 0 = idle, 1 = moving
    public int footstepToggle = 0;  // Switches 0 <-> 1 between footstep-1 and footstep-2

    // 4-directional movement weights in character facing space
    public float dirForward;        // +1 = forward, -1 = backward
    public float dirRight;          // +1 = strafe right, -1 = strafe left

    // Inertia & cloth spring physics
    public float prevBodyRot;
    public float turnVel;
    public float headLag;
    public float tailAngle;
    public float tailVel;
    public float tailTrail;

    // Sideways circling AI
    public float circleDir = 1f;
    public float circleSwitchTimer = 60f;

    // Dashes (approach dash, M1 micro-dash, thrust recoil/lunge, 2s cooldown backdash)
    public float dashTimer;
    public float dashVx;
    public float dashVy;
    public float approachDashCooldown;

    // 3-hit M1 combo state (1 = 1swing, 2 = 2swing, 3 = 3thrust)
    public int comboStep = 0;
    public boolean attackActive;
    public float attackPhase;       // 0..1 within current swing
    public boolean hitDealt;
    public boolean thrustBackStepped;
    public float comboCooldown;     // 2.0s (120 ticks) after Hit 3
    public float comboResetTimer;   // Resets combo back to Hit 1 if idle too long between hits
    public float attackBlend;       // Smooth blend between right-handed carry (0) and 2-handed combat (1)

    // Animated smear sprite state
    public int smearType;           // 0 = none, 1 = 1swing, 2 = 2swing, 3 = thrust
    public float smearTimer;
    public float smearDuration;
    public float smearWorldRot;
}
