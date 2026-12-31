package untitledfc.characters.erlking;

import arc.struct.IntSeq;

public class ErlkingAnimState {
    public boolean isRunning;
    public float runBlend;

    public float gaitPhase = 0.5f;
    public float moveBlend;
    public int footstepToggle = 0;

    public float dirForward = 1f;
    public float dirRight = 0f;

    public float smoothBodyRot;
    public boolean rotInitialized;
    public float turnVel;
    public float headLag;

    public float capeAngle;
    public float capeTrail;

    public int dodgeCharges = 2;
    public float dodgeRechargeTimer;
    public float dodgeGapTimer;
    public float lungeCooldown;
    public float dashTimer;
    public float dashVx;
    public float dashVy;

    public int comboStep = 0;
    public boolean attackActive;
    public float attackPhase;
    public float pauseTimer;
    public float comboCooldown;
    public float comboResetTimer;
    public boolean hitDealt;
    public boolean windupSoundPlayed;
    public boolean thrustLunged;
    public boolean swingSoundPlayed;
    public float attackBlend;
    public float hitStopTimer;

    public int activeSkillId = 0;
    public int skillPhase = 0;
    public float skillTimer = 0f;
    public boolean skillHitDealt = false;
    public boolean skillLunged = false;
    public boolean pendingAbilityRoll = false;
    public final IntSeq skillBag = new IntSeq();

    public int smearType;
    public float smearTimer;
    public float smearDuration;
    public float smearWorldRot;
    public float smearScale = 1.0f;

    public float shockTimer;
    public float shockDuration;
    public float shockWorldRot;
    public float shockScale = 0.78f;
}
