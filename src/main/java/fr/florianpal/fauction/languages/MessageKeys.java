package fr.florianpal.fauction.languages;


public enum MessageKeys {
    NO_AUCTION,
    AUCTION_OPEN,
    AUCTION_ADD_SUCCESS,

    BUY_AUCTION_TARGET_SUCCESS,
    REMOVE_AUCTION_SUCCESS,
    BUY_YOUR_ITEM,
    ITEM_AIR,
    SEARCH_AIR,
    NO_HAVE_MONEY,
    BUY_AUCTION_SUCCESS,
    AUCTION_EXPIRE,
    AUCTION_ALREADY_SELL,
    NEGATIVE_PRICE,
    MAX_AUCTION,
    AUCTION_EXPIRE_DROP,
    BUY_AUCTION_CANCELLED,
    MIN_PRICE,

    MAX_PRICE,

    SPAM,

    AUCTION_RELOAD,

    COMMANDS_RESTART_REQUIRED,

    CLEAR_CACHE,

    REMOVE_EXPIRE_SUCCESS,

    ITEM_BLACKLIST,

    TRANSFERT_BDD,

    AUCTION_PURGE,

    MIGRATE,

    IMPORT_SQLITE_REFUSED,
    IMPORT_ALREADY_RUNNING,
    IMPORT_NO_TYPE,
    IMPORT_CANCELLED_BY_EVENT,
    IMPORT_INVALID_OPTIONS,
    IMPORT_CONFIRM,
    IMPORT_NO_CONFIRMATION,
    IMPORT_UNAVAILABLE,
    IMPORT_STARTED,
    IMPORT_LIST_HEADER,
    IMPORT_LIST_ENTRY,
    IMPORT_LIST_EMPTY,
    IMPORT_STATUS,
    IMPORT_STATUS_NONE,
    IMPORT_CANCEL,
    IMPORT_CANCEL_NONE,
    IMPORT_FINISHED,
    IMPORT_REPORT_LINE,
    IMPORT_REPORT_SKIPPED,
    IMPORT_REPORT_FAILURE,
    IMPORT_REPORT_FILE,
    IMPORT_FORCE_WARNING,

    DATABASEERROR,

    BID_ADD_SUCCESS,

    BID_PLACED_SUCCESS,

    BID_TOO_LOW,

    OUTBID_NOTIFICATION,

    BID_WON,

    BID_SOLD,

    BID_ENDED_NO_WINNER,

    BID_YOUR_ITEM,

    BID_ALREADY_YOURS,

    MAX_BID,

    BID_CANCELLED,

    BID_CANCEL_SUCCESS,

    BID_CANCEL_HAS_BIDDER,

    BID_ENDED;

    private static final String PREFIX = "fauction";

    /**
     * The route of the key in the language file. The prefix and the lower-cased name are kept
     * exactly as ACF built them : the four language files are deployed on the servers of the users
     * and their keys depend on it.
     */
    private final String key = PREFIX + "." + this.name().toLowerCase();

    public String getKey() {
        return key;
    }
}
