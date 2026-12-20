package untitledfc.content;

import arc.graphics.Color;
import mindustry.content.Fx;
import mindustry.gen.Unit;
import mindustry.type.StatusEffect;
import untitledfc.characters.spread.SpreadSystem;

public class ModStatuses {
    public static StatusEffect spreadCorruption;

    public static void load() {
        spreadCorruption = new StatusEffect("spread-corruption") {{
            localizedName = "SPREAD Corruption";
            show = false; // Hidden status effect
            speedMultiplier = 0.45f;
            damage = 1.1f; // ~66 dps while infected
            color = Color.valueOf("4a0606");
            effect = Fx.none;
        }

            @Override
            public void draw(Unit unit, float time) {
                SpreadSystem.drawUnitWraps(unit);
            }
        };
    }
}
