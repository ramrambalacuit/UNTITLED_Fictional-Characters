package untitledfc.content;

import mindustry.type.UnitType;
import untitledfc.characters.erlking.ErlkingUnitType;
import untitledfc.characters.spread.InfectedDaggerUnitType;
import untitledfc.characters.spread.InfectedMaceUnitType;
import untitledfc.characters.spread.SeedlerAirUnitType;
import untitledfc.characters.spread.SeedlerUnitType;

public class ModUnits {
    public static UnitType seedler;
    public static UnitType seedler3;
    public static UnitType seedlerAir;
    public static UnitType infectedDagger;
    public static UnitType infectedMace;
    public static UnitType erlking;

    public static void load() {
        seedler = new SeedlerUnitType("seedler", 4, false);
        seedler3 = new SeedlerUnitType("seedler3", 3, true);
        seedlerAir = new SeedlerAirUnitType("seedler-air");
        infectedDagger = new InfectedDaggerUnitType("infected-dagger");
        infectedMace = new InfectedMaceUnitType("infected-mace");
        erlking = new ErlkingUnitType("erlking");
    }
}
