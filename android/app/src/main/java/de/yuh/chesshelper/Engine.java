package de.yuh.chesshelper;

import java.io.*;
import java.util.Locale;

class Engine {
    final String path; java.lang.Process p; BufferedWriter w; BufferedReader r;
    Engine(String path) { this.path = path; }

    void send(String s) throws IOException { w.write(s + "\n"); w.flush(); }

    synchronized String[] best(String fen, int ms) {
        try {
            if (p == null || !p.isAlive()) {
                p = new ProcessBuilder(path).redirectErrorStream(true).start();
                w = new BufferedWriter(new OutputStreamWriter(p.getOutputStream()));
                r = new BufferedReader(new InputStreamReader(p.getInputStream()));
                send("uci");
                String l; while ((l = r.readLine()) != null && !l.startsWith("uciok")) { }
            }
            send("ucinewgame"); send("position fen " + fen); send("go movetime " + ms);
            String line, score = "";
            while ((line = r.readLine()) != null) {
                if (line.startsWith("info") && line.contains(" score ")) {
                    String[] t = line.split(" ");
                    for (int i = 0; i + 2 < t.length; i++) if (t[i].equals("score")) {
                        int v = Integer.parseInt(t[i + 2]);
                        score = t[i + 1].equals("mate") ? "M" + v : String.format(Locale.US, "%+.2f", v / 100.0);
                    }
                }
                if (line.startsWith("bestmove")) return new String[]{line.split(" ")[1], score};
            }
        } catch (Exception e) { close(); return new String[]{"ERR", String.valueOf(e.getMessage())}; }
        close(); return new String[]{"ERR", "Engine beendet"};
    }

    void close() { if (p != null) p.destroy(); p = null; }
}
