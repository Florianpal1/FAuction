<p align="center">
  <h1 align="center">FAuction</h1>
  <p align="center">
    A fully GUI-driven auction house plugin for Minecraft Paper servers.
    <br />
    Browse, sell, search, and manage auctions — all from intuitive in-game menus.
    <br /><br />
    <a href="https://github.com/Florianpal1/FAuction/releases/latest"><img alt="Latest Release" src="https://img.shields.io/github/v/release/Florianpal1/FAuction?style=flat-square&label=latest"></a>
    <a href="https://github.com/Florianpal1/FAuction/blob/master/LICENCE"><img alt="License" src="https://img.shields.io/github/license/Florianpal1/FAuction?style=flat-square"></a>
    <a href="https://bstats.org/plugin/bukkit/FAuction/24018"><img alt="bStats" src="https://img.shields.io/bstats/servers/24018?style=flat-square&label=servers"></a>
    <br />
    <a href="https://github.com/Florianpal1/FAuction/wiki">Wiki</a>
    · <a href="https://github.com/Florianpal1/FAuction/issues">Report a Bug</a>
    · <a href="https://github.com/Florianpal1/FAuction/discussions">Discussions</a>
  </p>
</p>

[![bStats](https://bstats.org/signatures/bukkit/FAuction.svg)](https://bstats.org/plugin/bukkit/FAuction)
---

## Table of Contents

- [Features](#features)
- [Requirements](#requirements)
- [Installation](#installation)
- [Commands](#commands)
- [Permissions](#permissions)
- [Configuration](#configuration)
  - [Main Configuration](#main-configuration-configyml)
  - [Bids](#bids)
  - [Command names and aliases](#command-names-and-aliases)
  - [Database](#database-databaseyml)
  - [Categories](#categories-categoriesyml)
  - [Sorting](#sorting-sortyml)
  - [GUI Customization](#gui-customization)
  - [Languages](#languages)
- [Importing data from another plugin](#importing-data-from-another-plugin)
- [Integrations](#integrations)
  - [Vault](#vault)
  - [PlaceholderAPI](#placeholderapi)
  - [LuckPerms](#luckperms)
- [Developer API](#developer-api)
  - [Custom Events](#custom-events)
  - [Maven Dependency](#maven-dependency)
- [Building from Source](#building-from-source)
- [Support](#support)
- [License](#license)

---

## Features

- **100% GUI-based** — every interaction happens through fully configurable chest menus; no complex command trees to memorize.
- **Single command entry point** — `/ah` (or `/hdv`) opens the auction house; subcommands handle selling, searching, and administration.
- **Multiple currency modes** — pay with Vault economy, player experience points, or experience levels.
- **Robust database support** — SQLite out of the box, with MySQL, MariaDB, and PostgreSQL for production setups (powered by HikariCP connection pooling).
- **Category filtering** — browse auctions by material groups: weapons, tools, armor, blocks, food, potions, ores, shulker boxes, and more.
- **Flexible sorting** — sort listings by date (newest/oldest) or by price (lowest/highest).
- **Search by material** — quickly find auctions for a specific item type.
- **Auction expiration** — items automatically expire after a configurable duration and move to a collection inbox.
- **Purchase confirmation** — a dedicated confirmation GUI prevents accidental purchases.
- **Bids (`/ah bid`)** — put an item up for bidding: players raise the price from a dedicated GUI until the end date, the highest bidder wins. Each bid is escrowed (debited when placed, refunded when outbid) and the seller is paid once the item is delivered.
- **Transaction history** — players can review past purchases.
- **Player view** — see only your own active listings at a glance.
- **Price controls** — enforce per-item minimum and maximum prices, including content-aware pricing for shulker boxes.
- **Listing limits** — cap the number of active auctions per player, configurable by rank or LuckPerms meta.
- **Item blacklist** — prevent specific materials from being sold.
- **Anti-spam protection** — built-in packet spam guard to prevent GUI abuse.
- **Duplication protection** — optional hashcode-based control to prevent item duplication exploits.
- **Custom commands on purchase** — execute server commands when an item is bought.
- **Cached data** — background scheduled tasks keep auction data cached for fast GUI rendering.
- **Multi-language** — ships with English, French, Russian, and Simplified Chinese translations; easily add your own.
- **PlaceholderAPI support** — expose auction stats as placeholders for scoreboards, tab lists, etc.
- **bStats metrics** — anonymous usage statistics for plugin insights.

---

## Requirements

| Requirement   | Version       |
|---------------|---------------|
| Minecraft     | 1.16.5+       |
| Server        | [Paper](https://papermc.io/) (or forks) |
| Java          | 21 or newer   |

**Optional dependencies:**

| Plugin                                                        | Purpose                             |
|---------------------------------------------------------------|-------------------------------------|
| [Vault](https://github.com/MilkBowl/VaultAPI)                | Economy integration (Vault currency mode) |
| [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) | In-game placeholders               |
| [LuckPerms](https://luckperms.net/)                           | Per-rank auction limits via meta    |

---

## Installation

1. Download the latest JAR from the [Releases page](https://github.com/Florianpal1/FAuction/releases/latest).
2. Place `fauction-x.x.x.jar` in your server's `plugins/` folder.
3. Start (or restart) the server to generate default configuration files.
4. Edit the configuration files in `plugins/FAuction/` to your liking (see [Configuration](#configuration)).
5. Run `/ah admin reload` in-game or restart the server to apply changes.

---

## Commands

All commands use the `/ah` alias (or `/hdv`). Every name below is a default: the `commands:` section
of `config.yml` renames them and gives them as many aliases as you want — see
[Command names and aliases](#command-names-and-aliases).

### Player Commands

| Command                | Description                                          |
|------------------------|------------------------------------------------------|
| `/ah`                  | Open the default auction GUI (configurable)          |
| `/ah list`             | Open the auction house browser                       |
| `/ah sell <price>`     | Sell the item in your main hand at the given price   |
| `/ah search <material>`| Search auctions by item material (e.g. `DIAMOND_SWORD`) |
| `/ah expire`           | View and collect your expired items                  |
| `/ah help [query]`     | Show the command help menu, optionally for one command |
| `/ah bid <start price>`| Put the item in your main hand up for bidding         |
| `/ah bid list`         | Open the bids browser                                |
| `/ah bid cancel <id>`  | Cancel your bid while nobody has bid on it yet       |

### Admin Commands

| Command                         | Description                              |
|---------------------------------|------------------------------------------|
| `/ah admin reload`              | Reload all configuration files           |
| `/ah admin purge all`           | Purge all auctions, expired items, and history |
| `/ah admin purge auction`       | Purge all active auctions                |
| `/ah admin purge expire`        | Purge all expired items                  |
| `/ah admin purge historic`      | Purge all transaction history            |
| `/ah admin purge bid`           | Purge all active bids (the bidders are refunded) |
| `/ah admin transfertToPaper`    | Migrate database items to Paper serialization |
| `/ah admin transfertToBukkit`   | Migrate database items to Bukkit serialization |
| `/ah admin migrate <version>`   | Run data migration for a specific version (tab-completes the versions it knows) |
| `/ah admin import list\|run\|status\|cancel` | Import the data of another auction house plugin, see [Importing data](#importing-data-from-another-plugin) |

---

## Permissions

### Player Permissions

| Permission         | Description                  | Default |
|--------------------|------------------------------|---------|
| `fauction.user`    | Parent — grants all children | `true`  |
| `fauction.list`    | Open the auction GUI         | `true`  |
| `fauction.sell`    | Sell items on the auction    | `true`  |
| `fauction.expire`  | View expired items           | `true`  |
| `fauction.search`  | Search auctions by material  | `true`  |
| `fauction.bid`     | Start bids and bid on items  | `true`  |
| `fauction.bypass.spam` | Ignore the anti-spam protection | `op` |

### Moderator Permissions

| Permission            | Description                          | Default |
|-----------------------|--------------------------------------|---------|
| `fauction.mod.cancel` | Cancel the auction of another player | `op`    |
| `fauction.mod.bid.cancel` | Cancel the bid of another player (the item goes back to its seller, the bidder is refunded) | `op` |

### Admin Permissions

| Permission                          | Description                          | Default |
|-------------------------------------|--------------------------------------|---------|
| `fauction.admin`                    | Parent — grants all children         | `op`    |
| `fauction.admin.reload`             | Reload plugin configuration          | `op`    |
| `fauction.admin.purge.all`          | Purge all data                       | `op`    |
| `fauction.admin.purge.auction`      | Purge active auctions                | `op`    |
| `fauction.admin.purge.expire`       | Purge expired items                  | `op`    |
| `fauction.admin.purge.hictoric`     | Purge transaction history            | `op`    |
| `fauction.admin.purge.bid`          | Purge active bids                    | `op`    |
| `fauction.admin.transfertBddToPaper`| Migrate DB serialization format      | `op`    |
| `fauction.admin.migrate`            | Run version migrations               | `op`    |
| `fauction.admin.import`             | Import the data of another plugin    | `op`    |

---

## Configuration

All configuration files are generated in `plugins/FAuction/` on first startup.

### Main Configuration (`config.yml`)

```yaml
lang: "en"                         # Language file to use (en, fr, ru, zhcn)
currencyUse: VAULT                 # VAULT, EXPERIENCE, or LEVEL

defaultGui: AUCTION                # Default GUI: AUCTION, EXPIRE, HISTORIC, PLAYER, or MENU:<name>

commands:                          # Names and aliases of the commands, see below
  root: ["ah", "hdv"]
  list: ["list"]
  search: ["search"]
  sell: ["sell"]
  expire: ["expire"]
  help: ["help"]
  bid: ["bid"]
  admin: ["admin"]

feature-flipping:
  item-expiration: true            # Enable automatic auction expiration
  cache-update: true               # Enable periodic cache refresh
  money-format: false              # Format currency values with decimal pattern
  duplication-hashcode-control: false  # Extra duplication prevention

update-checker:
  enabled: true                    # Warn the console at startup and on reload when a newer release is published on GitHub

expiration:
  time: 3600                       # Expiration time in seconds (default: 1 hour)
  checkEvery: 72000                # Check interval in ticks (default: 1 hour)

currencyCheck:                     # Delivery of the payments owed to offline sellers
  time: 3600                       # In seconds — reserved, currently unused
  checkEvery: 72000                # Check interval in ticks (default: 1 hour)

cacheUpdate: 72000                 # Cache refresh interval in ticks (default: 1 hour)

limitations-use-meta-luckperms: false  # Use LuckPerms meta for auction limits
limitations:                       # Max active auctions per permission group
  default: 5

min-price-default:                 # Global minimum price per item
  enable: false
  value: 0
max-price-default:                 # Global maximum price per item
  enable: false
  value: 100000000

min-price:                         # Per-material minimum price
  COBBLESTONE: 0.5
max-price:                         # Per-material maximum price
  COBBLESTONE: 5

item-blacklist: []                 # Materials that cannot be auctioned

securityForSpammingPacket: true    # Anti-spam protection, bypassed with fauction.bypass.spam

anti-spam:                         # One budget per action type: "burst" actions in a row,
  messageCooldown: 3000            # then "perSecond" actions per second
  logThreshold: 25                 # Actions blocked in a row before warning the console (0 disables)
  interact:                        # Click on an item in a GUI
    burst: 8
    perSecond: 4
  command:                         # /ah, /ah search
    burst: 6
    perSecond: 2
  transaction:                     # Purchase confirmation, /ah sell
    burst: 4
    perSecond: 2

bid:                               # Bids (/ah bid), see below
  feature-flipping:
    item-expiration: true          # false stops ending the bids: items and escrowed money stay locked
  expiration:
    time: 3600                     # Duration of a bid in seconds (default: 1 hour)
    checkEvery: 72000              # End check interval in ticks (default: 1 hour)
  minIncrement: 1.0                # Minimum amount a new bid adds on top of the current one
  applyDefaultPriceLimits: false   # true: /ah bid also enforces min-price / max-price
  limitations:                     # Max active bids per permission group, separate from "limitations"
    default: 5
```

### Bids

`/ah bid <start price>` puts the item in your main hand up for bidding for `bid.expiration.time`
seconds. Other players open `/ah bid list` (or the `bidGui` button of any menu) and raise the price by
at least `bid.minIncrement`; when the bid ends, the highest bidder receives the item (in their
inventory, or in their expired items if they are offline or their inventory is full) and the seller is
paid. A bid nobody bid on goes back to its seller's expired items.

- **The money is escrowed.** A bidder is debited when bidding and refunded as soon as someone outbids
  them, so the winner can always pay.
- **A bid can be cancelled only while nobody has bid on it**: `/ah bid cancel <id>` or a click in the
  bids menu. A moderator (`fauction.mod.bid.cancel`) can cancel any bid; its current bidder is then
  refunded.
- **The bid limits are separate from the auction limits**: `bid.limitations`, or the LuckPerms meta
  `maxBids` (see [LuckPerms](#luckperms)).
- `bid.feature-flipping.item-expiration: false` is meant for maintenance only: no bid ends while it
  is off, and the console says so at every start.

### Command names and aliases

The `commands:` section of `config.yml` decides the name each command answers to. The **first value
of a list is the main name** — the one `/ah help` and the error messages show — and the next ones are
aliases:

```yaml
commands:
  root: ["marche", "ah", "hdv"]    # /marche, /ah and /hdv all open the auction house
  sell: ["vendre", "sell"]         # /marche vendre 10 and /marche sell 10 both sell
  admin: ["gestion"]               # /marche gestion reload
```

- **Permissions never move.** Renaming `sell` into `vendre` keeps `fauction.sell`: your LuckPerms
  setup is untouched.
- **A change takes effect on the next server start.** The server only takes the commands a plugin
  registers while it is starting, so `/ah admin reload` re-reads the file and tells you a restart is
  needed — it cannot rename a command that is already registered.
- **A name is one word**, without any of `| < > [ ] { } : / \ $ " '`, and is lowercased.
- **A mistake is never fatal.** An unusable name is ignored, and two subcommands claiming the same
  name send the whole section back to the defaults. Either way the plugin starts and the console says
  exactly what was refused.
- Leaving the section out, or leaving a key out, keeps the historical names.
- If another plugin already owns the name you chose, `/fauction:<name>` always reaches FAuction.

### Database (`database.yml`)

FAuction supports **SQLite**, **MySQL**, **MariaDB**, and **PostgreSQL**.

```yaml
database:
  type: SQLite                     # SQLite, MySQL, MariaDB, PostgreSQL
  url: "jdbc:sqlite:plugins/FAuction/database.db"
  user: "root"
  password: ""
  maximumPoolSize: 50              # HikariCP connection pool size
```

**MySQL example:**

```yaml
database:
  type: MySQL
  url: "jdbc:mysql://localhost:3306/fauction"
  user: "minecraft"
  password: "s3cret"
  maximumPoolSize: 10
```

### Categories (`categories.yml`)

Define material groups for the category filter in the auction GUI.

```yaml
categories:
  'default':
    displayName: "All"
    materials:
      - ALL
  'weapons':
    displayName: "Weapons"
    materials:
      - WEAPONS
  'armor':
    displayName: "Armor"
    materials:
      - ARMOR
  'tools':
    displayName: "Tools"
    materials:
      - TOOLS
  'food':
    displayName: "Food & Drinks"
    materials:
      - FOOD
  'blocks':
    displayName: "Building Blocks"
    materials:
      - BLOCKS
  # ... add your own categories with individual materials
```

Categories support both group keywords (`WEAPONS`, `ARMOR`, `TOOLS`, `BLOCKS`, `FOOD`, `POTIONS`, `MISC`, `CUSTOM`, `ALL`) and individual materials (e.g. `DIAMOND_SWORD`, `OAK_LOG`).

### Sorting (`sort.yml`)

Configure available sort options in the auction GUI.

```yaml
sort:
  'DEFAULT':
    displayName: "By date (Newer to Older)"
    type: DATE_NEWER_TO_OLDER
  'DATE_OLDER_TO_NEWER':
    displayName: "By date (Older to Newer)"
    type: DATE_OLDER_TO_NEWER
  'PRICE_LOWER_TO_HIGHER':
    displayName: "By price (Lower to Higher)"
    type: PRICE_LOWER_TO_HIGHER
  'PRICE_HIGHER_TO_LOWER':
    displayName: "By price (Higher to Lower)"
    type: PRICE_HIGHER_TO_LOWER
```

### GUI Customization

Every GUI screen is fully configurable through YAML files in `plugins/FAuction/gui/`:

| File                     | Screen                              |
|--------------------------|-------------------------------------|
| `auction.yml`            | Main auction browser                |
| `auctionConfirm.yml`     | Purchase confirmation dialog        |
| `expire.yml`             | Expired items collection            |
| `historic.yml`           | Transaction history viewer          |
| `playerView.yml`         | Player's own active listings        |
| `bid.yml`                | Bids browser                        |
| `bidConfirm.yml`         | Bid confirmation dialog             |
| `menus/main.yml`         | Custom main menu (when `defaultGui: MENU:main`) |

Each file lets you configure:

- **Layout** — inventory size, slot assignments, and utility types per slot
- **Materials and textures** — icon materials, player head textures
- **Titles and descriptions** — fully customizable with color codes and placeholders
- **Navigation** — previous/next page buttons with replacement items when unavailable

**Available placeholders in GUI descriptions:**

| Placeholder            | Value                          |
|------------------------|--------------------------------|
| `{ItemName}`           | Item display name              |
| `{OwnerName}`          | Seller's player name           |
| `{Price}`              | Listing price                  |
| `{ExpireTime}`         | Expiration date                |
| `{RemainingTime}`      | Time remaining until expiry    |
| `{Page}` / `{TotalPage}` | Current and total page numbers |
| `{TotalSale}`          | Total number of active listings|
| `{categoryDisplayName}`| Current category filter name   |
| `{sortDisplayName}`    | Current sort method name       |
| `{lore}`               | Original item lore             |
| `{StartPrice}` / `{CurrentBid}` / `{CurrentBidder}` | Bids only: start price, current bid and its bidder (`-` if none) |

The name of an item renamed by a player is inserted with its `%` signs neutralised, so it can never
be expanded as a PlaceholderAPI placeholder.

Any menu can open the bids browser with a block of `utility: bidGui` (shown only to players with
`fauction.bid`).

### Languages

FAuction ships with four language files:

- `lang_en.yml` — English
- `lang_fr.yml` — French
- `lang_ru.yml` — Russian
- `lang_zhcn.yml` — Simplified Chinese

Set the active language in `config.yml` with the `lang` key. You can create additional translation files following the same naming pattern (`lang_<code>.yml`).

Language files are versioned and updated automatically, like the other configuration files: new keys are
added, obsolete ones are removed, and any text you have edited is kept. The `version` key at the top is
managed by the plugin — leave it alone. The first time a file from an older version is updated, a
`lang_<code>.yml.bak` copy is left next to it.

A language the plugin does not ship is supported: none of your keys are removed, and the keys you have
not translated fall back to the English texts.

---

## Importing data from another plugin

`/ah admin import` brings the data of another auction house plugin into FAuction: items on sale, items waiting to be collected, sales history and money owed to players. Every row is validated, written in transactional batches and recorded, so an import can be run again (after a crash, a cancellation or a fix) without duplicating anything; `--dry-run` shows what would be imported first.

- **Requires MySQL, MariaDB or PostgreSQL**: the import is refused in SQLite mode.
- Modules included: **Auction-House** (ElaineQheart) and **NexusAuctionHouse**. Other plugins can provide their own through the [Importer API](https://github.com/Florianpal1/FAuction/wiki/Importer-API).

Step-by-step procedure, options and what each module imports: [wiki → Importing Data](https://github.com/Florianpal1/FAuction/wiki/Importing-Data).

---

## Integrations

### Vault

When `currencyUse` is set to `VAULT`, FAuction uses the Vault economy API for all transactions. Any Vault-compatible economy plugin (EssentialsX Economy, CMI, etc.) will work.

### PlaceholderAPI

When [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) is installed, the following placeholders become available:

| Placeholder                   | Returns                                        |
|-------------------------------|-------------------------------------------------|
| `%fauction_auction_number%`   | Number of the player's active auction listings  |
| `%fauction_expire_number%`    | Number of the player's expired items            |
| `%fauction_historic_number%`  | Number of the player's transaction history entries |

### LuckPerms

Enable `limitations-use-meta-luckperms: true` in `config.yml` to control per-player limits through LuckPerms meta values instead of the static config-based approach: `maxAuctions` for the auctions, `maxBids` for the bids (for example `/lp group vip meta set maxBids 10`).

---

## Developer API

FAuction exposes a static API instance and fires custom Bukkit events that other plugins can listen to.

### Accessing the API

```java
FAuction api = FAuction.getApi();
```

### Custom Events

Listen to these events using the standard Bukkit event system:

| Event                      | Fired when...                              | Key data                      |
|----------------------------|--------------------------------------------|-------------------------------|
| `AuctionAddEvent`          | A player lists a new item for sale         | Player, ItemStack, price      |
| `AuctionBuyEvent`          | A player purchases an auction              | Player, auction details       |
| `AuctionCancelEvent`       | A player cancels their own listing         | Player, auction details       |
| `ExpireAddEvent`           | An auction expires and moves to the inbox  | Expired item details          |
| `ExpireRemoveEvent`        | A player collects an expired item          | Expired item details          |
| `CacheReloadEvent`         | The auction cache is refreshed             | Updated auction list          |
| `CacheHistoricReloadEvent` | The history cache is refreshed             | Updated history list          |
| `BidAddEvent`              | A player puts an item up for bidding       | Player, ItemStack, start price |
| `BidPlaceEvent`            | A player places a bid                      | Player, bid, amount           |
| `BidCancelEvent`           | A bid is cancelled by its seller or a moderator | Player, bid, reason      |
| `BidWonEvent`              | A bid ends with a winner                   | Winner, bid                   |
| `CacheBidReloadEvent`      | The bids cache is refreshed                | Bids by seller                |
| `ImportStartEvent`         | An import is about to start (cancellable)  | Module id, types, dry run     |
| `ImportFinishEvent`        | An import finished (usually async)         | `ImportReport`                |

**Example listener:**

```java
@EventHandler
public void onAuctionBuy(AuctionBuyEvent event) {
    Player buyer = event.getPlayer();
    getLogger().info(buyer.getName() + " purchased an item from the auction house!");
}
```

### Maven Dependency

FAuction is published via GitHub Packages:

```xml
<repository>
    <id>github</id>
    <url>https://maven.pkg.github.com/florianpal1/fauction</url>
</repository>
```

```xml
<dependency>
    <groupId>fr.florianpal</groupId>
    <artifactId>fauction</artifactId>
    <version>2.0.0</version>
    <scope>provided</scope>
</dependency>
```

---

## Building from Source

**Prerequisites:** Java 21+, Maven 3.8+

```bash
git clone https://github.com/Florianpal1/FAuction.git
cd FAuction
mvn clean package
```

The compiled JAR will be in `target/fauction-x.x.x.jar`.

---

## Support

- [Wiki](https://github.com/Florianpal1/FAuction/wiki) — detailed documentation and guides
- [Discord](https://discord.com/invite/dEvR34ZzYQ) — community support
- [GitHub Discussions](https://github.com/Florianpal1/FAuction/discussions) — questions and ideas
- [SpigotMC](https://www.spigotmc.org/resources/fauction-auction-plugin-with-bungeecord-support.108552/) — plugin page
- [Hangar](https://hangar.papermc.io/Florianpal/FAuction) — PaperMC distribution
- [Modrinth](https://modrinth.com/plugin/fauction) — alternative download
- [bStats](https://bstats.org/plugin/bukkit/FAuction/24018) — usage statistics

---

## License

FAuction is licensed under the [GNU General Public License v3.0](https://github.com/Florianpal1/FAuction/blob/master/LICENCE).
