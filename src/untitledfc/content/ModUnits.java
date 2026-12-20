package untitledfc.content;

import mindustry.type.UnitType;
import untitledfc.characters.spread.InfectedDaggerUnitType;

public class ModUnits {
    public static UnitType infectedDagger;

    public static void load() {
        infectedDagger = new InfectedDaggerUnitType("infected-dagger");
    }
}
