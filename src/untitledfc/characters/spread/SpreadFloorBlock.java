package untitledfc.characters.spread;

import mindustry.world.Tile;
import mindustry.world.blocks.environment.OverlayFloor;

public class SpreadFloorBlock extends OverlayFloor {
    public SpreadFloorBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]SPREAD Roots[]";
        variants = 3; // Loads from assets/sprites/blocks/environment/spread-floor1..3.png
        needsSurface = false;
    }

    @Override
    public void drawBase(Tile tile) {
        // Drawn dynamically by SpreadSystem so roots breathe and tiles turn dark red -> black.
    }
}
