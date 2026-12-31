package untitledfc.content;

import arc.Core;
import arc.Events;
import arc.audio.Sound;
import arc.util.Log;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.gen.Sounds;

public class ModSounds {
    public static Sound footstep1 = Sounds.none;
    public static Sound footstep2 = Sounds.none;

    public static Sound swing1 = Sounds.none;
    public static Sound swing2 = Sounds.none;
    public static Sound thrust3 = Sounds.none;

    public static Sound swing1D = Sounds.none;
    public static Sound swing2D = Sounds.none;
    public static Sound thrust3D = Sounds.none;

    public static Sound grunt1 = Sounds.none;
    public static Sound grunt2 = Sounds.none;
    public static Sound grunt3 = Sounds.none;
    public static Sound thrust3Windup = Sounds.none;

    public static Sound behead1 = Sounds.none;
    public static Sound behead2 = Sounds.none;

    public static Sound dead = Sounds.none;

    private static boolean hooked = false;
    private static boolean loaded = false;

    public static void init() {
        if (hooked || Vars.headless) return;
        hooked = true;
        Events.on(ClientLoadEvent.class, e -> load());
    }

    public static void load() {
        if (loaded || Vars.headless) return;
        loaded = true;

        footstep1 = loadSound("footstep-1");
        footstep2 = loadSound("footstep-2");

        swing1 = loadSound("1swing");
        swing2 = loadSound("2swing");
        thrust3 = loadSound("3thrust");

        swing1D = loadSound("1swingD");
        swing2D = loadSound("2swingD");
        thrust3D = loadSound("3thrustD");

        grunt1 = loadSound("1grunt");
        grunt2 = loadSound("2grunt");
        grunt3 = loadSound("3grunt");
        thrust3Windup = loadSound("3thrust-windup");

        behead1 = loadSound("behead-1");
        behead2 = loadSound("behead-2");

        dead = loadSound("dead");
    }

    private static Sound loadSound(String name) {
        if (Vars.headless) return Sounds.none;
        try {
            String[] candidates = {
                    "sounds/" + name + ".ogg",
                    "sounds/" + name + ".mp3",
                    "sounds/" + name + ".wav",
                    name + ".ogg"
            };
            for (String path : candidates) {
                Sound existing = Core.assets.getOrNull(path, Sound.class);
                if (existing != null) return existing;
            }
            if (Vars.tree != null) {
                Sound s = Vars.tree.loadSound(name);
                if (s != null) return s;
            }
        } catch (Throwable t) {
            Log.warn("[WildHunt] Failed to load sound '@': @", name, t.getMessage());
        }
        return Sounds.none;
    }
}
