package nl.mpcjanssen.simpletask

import org.luaj.vm2.Globals
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.LoadState
import org.luaj.vm2.compiler.LuaC
import org.luaj.vm2.lib.BaseLib
import org.luaj.vm2.lib.Bit32Lib
import org.luaj.vm2.lib.CoroutineLib
import org.luaj.vm2.lib.StringLib
import org.luaj.vm2.lib.TableLib
import org.luaj.vm2.lib.jse.JseMathLib
import org.luaj.vm2.lib.jse.JseOsLib

/**
 * Builds the sandboxed Luaj environment in which all user/imported Lua scripts run
 *
 * Since script *source* can arrive from files the user imported (which may be untrusted),
 * scripts must not be able to use any of that. The legitimate scripting API (documented in
 * assets/script.*.md) only needs pure-Lua computation, the app-registered `toast`/`log` globals,
 * todolib helpers and `os.time` for due-date comparisons.
 *
 * This object deliberately has **no Android imports**, so the sandbox can be unit-tested on the
 * plain JVM (`app/src/test/.../LuaSandboxTest.kt`) without an emulator.
 */
object LuaSandbox {

    /** The `os` members kept for scripts; everything else is dropped (see class doc). */
    private val OS_KEEP = listOf("time", "date", "difftime", "clock")

    fun create(): Globals {
        val globals = Globals()

        // (1) Compiler infrastructure — REQUIRED: without these installs any
        // globals.load(sourceString) fails with LuaError "No compiler". They add no global
        // capabilities (verified: the global listing of an environment built with them contains
        // no extra names).
        LoadState.install(globals)
        LuaC.install(globals)

        // (2) Bookkeeping table required by the Luaj libraries: every lib finishes loading with
        // `package.loaded.<name> = self` (verified by decompiling TableLib.call and by probe).
        // PackageLib normally creates this table, but we must NOT load PackageLib (it would add
        // `require` and classpath resource loaders). A minimal `package` table with an empty
        // `loaded` sub-table satisfies the libs without exposing anything.
        val packageTable = LuaTable.tableOf()
        packageTable.set("loaded", LuaTable.tableOf())
        globals.set("package", packageTable)

        // Safe standard libraries (same set as standardGlobals minus the dangerous ones).
        globals.load(BaseLib())
        globals.load(TableLib())
        globals.load(StringLib())
        globals.load(CoroutineLib())
        globals.load(Bit32Lib())
        globals.load(JseMathLib())
        globals.load(JseOsLib())

        // (3) Prune `os` to the time functions used by the documented scripting API
        // (os.time appears in the bundled help examples; nothing else from `os` is documented).
        // Dropped: execute, exit, getenv, remove, rename, tmpname, setlocale.
        val os = globals.get("os")
        if (!os.isnil()) {
            val safeOs = LuaTable.tableOf()
            for (member in OS_KEEP) {
                val value = os.get(member)
                if (!value.isnil()) {
                    safeOs.set(member, value)
                }
            }
            globals.set("os", safeOs)
        }

        // (4) BaseLib registers dofile/loadfile; without an io library they must not dangle.
        globals.set("dofile", LuaValue.NIL)
        globals.set("loadfile", LuaValue.NIL)

        // Deliberately NOT loaded: PackageLib (require/classpath loaders), JseIoLib (io.*),
        // LuajavaLib (Java interop). Do not add them back without a security review.
        return globals
    }
}
