package killfx;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.function.Supplier;

public class MenuScreen extends Screen {
    private static final String[] NAMES = {"Случайный", "Лёд", "Пламя и пепел", "Кровавый распад", "Чёрная дыра", "Катана", "Глаз"};
    private static final String[] QUALITY = {"Низкое", "Среднее", "Высокое"};

    public MenuScreen() { super(Text.literal("Kill Effects")); }

    @Override
    protected void init() {
        button(0, () -> "Мод: " + onOff(KillFxMod.enabled), () -> KillFxMod.enabled = !KillFxMod.enabled);
        button(1, () -> "Эффект: " + NAMES[KillFxMod.effect], () -> KillFxMod.effect = (KillFxMod.effect + 1) % NAMES.length);
        button(2, () -> "На игроках: " + onOff(KillFxMod.players), () -> KillFxMod.players = !KillFxMod.players);
        button(3, () -> "На мобах: " + onOff(KillFxMod.mobs), () -> KillFxMod.mobs = !KillFxMod.mobs);
        button(4, () -> "Качество: " + QUALITY[KillFxMod.quality], () -> KillFxMod.quality = (KillFxMod.quality + 1) % 3);
        button(5, () -> "Показать эффект", () -> {
            var p = client.player;
            var look = p.getRotationVector();
            double len = Math.max(0.01, Math.hypot(look.x, look.z));
            // жертва появляется в 4 блоках перед тобой, спиной к тебе
            Effects.start(KillFxMod.effect, p.getX() + look.x / len * 4, p.getY(), p.getZ() + look.z / len * 4, p.getYaw(), 1.8f);
            close();
        });
        button(6, () -> "Частицы: " + onOff(KillFxMod.particles), () -> KillFxMod.particles = !KillFxMod.particles);
        button(7, () -> "Готово", this::close);
    }

    private void button(int row, Supplier<String> label, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label.get()), b -> {
            action.run();
            KillFxMod.save();
            b.setMessage(Text.literal(label.get()));
        }).dimensions(width / 2 - 100, height / 2 - 80 + row * 24, 200, 20).build());
    }

    private static String onOff(boolean v) { return v ? "ВКЛ" : "ВЫКЛ"; }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, height / 2 - 96, 0xFFFFFFFF);
    }
}
