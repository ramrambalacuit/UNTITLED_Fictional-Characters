package untitledfc.content;

import arc.graphics.Color;
import mindustry.content.Fx;
import mindustry.type.StatusEffect;

public class ModStatuses {
    public static StatusEffect spreadCorruption;
    public static StatusEffect spreadRootTrap;
    public static StatusEffect erlkingRun;

    public static void load() {
        spreadCorruption = new StatusEffect("spread-corruption") {{
            localizedName = "Nosoi Corruption";
            show = false;
            speedMultiplier = 0.45f;
            damage = 1.1f;
            color = Color.valueOf("3C2B1A");
            effect = Fx.none;
        }};

        // Root Tangle Pin: cannot move, 40% fire rate, 0 pin damage.
        spreadRootTrap = new StatusEffect("spread-root-trap") {{
            localizedName = "Root Tangle";
            show = false;
            speedMultiplier = 0.001f;
            reloadMultiplier = 0.40f;
            damage = 0f;
            color = Color.valueOf("240404");
            effect = Fx.none;
        }};

        // Hidden sprint boost for Erlking Heathcliff when an enemy is within viewRange.
        erlkingRun = new StatusEffect("erlking-run") {{
            localizedName = "Wild Hunt Pursuit";
            show = false;
            speedMultiplier = 1.90f;
            damage = 0f;
            color = Color.clear;
            effect = Fx.none;
        }};
    }
}
