# WellModificator

WellModificator - Bukkit/Spigot plugin for temporary command access modifiers.

Players activate a modifier item with right click. The plugin opens a confirmation menu, grants the configured permissions, stores the remaining time, and restores active modifiers after reconnect.

## Features

- Custom modifier items: material, name, lore, duration and permissions.
- Confirmation GUI for activation.
- Shift + right click activation without confirmation.
- Real remaining time in the active modifier confirmation menu.
- Permanent modifiers displayed as `Навсегда`.
- Re-activation overwrites the current timer instead of stacking time.

## Commands

```text
/wmod give <player> <modifier> [amount]
/wmod set <player> <modifier> <time|forever>
/wmod clear <player> <modifier>
/wmod status <player> <modifier>
/wmod list
/wmod reload
```

## Requirements

- Java 8+
- Spigot/Paper/Purpur 1.16.5+
- A plugin that provides the target commands, for example EssentialsX or WellUtils.

## Author

amiloxs aka t.me/tgkamiloxs
