package me.Fupery.ArtMap.Utils;

import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

import org.bukkit.Sound;
import org.bukkit.entity.Player;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import me.Fupery.ArtMap.ArtMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/**
 * Zero-NMS Paper Dialog title prompt replacing shaded AnvilGUI (which breaks on 26.3+).
 */
public final class TitlePromptDialog {

	private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
			.character('&')
			.hexColors()
			.build();

	private TitlePromptDialog() {
	}

	private static Component color(String raw) {
		return LEGACY.deserialize(raw);
	}

	public static void open(
			Player player,
			String heading,
			String description,
			String initialText,
			String confirmLabel,
			Consumer<String> onSubmit
	) {
		TextDialogInput titleInput = DialogInput.text("title", color("&#48ab76Artwork Title"))
				.width(260)
				.maxLength(64)
				.initial(initialText == null ? "" : initialText)
				.build();

		ClickCallback.Options opts = ClickCallback.Options.builder()
				.uses(1)
				.lifetime(Duration.ofMinutes(10))
				.build();

		ActionButton confirmBtn = ActionButton.builder(color("&#98fbcb✔ &f" + confirmLabel))
				.tooltip(color("&#48ab76" + confirmLabel + "\n\n&#7db597Click here &fto confirm this title."))
				.width(130)
				.action(DialogAction.customClick((res, aud) -> {
					if (!(aud instanceof Player p)) return;
					String raw = res.getText("title");
					String trimmed = raw == null ? "" : raw.trim();
					ArtMap.instance().getScheduler().SYNC.run(() -> {
						p.closeDialog();
						onSubmit.accept(trimmed);
					});
				}, opts))
				.build();

		ActionButton cancelBtn = ActionButton.builder(color("&#ffb3b3Cancel"))
				.tooltip(color("&#7db597Click here &fto cancel."))
				.width(110)
				.action(DialogAction.customClick((res, aud) -> {
					if (aud instanceof Player p) {
						ArtMap.instance().getScheduler().SYNC.run(p::closeDialog);
					} else {
						aud.closeDialog();
					}
				}, opts))
				.build();

		Dialog dialog = Dialog.create(b -> b.empty()
				.base(DialogBase.builder(color("&8• &#48ab76" + heading + " &8•"))
						.canCloseWithEscape(true)
						.pause(false)
						.afterAction(DialogBase.DialogAfterAction.NONE)
						.body(List.of(DialogBody.plainMessage(color("&f" + description), 280)))
						.inputs(List.of(titleInput))
						.build())
				.type(DialogType.multiAction(List.of(confirmBtn), cancelBtn, 1)));

		player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.35f, 1.2f);
		player.showDialog(dialog);
	}
}
