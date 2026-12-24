package nl.mpcjanssen.simpletask

import android.content.Context
import android.content.SharedPreferences
import android.util.Log

import java.util.UUID

/**
 * App-private store for complete filter-query definitions that are handed between components of
 * this app via Intent extras (see [Query.saveInIntentTrusted] and [Query.initFromIntent]).
 *
 * Filters can carry a Lua script that runs when the filter is applied. Internal handoffs of such
 * queries go through this store: the component stores the full definition here and passes only an
 * opaque id in the Intent, which [Query.initFromIntent] resolves back to it — so scripts survive
 * launcher shortcuts, widget configuration and the filter-editor handoff unchanged.
 *
 * Query store ids with no stored entry, fall back to an empty query; Intents without an id keep
 * their other filter settings but any script fields they carry are dropped (the filter then runs
 * without its Lua part).
 *
 * Storage is app-private SharedPreferences; the store is capped to [MAX_ENTRIES] entries with
 * oldest-first eviction so that frequently refreshed widget intents cannot grow it unbounded.
 */
object InternalQueryStore {
    private const val TAG = "InternalQueryStore"
    private const val PREFS_NAME = "internal_query_store"

    /** Key under which the insertion-ordered list of stored ids is kept. */
    private const val KEY_ORDER = "__order"

    private const val MAX_ENTRIES = 64

    /**
     * Store [queryJson] (the serialized, script-inclusive query definition produced by
     * [Query.saveInJSON]) and return the opaque id to put into an Intent.
     */
    fun store(context: Context, queryJson: String): String {
        val id = UUID.randomUUID().toString()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val order = getOrder(prefs).toMutableList()
        order.add(id)
        while (order.size > MAX_ENTRIES) {
            val evicted = order.removeAt(0)
            prefs.edit().remove(evicted).apply()
        }

        prefs.edit()
            .putString(id, queryJson)
            .putString(KEY_ORDER, order.joinToString(","))
            .apply()

        Log.d(TAG, "Stored internal query definition")
        return id
    }

    /**
     * Return the stored query definition for [id], or null if no such (trusted) definition exists.
     */
    fun get(context: Context, id: String): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(id, null)
        if (json == null) {
            Log.w(TAG, "Unknown internal query id presented")
        }
        return json
    }

    private fun getOrder(prefs: SharedPreferences): List<String> {
        return prefs.getString(KEY_ORDER, "")
            ?.split(",")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }
}
