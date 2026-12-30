package untitledfc.characters.erlking;

/**
 * Per-unit animation and locomotion state for Erlking Heathcliff.
 */
public class ErlkingAnimState {
    // Enemy detection / locomotion mode
    public boolean isRunning;
    public float runBlend;          // 0 = calm walk/idle, 1 = full combat sprint
    public float targetCheckTimer;  // Throttles enemy scan to every few ticks

    // Movement & body inertia
    public float moveBlend;         // 0 = standing still, 1 = moving
    public float prevBodyRot;
    public float turnVel;
    public float headLag;

    // Cloth spring-damper physics for upperScarf-tail
    public float tailAngle;
    public float tailVel;
    public float tailTrail;
}
