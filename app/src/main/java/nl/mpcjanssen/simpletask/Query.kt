package nl.mpcjanssen.simpletask

import android.app.SearchManager
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log

import nl.mpcjanssen.simpletask.task.*
import nl.mpcjanssen.simpletask.util.join
import nl.mpcjanssen.simpletask.util.todayAsString
import org.json.JSONObject
import java.util.*

data class NamedQuery(val name: String, val query: Query) {
    fun saveInPrefs(prefs: SharedPreferences) {
        query.saveInPrefs(prefs)
        prefs.edit().apply { putString(INTENT_TITLE, name) }.apply()
    }

    companion object {
        const val INTENT_TITLE = "TITLE"

        fun initFromPrefs(
            prefs: SharedPreferences, module: String, fallbackTitle: String
        ): NamedQuery {
            val query = Query(prefs, luaModule = module)
            val name = prefs.getString(INTENT_TITLE, null) ?: JSONObject(
                prefs.getString(
                    Query.INTENT_JSON, "{}"
                )!!
            ).optString(INTENT_TITLE, fallbackTitle)

            return NamedQuery(name, query)
        }
    }
}

/**
 * Active applyFilter, has methods for serialization in several formats
 */
data class Query(val luaModule: String) {
    var priorities = ArrayList<Priority>()
    var contexts = ArrayList<String>()
    var projects = ArrayList<String>()
    private var sorts: ArrayList<String>? = ArrayList()
    var projectsNot = false
    var search: String? = null
    var prioritiesNot = false
    var contextsNot = false
    var hideCompleted = false
    var hideFuture = false
    var hideHidden = true
    var hideLists = false
    var hideTags = false
    var hideCreateDate = false
    var createIsThreshold = false
    var useScript: Boolean = false
    var script: String? = null
    var scriptTestTask: String? = null

    constructor(json: JSONObject, luaModule: String) : this(luaModule) {
        initFromJSON(json)
    }

    constructor(intent: Intent, luaModule: String) : this(luaModule) {
        initFromIntent(intent)
    }

    constructor(prefs: SharedPreferences, luaModule: String) : this(luaModule) {
        initFromPrefs(prefs)
    }

    override fun toString(): String {
        return join(sorts, ",")
    }

    val prefill
        get() : String {
            val prefillLists =
                if (!contextsNot && contexts.size == 1 && contexts[0] != "-") "@${contexts[0]}" else ""
            val prefillTags =
                if (!projectsNot && projects.size == 1 && projects[0] != "-") "+${projects[0]}" else ""
            return " $prefillLists $prefillTags".trimEnd()
        }

    fun saveInJSON(json: JSONObject = JSONObject(), includeScripts: Boolean = true): JSONObject {
        return json.apply {
            put(INTENT_CONTEXTS_FILTER, join(contexts, "\n"))
            put(INTENT_CONTEXTS_FILTER_NOT, contextsNot)
            put(INTENT_PROJECTS_FILTER, join(projects, "\n"))
            put(INTENT_PROJECTS_FILTER_NOT, projectsNot)
            put(INTENT_PRIORITIES_FILTER, join(Priority.inCode(priorities), "\n"))
            put(INTENT_PRIORITIES_FILTER_NOT, prioritiesNot)
            put(INTENT_SORT_ORDER, join(sorts, "\n"))
            put(INTENT_HIDE_COMPLETED_FILTER, hideCompleted)
            put(INTENT_HIDE_FUTURE_FILTER, hideFuture)
            put(INTENT_HIDE_LISTS_FILTER, hideLists)
            put(INTENT_HIDE_TAGS_FILTER, hideTags)
            put(INTENT_HIDE_CREATE_DATE_FILTER, hideCreateDate)
            put(INTENT_HIDE_HIDDEN_FILTER, hideHidden)
            put(INTENT_CREATE_AS_THRESHOLD, createIsThreshold)
            if (includeScripts) {
                put(INTENT_SCRIPT_FILTER, script)
                put(INTENT_USE_SCRIPT_FILTER, useScript)
                put(INTENT_SCRIPT_TEST_TASK_FILTER, scriptTestTask)
            }
            put(SearchManager.QUERY, search)
        }
    }

