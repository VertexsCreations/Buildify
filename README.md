# Buildify

A Paper plugin (Minecraft 1.21.11, Java 21) for economy servers where many players
don't want to build. Players sell their builds as blueprints, buyers preview them
(and can test farms), collect the materials and paste them layer by layer.

> **Status: first draft.** This code was written without being compiled or run
> (no internet in the sandbox it was written in). Expect a few compile errors or
> small bugs to fix on the first build. See "First build" below.

## How it works

1. `/buildify tool` gives the wand. Left click = corner 1, right click = corner 2.
   A Create-style outline box (block displays) shows the area, with its size on top. When the second corner is set the tool breaks
   (with the item-break sound).
2. *(Optional, for farms)* `/buildify measure start` while looking at the container where
   the farm's items end up. After the test time (10 min by default, `/buildify measure stop`
   ends it early, minimum 1 min) Buildify works out items per hour.
3. `/buildify sell <price> <category> [name]` scans the selection, saves it and lists it in the shop.
   The latest measured rates are attached to the listing.
4. `/buildify shop` opens the shop. Clicking a build shows **Cancel / Buy / Preview**.
   Buying works without previewing. Farm listings show "Produces (seller-tested)" with
   items per hour.
5. **Preview**: the player goes to a void world with a white platform in **Adventure mode**:
   they can't place or break blocks, their inventory and XP are empty, they can't be hurt,
   and they are hidden from the tab list. They can use levers, buttons, hoppers and chests, so
   they can test the farm. The farm's items per hour are shown on a floating text next to the
   red **EXIT** portal. Walk into the portal to leave. If they go too far or fall off, they are
   sent back to the platform.
   On exit, the real inventory, XP, gamemode and location come back. Anything picked up in
   the preview is wiped. All of this is saved to disk first, so a crash can't lose items.
6. **Buying** gives a one-use **blueprint** (paper item).
   - Hold it and look at the ground: an outline box shows where the build will go
     (green = free space, red = blocks in the way, with a message in the action bar).
   - **Shift + right click**: materials screen (red/green checklist). Left click a material
     to deposit it from your inventory, right click to take a stack back, or use
     "Deposit everything possible".
   - **Right click** (or the green button in the materials screen): build. Needs every
     material deposited and a free box. The blueprint is used up and the build rises
     layer by layer. Redstone parts are placed again with block updates at the end so
     farms start correctly.

## How farm rates are measured

Buildify counts the items that enter the container you pointed at, but only items moved by
hoppers, droppers and hopper pickups of dropped items. Items a player puts in by hand are
not counted. Then it converts to items per hour. It is still labelled "seller-tested",
because a determined seller could fake a number (for example by dropping items on a hopper).
Mob farms need to be loaded the whole time, so stay near the farm during a measurement.

## Build the jar

### Option A: GitHub (no setup)
1. Create a repository and upload everything in this folder (including the hidden `.github` folder).
2. Open the **Actions** tab. The workflow "Build Buildify" runs on every push.
3. Open the finished run and download the **Buildify** artifact (it contains the jar).

### Option B: locally
Install JDK 21 and Gradle 8.x, then run `gradle build`.
The jar is in `build/libs/`.

### First build
If the build fails, the error list tells you the file and line. The spots most likely to
need a small fix (API names I could not check against 1.21.11):
- `Player#unlistPlayer` / `listPlayer` in `PreviewManager`
- `Block#isReplaceable` in `PasteManager`
- Anything about `Sound` or `Particle` names (I used string sound ids and `Particle.DUST`)

### Updating from 0.1.0
Old listings keep working (paper icon, "other" category). Delete `plugins/Buildify/config.yml`
to get the new options; without it the default categories are used anyway.

## Install

- Paper 1.21.11
- **Vault + an economy plugin** (needed to buy and sell)
- Multiverse-Core is optional. Set `preview.world` in `config.yml` to a void world you
  made with Multiverse, or leave it: Buildify creates a void world with that name.
  Mobs are allowed to spawn there by default so mob farms can be tested
  (`preview.allow-mob-spawning`).

## Commands and permissions (LuckPerms ready)

Every command has its own permission node, so you can control them with LuckPerms
(or any permission plugin).

| Command | Permission |
|---|---|
| `/buildify` (help), `exit`, `cancel` | `buildify.use` |
| `/buildify tool` | `buildify.tool` |
| `/buildify sell <price> <category> [name]` | `buildify.sell` |
| `/buildify icon <id>`, `/buildify category <id> <category>` (own listings), Remove button on own listings | `buildify.edit.own` |
| `/buildify shop` | `buildify.shop` |
| Buying (shop button, `/buildify buy`) | `buildify.buy` |
| Previewing | `buildify.preview` |
| `/buildify measure ...` | `buildify.measure` |
| Using blueprint items (materials screen, building) | `buildify.paste` |
| `/buildify admin reload` | `buildify.admin.reload` |
| `/buildify admin remove <id>`, Remove button on any listing | `buildify.admin.remove` |
| Edit other players' listings | `buildify.edit.others` |
| Use other commands while previewing | `buildify.bypass.preview-commands` |

**Groups of nodes**
- `buildify.player`: all normal player nodes. **Granted to everyone by default.**
- `buildify.admin`: all admin nodes. Operators only by default.
- `buildify.*`: everything.

**LuckPerms examples**
```
# nobody can sell by default, only the "builder" group can
/lp group default permission set buildify.sell false
/lp group builder permission set buildify.sell true

# opt-in setup: take everything away, then give back what you want
/lp group default permission set buildify.player false
/lp group default permission set buildify.use true
/lp group default permission set buildify.shop true
/lp group default permission set buildify.buy true
/lp group default permission set buildify.preview true

# moderators
/lp group mod permission set buildify.admin true
```
Keep LuckPerms' `apply-bukkit-child-permissions` on (it is by default) so the group nodes work.

## Config

See `src/main/resources/config.yml`: max build size, blocks per tick, tax percent,
unlimited sales on/off, preview world and distances, measurement time, categories,
outline look (`outline.fill`, `outline.thickness`).

## Decisions I made for you (change them if you disagree)

- A listing can be sold many times (`shop.unlimited-sales: true`). Each sale gives one
  single-use blueprint.
- Materials are **consumed** when the build is pasted.
- Deposited materials are stored on the server under the blueprint's id. If the
  blueprint item is destroyed, its deposits are lost.
- The build keeps its original orientation (no rotation yet).

## Known limits

- Chest and other container **contents are not saved** (stops people selling items
  through chests). Signs keep their text. Banners, skulls, etc. keep only the block.
  Because of this, farms that need items inside dispensers/droppers or a filled
  chest to run won't work in a preview until the tester adds items, which they can't
  (their inventory is empty). Farms that run on their own (crops, mob spawners with
  hoppers, etc.) are the ones that preview well.
- Protection plugins are checked in a simple way: Buildify fires a test block-break
  event at a few points of the area (`paste.protection-check`). There is no native
  WorldGuard hook.
- Paste jobs run on the main thread with a per-tick budget. On shutdown, unfinished
  pastes are completed instantly.
- After a hard server crash, leftover preview blocks are cleaned on the next start.

## Ideas for later
Rotation by facing direction, undo for a paste, seller earnings history, a messages.yml,
a native WorldGuard hook, listing icons and categories, saving container contents
for farms that need starter items.
