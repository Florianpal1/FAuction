<div align="center">

<img width="860" src=".github/assets/banner.png" alt="FAuction, auction house for Minecraft servers">

Browse, sell, search and manage auctions from fully configurable in-game menus. Players only need `/ah`.

[![Release](https://img.shields.io/github/v/release/Florianpal1/FAuction?style=flat&color=b8752a&labelColor=3b2314&label=release)](https://github.com/Florianpal1/FAuction/releases/latest)
[![Modrinth](https://img.shields.io/modrinth/dt/fauction?style=flat&color=b8752a&labelColor=3b2314&logo=modrinth&logoColor=white&label=modrinth)](https://modrinth.com/plugin/fauction)
[![Servers](https://img.shields.io/bstats/servers/24018?style=flat&color=b8752a&labelColor=3b2314&label=servers)](https://bstats.org/plugin/bukkit/FAuction/24018)
[![Java 21](https://img.shields.io/badge/Java-21+-b8752a?style=flat&labelColor=3b2314)](#installation)
[![License](https://img.shields.io/github/license/Florianpal1/FAuction?style=flat&color=b8752a&labelColor=3b2314)](LICENCE)

<a href="https://github.com/Florianpal1/FAuction/releases/latest"><img height="58" src=".github/assets/download.png" alt="Download the latest release"></a>

[Wiki](https://github.com/Florianpal1/FAuction/wiki) | [Discord](https://discord.com/invite/dEvR34ZzYQ) | [Installation](#installation) | [Commands](#commands) | [Permissions](#permissions) | [Configuration](#configuration) | [Developer API](#developer-api)

</div>

## Features

| For players | For server owners |
|---|---|
| Fixed-price sales and bids | Money, experience points or experience levels as currency |
| Filter by category, sort by date or price | SQLite, MySQL, MariaDB or PostgreSQL |
| Search by material | Minimum and maximum prices, also for the content of shulker boxes |
| Confirmation before every purchase | Listing limits per rank and an item blacklist |
| Expired items wait in an inbox | Protection against packet spam and duplication |
| Own listings and purchase history | Commands that run when an item is bought |
| English, French, Russian and Simplified Chinese | Every menu, text and command name can be changed |

What happens to an item after `/ah sell` or `/ah bid`:

```mermaid
flowchart LR
    S["/ah sell"] --> A[Auction]
    A -- bought --> P[Buyer gets the item,<br>seller gets the money]
    A -- time is over --> E["Inbox: /ah expire"]
    B["/ah bid"] --> G[Bidding]
    G -- time is over,<br>no bids --> E
    G -- time is over --> W[Highest bidder gets<br>the item, seller gets<br>the money]
    G -- outbid --> R[Previous bidder<br>is refunded]
```

## Installation

| Part | Needs |
|---|---|
| Server | [Paper](https://papermc.io/) or a fork, 1.16.5+. Folia is supported |
| Java | 21 or newer |
| Optional | [Vault](https://github.com/MilkBowl/VaultAPI) for money, [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) for placeholders, [LuckPerms](https://luckperms.net/) for limits per rank |

1. Download the JAR from the [releases](https://github.com/Florianpal1/FAuction/releases/latest), [Modrinth](https://modrinth.com/plugin/fauction), [Hangar](https://hangar.papermc.io/Florianpal/FAuction) or [SpigotMC](https://www.spigotmc.org/resources/fauction-auction-plugin-with-bungeecord-support.108552/)
2. Put it in the `plugins/` folder and start the server
3. Edit the files in `plugins/FAuction/`
4. Run `/ah admin reload` or restart the server

## Commands

`/hdv` works like `/ah`. All names here are defaults, you can [rename them](#command-names-and-aliases).

| Command | Description |
|---|---|
| `/ah` | Open the default menu (configurable) |
| `/ah list` | Open the auction house |
| `/ah sell <price>` | Sell the item in your main hand |
| `/ah search <material>` | Search by material, e.g. `DIAMOND_SWORD` |
| `/ah expire` | Collect your expired items |
| `/ah bid <start price>` | Put the item in your main hand up for bidding |
| `/ah bid list` | Open the bids |
| `/ah bid cancel <id>` | Cancel your bid while nobody has bid on it yet |
| `/ah help [query]` | Show the help, optionally for one command |

<details>
<summary>Admin commands</summary>

| Command | Description |
|---|---|
| `/ah admin reload` | Reload all configuration files |
| `/ah admin purge all` | Purge all auctions, expired items and history |
| `/ah admin purge auction` | Purge all active auctions |
| `/ah admin purge expire` | Purge all expired items |
| `/ah admin purge historic` | Purge the transaction history |
| `/ah admin purge bid` | Purge all active bids, the bidders are refunded |
| `/ah admin transfertToPaper` | Migrate the items in the database to Paper serialization |
| `/ah admin transfertToBukkit` | Migrate the items in the database to Bukkit serialization |
| `/ah admin migrate <version>` | Run the data migration for a version (tab-completes the versions it knows) |
| `/ah admin import list\|run\|status\|cancel` | [Import the data of another plugin](#importing-data-from-another-plugin) |

</details>

## Permissions

| Permission | Allows | Default |
|---|---|---|
| `fauction.user` | Everything below up to `fauction.bid` | everyone |
| `fauction.list` | Open the auction house | everyone |
| `fauction.sell` | Sell items | everyone |
| `fauction.expire` | View expired items | everyone |
| `fauction.search` | Search by material | everyone |
| `fauction.bid` | Start bids and bid on items | everyone |
| `fauction.bypass.spam` | Ignore the anti-spam protection | op |
| `fauction.mod.cancel` | Cancel the auction of another player | op |
| `fauction.mod.bid.cancel` | Cancel the bid of another player. The item goes back to its seller, the bidder is refunded | op |

<details>
<summary>Admin permissions</summary>

| Permission | Allows | Default |
|---|---|---|
| `fauction.admin` | All of these | op |
| `fauction.admin.reload` | Reload the configuration | op |
| `fauction.admin.purge.all` | Purge all data | op |
| `fauction.admin.purge.auction` | Purge active auctions | op |
| `fauction.admin.purge.expire` | Purge expired items | op |
| `fauction.admin.purge.hictoric` | Purge the transaction history (spelled like this in the plugin) | op |
| `fauction.admin.purge.bid` | Purge active bids | op |
| `fauction.admin.transfertBddToPaper` | Migrate the database serialization | op |
| `fauction.admin.migrate` | Run version migrations | op |
| `fauction.admin.import` | Import the data of another plugin | op |

</details>

## Configuration

All files are created in `plugins/FAuction/` on the first start.

| File | Contains |
|---|---|
| `config.yml` | Currency, prices, limits, expiration, bids, command names |
| `database.yml` | Database type and login |
| `categories.yml` | Material groups for the filter |
| `sort.yml` | Sort options |
| `gui/*.yml` | Every menu |
| `lang_<code>.yml` | Texts |

### Main configuration (config.yml)

<details>
<summary>The whole file with comments</summary>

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
  time: 3600                       # In seconds, reserved, currently unused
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

</details>

### Bids

`/ah bid <start price>` puts the item in your main hand up for bidding for `bid.expiration.time` seconds. Other players open `/ah bid list`, or the `bidGui` button of any menu, and raise the price by at least `bid.minIncrement`. The highest bidder gets the item in their inventory, or in their expired items if they are offline or have no space, and the seller is paid.

- Money is taken when a player bids and given back as soon as someone outbids them, so the winner can always pay
- A bid can only be cancelled while nobody has bid on it. Moderators with `fauction.mod.bid.cancel` can always cancel, the current bidder is refunded
- Limits are separate from auctions: `bid.limitations`, or the LuckPerms meta `maxBids`

> [!WARNING]
> `bid.feature-flipping.item-expiration: false` is meant for maintenance only. No bid ends while it is off, so items and money stay locked. The console says so at every start.

### Command names and aliases

The first name in a list is the main one, shown in `/ah help` and error messages. The others are aliases.

```yaml
commands:
  root: ["marche", "ah", "hdv"]    # /marche, /ah and /hdv all open the auction house
  sell: ["vendre", "sell"]         # /marche vendre 10 and /marche sell 10 both sell
  admin: ["gestion"]               # /marche gestion reload
```

New names need a **server restart**, `/ah admin reload` is not enough. Permissions stay the same.

<details>
<summary>Rules for names</summary>

- A name is one word, without any of `| < > [ ] { } : / \ $ " '`, and is lowercased.
- An unusable name is ignored, and two subcommands with the same name send the whole section back to the defaults. The plugin starts either way and the console says exactly what was refused.
- Leaving the section or a key out keeps the original names.
- If another plugin already owns the name, `/fauction:<name>` always reaches FAuction.

</details>

### Database (database.yml)

SQLite works without setup. For MySQL, MariaDB or PostgreSQL (with HikariCP connection pooling):

```yaml
database:
  type: MySQL                      # SQLite, MySQL, MariaDB, PostgreSQL
  url: "jdbc:mysql://localhost:3306/fauction"
  user: "minecraft"
  password: "s3cret"
  maximumPoolSize: 10
```

The default is `type: SQLite` with `url: "jdbc:sqlite:plugins/FAuction/database.db"`.

### Categories and sorting

<details>
<summary>categories.yml</summary>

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
  # ... add your own categories with individual materials
```

Use the groups `WEAPONS`, `ARMOR`, `TOOLS`, `BLOCKS`, `FOOD`, `POTIONS`, `MISC`, `CUSTOM` and `ALL`, or single materials such as `DIAMOND_SWORD` and `OAK_LOG`.

</details>

<details>
<summary>sort.yml</summary>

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

</details>

### Menus

Size, slots, icons, head textures, titles, texts and page buttons of every menu can be changed in `plugins/FAuction/gui/`:

| File | Menu |
|---|---|
| `auction.yml` | Auction house |
| `auctionConfirm.yml` | Purchase confirmation |
| `expire.yml` | Expired items |
| `historic.yml` | Transaction history |
| `playerView.yml` | Own listings |
| `bid.yml` | Bids |
| `bidConfirm.yml` | Bid confirmation |
| `menus/main.yml` | Custom main menu, with `defaultGui: MENU:main` |

A block with `utility: bidGui` opens the bids from any menu. Only players with `fauction.bid` see it.

<details>
<summary>Placeholders for menu texts</summary>

| Placeholder | Value |
|---|---|
| `{ItemName}` | Item name |
| `{OwnerName}` | Seller |
| `{Price}` | Price |
| `{ExpireTime}` | Expiration date |
| `{RemainingTime}` | Time left |
| `{Page}` / `{TotalPage}` | Current page and number of pages |
| `{TotalSale}` | Number of active listings |
| `{categoryDisplayName}` | Current category |
| `{sortDisplayName}` | Current sorting |
| `{lore}` | Original item lore |
| `{StartPrice}` / `{CurrentBid}` / `{CurrentBidder}` | Bids only: start price, current bid and its bidder (`-` if none) |

The `%` signs in the name of a renamed item are neutralised, so it can never be expanded as a PlaceholderAPI placeholder.

</details>

### Languages

Choose `en`, `fr`, `ru` or `zhcn` with the `lang` key, or add your own `lang_<code>.yml`. Texts you have not translated fall back to English.

Language files update themselves: new keys are added, old ones removed, and your own texts are kept. Leave the `version` key alone, the plugin manages it. The first update of an older file leaves a `lang_<code>.yml.bak` copy next to it.

## Importing data from another plugin

`/ah admin import` brings items on sale, items waiting to be collected, the sales history and money owed to players into FAuction. An import can be repeated after a crash or a fix without duplicating anything, and `--dry-run` shows first what would be imported.

It works with **Auction-House** (ElaineQheart) and **NexusAuctionHouse**, and needs MySQL, MariaDB or PostgreSQL, not SQLite. The steps are in the [wiki](https://github.com/Florianpal1/FAuction/wiki/Importing-Data). Other plugins can add their own module with the [Importer API](https://github.com/Florianpal1/FAuction/wiki/Importer-API).

## Integrations

| Plugin | What it adds |
|---|---|
| Vault | Any economy that supports Vault, such as EssentialsX Economy or CMI, with `currencyUse: VAULT` |
| LuckPerms | Limits per rank with the meta values `maxAuctions` and `maxBids`, after setting `limitations-use-meta-luckperms: true`. Example: `/lp group vip meta set maxBids 10` |
| PlaceholderAPI | `%fauction_auction_number%`, `%fauction_expire_number%` and `%fauction_historic_number%`: the player's active listings, expired items and history entries |

## Developer API

```java
FAuction api = FAuction.getApi();

@EventHandler
public void onAuctionBuy(AuctionBuyEvent event) {
    Player buyer = event.getPlayer();
    getLogger().info(buyer.getName() + " purchased an item from the auction house!");
}
```

<details>
<summary>All events</summary>

| Event | Fired when | Data |
|---|---|---|
| `AuctionAddEvent` | A player lists a new item | Player, ItemStack, price |
| `AuctionBuyEvent` | A player buys an auction | Player, auction |
| `AuctionCancelEvent` | A player cancels their own listing | Player, auction |
| `ExpireAddEvent` | An auction expires and moves to the inbox | Expired item |
| `ExpireRemoveEvent` | A player collects an expired item | Expired item |
| `CacheReloadEvent` | The auction cache is refreshed | Updated auctions |
| `CacheHistoricReloadEvent` | The history cache is refreshed | Updated history |
| `BidAddEvent` | A player puts an item up for bidding | Player, ItemStack, start price |
| `BidPlaceEvent` | A player places a bid | Player, bid, amount |
| `BidCancelEvent` | A bid is cancelled by its seller or a moderator | Player, bid, reason |
| `BidWonEvent` | A bid ends with a winner | Winner, bid |
| `CacheBidReloadEvent` | The bids cache is refreshed | Bids by seller |
| `ImportStartEvent` | An import is about to start (cancellable) | Module id, types, dry run |
| `ImportFinishEvent` | An import finished (usually async) | `ImportReport` |

</details>

FAuction is published on GitHub Packages:

```xml
<repository>
    <id>github</id>
    <url>https://maven.pkg.github.com/florianpal1/fauction</url>
</repository>

<dependency>
    <groupId>fr.florianpal</groupId>
    <artifactId>fauction</artifactId>
    <version>2.5.1</version>
    <scope>provided</scope>
</dependency>
```

## Building from source

With Java 21+ and Maven 3.8+:

```bash
git clone https://github.com/Florianpal1/FAuction.git
cd FAuction
mvn clean package
```

The JAR is then in `target/`. [CONTRIBUTING.md](CONTRIBUTING.md) explains how to help, and security problems go through [SECURITY.md](SECURITY.md).

<div align="center">

[![Servers and players over time](https://bstats.org/signatures/bukkit/FAuction.svg)](https://bstats.org/plugin/bukkit/FAuction/24018)

<sub>

[GNU GPL v3.0](LICENCE) | [Report a bug](https://github.com/Florianpal1/FAuction/issues) | [Discussions](https://github.com/Florianpal1/FAuction/discussions)

</sub></div>
