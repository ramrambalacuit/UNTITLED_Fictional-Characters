package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.scene.ui.layout.Table;
import arc.struct.EnumSet;
import arc.util.Align;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.StatusEffects;
import mindustry.entities.Fires;
import mindustry.entities.TargetPriority;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.FireBulletType;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Sounds;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.ui.Fonts;
import mindustry.ui.dialogs.BaseDialog;
import mindustry.world.Block;
import mindustry.world.meta.BlockFlag;
import mindustry.world.meta.BuildVisibility;
import untitledfc.content.ModBlocks;

public class DormantSeedBlock extends Block {
    public float startDelaySec = 600f; // 10 minutes countdown
    public float fireDamageMultiplier = 3f;
    public float spriteScale = 0.38f; // smaller dormant seed sprite
    public TextureRegion seedSprite;

    public DormantSeedBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]Nosoi Seed[]";
        description = "Dormant seed that hatches into a Nosoi Heart after 10 minutes.";
        size = 2;
        health = 4500;
        solid = true;
        destructible = true;
        update = true;
        breakable = false;   // dormant seed is unkillable
        underBullets = true; // bullets pass over it
        rebuildable = false;
        configurable = true;
        clipSize = 420f;
        hasShadow = false;
        drawTeamOverlay = false;
        targetable = false;  // units don't waste shots on it
        flags = EnumSet.of(BlockFlag.turret);
        priority = TargetPriority.turret;
        category = Category.effect;
        buildVisibility = BuildVisibility.sandboxOnly;

        breakSound = Sounds.plantBreak;
        destroySound = Sounds.plantBreak;
        destroyEffect = SpreadTreeBlock.spreadBreakEffect;
        breakEffect = SpreadTreeBlock.spreadBreakEffect;

        config(Boolean.class, (DormantSeedBuild b, Boolean skip) -> {
            if (Boolean.TRUE.equals(skip)) {
                b.countdown = 0f;
            }
        });
    }

    @Override
    public void load() {
        super.load();
        seedSprite = Core.atlas.find("untitled-fictional-characters-seed");
        if (!seedSprite.found()) seedSprite = Core.atlas.find("seed");
        if (seedSprite.found()) {
            region = seedSprite;
            uiIcon = seedSprite;
            fullIcon = seedSprite;
        }
    }

    public class DormantSeedBuild extends Building {
        public float countdown = startDelaySec;
        private boolean hatched = false;
        private float shakeLeft = 0f;
        private float shakeX = 0f;
        private float shakeY = 0f;

        // Unkillable while dormant.
        @Override
        public void damage(float amount) {
        }

        @Override
        public void add() {
            super.add();
            Time.run(1f, () -> {
                if (isValid()) SpreadSystem.ensureSpreadTeam(this);
            });
            SpreadSystem.registerDormantSeed(this);
        }

        @Override
        public void remove() {
            super.remove();
            SpreadSystem.unregisterDormantSeed(this);
        }

        @Override
        public void updateTile() {
            SpreadSystem.ensureSpreadTeam(this);

            // Random shake so you can tell it's alive.
            if (shakeLeft > 0f) {
                shakeLeft -= delta();
                shakeX = Mathf.range(1.3f);
                shakeY = Mathf.range(1.3f);
            } else {
                shakeX = 0f;
                shakeY = 0f;
                if (Mathf.chanceDelta(0.012)) shakeLeft = Mathf.random(10f, 26f);
            }

            if (hatched) return;

            countdown -= delta() / 60f;
            if (countdown <= 0f && !Vars.net.client()) {
                hatched = true;
                tile.setBlock(ModBlocks.spreadMainTree, SpreadSystem.SPREAD_TEAM);
            }
        }

        @Override
        public void buildConfiguration(Table table) {
            table.button("Skip Timer", () -> {
                BaseDialog confirm = new BaseDialog("Skip Countdown?");
                confirm.cont.add("Wake the Nosoi Heart immediately? Are you sure?").pad(14f).row();
                confirm.buttons.defaults().size(140f, 50f).pad(6f);
                confirm.buttons.button("Cancel", confirm::hide);
                confirm.buttons.button("Are You Sure?", () -> {
                    configure(Boolean.TRUE);
                    confirm.hide();
                    Vars.control.input.config.hideConfig();
                });
                confirm.show();
            }).size(150f, 44f);
        }

        @Override
        public void display(Table table) {
            super.display(table);
            table.row();
            table.label(() -> "[#b82525]Hatches in: " + formatTime(countdown) + "[]").padTop(4f);
        }

        private String formatTime(float sec) {
            int s = Math.max(0, Mathf.ceil(sec));
            int m = s / 60;
            int r = s % 60;
            return m + ":" + (r < 10 ? "0" + r : r);
        }

        @Override
        public boolean collision(Bullet other) {
            boolean hit = super.collision(other);
            if (hit && other != null && isValid() && isFireBullet(other.type())) {
                damage(other.damage() * other.type().buildingDamage(other) * (fireDamageMultiplier - 1f));
                SpreadTreeBlock.spreadBurnEffect.at(other.x, other.y);
            }
            return hit;
        }

        private boolean isFireBullet(BulletType type) {
            if (type == null) return false;
            return type instanceof FireBulletType || type.incendAmount > 0
                || type.status == StatusEffects.burning || type.status == StatusEffects.melting;
        }

        @Override
        public void draw() {
            TextureRegion reg = seedSprite.found() ? seedSprite : region;
            float scl = spriteScale * SpreadSystem.breatheScale(id * 7f, 46f, 0.04f);

            Draw.z(Layer.blockOver);
            if (reg.found()) {
                Draw.color(0f, 0f, 0f, 0.3f);
                Draw.rect(reg, x - 5f + shakeX, y - 5f + shakeY, reg.width * reg.scl() * scl, reg.height * reg.scl() * scl);
                Draw.z(Layer.power + 2f);
                Draw.color(Color.white);
                Draw.rect(reg, x + shakeX, y + shakeY, reg.width * reg.scl() * scl, reg.height * reg.scl() * scl);
            }

            Draw.z(Layer.flyingUnit + 1f);
            float prevX = Math.max(0.05f, Fonts.def.getScaleX());
            float prevY = Math.max(0.05f, Fonts.def.getScaleY());
            Fonts.def.getData().setScale(0.28f);
            Fonts.def.setColor(0.92f, 0.22f, 0.22f, 0.95f);
            Fonts.def.draw(formatTime(countdown), x, y + 18f, 0f, Align.center, false);
            Fonts.def.setColor(Color.white);
            Fonts.def.getData().setScale(prevX, prevY);
            Draw.reset();
        }

        @Override
        public void write(Writes write) {
            super.write(write);
            write.f(countdown);
        }

        @Override
        public void read(Reads read, byte revision) {
            super.read(read, revision);
            countdown = read.f();
        }
    }
}
