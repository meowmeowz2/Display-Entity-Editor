package com.dee.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 설정 화면. 조작 설정의 "설정 열기" 키(기본은 지정 안 됨)로 연다.
 * 숫자 칸은 올바른 값을 적는 즉시 적용되고, 화면을 닫을 때 파일에 저장한다. (범위를 벗어나면 가까운 값으로 맞춘다)
 */
public class SettingsScreen extends Screen {
    private static final int LABEL_W = 170;
    private static final int BOX_W = 70;

    private final List<EditBox> boxes = new ArrayList<>();
    private Button debugButton;
    private int top;
    private int rowH;

    public SettingsScreen() {
        super(Component.translatable("dee.settings.title"));
    }

    private static String format(DeeSettings.Field f) {
        double v = DeeSettings.get(f.id());
        return f.integer() ? String.valueOf((long) v) : String.format(Locale.ROOT, "%s", v);
    }

    @Override
    protected void init() {
        boxes.clear();
        int rows = DeeSettings.FIELDS.size() + 1; // 숫자 칸 + 디버그 토글
        rowH = Math.max(20, Math.min(24, (height - 80) / (rows + 1)));
        top = Math.max(26, (height - rowH * (rows + 1) - 24) / 2 + 14);
        int x = width / 2 - (LABEL_W + BOX_W) / 2;

        int y = top;
        for (DeeSettings.Field f : DeeSettings.FIELDS) {
            EditBox box = addRenderableWidget(new EditBox(font, x + LABEL_W, y, BOX_W, 18, Component.empty()));
            box.setMaxLength(8);
            box.setValue(format(f));
            box.setResponder(s -> {
                try {
                    DeeSettings.set(f.id(), Double.parseDouble(s.trim()));
                } catch (NumberFormatException ignored) {
                    // 입력 중이라 아직 숫자가 아니면 마지막 올바른 값을 그대로 둔다
                }
            });
            boxes.add(box);
            y += rowH;
        }

        debugButton = addRenderableWidget(Button.builder(debugLabel(), b -> {
            DeeSettings.debug = !DeeSettings.debug;
            b.setMessage(debugLabel());
        }).bounds(x, y, LABEL_W + BOX_W, 18).build());
        y += rowH + 4;

        int half = (LABEL_W + BOX_W - 4) / 2;
        addRenderableWidget(Button.builder(Component.translatable("dee.settings.reset"), b -> {
            DeeSettings.resetToDefaults();
            for (int i = 0; i < boxes.size(); i++) boxes.get(i).setValue(format(DeeSettings.FIELDS.get(i)));
            debugButton.setMessage(debugLabel());
        }).bounds(x, y, half, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("dee.button.done"), b -> onClose())
                .bounds(x + LABEL_W + BOX_W - half, y, half, 20).build());
    }

    private static Component debugLabel() {
        return Component.translatable("dee.option.entry", Component.translatable("dee.settings.debug"),
                Component.translatable(DeeSettings.debug ? "dee.state.on" : "dee.state.off"));
    }

    @Override
    public void onClose() {
        // 칸에 남은 값도 범위 안으로 맞춰 저장한다
        for (int i = 0; i < boxes.size(); i++) {
            try {
                DeeSettings.set(DeeSettings.FIELDS.get(i).id(), Double.parseDouble(boxes.get(i).getValue().trim()));
            } catch (NumberFormatException ignored) {
                // 숫자가 아니면 마지막 올바른 값 유지
            }
        }
        DeeSettings.save();
        minecraft.gui.setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, title, width / 2, Math.max(6, top - 18), 0xFFFFFFFF);
        int x = width / 2 - (LABEL_W + BOX_W) / 2;
        int y = top;
        for (DeeSettings.Field f : DeeSettings.FIELDS) {
            Component label = Component.translatable("dee.settings." + f.id())
                    .append(Component.literal(String.format(Locale.ROOT, "  (%s~%s)",
                            f.integer() ? String.valueOf((long) f.min()) : String.valueOf(f.min()),
                            f.integer() ? String.valueOf((long) f.max()) : String.valueOf(f.max()))));
            graphics.text(font, label, x, y + 5, 0xFFE0E0E0);
            y += rowH;
        }
    }
}
