package untitledfc;

import arc.Core;
import arc.Events;
import arc.audio.Sound;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Mathf;
import arc.math.geom.Rect;
import arc.util.Log;
import arc.util.Time;
import arc.util.Tmp;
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

    // Song & flash timing constants (2:50.5 = 170.5 seconds).
    private static final float SONG_LENGTH_SEC = 170.5f;
    private static final float BEAT_PERIOD_SEC = 1.3f;
    private static final float FLASH_START_SEC = 0.9f;
    private static final float FLASH_DURATION_SEC = 0.4f; // 0.9s to 1.3s
    private static final float WARN_RANGE = 240f;         // ~30 tiles outside screen

    private static float songTimer = 0f;
    private static float currentFlashAlpha = 0f;
    private static boolean wasAudible = false;

    public UntitledMod() {
        // Reset state when a new map/save loads.
        Events.on(WorldLoadEvent.class, e -> {
            SpreadTreeBlock.activeTrees.clear();
            songTimer = 0f;
            currentFlashAlpha = 0f;
            wasAudible = false;
        });

        // Load assets/sounds/spread-theme.ogg safely if present.
        Events.on(ClientLoadEvent.class, e -> {
            try {
                if (Vars.tree.resolve("sounds/spread-theme.ogg").exists()) {
                    spreadTheme = Vars.tree.loadSound("spread-theme");
                }
            } catch (Throwable err) {
                Log.err("Failed to load spread-theme.ogg", err);
            }
        });

        // Handle proximity music + beat-synced flash timer.
        Events.run(Trigger.update, () -> {
            if (Vars.headless || !Vars.state.isGame() || Vars.state.isPaused()) {
                currentFlashAlpha = 0f;
                return;
            }

            if (SpreadTreeBlock.activeTrees.isEmpty()) {
                wasAudible = false;
                songTimer = 0f;
                currentFlashAlpha = 0f;
                return;
            }

            // Check how close the nearest SPREAD tree is to the visible screen.
            Rect screen = Core.camera.bounds(Tmp.r1);
            float maxProx = 0f;

            for (int i = 0; i < SpreadTreeBlock.activeTrees.size; i++) {
                SpreadTreeBuild tree = SpreadTreeBlock.activeTrees.get(i);
                if (tree == null || !tree.isValid()) continue;

                if (screen.contains(tree.x, tree.y)) {
                    maxProx = 1f;
                    break; // On screen = full intensity, no need to check more!
                }

                float clampedX = Mathf.clamp(tree.x, screen.x, screen.x + screen.width);
                float clampedY = Mathf.clamp(tree.y, screen.y, screen.y + screen.height);
                float edgeDst = Mathf.dst(tree.x, tree.y, clampedX, clampedY);

                if (edgeDst < WARN_RANGE) {
                    float nearProx = (1f - (edgeDst / WARN_RANGE)) * 0.35f;
                    if (nearProx > maxProx) {
                        maxProx = nearProx;
                    }
                }
            }

            if (maxProx > 0.01f) {
                if (!wasAudible) {
                    songTimer = 0f; // Start synced from 0.0s when first entering range.
                    wasAudible = true;
                }

                songTimer = (songTimer + Time.delta / 60f) % SONG_LENGTH_SEC;

                // Flash darkish red at 0.9s -> 1.3s on the beat cycle.
                float beatPhase = songTimer % BEAT_PERIOD_SEC;
                float pulse = 0f;
                if (beatPhase >= FLASH_START_SEC) {
                    float progress = (beatPhase - FLASH_START_SEC) / FLASH_DURATION_SEC;
                    pulse = 1f - Mathf.clamp(progress, 0f, 1f);
                }

                currentFlashAlpha = pulse * maxProx * 0.78f;

                if (spreadTheme != null) {
                    Vars.control.sound.loop(spreadTheme, maxProx * 0.75f);
                }
            } else {
                wasAudible = false;
                songTimer = 0f;
                currentFlashAlpha = 0f;
            }
        });

        // Draw the darkish-red flash over the game screen (under UI buttons).
        Events.run(Trigger.drawOver, () -> {
            if (Vars.headless || currentFlashAlpha <= 0.005f) return;

            Draw.color(0.28f, 0.02f, 0.02f, currentFlashAlpha);
            Fill.rect(Core.camera.position.x, Core.camera.position.y, Core.camera.width + 8f, Core.camera.height + 8f);
            Draw.reset();
        });
    }

    @Override
    public void loadContent() {
        ModBlocks.load();
    }
}
