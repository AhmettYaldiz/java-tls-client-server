package ppc;

import java.io.*;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Subconjunto HTTP/1.1: longitud explicita y una peticion por conexion. */
public final class Http {
    private Http() {}
    public static final int MAX_BODY = 8192;
    public static final class Failure extends IOException {
        public final int status;
        public Failure(int status, String message) { super(message); this.status = status; }
    }
    public record Message(String first, Map<String,String> headers, byte[] body) {}

    private static String line(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int previous = -1;
        for (int i = 0; i < 8192; i++) {
            int b = in.read();
            if (b < 0) {
                if (out.size() == 0) return null;
                throw new Failure(400, "Linea incompleta");
            }
            if (b == '\n') {
                if (previous != '\r') throw new Failure(400, "Se requiere CRLF");
                byte[] bytes = out.toByteArray();
                return new String(bytes, 0, bytes.length - 1, StandardCharsets.ISO_8859_1);
            }
            out.write(b); previous = b;
        }
        throw new Failure(431, "Linea demasiado larga");
    }
    public static Message read(InputStream in, int bodyLimit) throws IOException {
        String first = line(in);
        if (first == null) throw new EOFException("Conexion sin mensaje");
        Map<String,String> headers = new LinkedHashMap<>();
        int total = first.length();
        for (int count = 0; ; count++) {
            String row = line(in);
            if (row == null) throw new Failure(400, "Cabeceras incompletas");
            total += row.length();
            if (count > 50 || total > 16384) throw new Failure(431, "Demasiadas cabeceras");
            if (row.isEmpty()) break;
            int colon = row.indexOf(':');
            if (colon <= 0) throw new Failure(400, "Cabecera incorrecta");
            String name = row.substring(0, colon).toLowerCase(Locale.ROOT);
            if (!name.matches("[a-z0-9!#$%&'*+.^_`|~-]+")) throw new Failure(400, "Nombre de cabecera incorrecto");
            String value = row.substring(colon + 1).trim();
            if (headers.containsKey(name)) throw new Failure(400, "Cabecera duplicada");
            headers.put(name, value);
        }
        if (headers.containsKey("transfer-encoding")) throw new Failure(501, "Transfer-Encoding no implementado");
        if (headers.containsKey("expect")) throw new Failure(417, "Expect no implementado");
        int length = 0;
        if (headers.containsKey("content-length")) {
            String value = headers.get("content-length");
            if (!value.matches("[0-9]+")) throw new Failure(400, "Longitud incorrecta");
            try { length = Integer.parseInt(value); }
            catch (NumberFormatException e) { throw new Failure(413, "Cuerpo demasiado grande"); }
        }
        if (length > bodyLimit) throw new Failure(413, "Cuerpo demasiado grande");
        byte[] body = in.readNBytes(length);
        if (body.length != length) throw new Failure(400, "Cuerpo incompleto");
        return new Message(first, headers, body);
    }
    public static Map<String,String> form(String input) throws Failure {
        Map<String,String> result = new LinkedHashMap<>();
        if (input == null || input.isEmpty()) return result;
        try {
            for (String pair : input.split("&")) {
                String[] parts = pair.split("=", 2);
                String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
                String value = URLDecoder.decode(parts.length == 2 ? parts[1] : "", StandardCharsets.UTF_8);
                if (result.putIfAbsent(key, value) != null) throw new Failure(400, "Parametro duplicado");
            }
        } catch (IllegalArgumentException e) { throw new Failure(400, "Codificacion incorrecta"); }
        return result;
    }
    public static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
    public static String reason(int status) {
        return switch (status) {
            case 200 -> "OK"; case 400 -> "Bad Request"; case 404 -> "Not Found";
            case 405 -> "Method Not Allowed"; case 408 -> "Request Timeout";
            case 411 -> "Length Required"; case 413 -> "Content Too Large";
            case 415 -> "Unsupported Media Type"; case 417 -> "Expectation Failed";
            case 431 -> "Request Header Fields Too Large"; case 501 -> "Not Implemented";
            case 505 -> "HTTP Version Not Supported"; default -> "Internal Server Error";
        };
    }
    public static void response(OutputStream out, int status, String html, String cookie, boolean secure) throws IOException {
        byte[] body = html.getBytes(StandardCharsets.UTF_8);
        StringBuilder head = new StringBuilder("HTTP/1.1 " + status + " " + reason(status) + "\r\n");
        head.append("Content-Type: text/html; charset=UTF-8\r\nContent-Length: ").append(body.length);
        head.append("\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n");
        if (status == 405) head.append("Allow: GET, POST\r\n");
        if (cookie != null) head.append("Set-Cookie: ").append(secure ? "carrito_tls=" : "carrito_http=")
            .append(cookie).append("; Path=/; HttpOnly; SameSite=Strict").append(secure ? "; Secure" : "").append("\r\n");
        head.append("\r\n");
        out.write(head.toString().getBytes(StandardCharsets.ISO_8859_1)); out.write(body); out.flush();
    }
}
