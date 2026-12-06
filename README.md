# Just4USettings

A clean, bug-free Minecraft settings plugin for **Just4U SMP** supporting both:
- **Modern Dialog Menu** (Minecraft 1.21.7+ / Paper Dialog API, 2-column button grid with custom block/icon glyphs)
- **Legacy Chest GUI** (Inventory GUI for older servers, Bedrock/Geyser players, or players who prefer chest menus)

## Features
- **5 Organized Categories**:
  1. **Chat & Messages** (`private_messages`, `welcome_messages`, `join_messages`, `kill_messages`, `announcements`)
  2. **Notifications & Alerts** (`clearlag_alerts`, `auction_alerts`, `keyall_alerts`, `bounty_alerts`, `coinflip_alerts`, `crate_alerts`, `order_alerts`, `rtpqueue_broadcasts`)
  3. **Economy & Trade** (`payments`, `payalerts`, `payconfirm`, `worth_lore`)
  4. **Gameplay & Visuals** (`scoreboard`, `tpa_auto_accept`)
  5. **Tierlist** (`tier_tag`, `tier_progress_bar`, `tier_up_broadcasts`, `tier_sounds_music`)
- **Dual Menu System**:
  - `menu-mode: AUTO` automatically opens the Dialog menu on Paper 1.21.7+ and falls back to the Chest GUI on older versions or if disabled.
  - Players can switch anytime via `/settings gui`, `/settings dialog`, `/settings mode <auto|gui|dialog>`, or the mode switch button in the menu.
- **Custom Blocks / Icons**:
  - Each category and toggle supports `dialog-icon` (Unicode symbols or custom resource-pack font glyphs like `\uE001`) for the Dialog menu, and `gui-material` + `custom-model-data` + `item-model` for the Chest GUI.
- **PlaceholderAPI Expansion**:
  - `%just4usettings_<toggle_id>%` -> `true` / `false`
  - `%just4usettings_<toggle_id>_status%` -> configured `status.on` / `status.off`
  - `%just4usettings_mode%` -> player's active menu mode

## Building on GitHub
1. Upload the contents of this archive to a GitHub repository.
2. GitHub Actions (`.github/workflows/build.yml`) will automatically build the JAR using Java 21 & Maven (`mvn -B clean package`).
3. Download the compiled `Just4USettings-1.0.0.jar` from the **Actions** tab artifacts.

## Tierlist Integration Notes
`d3faultTIERLIST` uses global config flags by default. The 4 Tierlist toggles in `config.yml` manage inverted mute permissions:
- `d3faulttierlist.hide.tag`
- `d3faulttierlist.hide.progress`
- `d3faulttierlist.hide.broadcast`
- `d3faulttierlist.hide.sounds`
And expose `%just4usettings_tier_tag%`, `%just4usettings_tier_progress_bar%`, `%just4usettings_tier_up_broadcasts%`, and `%just4usettings_tier_sounds_music%` via PlaceholderAPI.
