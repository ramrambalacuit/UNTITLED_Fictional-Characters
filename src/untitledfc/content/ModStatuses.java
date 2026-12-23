package untitledfc.content;

import arc.graphics.Color;
import mindustry.content.Fx;
import mindustry.type.StatusEffect;

public class ModStatuses {
    public static StatusEffect spreadCorruption;
    public static StatusEffect spreadRootTrap;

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
            localizedName = "Root Snare";
            show = false;
            speedMultiplier = 0.16f;
            damage = 0.45f;
            color = Color.valueOf("240404");
            effect = Fx.none;
        }};
    }
}
