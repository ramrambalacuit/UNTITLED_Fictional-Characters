package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.content.Fx;
import mindustry.entities.Units;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import untitledfc.content.ModStatuses;

public class SeedlerUnitType extends UnitType {
    public TextureRegion[] bodies = new TextureRegion[4];
    public TextureRegion leg, legBase, foot, tentacle1, tentacle2;

    public SeedlerUnitType(String name) {
        super(name);
        localizedName = "[#3C2B1A]Seedler[]";
        health = 50; speed = 0.8f; hitSize = 6f; range = 24f; // 3 tile range
        rotateSpeed = 12f; drawCell = false; targetAir = false; targetGround = true;
        useUnitCap = false; ignoreUnitCap = true;
        
        // Atrax-style leg settings
        legCount = 4;
        legLength = 12f;
        legBaseOffset = 8f;
        legStraightness = 0.3f;
        legExtension = -2f;

        weapons.add(new Weapon("seedler-bite") {{
            x = 0f; y = 0f; mirror = false; reload = 20f; shootCone = 360f; // 360 attack
            bullet = new mindustry.entities.bullet.BasicBulletType(0f, 10f) {{
                width = 0f; height = 0f; lifetime = 1f; hitSize = 12f;
                status = ModStatuses.spreadCorruption; statusDuration = 180f;
                shootEffect = Fx.none; smokeEffect = Fx.none; hitEffect = Fx.none; despawnEffect = Fx.none;
            }};
        }});
    }

    @Override
    public void load() {
        super.load();
        for(int i=0; i<4; i++) {
            bodies[i] = Core.atlas.find("untitled-fictional-characters-seedler" + (i+1));
            if(!bodies[i].found()) bodies[i] = Core.atlas.find("seedler" + (i+1));
        }
        leg = findSprite("seedler-leg"); legBase = findSprite("seedler-leg-base");
        foot = findSprite("seedler-foot"); tentacle1 = findSprite("tentacle1"); tentacle2 = findSprite("tentacle2");
    }

    private TextureRegion findSprite(String s) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + s);
        return r.found() ? r : Core.atlas.find(s);
    }

    @Override
    public void draw(Unit unit) {
        Draw.z(Layer.groundUnit);
        // Draw body (randomized)
        int bodyIdx = Mathf.randomSeed(unit.id, 0, 3);
        TextureRegion body = bodies[bodyIdx];
        if (body.found()) {
            // Rotate -90 because bodies point UP, Mindustry expects RIGHT
            Draw.rect(body, unit.x, unit.y, unit.rotation - 90f); 
        }
        
        // Draw tentacles (swaying)
        if (tentacle1.found() && tentacle2.found()) {
            float sway = Mathf.sin(Time.time + unit.id, 4f, 10f);
            Draw.rect(tentacle1, unit.x + sway, unit.y, unit.rotation - 90f);
            Draw.rect(tentacle2, unit.x - sway, unit.y, unit.rotation - 90f);
        }
        Draw.reset();
    }
}
