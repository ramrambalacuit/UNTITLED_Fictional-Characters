package untitledfc;

import arc.Core;
import arc.Events;
import arc.audio.Sound;
import arc.math.Mathf;
import arc.util.Log;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.mod.Mod;
import untitledfc.characters.spread.SpreadTreeBlock;
import untitledfc.characters.spread.SpreadTreeBlock.SpreadTreeBuild;
import untitledfc.content.ModBlocks;

public class UntitledMod extends Mod {
    public static Sound spreadTheme;

    public UntitledMod() {
        // Clear tracked trees whenever a new map/save loads.
        Events.on(WorldLoadEvent.class, e -> SpreadTreeBlock.activeTrees.clear());

        // Safely load SPREAD's looping music if assets/sounds/spread-theme.ogg exists.
        Events.on(ClientLoadEvent.class, e -> {
            try {
                if (Vars.tree.resolve("sounds/spread-theme.ogg").exists()) {
                    spreadTheme = Vars.tree.loadSound("spread-theme");
                }
            } catch (Throwable err) {
                Log.err("Failed to load spread-theme.ogg", err);
            }
        });

        // Play ONE single music loop from whichever SPREAD tree is closest to the camera.
        Events.run(Trigger.update, () -> {
            if (spreadTheme == null || Vars.headless) return;
            if (!Vars.state.isGame() || Vars.state.isPaused()) return;
            if (SpreadTreeBlock.activeTrees.isEmpty()) return;

            SpreadTreeBuild closest = null;
            float bestDst2 = Float.MAX_VALUE;
            float camX = Core.camera.position.x;
            float camY = Core.camera.position.y;

            for (int i = 0; i < SpreadTreeBlock.activeTrees.size; i++) {
                SpreadTreeBuild tree = SpreadTreeBlock.activeTrees.get(i);
                if (tree == null || !tree.isValid()) continue;

                float d2 = Mathf.dst2(camX, camY, tree.x, tree.y);
                if (d2 < bestDst2) {
                    bestDst2 = d2;
                    closest = tree;
                }
            }

            if (closest != null) {
                Vars.control.sound.loop(spreadTheme, closest, 0.7f);
            }
        });
    }

    @Override
    public void loadContent() {
        ModBlocks.load();
    }
}
