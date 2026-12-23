package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.g2d.TextureRegion;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.OverlayFloor;

public class SpreadFloorBlock extends OverlayFloor {
    public TextureRegion rootSprite;

    public SpreadFloorBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]Nosoi Roots[]";
        variants = 0;
        needsSurface = false;
    }

    @Override
    public void load() {
        super.load();
        rootSprite = Core.atlas.find("untitled-fictional-characters-spread-floor");
        if (!rootSprite.found()) rootSprite = Core.atlas.find("spread-floor");
        if (!rootSprite.found()) rootSprite = Core.atlas.find("untitled-fictional-characters-spread-floor1");
        if (rootSprite.found()) {
            region = rootSprite;
            uiIcon = rootSprite;
            fullIcon = rootSprite;
        }
    }

    @Override
    public void drawBase(Tile tile) {
        // Drawn dynamically by SpreadSystem.
    }
}
