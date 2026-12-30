package untitledfc.content;

import arc.graphics.Color;
import mindustry.content.Fx;
import mindustry.type.StatusEffect;

public class ModStatuses {
    public static StatusEffect spreadCorruption;
    public static StatusEffect spreadRootTrap;
    public static StatusEffect erlkingRun;
    public static StatusEffect erlkingMicroStun;
    public static StatusEffect erlkingSlow;

    public static void load() {
        spreadCorruption = new StatusEffect("spread-corruption") {{
            localizedName = "Nosoi Corruption";
            show = false;
            speedMultiplier = 0.45f;
            damage = 1.1f;
            color = Color.valueOf("3C2B1A");
            effect = Fx.none;
        }};

        spreadRootTrap = new StatusEffect("spread-root-trap") {{
            localizedName = "Root Tangle";
            show = false;
            speedMultiplier = 0.001f;
            reloadMultiplier = 0.40f;
            damage = 0f;
            color = Color.valueOf("240404");
            effect = Fx.none;
        }};

        erlkingRun = new StatusEffect("erlking-run") {{
            localizedName = "Wild Hunt Pursuit";
            show = false;
            speedMultiplier = 1.55f;
            damage = 0f;
            color = Color.clear;
            effect = Fx.none;
        }};

        erlkingMicroStun = new StatusEffect("erlking-micro-stun") {{
            localizedName = "Stagger";
            show = false;
            speedMultiplier = 0.001f;
            reloadMultiplier = 0.001f;
            disarm = true;
            damage = 0f;
            color = Color.valueOf("D92332");
            effect = Fx.none;
        }};

        erlkingSlow = new StatusEffect("erlking-slow") {{
            localizedName = "Lacerated";
            show = false;
            speedMultiplier = 0.55f;
            damage = 0f;
            color = Color.valueOf("7A1118");
            effect = Fx.none;
        }};
    }
}
