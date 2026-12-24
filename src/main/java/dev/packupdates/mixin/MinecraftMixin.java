package dev.packupdates.mixin;

import dev.packupdates.PackUpdates;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void packupdates$announce(CallbackInfo ci) {
        Minecraft self = (Minecraft) (Object) this;
        if (self.level == null || self.player == null) {
            return;
        }
        PackUpdates updates = PackUpdates.get();
        // The title screen starts the check, but a game launched straight into a world never shows it.
        updates.start();
        if (!updates.takeChatAnnouncement()) {
            return;
        }

        PackUpdates.Update update = updates.update();
        MutableComponent message = Component
                .translatableWithFallback("packupdates.chat", "%s %s is out.", updates.config().packName(), update.version())
                .withStyle(ChatFormatting.YELLOW);
        if (update.page() != null) {
            message.append(" ").append(Component
                    .translatableWithFallback("packupdates.chat.link", "[Get it]")
                    .withStyle(style -> style
                            .withColor(ChatFormatting.GREEN)
                            .withUnderlined(true)
                            .withClickEvent(new ClickEvent.OpenUrl(update.page()))));
        }
        self.gui.hud.getChat().addClientSystemMessage(message);
    }
}
