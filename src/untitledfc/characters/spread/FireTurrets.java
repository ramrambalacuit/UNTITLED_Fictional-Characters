package untitledfc.characters.spread;

import arc.Core;
import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.util.Log;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.content.StatusEffects;
import mindustry.entities.Effect;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.pattern.ShootSpread;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Sounds;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.type.Liquid;
import mindustry.ui.Bar;
import mindustry.world.Block;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.draw.DrawTurret;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatValues;

import static mindustry.type.ItemStack.with;

public class FireTurrets {
    public static Block morningStar, conflagration;

    private static TextureRegion fireExplosionRegion;
    private static Sound bombSound = Sounds.explosion;
    private static Sound bombFallingSound = Sounds.none;

    public static void load() {
        morningStar = new MorningStarTurret();
        conflagration = new ConflagrationTurret();
    }

    private static TextureRegion findTex(String name) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + name);
        return r.found() ? r : Core.atlas.find(name);
    }

    private static Sound loadSoundSafe(String name, Sound fallback) {
        if (Vars.headless) return fallback;
        try {
            Sound existing = Core.assets.getOrNull("sounds/" + name + ".ogg", Sound.class);
            if (existing != null) return existing;
            if (Vars.tree != null && Vars.tree.resolve("sounds/" + name + ".ogg").exists()) {
                Sound s = Vars.tree.loadSound(name);
                if (s != null) return s;
            }
        } catch (Throwable err) {
            Log.err("Failed to load sound: " + name, err);
        }
        return fallback;
    }

    public static final Effect realisticFireExplosion = new Effect(48f, 140f, e -> {
        float t = e.fin();
        float lifeScale = t < 0.25f ? (t / 0.25f) : Mathf.clamp(1f - (t - 0.25f) / 0.75f, 0f, 1f);
        float sizeVar = Mathf.randomSeed(e.id + 3L, 0.75f, 1.35f);
        float dir8 = Mathf.randomSeed(e.id + 7L, 0, 7) * 45f;

        if (fireExplosionRegion != null && fireExplosionRegion.found()) {
            Draw.z(Layer.effect + 0.01f);
            Draw.color(1f, 1f, 1f, lifeScale);
            float sz = (24f + 46f * (t < 0.3f ? t / 0.3f : 1f)) * sizeVar * lifeScale;
            Draw.rect(fireExplosionRegion, e.x, e.y, sz, sz, dir8);
        }

        Draw.z(Layer.effect);
        Draw.color(Color.valueOf("2b2726"), lifeScale * 0.75f);
        Angles.randLenVectors(e.id + 11L, 8, 4f + e.finpow() * 28f * sizeVar, (vx, vy) -> {
            Fill.circle(e.x + vx, e.y + vy, e.fout() * 6.5f * sizeVar);
        });

        Draw.z(Layer.effect + 0.02f);
        Draw.color(Color.valueOf("fff0a8"), Color.valueOf("d93b00"), t);
        Angles.randLenVectors(e.id + 19L, 10, 4f + e.finpow() * 34f * sizeVar, (vx, vy) -> {
            Fill.circle(e.x + vx, e.y + vy, e.fout() * 3.0f * sizeVar);
        });
        Draw.reset();
    });

    private static Effect makeScorchConeEffect(Color coreColor, Color midColor, Color darkColor) {
        return new Effect(34f, 190f, e -> {
            Draw.color(coreColor, midColor, darkColor, e.fin());
            Angles.randLenVectors(e.id, 10, e.finpow() * 185f, e.rotation, 12f, (x, y) -> {
                Fill.circle(e.x + x, e.y + y, 0.75f + e.fout() * 2.35f);
            });
            Draw.reset();
        });
    }

    public static final Effect conflagFlameCoal = makeScorchConeEffect(
        Pal.lightFlame, Pal.darkFlame, Color.gray
    );
    public static final Effect conflagFlamePyra = makeScorchConeEffect(
        Pal.lightPyraFlame, Pal.darkPyraFlame, Color.gray
    );
    public static final Effect conflagFlameSpore = makeScorchConeEffect(
        Color.valueOf("f5baff"), Color.valueOf("a447d6"), Color.gray
    );

    public static class OrbitalData {
        public float tx, ty;
        public boolean playedFall;
    }

    public static class OrbitalBulletType extends BulletType {
        public float fallSoundDurationTicks = 2.7f * 60f;
        public float minFlightTicks = 185f;

        public OrbitalBulletType(float speed, float splashDmg) {
            super(speed, 0f);
            splashDamage = splashDmg;
            splashDamageRadius = 44f;
            scaledSplashDamage = true;

            collides = false;
            collidesTiles = false;
            collidesAir = false;
            collidesGround = false;
            despawnHit = true;
            hittable = false;
            absorbable = false;
            reflectable = false;
            scaleLife = true;

            hitSound = Sounds.none;
            hitSoundVolume = 1.0f;
            hitEffect = realisticFireExplosion;
            despawnEffect = Fx.none;
            trailEffect = Fx.none;
            smokeEffect = Fx.none;
            shootEffect = Fx.shootBig;

            status = StatusEffects.burning;
            statusDuration = 60f * 10f;
            makeFire = true;
            incendAmount = 6;
            incendChance = 1.0f;
            incendSpread = 16f;
        }

        @Override
        public void init(Bullet b) {
            super.init(b);
            float tx = b.x + b.vel.x * b.lifetime;
            float ty = b.y + b.vel.y * b.lifetime;

            if (b.lifetime < minFlightTicks) {
                b.lifetime = minFlightTicks;
            }
            b.vel.set(tx - b.x, ty - b.y).scl(1f / Math.max(1f, b.lifetime));

            OrbitalData data = new OrbitalData();
            data.tx = tx;
            data.ty = ty;
            b.data = data;
        }

        @Override
        public void update(Bullet b) {
            super.update(b);
            if (!Vars.headless && b.data instanceof OrbitalData data && !data.playedFall) {
                if (b.lifetime - b.time <= fallSoundDurationTicks) {
                    data.playedFall = true;
                    if (bombFallingSound != null && bombFallingSound != Sounds.none) {
                        bombFallingSound.at(data.tx, data.ty, 1f, 0.85f);
                    }
                }
            }
        }

        @Override
        public void hit(Bullet b, float x, float y) {
            super.hit(b, x, y);
            if (!Vars.headless && bombSound != null && bombSound != Sounds.none) {
                bombSound.at(x, y, 1f, hitSoundVolume);
            }
        }

        @Override
        public void draw(Bullet b) {
        }
    }

    public static class MorningStarTurret extends ItemTurret {
        public MorningStarTurret() {
            super("morningStar");
            category = Category.turret;
            size = 2;
            health = 960;
            range = 340f;
            minRange = 64f;
            reload = 165f;
            recoil = 2.8f;
            rotateSpeed = 4.2f;
            shootY = 6f;
            targetAir = false;
            targetGround = true;
            ammoPerShot = 2;
            maxAmmo = 30;
            inaccuracy = 5f;
            shootCone = 25f;
            shootSound = Sounds.shootArtillery;
            heatColor = Color.valueOf("ff6b1a");
            drawer = new DrawTurret();
            requirements(Category.turret, with(Items.copper, 95, Items.lead, 70, Items.graphite, 55, Items.titanium, 35));

            shoot = new ShootSpread(3, 0f) {{
                shotDelay = 30f;
            }};

            ammo(
                Items.coal, makeBomb(135f, 38f, 4, 1.0f, 1.0f),
                Items.pyratite, makeBomb(185f, 46f, 6, 1.0f, 1.1f),
                Items.blastCompound, makeBomb(250f, 54f, 6, 1.15f, 0.9f)
            );
        }

        private BulletType makeBomb(float splashDmg, float radius, int mult, float rangeMult, float reloadMult) {
            return new OrbitalBulletType(4.2f, splashDmg) {{
                splashDamageRadius = radius;
                ammoMultiplier = mult;
                rangeChange = (rangeMult - 1f) * 60f;
                reloadMultiplier = reloadMult;
                lifetime = 210f;
                knockback = 1.4f;
            }};
        }

        @Override
        public void load() {
            super.load();
            fireExplosionRegion = findTex("fire-explode");
            bombSound = loadSoundSafe("bomb", Sounds.explosion);
            bombFallingSound = loadSoundSafe("bomb-falling", Sounds.none);
        }
    }

    public static class ConflagrationTurret extends ItemTurret {
        public final Liquid fuelLiquid = Liquids.oil;
        public final float fuelPerSecond = 8f;

        public ConflagrationTurret() {
            super("conflagration");
            category = Category.turret;
            size = 3;
            health = 2100;
            range = 175f;
            reload = 4f;
            recoil = 1.1f;
            rotateSpeed = 4.8f;
            shootY = 12f;
            shootCone = 28f;
            inaccuracy = 4f;
            targetAir = true;
            targetGround = true;
            maxAmmo = 45;
            hasLiquids = true;
            liquidCapacity = 60f;
            shootSound = Sounds.shootFlame;
            heatColor = Color.valueOf("ff6b1a");
            drawer = new DrawTurret();
            requirements(Category.turret, with(Items.copper, 180, Items.lead, 140, Items.graphite, 110, Items.titanium, 85, Items.silicon, 70));

            ammo(
                Items.coal, makeFlame(16f, 4, 1.0f, conflagFlameCoal, Pal.lightFlame),
                Items.sporePod, makeFlame(20f, 5, 1.05f, conflagFlameSpore, Color.valueOf("c96bf2")),
                Items.pyratite, makeFlame(27f, 6, 1.15f, conflagFlamePyra, Pal.lightPyraFlame)
            );
        }

        @Override
        public void init() {
            super.init();
            liquidFilter[fuelLiquid.id] = true;
        }

        @Override
        public void setStats() {
            super.setStats();
            stats.remove(Stat.ammo);
            stats.add(Stat.ammo, StatValues.ammo(ammoTypes));
            stats.add(Stat.input, StatValues.liquid(fuelLiquid, fuelPerSecond, true));
        }

        @Override
        public void setBars() {
            super.setBars();
            addBar("fuel", (ConflagrationBuild b) -> new Bar(
                () -> fuelLiquid.localizedName + " " + Mathf.round(b.liquids.get(fuelLiquid)) + "/" + (int) liquidCapacity,
                () -> fuelLiquid.color,
                () -> b.liquids.get(fuelLiquid) / liquidCapacity
            ));
        }

        private BulletType makeFlame(float dmg, int mult, float reloadMult, Effect flameShootEffect, Color hitClr) {
            return new BulletType(5.3f, dmg) {{
                ammoMultiplier = mult;
                reloadMultiplier = reloadMult;
                lifetime = 35f;
                hitSize = 9f;
                pierce = true;
                pierceBuilding = true;
                pierceCap = -1;
                status = StatusEffects.burning;
                statusDuration = 60f * 8f;
                makeFire = true;
                incendAmount = 2;
                incendChance = 0.7f;
                incendSpread = 6f;
                shootEffect = flameShootEffect;
                hitEffect = Fx.hitFlameSmall;
                hitColor = hitClr;
                smokeEffect = Fx.none;
                despawnEffect = Fx.none;
                hittable = false;
                reflectable = false;
                absorbable = false;
            }

                @Override
                public void draw(Bullet b) {
                }
            };
        }

        @Override
        public void load() {
            super.load();
            fireExplosionRegion = findTex("fire-explode");
        }

        public class ConflagrationBuild extends ItemTurretBuild {
            @Override
            public boolean acceptLiquid(Building source, Liquid liquid) {
                return liquid == fuelLiquid && liquids.get(fuelLiquid) < liquidCapacity;
            }

            @Override
            public boolean shouldTurn() {
                return super.shouldTurn() && liquids.get(fuelLiquid) >= 0.05f;
            }

            @Override
            public void updateTile() {
                boolean hadFuel = liquids.get(fuelLiquid) >= 0.1f;
                if (!hadFuel) {
                    reloadCounter = 0f;
                }
                super.updateTile();
                if (isShooting() && hasAmmo() && hadFuel) {
                    liquids.remove(fuelLiquid, (fuelPerSecond / 60f) * edelta());
                }
            }

            @Override
            public void drawSelect() {
                super.drawSelect();
                if (liquids.get(fuelLiquid) < 0.5f) {
                    Drawf.circles(x, y, 14f, Color.valueOf("ff9440"));
                }
            }
        }
    }
}
