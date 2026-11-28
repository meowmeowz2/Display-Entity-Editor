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
    /** 이 일수 동안 에디터에서 보지 못한 그룹을 정리 대상으로 본다. */
    private static final int GROUP_STALE_DAYS = 90;

    private final List<EditBox> boxes = new ArrayList<>();
    /** 켜고 끄는 항목. 기본값 복원 때 글자를 다시 맞추려고 들고 있는다. */
    private record Toggle(String id, Button button, java.util.function.BooleanSupplier get) {}
    private final List<Toggle> toggles = new ArrayList<>();
    private int top;
    private int rowH;

    /** 닫으면 돌아갈 화면. 일시정지 메뉴에서 열었으면 그 메뉴로 돌아간다. 없으면 게임 화면. */
    private final Screen parent;

    public SettingsScreen() {
        this(null);
    }

    public SettingsScreen(Screen parent) {
        super(Component.translatable("dee.settings.title"));
        this.parent = parent;
    }

    private static String format(DeeSettings.Field f) {
        double v = DeeSettings.get(f.id());
        return f.integer() ? String.valueOf((long) v) : String.format(Locale.ROOT, "%s", v);
    }

    @Override
    protected void init() {
        boxes.clear();
        toggles.clear();
        int rows = DeeSettings.FIELDS.size() + 4; // 숫자 칸 + 켜고 끄는 항목 3개 + 그룹 정리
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

        y = addToggle(x, y, "export_relative", () -> DeeSettings.exportRelative, v -> DeeSettings.exportRelative = v);
        y = addToggle(x, y, "export_group_tags", () -> DeeSettings.exportGroupTags, v -> DeeSettings.exportGroupTags = v);
        y = addToggle(x, y, "debug", () -> DeeSettings.debug, v -> DeeSettings.debug = v);
        addRenderableWidget(Button.builder(Component.translatable("dee.settings.cleanup_groups"), b -> {
                    int removed = DisplayGroups.cleanup(GROUP_STALE_DAYS);
                    b.setMessage(Component.translatable("dee.settings.cleanup_groups.done", removed));
                })
                .bounds(x, y, LABEL_W + BOX_W, 18)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(
                        Component.translatable("dee.settings.cleanup_groups.tip", GROUP_STALE_DAYS)))
                .build());
        y += rowH + 4;

        int half = (LABEL_W + BOX_W - 4) / 2;
        addRenderableWidget(Button.builder(Component.translatable("dee.settings.reset"), b -> {
            DeeSettings.resetToDefaults();
            for (int i = 0; i < boxes.size(); i++) boxes.get(i).setValue(format(DeeSettings.FIELDS.get(i)));
            for (Toggle t : toggles) t.button().setMessage(toggleLabel(t.id(), t.get().getAsBoolean()));
        }).bounds(x, y, half, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("dee.button.done"), b -> onClose())
                .bounds(x + LABEL_W + BOX_W - half, y, half, 20).build());
    }

    private int addToggle(int x, int y, String id, java.util.function.BooleanSupplier get,
                          java.util.function.Consumer<Boolean> set) {
        Button button = addRenderableWidget(Button.builder(toggleLabel(id, get.getAsBoolean()), b -> {
                    set.accept(!get.getAsBoolean());
                    b.setMessage(toggleLabel(id, get.getAsBoolean()));
                })
                .bounds(x, y, LABEL_W + BOX_W, 18)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("dee.settings." + id + ".tip")))
                .build());
        toggles.add(new Toggle(id, button, get));
        return y + rowH;
    }

    private static Component toggleLabel(String id, boolean on) {
        return Component.translatable("dee.option.entry", Component.translatable("dee.settings." + id),
                Component.translatable(on ? "dee.state.on" : "dee.state.off"));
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
        minecraft.gui.setScreen(parent);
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
