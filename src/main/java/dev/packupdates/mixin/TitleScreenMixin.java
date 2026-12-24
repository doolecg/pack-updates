package dev.packupdates.mixin;

import dev.packupdates.PackUpdates;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
abstract class TitleScreenMixin extends Screen {
    @Unique
    private boolean packupdates$buttonAdded;

    protected TitleScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void packupdates$init(CallbackInfo ci) {
        PackUpdates.get().start();
        packupdates$buttonAdded = false;
        packupdates$addButton();
    }

    /** The answer usually arrives after the screen has opened. */
    @Inject(method = "tick", at = @At("TAIL"))
    private void packupdates$tick(CallbackInfo ci) {
        if (!packupdates$buttonAdded) {
            packupdates$addButton();
        }
    }

    @Unique
    private void packupdates$addButton() {
        PackUpdates updates = PackUpdates.get();
        PackUpdates.Update update = updates.update();
        if (update == null || !updates.config().showOnTitleScreen()) {
            return;
        }
        packupdates$buttonAdded = true;

        Component label = Component.translatableWithFallback("packupdates.button", "Update available: %s", update.version());
        int buttonWidth = Math.max(60, Math.min(width / 2 - 4, font.width(label) + 20));
        Button button = Button.builder(label, b -> {
            if (update.page() != null) {
                ConfirmLinkScreen.confirmLinkNow(this, update.page(), true);
            }
        }).bounds(4, 4, buttonWidth, 20).build();
        button.active = update.page() != null;
        addRenderableWidget(button);
    }
}