    private fun initFromJSON(json: JSONObject?, allowScripts: Boolean = true): Query {
        if (json == null) {
            return this
        }

        val prios = json.optString(INTENT_PRIORITIES_FILTER)
        val tags = json.optString(INTENT_PROJECTS_FILTER)
        val lists = json.optString(INTENT_CONTEXTS_FILTER)
        val sorts = json.optString(INTENT_SORT_ORDER)

        if (allowScripts) {
            useScript = json.optBoolean(INTENT_USE_SCRIPT_FILTER, false)
            script = json.optString(INTENT_SCRIPT_FILTER)
            scriptTestTask = json.optString(INTENT_SCRIPT_TEST_TASK_FILTER)
        } else {
            // Filter scripts are only ever accepted from trusted internal sources
            // (InternalQueryStore handoff ids, app-private preferences).
            // Anything parsed from an Intent is untrusted: a script would be
            // executed by the unsandboxed Luaj interpreter in Query.applyFilter().
            useScript = false
            script = null
            scriptTestTask = null
        }

        prioritiesNot = json.optBoolean(INTENT_PRIORITIES_FILTER_NOT)
        projectsNot = json.optBoolean(INTENT_PROJECTS_FILTER_NOT)
        contextsNot = json.optBoolean(INTENT_CONTEXTS_FILTER_NOT)

        hideCompleted = json.optBoolean(INTENT_HIDE_COMPLETED_FILTER)
        hideFuture = json.optBoolean(
            INTENT_HIDE_FUTURE_FILTER
        )
        hideLists = json.optBoolean(
            INTENT_HIDE_LISTS_FILTER
        )
        hideTags = json.optBoolean(
            INTENT_HIDE_TAGS_FILTER
        )
        hideCreateDate = json.optBoolean(
            INTENT_HIDE_CREATE_DATE_FILTER
        )
        hideHidden = json.optBoolean(
            INTENT_HIDE_HIDDEN_FILTER
        )

        createIsThreshold = json.optBoolean(
            INTENT_CREATE_AS_THRESHOLD
        )

        search = json.optString(SearchManager.QUERY)

        if (sorts != null && sorts != "") {
            this@Query.sorts = ArrayList(listOf(*sorts.split(INTENT_EXTRA_DELIMITERS.toRegex())
                .dropLastWhile { it.isEmpty() }.toTypedArray()
            )
            )
        }
        if (prios != null && prios != "") {
            priorities = Priority.toPriority(listOf(*prios.split(INTENT_EXTRA_DELIMITERS.toRegex())
                .dropLastWhile { it.isEmpty() }.toTypedArray()
            )
            )
        }
        if (tags != null && tags != "") {
            this.projects = ArrayList(listOf(*tags.split(INTENT_EXTRA_DELIMITERS.toRegex())
                .dropLastWhile { it.isEmpty() }.toTypedArray()
            )
            )
        }
        if (lists != null && lists != "") {
            this.contexts = ArrayList(listOf(*lists.split(INTENT_EXTRA_DELIMITERS.toRegex())
                .dropLastWhile { it.isEmpty() }.toTypedArray()
            )
            )
        }

        return this
    }

    fun hasFilter(): Boolean {
        return contexts.size + projects.size + priorities.size > 0 || !search.isNullOrEmpty() || Interpreter.hasFilterCallback(
            luaModule
        )
    }

    fun getTitle(
        visible: Int,
        total: Int,
        prio: CharSequence,
        tag: CharSequence,
        list: CharSequence,
        search: CharSequence,
        script: CharSequence,
        filterApplied: CharSequence,
        noFilter: CharSequence
    ): String {
        var filterTitle = "" + filterApplied
        if (hasFilter()) {
            filterTitle = "($visible/$total) $filterTitle"
            val activeParts = ArrayList<String>()
            if (priorities.isNotEmpty()) {
                activeParts.add(prio.toString())
            }
            if (projects.isNotEmpty()) {
                activeParts.add(tag.toString())
            }
            if (contexts.isNotEmpty()) {
                activeParts.add(list.toString())
            }
            if (!this.search.isNullOrEmpty()) {
                activeParts.add(search.toString())
            }
            if (useScript && !this.script.isNullOrEmpty()) {
                activeParts.add(script.toString())
            }
            filterTitle = filterTitle + " " + join(activeParts, ",")
        } else {
            filterTitle = "" + noFilter
        }

        return filterTitle
    }

