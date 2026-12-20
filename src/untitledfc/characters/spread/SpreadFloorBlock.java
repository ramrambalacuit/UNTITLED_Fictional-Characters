package untitledfc.characters.spread;

import mindustry.world.blocks.environment.OverlayFloor;

public class SpreadFloorBlock extends OverlayFloor {
    public SpreadFloorBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]SPREAD Roots[]";
        variants = 3; // Loads spread-floor1, spread-floor2, spread-floor3
        needsSurface = false;
        walkable = true;
    }
}
