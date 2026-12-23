package untitledfc.content;

import mindustry.type.UnitType;
import untitledfc.characters.spread.InfectedDaggerUnitType;
import untitledfc.characters.spread.SeedlerUnitType;

public class ModUnits {
    public static UnitType infectedDagger;
    public static UnitType seedler;

    public static void load() {
        seedler = new SeedlerUnitType("seedler");
        infectedDagger = new InfectedDaggerUnitType("infected-dagger");
    }
}