    val proposedName: String
        get() {
            val appliedFilters = ArrayList<String>()
            appliedFilters.addAll(contexts)
            appliedFilters.remove("-")
            appliedFilters.addAll(Priority.inCode(priorities))
            appliedFilters.addAll(projects)
            appliedFilters.remove("-")

            return if (appliedFilters.size == 1) {
                appliedFilters[0]
            } else {
                ""
            }
        }

    fun getSort(defaultSort: Array<String>?): ArrayList<String> {
        var sorts = sorts
        if (sorts == null || sorts.isEmpty() || sorts[0].isEmpty()) {
            // Set a default sort
            sorts = ArrayList<String>()
            if (defaultSort == null) {
                return sorts
            }

            for (type in defaultSort) {
                sorts.add(NORMAL_SORT + SORT_SEPARATOR + type)
            }

        }

        return sorts
    }

    private inline val json: JSONObject get() = this.saveInJSON()

    fun saveInIntent(target: Intent?): Intent? {
        return target?.apply {
            // Never serialize filter scripts into intent extras.
            // Scripted queries must use saveInIntentTrusted() instead.
            putExtra(INTENT_JSON, saveInJSON(JSONObject(), includeScripts = false).toString(2))
            // A stale handoff id would take precedence over the inline JSON on the receiving side.
            removeExtra(Constants.EXTRA_INTERNAL_QUERY_ID)
        }
    }

    /**
     * Save this query for handoff to another component of *this app* via [target].
     *
     * If the query carries a user-configured Lua filter script, the full (script-inclusive)
     * definition is stored in [InternalQueryStore] (app-private storage) and only an opaque,
     * unguessable id is placed into the intent; [initFromIntent] resolves such ids back to the
     * trusted definition. The inline (script-free) JSON extras are still written for components
     * that only need the non-script parts of the query.
     *
     * Script-free queries are handed off via plain inline extras ([saveInIntent]).
     */
    fun saveInIntentTrusted(target: Intent?): Intent? {
        target ?: return null
        saveInIntent(target)
        if (useScript || !script.isNullOrEmpty()) {
            val id = InternalQueryStore.store(TodoApplication.app, saveInJSON().toString())
            target.putExtra(Constants.EXTRA_INTERNAL_QUERY_ID, id)
        }
        return target
    }

    fun saveInPrefs(prefs: SharedPreferences?) {
        prefs?.edit()?.putString(INTENT_JSON, json.toString(2))?.apply()
    }

    fun clear(): Query {
        priorities = ArrayList<Priority>()
        contexts = ArrayList<String>()
        projects = ArrayList<String>()
        projectsNot = false
        search = null
        prioritiesNot = false
        contextsNot = false
        useScript = false

        return this
    }

    fun initInterpreter(code: String?) {
        try {
            Interpreter.clearOnFilter(luaModule)
            Interpreter.evalScript(luaModule, code)
        } catch (e: Exception) {
            Log.d(TAG, "Lua execution failed " + e.message)
        }
    }

    fun applyFilter(items: List<Task>?, showSelected: Boolean): List<Task> {
        val code = if (useScript) script else null
        initInterpreter(code)

        val filter = AndFilter()
        if (items == null) {
            return ArrayList()
        }

        try {
            val today = todayAsString
            return items.filter {
                if (showSelected && TodoApplication.todoList.isSelected(it)) {
                    return@filter true
                }
                if (this.hideCompleted && it.isCompleted()) {
                    return@filter false
                }
                if (this.hideFuture && it.inFuture(today, createIsThreshold)) {
                    return@filter false
                }
                if (this.hideHidden && it.isHidden()) {
                    return@filter false
                }
                if ("" == it.inFileFormat(false).trim { it <= ' ' }) {
                    return@filter false
                }
                if (!filter.apply(it)) {
                    return@filter false
                }
                if (useScript && !Interpreter.onFilterCallback(luaModule, it).first) {
                    return@filter false
                }
                return@filter true
            }
        } catch (e: Exception) {
            Log.d(TAG, "Lua execution failed " + e.message)
        }

        return ArrayList()
    }

    fun setSort(sort: ArrayList<String>) {
        this.sorts = sort
    }

