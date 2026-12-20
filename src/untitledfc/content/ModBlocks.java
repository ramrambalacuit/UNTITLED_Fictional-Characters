package untitledfc.content;

import mindustry.world.Block;
import untitledfc.characters.spread.SpreadFloorBlock;
import untitledfc.characters.spread.SpreadMainTreeBlock;
import untitledfc.characters.spread.SpreadTreeBlock;

public class ModBlocks {
    public static SpreadFloorBlock spreadFloor;
    public static Block spreadTree;
    public static Block spreadMainTree;

    public static void load() {
        spreadFloor = new SpreadFloorBlock("spread-floor");
        spreadTree = new SpreadTreeBlock("spread-tree");
        spreadMainTree = new SpreadMainTreeBlock("spread-main-tree");
    }
}
