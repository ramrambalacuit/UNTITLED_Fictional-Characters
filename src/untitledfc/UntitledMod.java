package untitledfc;

import mindustry.mod.Mod;
import untitledfc.characters.spread.NosoiObjectives;
import untitledfc.characters.spread.SpreadSystem;
import untitledfc.content.ModBlocks;
import untitledfc.content.ModStatuses;
import untitledfc.content.ModUnits;

public class UntitledMod extends Mod {
    public UntitledMod() {
        NosoiObjectives.init();
        SpreadSystem.init();
    }

    @Override
    public void loadContent() {
        ModStatuses.load();
        ModUnits.load();
        ModBlocks.load();
    }
}
