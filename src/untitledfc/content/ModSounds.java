package untitledfc.content;

import arc.audio.Sound;
import mindustry.Vars;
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

    private static boolean loaded = false;

    public static void load() {
        if (loaded) return;
        loaded = true;

        footstep1 = loadSound("footstep-1");
        footstep2 = loadSound("footstep-2");

        swing1 = loadSound("1swing");
        swing2 = loadSound("2swing");
        thrust3 = loadSound("3thrust");

        swing1D = loadSound("1swingD");
        swing2D = loadSound("2swingD");
        thrust3D = loadSound("3thrustD");
    }

    private static Sound loadSound(String name) {
        if (Vars.headless || Vars.tree == null) return Sounds.none;
        try {
            Sound s = Vars.tree.loadSound(name);
            return s != null ? s : Sounds.none;
        } catch (Throwable ignored) {
            return Sounds.none;
        }
    }
}