    private inner class AndFilter {
        private val filters = ArrayList<TaskFilter>()

        init {
            filters.clear()
            if (priorities.isNotEmpty()) {
                addFilter(ByPriorityFilter(priorities, prioritiesNot))
            }
            if (contexts.isNotEmpty()) {
                addFilter(ByContextFilter(contexts, contextsNot))
            }
            if (projects.isNotEmpty()) {
                addFilter(ByProjectFilter(projects, projectsNot))
            }
            if (!search.isNullOrEmpty()) {
                addFilter(ByTextFilter(luaModule, search, false))
            }
        }

        fun addFilter(filter: TaskFilter?) {
            if (filter != null) {
                filters.add(filter)
            }
        }

        fun apply(input: Task): Boolean {
            return filters.all { it.apply(input) }
        }
    }

    companion object {
        internal val TAG = Query::class.java.simpleName

        const val NORMAL_SORT = "+"
        const val REVERSED_SORT = "-"
        const val SORT_SEPARATOR = "!"

        // Strings used in intent extras and other_preferences
        //
        // Do NOT modify this without good reason.
        // Changing this will break existing shortcuts and widgets

        const val INTENT_JSON = "JSON"
        const val INTENT_SORT_ORDER = "SORTS"
        const val INTENT_CONTEXTS_FILTER = "CONTEXTS"
        const val INTENT_PROJECTS_FILTER = "PROJECTS"
        const val INTENT_PRIORITIES_FILTER = "PRIORITIES"
        const val INTENT_CONTEXTS_FILTER_NOT = "CONTEXTSnot"
        const val INTENT_PROJECTS_FILTER_NOT = "PROJECTSnot"
        const val INTENT_PRIORITIES_FILTER_NOT = "PRIORITIESnot"

        const val INTENT_HIDE_COMPLETED_FILTER = "HIDECOMPLETED"
        const val INTENT_HIDE_FUTURE_FILTER = "HIDEFUTURE"
        const val INTENT_HIDE_LISTS_FILTER = "HIDELISTS"
        const val INTENT_HIDE_TAGS_FILTER = "HIDETAGS"
        const val INTENT_HIDE_HIDDEN_FILTER = "HIDEHIDDEN"
        const val INTENT_HIDE_CREATE_DATE_FILTER = "HIDECREATEDATE"

        const val INTENT_CREATE_AS_THRESHOLD = "CREATEISTHRESHOLD"

        const val INTENT_USE_SCRIPT_FILTER = "USE_SCRIPT"
        const val INTENT_LUA_MODULE = "MODULE"
        const val INTENT_SCRIPT_FILTER = "LUASCRIPT"
        const val INTENT_SCRIPT_TEST_TASK_FILTER = "LUASCRIPT_TEST_TASK"

        const val INTENT_EXTRA_DELIMITERS = "\n"
    }

