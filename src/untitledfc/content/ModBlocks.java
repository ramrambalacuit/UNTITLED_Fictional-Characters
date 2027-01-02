package untitledfc.content;

import mindustry.content.Blocks;
import mindustry.content.TechTree.TechNode;
import mindustry.world.Block;
import untitledfc.characters.spread.DormantSeedBlock;
import untitledfc.characters.spread.FireTurrets;
import untitledfc.characters.spread.HealRootBlock;
import untitledfc.characters.spread.InfectedHuskWall;
import untitledfc.characters.spread.PurifierDomeBlock;
import untitledfc.characters.spread.SeedPodBlock;
import untitledfc.characters.spread.SpreadFloorBlock;
import untitledfc.characters.spread.SpreadMainTreeBlock;
import untitledfc.characters.spread.SpreadTreeBlock;
import untitledfc.characters.spread.SpreadTurretBlock;
import untitledfc.characters.spread.TrapRootBlock;

public class ModBlocks {
    public static SpreadFloorBlock spreadFloor;
    public static Block spreadTree, spreadMainTree, dormantSeed, purifierDome;
    public static Block spreadTurret1, seedPod, trapRoot, healRoot;
    public static Block infectedHusk1, infectedHusk2, infectedHusk3, infectedHusk4, infectedHusk5;
    public static final Block[] infectedHusks = new Block[11];
    public static Block morningStar, conflagration;

    public static void load() {
        spreadFloor = new SpreadFloorBlock("spread-floor");
        spreadTree = new SpreadTreeBlock("spread-tree");
        spreadMainTree = new SpreadMainTreeBlock("spread-main-tree");
        dormantSeed = new DormantSeedBlock("dormant-seed");
        purifierDome = new PurifierDomeBlock("purifier-dome");
        spreadTurret1 = new SpreadTurretBlock("spread-turret1");
        seedPod = new SeedPodBlock("seed-pod");
        trapRoot = new TrapRootBlock("trap-root");
        healRoot = new HealRootBlock("heal-root");

        for (int s = 1; s <= 10; s++) {
            infectedHusks[s] = new InfectedHuskWall("infected-husk" + s, s);
        }
        infectedHusk1 = infectedHusks[1];
        infectedHusk2 = infectedHusks[2];
        infectedHusk3 = infectedHusks[3];
        infectedHusk4 = infectedHusks[4];
        infectedHusk5 = infectedHusks[5];

        FireTurrets.load();
        morningStar = FireTurrets.morningStar;
        conflagration = FireTurrets.conflagration;

        if (Blocks.scorch.techNode != null) {
            TechNode msNode = new TechNode(Blocks.scorch.techNode, morningStar, morningStar.researchRequirements());
            new TechNode(msNode, conflagration, conflagration.researchRequirements());
        }
    }

    public static Block getHuskForSize(int size) {
        return infectedHusks[Math.max(1, Math.min(10, size))];
    }
}