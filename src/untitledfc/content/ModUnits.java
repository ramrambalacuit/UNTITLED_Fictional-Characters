package untitledfc.content;

import mindustry.type.UnitType;
import untitledfc.characters.spread.InfectedDaggerUnitType;
import untitledfc.characters.spread.SeedlerUnitType;

public class ModUnits {
    public static UnitType seedler;
    public static UnitType seedler3;
    public static UnitType infectedDagger;

    public static void load() {
        // Seedlers must load before InfectedDagger.
        seedler = new SeedlerUnitType("seedler", 4, false);
        seedler3 = new SeedlerUnitType("seedler3", 3, true);
        infectedDagger = new InfectedDaggerUnitType("infected-dagger");
    }
}