    private fun initFromIntent(intent: Intent): Query {
        // Trusted internal handoff (see InternalQueryStore): only definitions stored there may
        // carry Lua filter scripts. When a handoff id is presented, it is the *only* source that
        // is trusted; untrusted extras are ignored entirely.
        val handoffId = intent.getStringExtra(Constants.EXTRA_INTERNAL_QUERY_ID)
        if (handoffId != null) {
            InternalQueryStore.get(TodoApplication.app, handoffId)?.let { storedJson ->
                initFromJSON(JSONObject(storedJson))
            }
            return this
        }

        if (intent.hasExtra(INTENT_JSON)) {
            val jsonFromIntent = intent.getStringExtra(INTENT_JSON)!!
            // Untrusted source: parse everything except the script fields.
            initFromJSON(JSONObject(jsonFromIntent), allowScripts = false)
        } else {
            val projects: String?
            val contexts: String?

            // Older non JSON version of applyFilter. Use legacy loading
            val prios = intent.getStringExtra(INTENT_PRIORITIES_FILTER)
            projects = intent.getStringExtra(INTENT_PROJECTS_FILTER)
            contexts = intent.getStringExtra(INTENT_CONTEXTS_FILTER)
            val sorts = intent.getStringExtra(INTENT_SORT_ORDER)

            // C1 fix: the legacy (non-JSON) intent path never accepts script fields either.

            prioritiesNot = intent.getBooleanExtra(
                INTENT_PRIORITIES_FILTER_NOT, false
            )
            projectsNot = intent.getBooleanExtra(
                INTENT_PROJECTS_FILTER_NOT, false
            )
            contextsNot = intent.getBooleanExtra(
                INTENT_CONTEXTS_FILTER_NOT, false
            )
            hideCompleted = intent.getBooleanExtra(
                INTENT_HIDE_COMPLETED_FILTER, false
            )
            hideFuture = intent.getBooleanExtra(
                INTENT_HIDE_FUTURE_FILTER, false
            )
            hideLists = intent.getBooleanExtra(
                INTENT_HIDE_LISTS_FILTER, false
            )
            hideTags = intent.getBooleanExtra(
                INTENT_HIDE_TAGS_FILTER, false
            )
            hideCreateDate = intent.getBooleanExtra(
                INTENT_HIDE_CREATE_DATE_FILTER, false
            )
            hideHidden = intent.getBooleanExtra(
                INTENT_HIDE_HIDDEN_FILTER, true
            )
            search = intent.getStringExtra(SearchManager.QUERY)
            if (sorts != null && sorts != "") {
                this@Query.sorts = ArrayList(
                    listOf(
                        *sorts.split(INTENT_EXTRA_DELIMITERS.toRegex())
                            .dropLastWhile { it.isEmpty() }.toTypedArray()
                    )
                )
            }
            if (prios != null && prios != "") {
                priorities = Priority.toPriority(
                    listOf(
                        *prios.split(INTENT_EXTRA_DELIMITERS.toRegex())
                            .dropLastWhile { it.isEmpty() }.toTypedArray()
                    )
                )
            }
            if (projects != null && projects != "") {
                this.projects = ArrayList(
                    listOf(
                        *projects.split(INTENT_EXTRA_DELIMITERS.toRegex())
                            .dropLastWhile { it.isEmpty() }.toTypedArray()
                    )
                )
            }
            if (contexts != null && contexts != "") {
                this.contexts = ArrayList(
                    listOf(
                        *contexts.split(INTENT_EXTRA_DELIMITERS.toRegex())
                            .dropLastWhile { it.isEmpty() }.toTypedArray()
                    )
                )
            }
        }

        return this
    }

    private fun initFromPrefs(prefs: SharedPreferences): Query {
        val jsonFromPref = prefs.getString(INTENT_JSON, null)
        if (jsonFromPref != null) {
            initFromJSON(JSONObject(jsonFromPref))
        } else {
            // Older non JSON version of applyFilter. Use legacy loading
            sorts = ArrayList<String>()
            sorts!!.addAll(listOf(*prefs.getString(INTENT_SORT_ORDER, "")!!
                .split(INTENT_EXTRA_DELIMITERS.toRegex()).dropLastWhile { it.isEmpty() }
                .toTypedArray()))
            contexts = ArrayList(
                prefs.getStringSet(
                    INTENT_CONTEXTS_FILTER, null
                ) ?: emptySet<String>()
            )
            priorities = Priority.toPriority(
                ArrayList(
                    prefs.getStringSet(INTENT_PRIORITIES_FILTER, null) ?: emptySet<String>()
                )
            )
            projects = ArrayList(
                prefs.getStringSet(
                    INTENT_PROJECTS_FILTER, null
                ) ?: emptySet<String>()
            )
            contextsNot = prefs.getBoolean(INTENT_CONTEXTS_FILTER_NOT, false)
            prioritiesNot = prefs.getBoolean(INTENT_PRIORITIES_FILTER_NOT, false)
            projectsNot = prefs.getBoolean(INTENT_PROJECTS_FILTER_NOT, false)
            hideCompleted = prefs.getBoolean(INTENT_HIDE_COMPLETED_FILTER, false)
            hideFuture = prefs.getBoolean(INTENT_HIDE_FUTURE_FILTER, false)
            hideLists = prefs.getBoolean(INTENT_HIDE_LISTS_FILTER, false)
            hideTags = prefs.getBoolean(INTENT_HIDE_TAGS_FILTER, false)
            hideCreateDate = prefs.getBoolean(INTENT_HIDE_CREATE_DATE_FILTER, false)
            hideHidden = prefs.getBoolean(INTENT_HIDE_HIDDEN_FILTER, true)
            search = prefs.getString(SearchManager.QUERY, null)
            script = prefs.getString(INTENT_SCRIPT_FILTER, null)
            scriptTestTask = prefs.getString(INTENT_SCRIPT_TEST_TASK_FILTER, null)
        }

        return this
    }
}
