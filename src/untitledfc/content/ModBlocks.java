package untitledfc.content;

import mindustry.world.Block;
import untitledfc.characters.spread.HealRootBlock;
import untitledfc.characters.spread.SeedPodBlock;
import untitledfc.characters.spread.SpreadFloorBlock;
import untitledfc.characters.spread.SpreadMainTreeBlock;
import untitledfc.characters.spread.SpreadTreeBlock;
import untitledfc.characters.spread.SpreadTurretBlock;
import untitledfc.characters.spread.TrapRootBlock;

public class ModBlocks {
    public static SpreadFloorBlock spreadFloor;
    public static Block spreadTree;
    public static Block spreadMainTree;
    public static Block spreadTurret1;
    public static Block seedPod;
    public static Block trapRoot;
    public static Block healRoot;

    public static void load() {
        spreadFloor = new SpreadFloorBlock("spread-floor");
        spreadTree = new SpreadTreeBlock("spread-tree");
        spreadMainTree = new SpreadMainTreeBlock("spread-main-tree");
        spreadTurret1 = new SpreadTurretBlock("spread-turret1");
        seedPod = new SeedPodBlock("seed-pod");
        trapRoot = new TrapRootBlock("trap-root");
        healRoot = new HealRootBlock("heal-root");
    }
}
