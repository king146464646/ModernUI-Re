/*
 * Modern UI.
 * Copyright (C) 2019-2023 BloCamLimb. All rights reserved.
 *
 * Modern UI is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * Modern UI is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with Modern UI. If not, see <https://www.gnu.org/licenses/>.
 */

package icyllis.modernui.mc.mixin;

import icyllis.modernui.mc.MuiModApi;
import icyllis.modernui.mc.ScrollController;
import icyllis.modernui.mc.ScrollPanelDuck;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.client.gui.widget.ScrollPanel;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nonnull;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

@Mixin(ScrollPanel.class)
public abstract class MixinScrollPanel implements ScrollController.IListener, ScrollPanelDuck {

    @Shadow(remap = false)
    protected float scrollDistance;

    @Shadow(remap = false)
    protected abstract int getScrollAmount();

    @Shadow(remap = false)
    protected abstract int getMaxScroll();

    @Shadow(remap = false)
    private boolean scrolling;

    @Shadow(remap = false)
    @Final
    @Mutable
    protected int height;

    @Shadow(remap = false)
    @Final
    protected int left;

    @Shadow(remap = false)
    @Final
    protected int right;

    @Shadow(remap = false)
    @Final
    protected int top;

    @Shadow(remap = false)
    @Final
    protected int bottom;

    @Shadow(remap = false)
    @Final
    protected int border;

    @Shadow(remap = false)
    protected abstract int getBarHeight();

    @Shadow(remap = false)
    @Final
    private Minecraft client;

    @Unique
    private final ScrollController modernUI_MC$mScrollController = new ScrollController(this);

    @Unique
    private final Set<Slot> modernui$managedSlots = Collections.newSetFromMap(new IdentityHashMap<>());

    @Unique
    private static final Map<Screen, Map<String, Float>> modernui$scrollMemory = new WeakHashMap<>();

    @Unique
    private int[] modernui$layoutSnapshot = new int[0];

    @Unique
    private float modernui$lastVisual = Float.NaN;

    @Unique
    private float modernui$visualScroll;

    @Unique
    private float modernui$lastLayout = Float.NaN;

    @Unique
    private boolean modernui$initialized;

    @Unique
    private boolean modernui$layoutModeKnown;

    @Unique
    private boolean modernui$slotLayoutMode;

    @Unique
    private boolean modernui$dirtyLayout;

    @Unique
    private ScrollPanelDuck modernui$previousPanel;

    @Unique
    private double modernui$frameOffset;

    @Unique
    private boolean modernui$backgroundTranslated;

