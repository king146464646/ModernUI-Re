/*
 * Modern UI.
 * Copyright (C) 2019-2024 BloCamLimb. All rights reserved.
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

import icyllis.modernui.mc.CreativeModeInventoryScreenDuck;
import icyllis.modernui.mc.ScrollPanelDuck;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies the creative item list and scroll panel draw offsets to slot hover detection.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class MixinAbstractContainerScreen {

    @Shadow
    protected int leftPos;

    @Shadow
    protected int topPos;

    @Shadow
    protected abstract boolean isHovering(int x, int y, int width, int height,
                                          double mouseX, double mouseY);

    @Inject(method = "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z",
            at = @At("HEAD"), cancellable = true)
    private void modernui$offsetSlotHover(Slot slot, double mouseX, double mouseY,
                                          CallbackInfoReturnable<Boolean> cir) {
        ScrollPanelDuck renderingPanel = ScrollPanelDuck.RENDERING_PANEL.get();
        if (renderingPanel == null) {
            for (GuiEventListener child : ((Screen) (Object) this).children()) {
                if (child instanceof ScrollPanelDuck duck) {
                    duck.modernui$ensureSlotLayout();
                }
            }
        }
        ScrollPanelDuck panel = renderingPanel;
        int slotX = leftPos + slot.x;
        int slotY = topPos + slot.y;
        if (panel != null) {
            if (!panel.modernui$isSlotManaged(slot, slotX, slotY)) {
                panel = null;
            }
        }
        if (panel == null) {
            for (GuiEventListener child : ((Screen) (Object) this).children()) {
                if (child instanceof ScrollPanelDuck duck &&
                        duck.modernui$isSlotManaged(slot, slotX, slotY)) {
                    panel = duck;
                    break;
                }
            }
        }
        if (panel != null) {
            if (!panel.modernui$isMouseInPanel(mouseX, mouseY)) {
                cir.setReturnValue(false);
            } else {
                cir.setReturnValue(isHovering(slot.x, slot.y, 16, 16, mouseX,
                        mouseY + panel.modernui$getHoverOffset()));
            }
            return;
        }
        if (this instanceof CreativeModeInventoryScreenDuck duck &&
                duck.modernui$isSelectedTabScrollable() &&
                duck.modernui$isMouseInBounds() &&
                slot.index < 45) {
            cir.setReturnValue(isHovering(slot.x, slot.y, 16, 16, mouseX,
                    mouseY - Math.round(duck.modernui$getDrawOffset())));
        }
    }
}
