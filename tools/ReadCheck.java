import app.nexus.access.Inspection;
import app.nexus.access.Operation;
import app.nexus.access.Parser;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Hardware verification of the production parser. No raw lines or field contents are printed. */
public final class ReadCheck {
    public static void main(String[] args) throws Exception {
        if (args.length != 1 || !args[0].matches("[0-9]+")) throw new IllegalArgumentException("Expected ADB transport ID");
        for (var operation : Operation.values()) {
            var parser = new Parser(operation);
            var p = new ProcessBuilder("adb","-t",args[0],"shell",operation.getCommand())
                    .redirectErrorStream(true).start();
            var timer = new java.util.Timer(true);
            timer.schedule(new java.util.TimerTask() {
                public void run() { p.destroyForcibly(); }
            }, 20000L);
            try (var reader = new BufferedReader(new InputStreamReader(p.getInputStream(),StandardCharsets.UTF_8))) {
                int remaining=12_000_000;
                for (String line; (line=reader.readLine())!=null;) {
                    remaining-=line.length()+1;
                    if (remaining<0) throw new IllegalStateException("Output limit");
                    parser.accept(line);
                }
                if (!p.waitFor(1,TimeUnit.SECONDS)) throw new IllegalStateException("Command timeout");
                Inspection result=parser.finish(p.exitValue());
                if (result.getFields().size()>160) throw new AssertionError("Field bound");
                System.out.printf("%s | %s | rc=%d | fields=%d%n",operation.getCommand(),result.getState(),p.exitValue(),result.getFields().size());
            } finally { timer.cancel(); p.destroy(); }
        }
    }
}
