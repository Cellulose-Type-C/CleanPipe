package org.schabi.newpipe.youtubeaccount

import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs QuickJS itself, with the library of the desktop. */
class QuickJsRuntimeTest {

    private val runtime = QuickJsRuntime()

    @Test
    fun resultIsTheValueOfTheLastStatement() {
        assertEquals("3", runtime.evaluate("var a = 1; var b = 2; String(a + b);"))
    }

    @Test
    fun modernJavaScriptWorks() {
        // What the parser of the solver is written in
        val program = """
            const o = { a: { b: [1, 2, 3] } };
            const sum = o?.a?.b.reduce((x, y) => x + y, 0);
            class Box { #v; constructor(v) { this.#v = v; } get v() { return this.#v; } }
            const text = [..."ab"].map(c => c.toUpperCase()).join('') + new Box(sum).v + [1,2,3].at(-1)
                + Object.hasOwn(o, 'a') + 'x'.replaceAll('x', 'y') + (10n ** 3n) + ('a' ?? 'b');
            text;
        """.trimIndent()

        assertEquals("AB63truey1000a", runtime.evaluate(program))
    }

    @Test
    fun jsonRoundTrips() {
        val program = """
            JSON.stringify({ n: "caf\u00e9 \u2028 \u0000", list: [1, 2, { x: null }] });
        """.trimIndent()

        assertEquals("{\"n\":\"café \u2028 \\u0000\",\"list\":[1,2,{\"x\":null}]}", runtime.evaluate(program))
    }

    @Test
    fun programsDoNotShareAnything() {
        runtime.evaluate("globalThis.secret = 'left over'; 'x';")

        assertEquals("undefined", runtime.evaluate("typeof globalThis.secret;"))
    }

    @Test
    fun thereIsNothingButTheLanguage() {
        assertEquals(
            "undefined undefined undefined",
            runtime.evaluate("[typeof window, typeof require, typeof process].join(' ');")
        )
    }

    @Test
    fun errorOfTheProgramIsAnException() {
        val e = assertThrows(RuntimeException::class.java) { runtime.evaluate("throw new Error('broken program');") }

        assertTrue(e.toString(), e.toString().contains("broken program"))
    }

    @Test
    fun syntaxErrorIsAnException() {
        assertThrows(RuntimeException::class.java) { runtime.evaluate("var = ;") }
    }

    @Test
    fun resultWhichIsNotAStringIsAnException() {
        assertThrows(RuntimeException::class.java) { runtime.evaluate("({ a: 1 });") }
    }

    @Test
    fun deepRecursionWorksWithTheBigStack() {
        // The solver parses with a recursive descent, which goes deep on a big player
        val program = "function f(n) { return n === 0 ? 0 : 1 + f(n - 1); } String(f(20000));"

        assertEquals("20000", runtime.evaluate(program))
    }

    @Test
    fun infiniteRecursionIsAnExceptionAndNotACrash() {
        assertThrows(RuntimeException::class.java) { runtime.evaluate("function f() { return f() + 1; } String(f());") }
    }

    @Test
    fun programWhichUsesTooMuchMemoryIsStopped() {
        val limited = QuickJsRuntime(memoryLimitBytes = 32L * 1024 * 1024)

        assertThrows(RuntimeException::class.java) {
            limited.evaluate("const a = []; while (true) { a.push('x'.repeat(100000) + a.length); } 'x';")
        }
    }

    @Test
    fun programWhichRunsForeverIsStoppedByTheTimeout() {
        val impatient = QuickJsRuntime(timeoutMillis = 500)
        val started = System.nanoTime()

        assertThrows(RuntimeException::class.java) { impatient.evaluate("while (true) {} 'x';") }

        assertTrue((System.nanoTime() - started) < 30_000_000_000L)
    }

    @Test
    fun interruptingTheCallerStopsTheProgram() {
        val failure = AtomicReference<Throwable>()
        val wasInterrupted = AtomicReference<Boolean>()
        val caller = Thread {
            try {
                runtime.evaluate("while (true) {} 'x';")
            } catch (e: Throwable) {
                failure.set(e)
                wasInterrupted.set(Thread.currentThread().isInterrupted)
            }
        }
        caller.start()
        Thread.sleep(500)

        caller.interrupt()
        caller.join(30_000)

        assertFalse(caller.isAlive)
        assertTrue(failure.get() is IllegalStateException)
        assertTrue(wasInterrupted.get() == true)
    }

    @Test
    fun severalProgramsCanRunAtTheSameTime() {
        val results = java.util.Collections.synchronizedList(mutableListOf<String>())
        val threads = (1..4).map { i ->
            Thread { results += runtime.evaluate("var s = 0; for (var i = 0; i < 1000000; i++) s += i; String(s) + '-$i';") }
        }

        threads.forEach(Thread::start)
        threads.forEach(Thread::join)

        assertEquals(setOf("499999500000-1", "499999500000-2", "499999500000-3", "499999500000-4"), results.toSet())
    }
}
