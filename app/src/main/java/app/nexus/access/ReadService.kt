package app.nexus.access

import android.os.Process
import java.io.File
import java.util.Timer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.schedule
import kotlin.system.exitProcess

/** Instantiated only by Shizuku UserService. No shell, user arguments, settings writes or raw replies. */
class ReadService : IReader.Stub() {
    override fun identity() = Process.myUid()
    override fun destroy() { exitProcess(0) }

    @Synchronized override fun read(operation: Int): String {
        val op = Operation.entries.getOrNull(operation) ?: return Inspection(Availability.MISSING).encode()
        val args = op.command.split(" ").toMutableList()
        val binary = File("/system/bin",args.first())
        if (!binary.isFile) return Inspection(Availability.MISSING).encode()
        if (!binary.canExecute()) return Inspection(Availability.DENIED).encode()
        args[0] = binary.path
        val process = try { ProcessBuilder(args).redirectErrorStream(true).start() }
            catch (_: Exception) { return Inspection(Availability.UNCLEAR).encode() }
        val timer = Timer(true)
        val expired = AtomicBoolean()
        timer.schedule(8000L) { expired.set(true); process.destroy(); runCatching { process.inputStream.close() } }
        return try {
            val parser = Parser(op)
            var remaining = 12000000
            process.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    remaining -= line.length+1
                    if (remaining < 0 || expired.get()) { process.destroy(); break }
                    parser.accept(line)
                }
            }
            val code = process.waitFor()
            when {
                expired.get() -> Inspection(Availability.TIMEOUT)
                remaining < 0 -> Inspection(Availability.UNCLEAR,code)
                else -> parser.finish(code)
            }.encode()
        } catch (_: Exception) {
            Inspection(if (expired.get()) Availability.TIMEOUT else Availability.UNCLEAR).encode()
        } finally { timer.cancel(); process.destroy() }
    }
}