    /**
     * @author BloCamLimb
     * @reason Smoothing scrolling
     */
    @Overwrite
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            modernUI_MC$mScrollController.setMaxScroll(getMaxScroll());
            modernui$syncInitialScroll();
            float amount = getScrollAmount();
            if (modernui$slotLayoutMode) {
                amount = amount * (5.0F / 3.0F);
            }
            modernUI_MC$mScrollController.scrollBy((float) (-scrollY * amount));
            modernui$dirtyLayout = true;
            return true;
        }
        return false;
    }

    @Unique
    private void modernui$syncInitialScroll() {
        if (!modernui$initialized) {
            modernui$initialized = true;
            if (Float.isFinite(scrollDistance) && scrollDistance != 0.0F) {
                modernUI_MC$mScrollController.syncTo(scrollDistance);
            }
        }
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void preRender(GuiGraphics gr, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        modernUI_MC$mScrollController.setMaxScroll(getMaxScroll());
        float fieldValue = scrollDistance;
        if (!modernui$initialized) {
            modernui$initialized = true;
            float remembered = modernui$recallScroll();
            if (Float.isFinite(remembered) && remembered != 0.0F) {
                int scrollAmount = getScrollAmount();
                int max = Math.max(0, getMaxScroll());
                if (scrollAmount > 0 && remembered > max && max >= scrollAmount) {
                    float remainder = remembered
                            - (float) (Math.floor(remembered / scrollAmount) * scrollAmount);
                    if (remainder > 1.0e-3F && remainder < scrollAmount - 1.0e-3F) {
                        remembered = max - scrollAmount + remainder;
                    }
                }
                fieldValue = remembered;
                scrollDistance = remembered;
            }
            if (Float.isFinite(fieldValue) && fieldValue != 0.0F) {
                modernUI_MC$mScrollController.syncTo(fieldValue);
                modernui$dirtyLayout = true;
            }
        } else if (Float.isFinite(modernui$lastVisual) && Float.isFinite(fieldValue) &&
                fieldValue != modernui$lastVisual) {
            modernUI_MC$mScrollController.syncTo(fieldValue);
            modernui$dirtyLayout = true;
        }
        modernUI_MC$mScrollController.update(MuiModApi.getElapsedTime());
        float visual = modernUI_MC$mScrollController.getCurrValue();
        if (!Float.isFinite(visual)) {
            modernUI_MC$mScrollController.syncTo(0.0F);
            visual = modernUI_MC$mScrollController.getCurrValue();
        }
        int step = getScrollAmount();
        if (step <= 0) {
            step = 1;
        }
        float aligned = (float) (Math.floor(visual / step) * step);
        if (!modernui$layoutModeKnown) {
            modernui$layoutModeKnown = true;
            modernui$slotLayoutMode = modernui$detectSlotLayout(step, aligned);
            modernui$lastLayout = aligned;
        } else if (modernui$slotLayoutMode) {
            if (modernui$dirtyLayout || aligned != modernui$lastLayout || !modernui$layoutMatches()) {
                modernui$refreshLayout(step, aligned);
                modernui$lastLayout = aligned;
            }
        } else if (aligned != modernui$lastLayout) {
            modernui$slotLayoutMode = modernui$detectSlotLayout(step, aligned);
            modernui$lastLayout = aligned;
        }
        modernui$visualScroll = visual;
        modernui$dirtyLayout = false;
        if (modernui$slotLayoutMode) {
            scrollDistance = aligned;
        } else {
            scrollDistance = visual;
        }
        double offset = modernui$slotLayoutMode
                ? aligned - visual
                : (int) visual - visual;
        double scale = client.getWindow().getGuiScale();
        modernui$frameOffset = (int) (offset * scale) / scale;
        modernui$rememberScroll();
    }

    @Unique
    private boolean modernui$detectSlotLayout(int step, float aligned) {
        if (!(client.screen instanceof AbstractContainerScreen<?> screen)) {
            return false;
        }
        List<Slot> slots = screen.getMenu().slots;
        if (slots.isEmpty()) {
            return false;
        }
        int[] before = new int[slots.size() * 2];
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            before[i * 2] = slot.x;
            before[i * 2 + 1] = slot.y;
        }
        modernui$refreshLayout(step, aligned);
        boolean changed = false;
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            if (slot.x != before[i * 2] || slot.y != before[i * 2 + 1]) {
                changed = true;
                break;
            }
        }
        if (changed) {
            return true;
        }
        modernui$refreshLayout(step, aligned + step);
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            if (slot.x != before[i * 2] || slot.y != before[i * 2 + 1]) {
                modernui$refreshLayout(step, aligned);
                return true;
            }
        }
        return false;
    }

    @Unique
    private void modernui$refreshLayout(int step, float aligned) {
        int oldHeight = height;
        height = oldHeight + step;
        try {
            scrollDistance = aligned;
            mouseScrolled(-1.0e9, -1.0e9, 0.0, 0.0);
        } finally {
            height = oldHeight;
        }
        modernui$captureLayout();
    }

    @Unique
    private void modernui$captureLayout() {
        if (!(client.screen instanceof AbstractContainerScreen<?> screen)) {
            modernui$layoutSnapshot = new int[0];
            return;
        }
        List<Slot> slots = screen.getMenu().slots;
        int[] snapshot = new int[slots.size() * 2];
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            snapshot[i * 2] = slot.x;
            snapshot[i * 2 + 1] = slot.y;
        }
        modernui$layoutSnapshot = snapshot;
    }

    @Unique
    private boolean modernui$layoutMatches() {
        if (!(client.screen instanceof AbstractContainerScreen<?> screen)) {
            return true;
        }
        List<Slot> slots = screen.getMenu().slots;
        int[] snapshot = modernui$layoutSnapshot;
        if (snapshot.length != slots.size() * 2) {
            return false;
        }
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            if (slot.x != snapshot[i * 2] || slot.y != snapshot[i * 2 + 1]) {
                return false;
            }
        }
        return true;
    }

    @Unique
    private int modernui$memoryIndex() {
        Screen screen = client.screen;
        if (screen == null) {
            return 0;
        }
        int index = 0;
        for (GuiEventListener child : screen.children()) {
            if (child == this) {
                return index;
            }
            if (child.getClass() == this.getClass()) {
                index++;
            }
        }
        return index;
    }

    @Unique
    private static String modernui$memoryKey(Class<?> type, int index) {
        return type.getName() + '#' + index;
    }

    @Unique
    private float modernui$recallScroll() {
        Screen screen = client.screen;
        if (screen == null) {
            return Float.NaN;
        }
        Map<String, Float> states = modernui$scrollMemory.get(screen);
        if (states == null) {
            return Float.NaN;
        }
        Float value = states.remove(modernui$memoryKey(this.getClass(), modernui$memoryIndex()));
        if (states.isEmpty()) {
            modernui$scrollMemory.remove(screen);
        }
        return value != null ? value : Float.NaN;
    }

    @Unique
    private void modernui$rememberScroll() {
        Screen screen = client.screen;
        if (screen == null || !Float.isFinite(modernui$visualScroll)) {
            return;
        }
        Map<String, Float> states = modernui$scrollMemory.computeIfAbsent(screen, k -> new HashMap<>());
        states.put(modernui$memoryKey(this.getClass(), modernui$memoryIndex()), modernui$visualScroll);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.BEFORE, target = "Lnet/neoforged/neoforge" +
            "/client/gui/widget/ScrollPanel;drawBackground(Lnet/minecraft/client/gui/GuiGraphics;" +
            "Lcom/mojang/blaze3d/vertex/Tesselator;F)V"), remap = false)
    private void preDrawBackground(GuiGraphics gr, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        modernui$backgroundTranslated = modernui$slotLayoutMode;
        if (modernui$backgroundTranslated) {
            gr.pose().pushPose();
            gr.pose().translate(0, modernui$frameOffset, 0);
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER, target = "Lnet/neoforged/neoforge" +
            "/client/gui/widget/ScrollPanel;drawBackground(Lnet/minecraft/client/gui/GuiGraphics;" +
            "Lcom/mojang/blaze3d/vertex/Tesselator;F)V"), remap = false)
    private void postDrawBackground(GuiGraphics gr, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        if (modernui$backgroundTranslated) {
            gr.pose().popPose();
            modernui$backgroundTranslated = false;
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.BEFORE, target = "Lnet/neoforged/neoforge" +
            "/client/gui/widget/ScrollPanel;drawPanel(Lnet/minecraft/client/gui/GuiGraphics;" +
            "IILcom/mojang/blaze3d/vertex/Tesselator;II)V"), remap = false)
    private void preDrawPanel(@Nonnull GuiGraphics gr, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        gr.pose().pushPose();
        gr.pose().translate(0, modernui$frameOffset, 0);
        modernui$previousPanel = ScrollPanelDuck.RENDERING_PANEL.get();
        ScrollPanelDuck.RENDERING_PANEL.set(this);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER, target = "Lnet/neoforged/neoforge" +
            "/client/gui/widget/ScrollPanel;drawPanel(Lnet/minecraft/client/gui/GuiGraphics;" +
            "IILcom/mojang/blaze3d/vertex/Tesselator;II)V"), remap = false)
    private void postDrawPanel(@Nonnull GuiGraphics gr, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        gr.pose().popPose();
        scrollDistance = modernui$visualScroll;
        modernui$lastVisual = modernui$visualScroll;
        if (modernui$previousPanel == null) {
            ScrollPanelDuck.RENDERING_PANEL.remove();
        } else {
            ScrollPanelDuck.RENDERING_PANEL.set(modernui$previousPanel);
        }
        modernui$previousPanel = null;
    }

    @Override
    public boolean modernui$ensureSlotLayout() {
        if (!modernui$slotLayoutMode || modernui$layoutMatches()) {
            return false;
        }
        int step = getScrollAmount();
        if (step <= 0) {
            step = 1;
        }
        float visual = modernui$visualScroll;
        if (!Float.isFinite(visual)) {
            visual = 0.0F;
        }
        float aligned = (float) (Math.floor(visual / step) * step);
        float previousScroll = scrollDistance;
        modernui$refreshLayout(step, aligned);
        modernui$lastLayout = aligned;
        scrollDistance = previousScroll;
        return true;
    }

    @Override
    public boolean modernui$isSlotManaged(Slot slot, int slotX, int slotY) {
        if (modernui$managedSlots.contains(slot)) {
            return true;
        }
        if (slotX < left || slotX >= right ||
                slotY < top || slotY > bottom + border + 1) {
            return false;
        }
        if (ScrollPanelDuck.RENDERING_PANEL.get() == this) {
            if (!modernui$slotLayoutMode) {
                modernui$slotLayoutMode = true;
                modernui$dirtyLayout = true;
            }
            modernui$managedSlots.add(slot);
            return true;
        }
        if (modernui$slotLayoutMode) {
            modernui$managedSlots.add(slot);
            return true;
        }
        return false;
    }

    @Override
    public boolean modernui$isMouseInPanel(double mouseX, double mouseY) {
        return mouseX >= left && mouseX < right &&
                mouseY >= top && mouseY < bottom;
    }

    @Override
    public double modernui$getHoverOffset() {
        return modernui$slotLayoutMode
                ? -modernui$frameOffset
                : 0.0;
    }

    @Override
    public void onScrollAmountUpdated(ScrollController controller, float amount) {
        scrollDistance = amount;
    }

    /**
     * @author BloCamLimb
     * @reason Smooth scrolling
     */
    @Overwrite
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (scrolling) {
            int maxScroll = height - getBarHeight();
            float moved = maxScroll > 0 ? (float) (deltaY / maxScroll) : 0.0F;
            modernUI_MC$mScrollController.setMaxScroll(getMaxScroll());
            modernui$syncInitialScroll();
            modernUI_MC$mScrollController.scrollBy(getMaxScroll() * moved);
            modernUI_MC$mScrollController.abortAnimation();
            modernui$dirtyLayout = true;
            return true;
        }
        return false;
    }
}
