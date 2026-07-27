package kairoku.cycle.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import kairoku.cycle.CycleReborn;
import kairoku.cycle.client.screen.PatchNotesScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The between-versions changelog popup. The notes themselves live in
 * {@code assets/cycle-reborn/patchnotes.json} (newest release first) — add a new entry there whenever
 * {@code mod_version} in gradle.properties is bumped for a release build. The last version the player
 * has seen is remembered in the config folder, so the popup appears exactly once: on the first world
 * join after the installed version changes, listing every release since the one they last saw.
 */
public final class PatchNotes {
	public record Entry(String version, String date, List<String> changes) {
	}

	/** How long the player must be in-world with no other screen open before the popup appears. */
	private static final int GRACE_TICKS = 20;

	private static boolean handled;
	private static boolean seenWritten;
	private static int graceTicks;

	private PatchNotes() {
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (handled) {
				return;
			}
			if (client.player == null) {
				graceTicks = 0;
				return;
			}
			if (client.gui.screen() != null) {
				return; // never stomp another screen; wait for a quiet moment
			}
			if (++graceTicks < GRACE_TICKS) {
				return;
			}
			handled = true;
			List<Entry> unseen = unseenEntries();
			if (unseen.isEmpty()) {
				markSeen(); // still record the new version so we don't re-check every launch
				return;
			}
			client.gui.setScreen(new PatchNotesScreen(unseen));
		});
	}

	/**
	 * Every changelog entry newer than the last version this player saw, newest first. Empty when the
	 * version hasn't changed. A fresh install (no marker file yet) shows just the latest entry.
	 */
	static List<Entry> unseenEntries() {
		String current = currentVersion();
		String seen = readSeenVersion();
		if (current.equals(seen)) {
			return List.of();
		}
		List<Entry> all = loadEntries();
		if (all.isEmpty()) {
			return List.of();
		}
		if (seen == null) {
			return List.of(all.getFirst());
		}
		List<Entry> unseen = new ArrayList<>();
		for (Entry entry : all) {
			if (entry.version().equals(seen)) {
				break;
			}
			unseen.add(entry);
		}
		return unseen; // if the seen version has no entry, everything in the file is fair game
	}

	/** Records the installed version so the popup won't show again until the next version bump. */
	public static void markSeen() {
		if (seenWritten) {
			return;
		}
		seenWritten = true;
		try {
			Files.writeString(seenVersionFile(), currentVersion(), StandardCharsets.UTF_8);
		} catch (Exception e) {
			CycleReborn.LOGGER.warn("Could not record last-seen patch notes version", e);
		}
	}

	private static String currentVersion() {
		return FabricLoader.getInstance().getModContainer(CycleReborn.MOD_ID)
				.map(mod -> mod.getMetadata().getVersion().getFriendlyString())
				.orElse("unknown");
	}

	private static Path seenVersionFile() {
		return FabricLoader.getInstance().getConfigDir().resolve("cycle-reborn.last-seen-version.txt");
	}

	private static String readSeenVersion() {
		try {
			Path file = seenVersionFile();
			if (Files.exists(file)) {
				String version = Files.readString(file, StandardCharsets.UTF_8).trim();
				return version.isEmpty() ? null : version;
			}
		} catch (Exception e) {
			CycleReborn.LOGGER.warn("Could not read last-seen patch notes version", e);
		}
		return null;
	}

	private static List<Entry> loadEntries() {
		try (InputStream stream = PatchNotes.class
				.getResourceAsStream("/assets/cycle-reborn/patchnotes.json")) {
			if (stream == null) {
				return List.of();
			}
			JsonArray array = JsonParser
					.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonArray();
			List<Entry> entries = new ArrayList<>();
			for (JsonElement element : array) {
				JsonObject obj = element.getAsJsonObject();
				List<String> changes = new ArrayList<>();
				for (JsonElement change : obj.getAsJsonArray("changes")) {
					changes.add(change.getAsString());
				}
				entries.add(new Entry(obj.get("version").getAsString(),
						obj.has("date") ? obj.get("date").getAsString() : "", changes));
			}
			return entries;
		} catch (Exception e) {
			CycleReborn.LOGGER.warn("Could not parse patchnotes.json", e);
			return List.of();
		}
	}
}
