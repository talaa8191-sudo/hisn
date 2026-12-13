package com.abdulrhman.hisn;
import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
/** Sorted domain list + suffix-walk lookup (subdomains of a listed domain match). */
public final class Blocklist {
    private final HashSet<String> domains = new HashSet<>();
    public int size() { return domains.size(); }
    public void load(InputStream gz) throws IOException {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new GZIPInputStream(gz), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim().toLowerCase(Locale.ROOT);
                if (!line.isEmpty()) domains.add(line);
            }
        }
    }
    /** Keyword layer (Abdulrhman's rule): any domain containing "porn"
     *  is blocked outright. Other keywords match on labels/tokens to
     *  avoid innocent substrings (essex, sussex, sexton stay allowed). */
    private static final java.util.Set<String> ALLOW = new java.util.HashSet<>(java.util.Arrays.asList(
        "adultswim.com", "essex.ac.uk", "sussex.ac.uk"));
    private static final java.util.Set<String> TOKENS = new java.util.HashSet<>(java.util.Arrays.asList(
        "xxx", "hentai", "erotic", "erotica", "nudity", "nude", "nudes",
        "adult", "adults", "sex", "sexy", "porn", "porno", "nsfw"));
    public boolean keywordBlocked(String d) {
        if (ALLOW.contains(d)) return false;
        // Outright substrings: no common innocent word contains these.
        if (d.contains("porn") || d.contains("hentai") || d.contains("erotic")
            || d.contains("erotica")) return true;
        for (String label : d.split("\\.")) {
            if (label.equals("xxx") || label.contains("xxx")) return true;
            for (String tok : label.split("[-_0-9]+")) {
                if (TOKENS.contains(tok)) return true;
                // sex-compounds: sexvideo, sextube, livesex... but not essex/sexton
                if (tok.matches("sex(video|cam|tube|chat|free|hd|live|online|hub|film|movie|show|site|shop|toy|doll|dating).*")
                    || tok.matches(".*(video|cam|tube|free|hd|live|online|hub|chat)sex")) return true;
                if (tok.startsWith("nude") && !tok.equals("nudelman")) return true;
                if (tok.startsWith("adult") && !tok.equals("adultswim")) return true;
            }
        }
        return false;
    }
    public boolean isBlocked(String qname) {
        if (qname == null) return false;
        String d = qname.toLowerCase(Locale.ROOT);
        if (d.endsWith(".")) d = d.substring(0, d.length() - 1);
        if (keywordBlocked(d)) return true;
        while (true) {
            if (domains.contains(d)) return true;
            int dot = d.indexOf('.');
            if (dot < 0) return false;
            d = d.substring(dot + 1);
            if (d.indexOf('.') < 0) return domains.contains(d);
        }
    }
}
