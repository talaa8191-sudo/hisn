package com.abdulrhman.hisn;
import java.io.*;
import java.util.*;
/** Pure DNS wire-format helpers (unit-testable, no Android deps). */
public final class DnsPacket {
    public static final class Query {
        public int id; public String qname; public int qtype; public int questionEnd;
    }
    /** Parse header+first question. Returns null on malformed input. */
    public static Query parse(byte[] data, int len) {
        try {
            if (data == null || len < 12 || len > data.length) return null;
            int qd = u16(data, 4);
            if (qd < 1) return null;
            Query q = new Query();
            q.id = u16(data, 0);
            StringBuilder name = new StringBuilder();
            int pos = 12, guard = 0;
            while (true) {
                if (pos >= len || ++guard > 128) return null;
                int labelLen = data[pos] & 0xff;
                if (labelLen == 0) { pos++; break; }
                if (labelLen > 63 || pos + 1 + labelLen > len) return null;
                if (name.length() > 0) name.append('.');
                for (int i = 0; i < labelLen; i++) {
                    int c = data[pos + 1 + i] & 0xff;
                    if (c < 33 || c > 126) return null;
                    name.append((char) c);
                }
                pos += 1 + labelLen;
            }
            if (pos + 4 > len || name.length() == 0 || name.length() > 253) return null;
            q.qname = name.toString().toLowerCase(Locale.ROOT);
            q.qtype = u16(data, pos);
            q.questionEnd = pos + 4;
            return q;
        } catch (Exception e) { return null; }
    }
    /** Build NXDOMAIN response echoing the question. */
    public static byte[] nxdomain(byte[] query, int len, Query q) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(query, 0, 2);              // id
        int rd = query[2] & 0x01;
        out.write(0x81); out.write(0x83 | (rd << 0)); // QR, RD copied-ish, RA, NXDOMAIN(3)
        out.write(0); out.write(1);          // QDCOUNT
        out.write(0); out.write(0);          // ANCOUNT
        out.write(0); out.write(0);          // NSCOUNT
        out.write(0); out.write(0);          // ARCOUNT
        out.write(query, 12, q.questionEnd - 12);
        return out.toByteArray();
    }
    static int u16(byte[] d, int o) { return ((d[o] & 0xff) << 8) | (d[o+1] & 0xff); }
}
