package untitledfc.content;

import mindustry.world.Block;
import untitledfc.characters.spread.SpreadTreeBlock;

public class ModBlocks {
    public static Block spreadTree;

    public static void load() {
        spreadTree = new SpreadTreeBlock("spread-tree");
    }
}
