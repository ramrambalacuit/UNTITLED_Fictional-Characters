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
        infectedHusk1 = new InfectedHuskWall("infected-husk1", 1);
        infectedHusk2 = new InfectedHuskWall("infected-husk2", 2);
        infectedHusk3 = new InfectedHuskWall("infected-husk3", 3);
        infectedHusk4 = new InfectedHuskWall("infected-husk4", 4);
        infectedHusk5 = new InfectedHuskWall("infected-husk5", 5);

        FireTurrets.load();
        morningStar = FireTurrets.morningStar;
        conflagration = FireTurrets.conflagration;

        // Research tree: Scorch -> Morning Star -> Conflagration
        if (Blocks.scorch.techNode != null) {
            TechNode msNode = new TechNode(Blocks.scorch.techNode, morningStar, morningStar.researchRequirements());
            new TechNode(msNode, conflagration, conflagration.researchRequirements());
        }
    }

    public static Block getHuskForSize(int size) {
        return switch (size) {
            case 2 -> infectedHusk2;
            case 3 -> infectedHusk3;
            case 4 -> infectedHusk4;
            case 5 -> infectedHusk5;
            default -> infectedHusk1;
        };
    }
}
